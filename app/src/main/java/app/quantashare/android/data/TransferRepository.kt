package app.quantashare.android.data

import app.quantashare.android.security.VaultCipher
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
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
import kotlinx.serialization.json.Json

class TransferRepository(private val root: File, private val cipher: VaultCipher, scope: CoroutineScope) {
    private companion object { const val MAX_HISTORY_BYTES = 32 * 1024 * 1024 }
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

    init {
        scope.launch(Dispatchers.IO) {
            try {
                root.mkdirs()
                if (path.exists()) {
                    require(path.length() <= MAX_HISTORY_BYTES.toLong() + VaultCipher.SEALED_OVERHEAD_BYTES)
                    val plain = cipher.decrypt(path.readBytes(), "quanta:history:v1")
                    try {
                        val loaded = json.decodeFromString<AppState>(plain.toString(Charsets.UTF_8))
                        mutable.value = loaded.copy(preferences = loaded.preferences.copy(protectScreens = false, reduceMotion = false), records = loaded.records.map { legacy ->
                            val it = legacy.copy(shareUrl = legacy.shareUrl?.replace("tgstore.100coldice.workers.dev", "quanta-share.100coldice.workers.dev"))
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
        if (result != null) { save(next); mutable.value = next }
        result
    }
    fun progress(id: String, epoch: Long, bytes: Long) {
        val now = System.nanoTime() / 1_000_000
        mutable.update { value -> value.copy(records = value.records.map {
            if (it.id == id && it.epoch == epoch && it.status.running) {
                val elapsed = now - it.sampleAt
                val reset = it.sampleAt == 0L || bytes < it.sampleBytes || elapsed > 15_000
                val sample = elapsed >= 500 && !reset
                val measured = if (sample) ((bytes - it.sampleBytes).coerceAtLeast(0) * 1000 / elapsed.coerceAtLeast(1)) else 0L
                it.copy(progressBytes = bytes.coerceAtLeast(0), bytesPerSecond = if (reset) 0 else if (sample) {
                    if (it.bytesPerSecond == 0L) measured else (it.bytesPerSecond * 2 + measured) / 3
                } else it.bytesPerSecond, sampleAt = if (reset || sample) now else it.sampleAt, sampleBytes = if (reset || sample) bytes else it.sampleBytes)
            } else it
        }) }
    }
    suspend fun cloudIdentity(identity: CloudIdentity?) = mutex.withLock {
        awaitLoaded(); val next = mutable.value.copy(cloudIdentity = identity)
        save(next); mutable.value = next
    }
    suspend fun preferences(transform: (Preferences) -> Preferences) = mutex.withLock {
        awaitLoaded(); val next = mutable.value.copy(preferences = transform(mutable.value.preferences))
        save(next); mutable.value = next
    }
    suspend fun remove(id: String) = mutex.withLock {
        awaitLoaded(); require(record(id)?.status?.pending != true)
        val next = mutable.value.copy(records = mutable.value.records.filterNot { row -> row.id == id })
        save(next); mutable.value = next
    }
    suspend fun reset(keepPreferences: Boolean = false) = mutex.withLock {
        awaitLoaded(); loadError.value = null
        val next = AppState(preferences = if (keepPreferences) mutable.value.preferences else Preferences(), cloudIdentity = if (keepPreferences) mutable.value.cloudIdentity else null); save(next); mutable.value = next
    }
}
