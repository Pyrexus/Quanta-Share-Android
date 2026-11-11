package app.quantashare.android.data

import app.quantashare.android.security.VaultCipher
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class TransferRepository(private val root: File, private val cipher: VaultCipher, scope: CoroutineScope) {
    private companion object { const val MAX_HISTORY_BYTES = 32 * 1024 * 1024 }
    @Serializable private data class StoredCloudPreference(val saveToCloud: Boolean? = null)
    @Serializable private data class StoredPreferences(val preferences: StoredCloudPreference = StoredCloudPreference())
    private val mutex = Mutex()
    private val initialized = CompletableDeferred<Unit>()
    private val json = Json { ignoreUnknownKeys = true }
    private val mutable = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = mutable.asStateFlow()
    private val loadError = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = loadError.asStateFlow()
    private val mutableReady = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = mutableReady.asStateFlow()
    private val path = File(root, "history.vault")
    private data class Meter(val epoch: Long, val status: TransferStatus, val sampler: TransferSpeedSampler)
    private val meters = ConcurrentHashMap<String, Meter>()

    init {
        scope.launch(Dispatchers.IO) {
            try {
                root.mkdirs()
                if (path.exists()) {
                    require(path.length() <= MAX_HISTORY_BYTES.toLong() + VaultCipher.SEALED_OVERHEAD_BYTES)
                    val plain = cipher.decrypt(path.readBytes(), "quanta:history:v1")
                    try {
                        val serialized = plain.toString(Charsets.UTF_8)
                        val loaded = json.decodeFromString<AppState>(serialized)
                        // Older vaults omitted the previous true default. Keep that
                        // choice for linked accounts; future vaults encode it explicitly.
                        val storedCloudPreference = json.decodeFromString<StoredPreferences>(serialized).preferences.saveToCloud
                        val cloudSaving = storedCloudPreference ?: (loaded.cloudIdentity?.firebaseUid != null)
                        mutable.value = loaded.copy(preferences = loaded.preferences.copy(protectScreens = false, reduceMotion = false, saveToCloud = cloudSaving), records = loaded.records.map { legacy ->
                            val it = legacy.copy(shareUrl = legacy.shareUrl?.replace("tgstore.100coldice.workers.dev", "quanta-share.100coldice.workers.dev"),
                                cloudProfileId = legacy.cloudProfileId ?: loaded.cloudIdentity?.id,
                                bytesPerSecond = 0, sampleAt = 0)
                            when {
                                it.status == TransferStatus.CANCELLING -> it.copy(status = TransferStatus.PAUSED,
                                    error = "Cancellation was interrupted. Cancel again to confirm cleanup, or resume when you are ready.", errorCode = "CANCEL_UNCONFIRMED")
                                it.status.running -> it.copy(status = TransferStatus.PAUSED, error = "Transfer interrupted. Resume when you are ready.")
                                else -> it
                            }
                        })
                    } finally { plain.fill(0) }
                }
            } catch (_: Exception) { loadError.value = "Your saved history could not be unlocked. Reset local history to continue." }
            finally { mutableReady.value = true; initialized.complete(Unit) }
        }
    }
    suspend fun awaitLoaded() { initialized.await() }
    fun record(id: String): TransferRecord? = state.value.records.find { it.id == id }
    /** Local URIs are hints only. Callers must validate readability and fall back to the cloud. */
    fun localSource(token: String, fileId: String? = null): String? = state.value.records.asSequence()
        .filter { it.status == TransferStatus.COMPLETE && (it.shareToken == token ||
            it.shortUrl?.substringAfterLast('/') == token || fileId != null && it.fileId == fileId) }
        .mapNotNull { if (it.kind == TransferKind.DOWNLOAD) it.destinationUri else it.localUri }
        .firstOrNull()
    private fun save(value: AppState) {
        check(loadError.value == null) { "Local history needs to be reset" }
        val plain = json.encodeToString(value).toByteArray(Charsets.UTF_8)
        require(plain.size <= MAX_HISTORY_BYTES) { "Local history is full. Remove older entries to continue." }
        val sealed = try { cipher.encrypt(plain, "quanta:history:v1") } finally { plain.fill(0) }
        val temp = File(root, "history.vault.tmp")
        FileOutputStream(temp).use { it.write(sealed); it.fd.sync() }
        Files.move(temp.toPath(), path.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
    suspend fun add(records: List<TransferRecord>) = mutex.withLock {
        awaitLoaded(); check(error.value == null)
        require(records.all { record(it.id) == null } && records.map { it.id }.distinct().size == records.size)
        val next = mutable.value.copy(records = records + mutable.value.records)
        save(next); mutable.value = next
    }
    suspend fun update(id: String, epoch: Long? = null, transform: (TransferRecord) -> TransferRecord): TransferRecord? = mutex.withLock {
        awaitLoaded()
        var result: TransferRecord? = null
        val next = mutable.value.let { value -> value.copy(records = value.records.map { old ->
            if (old.id == id && (epoch == null || old.epoch == epoch)) transform(old).let { transformed ->
                if (transformed.status != old.status || transformed.epoch != old.epoch) transformed.copy(bytesPerSecond = 0, sampleAt = 0, sampleBytes = transformed.progressBytes) else transformed
            }.also { result = it } else old
        }) }
        if (result != null) {
            save(next); mutable.value = next
            result?.let { row -> meters[row.id]?.takeIf { it.epoch != row.epoch || it.status != row.status }?.let { meters.remove(row.id, it) } }
        }
        result
    }
    fun progress(id: String, epoch: Long, bytes: Long) {
        val now = System.nanoTime() / 1_000_000
        val row = record(id)?.takeIf { it.epoch == epoch && it.status.running } ?: return
        val meter = meters.compute(id) { _, old ->
            old?.takeIf { it.epoch == epoch && it.status == row.status }
                ?: Meter(epoch, row.status, TransferSpeedSampler(row.progressBytes, now))
        } ?: return
        meter.sampler.record(bytes.coerceAtLeast(0))
        publishSample(id, epoch, meter, now)
    }
    /** The transfer's timer also samples idle periods so stalls do not keep showing stale speed. */
    fun sampleProgress(id: String, epoch: Long): TransferRecord? {
        val row = record(id)?.takeIf { it.epoch == epoch && it.status.running } ?: return null
        val now = System.nanoTime() / 1_000_000
        val meter = meters.compute(id) { _, old -> old?.takeIf { it.epoch == epoch && it.status == row.status }
            ?: Meter(epoch, row.status, TransferSpeedSampler(row.progressBytes, now)) } ?: return row
        publishSample(id, epoch, meter, now)
        return record(id)?.takeIf { it.epoch == epoch && it.status.running }
    }
    private fun publishSample(id: String, epoch: Long, meter: Meter, now: Long) {
        val sample = meter.sampler.sample(now) ?: return
        mutable.update { value -> value.copy(records = value.records.map { row ->
            if (row.id == id && row.epoch == epoch && row.status == meter.status)
                row.copy(progressBytes = if (row.size >= 0) minOf(sample.bytes, row.size) else sample.bytes,
                    bytesPerSecond = sample.bytesPerSecond, sampleAt = sample.at, sampleBytes = sample.bytes)
            else row
        }) }
    }
    suspend fun cloudIdentity(identity: CloudIdentity?, legacyOwnerId: String? = null) = mutex.withLock {
        awaitLoaded()
        val signed = identity?.firebaseUid != null
        val next = mutable.value.copy(cloudIdentity = identity,
            legacyCloudToken = if (signed) null else mutable.value.legacyCloudToken,
            preferences = when {
                signed -> mutable.value.preferences.copy(displayName = checkNotNull(identity).name)
                identity == null -> mutable.value.preferences.copy(displayName = "", saveToCloud = false)
                else -> mutable.value.preferences
            },
            records = if (signed && legacyOwnerId != null) mutable.value.records.map { row ->
                if (row.cloudProfileId == legacyOwnerId) row.copy(cloudProfileId = checkNotNull(identity).id) else row
            } else mutable.value.records)
        save(next); mutable.value = next
    }
    /** Apply an edit without restoring a captured session or reviving a signed-out account. */
    suspend fun updateCloudName(profileId: String, firebaseUid: String, name: String): CloudIdentity? = mutex.withLock {
        awaitLoaded()
        val current = mutable.value.cloudIdentity?.takeIf { it.id == profileId && it.firebaseUid == firebaseUid } ?: return@withLock null
        val identity = current.copy(name = name)
        val next = mutable.value.copy(cloudIdentity = identity, preferences = mutable.value.preferences.copy(displayName = name))
        save(next); mutable.value = next
        identity
    }
    suspend fun preserveLegacyToken(token: String?) = mutex.withLock {
        awaitLoaded(); val next = mutable.value.copy(legacyCloudToken = token)
        save(next); mutable.value = next
    }
    suspend fun preferences(transform: (Preferences) -> Preferences) = mutex.withLock {
        awaitLoaded(); val next = mutable.value.copy(preferences = transform(mutable.value.preferences))
        save(next); mutable.value = next
    }
    suspend fun remove(id: String): Unit = mutex.withLock {
        awaitLoaded(); require(record(id)?.status?.pending != true)
        val next = mutable.value.copy(records = mutable.value.records.filterNot { row -> row.id == id })
        save(next); mutable.value = next; meters.remove(id)
        Unit
    }
    suspend fun reset(keepPreferences: Boolean = false) = mutex.withLock {
        awaitLoaded(); loadError.value = null
        val next = AppState(preferences = if (keepPreferences) mutable.value.preferences else Preferences(), cloudIdentity = if (keepPreferences) mutable.value.cloudIdentity else null,
            legacyCloudToken = if (keepPreferences) mutable.value.legacyCloudToken else null); save(next); mutable.value = next; meters.clear()
    }
}
