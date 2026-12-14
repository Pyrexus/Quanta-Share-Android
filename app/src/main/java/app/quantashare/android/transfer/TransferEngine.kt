package app.quantashare.android.transfer

import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.network.ApiException
import app.quantashare.android.network.Completion
import app.quantashare.android.network.DownloadMetadata
import app.quantashare.android.network.ProtocolException
import app.quantashare.android.network.QuantaApi
import app.quantashare.android.network.UploadState
import app.quantashare.android.network.replaySafe
import app.quantashare.android.network.recoverTransfer
import app.quantashare.android.security.EncryptedFileCache
import app.quantashare.android.util.DOWNLOAD_RANGE_BYTES
import app.quantashare.android.util.ENCRYPTED_RECORD_BYTES
import app.quantashare.android.util.FileRules
import app.quantashare.android.util.MAX_SAFE_BYTES
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class TransferFailure(val code: String, message: String) : IOException(message)
private class Superseded : CancellationException("Transfer control changed")
fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

/** Bounded memory, authenticated local snapshots, durable checkpoints, and epoch-based controls. */
class TransferEngine(
    private val repository: TransferRepository,
    private val cache: EncryptedFileCache,
    private val api: QuantaApi,
    private val content: ContentAccess,
    private val refreshCloudIdentity: (suspend () -> CloudIdentity?)? = null,
) {
    private val slots = Semaphore(2)
    private val locks = ConcurrentHashMap<String, Mutex>()
    private data class Running(val epoch: Long, val job: Job)
    private val running = ConcurrentHashMap<String, Running>()

    // Scheduler cancellation can be asynchronous. Interrupt this exact attempt's
    // sockets and backoff immediately, leaving any newer attempt untouched.
    internal fun interrupt(id: String, epoch: Long) {
        running[id]?.takeIf { it.epoch == epoch }?.job?.cancel(Superseded())
    }

    suspend fun <T> locked(id: String, block: suspend () -> T): T = locks.getOrPut(id) { Mutex() }.withLock { block() }

    suspend fun run(id: String, epoch: Long, notify: (TransferRecord) -> Unit = {}) = withContext(Dispatchers.IO) {
        repository.awaitLoaded()
        val heartbeat = launch {
            while (isActive) {
                repository.sampleProgress(id, epoch)?.let(notify)
                delay(250)
            }
        }
        try { slots.withPermit {
            locked(id) {
                val attempt = Running(epoch, checkNotNull(currentCoroutineContext()[Job]))
                running[id] = attempt
                try {
                    val initial = repository.record(id) ?: return@locked
                    if (initial.epoch != epoch || initial.status !in setOf(TransferStatus.QUEUED, TransferStatus.PAUSED)) return@locked
                    if (initial.status == TransferStatus.PAUSED) repository.update(id, epoch) { it.copy(status = TransferStatus.QUEUED) }
                    if (initial.kind == TransferKind.UPLOAD) upload(id, epoch, notify) else download(id, epoch, notify)
                } catch (cancelled: CancellationException) {
                    withContext(NonCancellable) {
                        repository.update(id, epoch) { row ->
                            if (row.status.pending && row.status != TransferStatus.CANCELLING) row.copy(status = TransferStatus.PAUSED, error = "Transfer paused. Resume when you are ready.") else row
                        }
                    }
                    throw cancelled
                } catch (error: Exception) {
                    val (code, message) = when (error) {
                        is TransferFailure -> error.code to (error.message ?: "The transfer could not finish.")
                        is ApiException -> error.code to (error.message ?: "The service is unavailable.")
                        is ProtocolException -> "RESPONSE_INVALID" to (error.message ?: "The server response could not be verified.")
                        is GeneralSecurityException, is IllegalArgumentException -> "LOCAL_INTEGRITY" to "The private file copy could not be verified. Remove this transfer and choose the file again."
                        is SecurityException -> "SOURCE_PERMISSION" to "Android could not open this file. Choose it again or select another save location."
                        is IOException -> "CONNECTION_LOST" to "The connection or file access was interrupted. Your progress is saved; resume to try again."
                        else -> "TRANSFER_FAILED" to "The transfer could not finish. Your progress is saved; try again."
                    }
                    repository.update(id, epoch) { if (it.status == TransferStatus.COMPLETE) it else it.copy(status = TransferStatus.FAILED, error = message, errorCode = code) }?.let(notify)
                } finally { running.remove(id, attempt) }
            }
        } } finally { heartbeat.cancel() }
    }
    private suspend fun row(id: String, epoch: Long): TransferRecord {
        currentCoroutineContext().ensureActive()
        return repository.record(id)?.takeIf { it.epoch == epoch && it.status.pending && it.status != TransferStatus.CANCELLING } ?: throw Superseded()
    }
    private suspend fun change(id: String, epoch: Long, notify: (TransferRecord) -> Unit, transform: (TransferRecord) -> TransferRecord): TransferRecord {
        row(id, epoch)
        return repository.update(id, epoch, transform)?.also(notify) ?: throw Superseded()
    }
    private fun progress(id: String, epoch: Long, bytes: Long) {
        repository.progress(id, epoch, bytes)
    }
    private suspend fun snapshot(id: String, epoch: Long, notify: (TransferRecord) -> Unit): TransferRecord {
        var item = row(id, epoch)
        if (item.cacheReady) {
            if (!cache.exists(id)) throw TransferFailure("SOURCE_UNAVAILABLE", "The private file copy is missing. Remove this transfer and choose the file again.")
            return item
        }
        change(id, epoch, notify) { it.copy(status = TransferStatus.PREPARING, progressBytes = 0, cachedBytes = 0, error = null, errorCode = null) }
        if (item.size > 0 && item.size > cache.usableSpace() - 3L * ENCRYPTED_RECORD_BYTES) throw TransferFailure("STORAGE_FULL", "Not enough space for a private transfer copy. Free some device storage, then resume.")
        val source = item.sourceUri ?: throw TransferFailure("SOURCE_UNAVAILABLE", "Choose this file again to upload it.")
        cache.create(id)
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(ENCRYPTED_RECORD_BYTES)
        var bytes = 0L
        var index = 0L
        try {
            content.source(source).use { input ->
                while (true) {
                    row(id, epoch)
                    val count = readChunk(input, buffer)
                    if (count == 0) break
                    if (bytes > MAX_SAFE_BYTES - count) throw TransferFailure("SIZE_UNSUPPORTED", "This file exceeds the service's byte representation. Choose a smaller file.")
                    if (cache.usableSpace() < count + 3L * ENCRYPTED_RECORD_BYTES) throw TransferFailure("STORAGE_FULL", "Device storage is full. Free some space, then resume.")
                    val chunk = if (count == buffer.size) buffer else buffer.copyOf(count)
                    try { index = cache.append(id, chunk, index); hash.update(chunk) }
                    finally { if (chunk !== buffer) chunk.fill(0) }
                    bytes += count; progress(id, epoch, bytes)
                }
            }
        } finally { buffer.fill(0) }
        item = change(id, epoch, notify) { it.copy(cacheReady = true, cachedBytes = bytes, size = bytes, sha256 = hash.digest().hex(), sourceUri = null,
            localUri = it.localUri ?: source, progressBytes = 0) }
        return item
    }
    private suspend fun upload(id: String, epoch: Long, notify: (TransferRecord) -> Unit) {
        var item = row(id, epoch)
        if (item.cacheReady && !cache.exists(id)) throw TransferFailure("SOURCE_UNAVAILABLE", "The private file copy is missing. Remove this transfer and choose the file again.")
        // A provider without a declared length still needs a complete snapshot
        // to establish the upload manifest. Known lengths can start immediately.
        if (item.size < 0) item = snapshot(id, epoch, notify)
        item = change(id, epoch, notify) { it.copy(status = TransferStatus.UPLOADING, error = null, errorCode = null, progressBytes = minOf(it.nextPart * it.partSize, it.size)) }
        var retryVerification = false
        if (item.uploadId != null && item.uploadToken != null) {
            var status = recover(id, epoch, notify) { api.uploadState(checkNotNull(item.uploadId), checkNotNull(item.uploadToken)) }
            if (status.state == "aborted" || (status.state in setOf("pending", "uploading") && status.expires_at <= System.currentTimeMillis())) {
                item = change(id, epoch, notify) { it.copy(uploadId = null, uploadToken = null, uploadTransport = null, partSize = 0, nextPart = 0, progressBytes = 0) }
            } else {
                if (status.part_size != item.partSize || status.total_parts != FileRules.parts(item.size, item.partSize)) throw ProtocolException()
                item = change(id, epoch, notify) { it.copy(uploadTransport = status.upload_transport ?: it.uploadTransport) }
                retryVerification = status.finalization_error != null
                if (status.state in setOf("completing", "completed")) {
                    item = change(id, epoch, notify) { it.copy(nextPart = status.total_parts, progressBytes = it.size) }
                } else {
                    if (status.state !in setOf("pending", "uploading")) throw ProtocolException()
                    var next = contiguous(status, 0)
                    while (status.next_cursor != null && next == status.next_cursor?.toLongOrNull()) {
                        val cursor = status.next_cursor
                        status = recover(id, epoch, notify) { api.uploadState(checkNotNull(item.uploadId), checkNotNull(item.uploadToken), cursor) }
                        next = contiguous(status, next)
                    }
                    item = change(id, epoch, notify) { it.copy(nextPart = next, progressBytes = minOf(next * it.partSize, it.size)) }
                }
            }
        }
        if (item.uploadId == null || item.uploadToken == null) {
            item = initializeUpload(id, epoch, notify, item)
        }
        if (item.uploadTransport != "websocket" && !item.cacheReady) {
            val declaredSize = item.size
            item = snapshot(id, epoch, notify)
            // Older servers may not advertise the stream. No part has been sent
            // yet when a newly prepared snapshot establishes a different size.
            if (item.size != declaredSize) {
                if (item.nextPart != 0L) throw TransferFailure("FILE_CHANGED", "The selected file changed during upload. Choose it again.")
                recover(id, epoch, notify) { api.abort(checkNotNull(item.uploadId), checkNotNull(item.uploadToken)) }
                item = change(id, epoch, notify) { it.copy(uploadId = null, uploadToken = null, uploadTransport = null, partSize = 0, nextPart = 0) }
                item = initializeUpload(id, epoch, notify, item)
            }
            item = change(id, epoch, notify) { it.copy(status = TransferStatus.UPLOADING, progressBytes = minOf(it.nextPart * it.partSize, it.size)) }
        }
        val total = FileRules.parts(item.size, item.partSize)
        if (item.uploadTransport == "websocket") {
            val context = currentCoroutineContext()
            val sourceUri = item.sourceUri
            ProgressiveUploadSource(cache, id, item.size, {
                if (sourceUri == null && item.size == 0L && item.cacheReady) ByteArrayInputStream(ByteArray(0))
                else content.source(sourceUri ?: throw TransferFailure("SOURCE_UNAVAILABLE", "Choose this file again to finish uploading it."))
            }, {
                context.ensureActive()
                val current = repository.record(id)
                if (current == null || current.epoch != epoch || !current.status.pending || current.status == TransferStatus.CANCELLING) throw Superseded()
            }).use { source ->
                try {
                    if (item.cacheReady && !source.completed || item.sha256 != null && source.sha256 != null && item.sha256 != source.sha256)
                        throw TransferFailure("LOCAL_INTEGRITY", "The private file copy could not be verified. Choose the file again.")
                    if (item.nextPart < total) recover(id, epoch, notify) {
                        change(id, epoch, notify) { it.copy(error = null, errorCode = null) }
                        var firstCheckpoint = true
                        api.streamUpload(checkNotNull(item.uploadId), checkNotNull(item.uploadToken), item.size, item.partSize,
                            { offset -> source.open(offset) }, { received -> progress(id, epoch, received) }, { committed ->
                                item = change(id, epoch, notify) { it.copy(nextPart = if (committed == it.size) total else committed / it.partSize,
                                    cachedBytes = source.cachedBytes, cacheReady = source.completed, sha256 = source.sha256,
                                    progressBytes = if (firstCheckpoint) committed else maxOf(it.progressBytes, committed), error = null, errorCode = null) }
                                firstCheckpoint = false
                            })
                    }
                    if (!source.completed) throw TransferFailure("LOCAL_INTEGRITY", "The saved upload copy is incomplete. Choose the file again.")
                } finally {
                    // The journal syncs bytes before sending. It also recovers
                    // complete records after a crash between this metadata save.
                    withContext(NonCancellable) {
                        repository.update(id, epoch) { it.copy(cachedBytes = source.cachedBytes, cacheReady = source.completed, sha256 = source.sha256,
                            sourceUri = if (source.completed) null else it.sourceUri, localUri = it.localUri ?: sourceUri) }?.let { item = it }
                    }
                }
            }
        } else if (item.nextPart < total) coroutineScope {
            // Hash one part ahead while the current part travels, using a single sequential
            // reader. Requests and acknowledged checkpoints stay ordered and resumable.
            cache.open(id, item.nextPart * item.partSize).use { hashInput ->
                var pendingHash: Deferred<String>? = async { hash(hashInput, minOf(item.partSize, item.size - item.nextPart * item.partSize)) }
                while (item.nextPart < total) {
                    row(id, epoch)
                    val number = item.nextPart
                    val offset = number * item.partSize
                    val count = minOf(item.partSize, item.size - offset)
                    val partHash = checkNotNull(pendingHash).await()
                    val nextOffset = offset + count
                    pendingHash = if (number + 1 < total) async { hash(hashInput, minOf(item.partSize, item.size - nextOffset)) } else null
                    var lastPutAt = System.nanoTime() / 1_000_000
                    recover(id, epoch, notify) { retrying ->
                        row(id, epoch)
                        if (retrying) {
                            // The response may be lost after the server has committed.
                            // Poll its checkpoint before sending the same bytes again.
                            val state = api.uploadState(checkNotNull(item.uploadId), checkNotNull(item.uploadToken), number.toString())
                            if (state.part_size != item.partSize || state.total_parts != total) throw ProtocolException()
                            if (state.state in setOf("completing", "completed")) return@recover
                            if (state.state !in setOf("pending", "uploading") || state.expires_at <= System.currentTimeMillis())
                                throw TransferFailure("UPLOAD_EXPIRED", "This upload session ended. Your private copy is safe; resume to start a new session.")
                            val saved = state.parts.firstOrNull { it.part_number == number }
                            if (saved?.hash != null && saved.hash != partHash || saved?.size != null && saved.size != count) throw ProtocolException("The server's saved part does not match this file.")
                            if (saved?.status == "ready") return@recover
                            // An abandoned writer remains "writing" until a new PUT
                            // reclaims its server lease. Probe at most once a minute;
                            // the server still decides whether that lease is active.
                            if (saved?.status == "writing" && System.nanoTime() / 1_000_000 - lastPutAt < 60_000)
                                throw ApiException("PART_BUSY", 409, 2)
                        }
                        change(id, epoch, notify) { it.copy(error = null, errorCode = null) }
                        lastPutAt = System.nanoTime() / 1_000_000
                        coroutineScope {
                            val sent = CompletableDeferred<Unit>()
                            val waiting = launch {
                                sent.await()
                                // Avoid flashing a separate phase for fast receipts.
                                delay(750)
                                change(id, epoch, notify) { it.copy(error = "Waiting for storage confirmation…", errorCode = "UPLOAD_ACK") }
                            }
                            try {
                                api.putPart(checkNotNull(item.uploadId), checkNotNull(item.uploadToken), number, count, partHash,
                                    { cache.open(id, offset) }, { progress(id, epoch, offset + it) }, { sent.complete(Unit); Unit })
                            } finally { waiting.cancelAndJoin() }
                        }
                    }
                    item = change(id, epoch, notify) { it.copy(nextPart = number + 1, progressBytes = offset + count, error = null, errorCode = null) }
                }
            }
        }
        item = change(id, epoch, notify) { it.copy(status = TransferStatus.VERIFYING, progressBytes = it.size, error = null, errorCode = null) }
        var checks = 0
        while (true) {
            row(id, epoch)
            val result = recover(id, epoch, notify) { api.complete(checkNotNull(item.uploadId), checkNotNull(item.uploadToken), retryVerification) }
            retryVerification = false
            when (result) {
                is Completion.Pending -> {
                    if (++checks > 300) throw TransferFailure("VERIFICATION_PENDING", "Verification is taking longer than usual. Resume later to check the result.")
                    delay(result.retryAfterSeconds * 1000)
                }
                is Completion.Published -> {
                    if (result.value.file.size != item.size) throw ProtocolException("The uploaded file size could not be verified. Resume to check again.")
                    // Completion is authenticated with the upload capability. Its stored
                    // digest remains usable even after an outward link expires or is claimed.
                    val metadata = if (result.value.file.sha256 == null) recover(id, epoch, notify) { api.head(result.value.share.token) } else null
                    if (metadata?.size?.let { it != item.size } == true || (result.value.file.sha256 ?: metadata?.sha256) != item.sha256)
                        throw TransferFailure("HASH_MISMATCH", "File verification failed. The share link was not added to your library.")
                    change(id, epoch, notify) { it.copy(status = TransferStatus.COMPLETE, shareToken = result.value.share.token, shareUrl = result.value.share.url,
                        shortUrl = result.value.share.short_url, fileId = result.value.file.id, shareExpiresAt = result.value.share.expires_at, oneTimeShare = result.value.share.one_time, cacheReady = false, cachedBytes = 0, etag = metadata?.etag, error = null, errorCode = null,
                        uploadId = if ((!it.saveToCloud || it.cloudProfileId == null) && it.batchId == null) null else it.uploadId,
                        uploadToken = if ((!it.saveToCloud || it.cloudProfileId == null) && it.batchId == null) null else it.uploadToken) }
                    runCatching { cache.delete(id) }
                    CloudPublishing.sync(repository, api, refreshCloudIdentity)
                    return
                }
            }
        }
    }
    private suspend fun initializeUpload(id: String, epoch: Long, notify: (TransferRecord) -> Unit, item: TransferRecord): TransferRecord {
        if (repository.state.value.cloudIdentity?.firebaseUid != null) refreshCloudIdentity?.invoke()
        val identity = repository.state.value.cloudIdentity?.takeIf { it.id == item.cloudProfileId }
        if (item.saveToCloud && item.cloudProfileId != null && (identity == null || identity.firebaseUid == null || identity.expiresAt <= System.currentTimeMillis()))
            throw TransferFailure("LOGIN_REQUIRED", "Sign in to the account that started this upload, then resume to save it to Cloud.")
        val session = api.initialize(item.name, item.size, item.mime, identity?.token, item.senderName == null, item.shareExpiresIn, item.oneTimeShare)
        return change(id, epoch, notify) { it.copy(uploadId = session.id, uploadToken = session.upload_token, uploadTransport = session.upload_transport, partSize = session.part_size, nextPart = 0) }
    }
    private suspend fun <T> recover(id: String, epoch: Long, notify: (TransferRecord) -> Unit, block: suspend (Boolean) -> T): T = recoverTransfer(
        onRetry = { error, seconds ->
            if (error is TransferFailure) throw error
            val message = if (error is ApiException && error.code == "PART_BUSY")
                "The server is reconnecting this upload. Continuing automatically…"
            else "Connection interrupted. Retrying automatically in ${seconds}s…"
            change(id, epoch, notify) { it.copy(error = message, errorCode = "UPLOAD_RETRY") }
        },
    ) { retrying ->
        row(id, epoch)
        block(retrying)
    }
    private fun contiguous(state: UploadState, start: Long): Long {
        var next = start
        for (part in state.parts.sortedBy { it.part_number }) {
            if (part.part_number < next) continue
            if (part.part_number != next || part.status != "ready") break
            next++
        }
        return next
    }
    private suspend fun download(id: String, epoch: Long, notify: (TransferRecord) -> Unit) {
        var item = change(id, epoch, notify) { it.copy(status = TransferStatus.DOWNLOADING, progressBytes = it.cachedBytes, error = null, errorCode = null) }
        val token = item.shareToken ?: throw TransferFailure("LINK_INVALID", "Paste a valid Quanta Share link.")
        if (!item.cacheReady) {
            suspend fun cloudAccess(): app.quantashare.android.network.CloudAccess? {
                val fileId = item.privateCloudFileId ?: return null
                refreshCloudIdentity?.invoke()
                val identity = repository.state.value.cloudIdentity?.takeIf { it.id == item.cloudProfileId && it.firebaseUid != null }
                    ?: throw TransferFailure("LOGIN_REQUIRED", "Sign in to the account that owns this Cloud file, then resume.")
                return app.quantashare.android.network.CloudAccess(fileId, identity.token)
            }
            if (item.oneTimeShare && item.privateCloudFileId == null && item.downloadSessionExpiresAt == null) {
                if (item.downloadSession == null) {
                    val secret = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
                    val proposed = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(secret)
                    secret.fill(0)
                    item = change(id, epoch, notify) { it.copy(downloadSession = proposed) }
                }
                val session = replaySafe { api.downloadSession(token, checkNotNull(item.downloadSession)) }
                item = change(id, epoch, notify) { it.copy(downloadSession = session.session_token, downloadSessionExpiresAt = session.expires_at) }
            }
            val metadata = replaySafe { api.head(token, item.downloadSession, cloudAccess()) }
            if (item.size >= 0 && metadata.size != item.size || item.etag != null && metadata.etag != item.etag) throw TransferFailure("FILE_CHANGED", "The file changed. Remove this download and start it again.")
            item = change(id, epoch, notify) { it.copy(size = metadata.size, etag = metadata.etag, sha256 = metadata.sha256) }
            if (metadata.size - item.cachedBytes > cache.usableSpace() - 3L * ENCRYPTED_RECORD_BYTES) throw TransferFailure("STORAGE_FULL", "Not enough space for a verified download. Free device storage, then resume.")
            var index = cache.truncate(id, item.cachedBytes)
            val digest = MessageDigest.getInstance("SHA-256")
            cache.open(id).use { input -> digestInput(input, digest, item.cachedBytes) }
            if (item.cachedBytes < metadata.size) coroutineScope {
                fun fetch(start: Long): Deferred<ByteArray> = async {
                    val end = minOf(start + DOWNLOAD_RANGE_BYTES - 1, metadata.size - 1)
                    replaySafe { row(id, epoch); api.range(token, metadata, start, end, item.downloadSession, cloudAccess()) { progress(id, epoch, start + it) } }
                }
                var pending: Deferred<ByteArray>? = fetch(item.cachedBytes)
                try {
                    while (item.cachedBytes < metadata.size) {
                        row(id, epoch)
                        val start = item.cachedBytes
                        val end = minOf(start + DOWNLOAD_RANGE_BYTES - 1, metadata.size - 1)
                        val bytes = checkNotNull(pending).await()
                        pending = null
                        try {
                            // At most one range is prefetched. Its bytes are committed in order,
                            // after authenticated encryption and a durable checkpoint.
                            if (end + 1 < metadata.size) pending = fetch(end + 1)
                            row(id, epoch)
                            index = cache.append(id, bytes, index); digest.update(bytes)
                            progress(id, epoch, end + 1)
                            item = change(id, epoch, notify) { it.copy(cachedBytes = end + 1, progressBytes = maxOf(it.progressBytes, end + 1)) }
                        } finally { bytes.fill(0) }
                    }
                } finally {
                    withContext(NonCancellable) {
                        pending?.let { task -> task.cancel(); runCatching { task.await() }.getOrNull()?.fill(0) }
                    }
                }
            }
            change(id, epoch, notify) { it.copy(status = TransferStatus.VERIFYING) }
            if (digest.digest().hex() != metadata.sha256) throw TransferFailure("HASH_MISMATCH", "Download verification failed. Remove this transfer and try the link again.")
            item = change(id, epoch, notify) { it.copy(cacheReady = true) }
        }
        val destination = item.destinationUri ?: throw TransferFailure("SAVE_FAILED", "Choose a location to save your verified file.")
        change(id, epoch, notify) { it.copy(status = TransferStatus.SAVING, progressBytes = 0) }
        val buffer = ByteArray(64 * 1024)
        try {
            content.destination(destination).use { output ->
                cache.open(id).use { input ->
                    var copied = 0L
                    while (true) {
                        row(id, epoch)
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        output.write(buffer, 0, count); copied += count; progress(id, epoch, copied)
                    }
                    if (copied != item.size) throw TransferFailure("LOCAL_INTEGRITY", "The private download copy is incomplete. Restart the download.")
                    output.flush()
                }
            }
        } finally { buffer.fill(0) }
        change(id, epoch, notify) { it.copy(status = TransferStatus.COMPLETE, progressBytes = it.size, cacheReady = false, cachedBytes = 0, downloadSession = null, downloadSessionExpiresAt = null, error = null, errorCode = null) }
        runCatching { cache.delete(id) }
    }
    private suspend fun readChunk(input: InputStream, buffer: ByteArray): Int = coroutineScope {
        // Unknown-length and legacy uploads can block in a document provider.
        // Close the descriptor from the waiting coroutine to unblock its read.
        val reader = async(Dispatchers.IO) {
            var position = 0
            while (position < buffer.size) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer, position, buffer.size - position)
                if (count < 0) break
                if (count > 0) position += count
            }
            position
        }
        try { reader.await() }
        finally { if (!reader.isCompleted) runCatching { input.close() } }
    }
    private suspend fun hash(input: InputStream, count: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digestInput(input, digest, count)
        return digest.digest().hex()
    }
    private suspend fun digestInput(input: InputStream, digest: MessageDigest, count: Long) {
        val buffer = ByteArray(64 * 1024)
        var read = 0L
        try {
            while (read < count) {
                currentCoroutineContext().ensureActive()
                val length = input.read(buffer, 0, minOf(buffer.size.toLong(), count - read).toInt())
                if (length < 0) throw TransferFailure("LOCAL_INTEGRITY", "The private file copy is incomplete. Choose the file again.")
                if (length > 0) { digest.update(buffer, 0, length); read += length }
            }
        } finally { buffer.fill(0) }
    }
}
