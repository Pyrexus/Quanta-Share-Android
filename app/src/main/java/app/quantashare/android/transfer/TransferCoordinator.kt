package app.quantashare.android.transfer

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.quantashare.android.data.SelectedFile
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.ApiException
import app.quantashare.android.network.Completion
import app.quantashare.android.network.QuantaApi
import app.quantashare.android.network.SharedFile
import app.quantashare.android.security.EncryptedFileCache
import app.quantashare.android.util.FileRules
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class TransferCoordinator(
    private val context: Context,
    private val repository: TransferRepository,
    private val cache: EncryptedFileCache,
    private val engine: TransferEngine,
    private val api: QuantaApi,
    private val content: ContentAccess,
    private val notifications: TransferNotifications,
    private val scope: CoroutineScope,
    private val refreshCloudIdentity: (suspend () -> CloudIdentity?)? = null,
) {
    private val controls = Mutex()
    private val random = SecureRandom()
    private fun nextJobId(used: Set<Int>): Int {
        var id: Int
        do { id = random.nextInt(0x3ffffffe) + 1 } while (id in used)
        return id
    }
    suspend fun upload(files: List<SelectedFile>, folderId: String? = null): Int = withContext(Dispatchers.IO) {
        require(files.isNotEmpty())
        val rows = controls.withLock {
            repository.awaitLoaded()
            val used = repository.state.value.records.map { it.jobId }.toMutableSet()
            val preferences = repository.state.value.preferences
            val identity = repository.state.value.cloudIdentity
            require(!preferences.saveToCloud || identity?.firebaseUid != null) { "Sign in with Google to upload to your Cloud." }
            val batchId = if (files.size > 1 && preferences.batchUpload) UUID.randomUUID().toString() else null
            val sender = repository.state.value.cloudIdentity?.name?.takeIf { preferences.shareWithName && it.isNotBlank() }
            files.map { file ->
                require(Uri.parse(file.uri).scheme == "content")
                val jobId = nextJobId(used).also { used.add(it) }
                TransferRecord(UUID.randomUUID().toString(), jobId, TransferKind.UPLOAD, FileRules.name(file.name), FileRules.mime(file.mime), file.size, sourceUri = file.uri,
                    localUri = file.uri, batchId = batchId, senderName = sender, saveToCloud = preferences.saveToCloud && identity?.firebaseUid != null,
                    cloudFolderId = folderId, cloudProfileId = identity?.id, shareExpiresIn = preferences.shareExpiresIn, oneTimeShare = preferences.oneTimeShare)
            }.also { repository.add(it) }
        }
        rows.forEach { schedule(it) }; rows.size
    }
    suspend fun download(token: String, file: SharedFile, destination: String) = withContext(Dispatchers.IO) {
        api.urls.token(token); require(Uri.parse(destination).scheme == "content")
        val record = controls.withLock {
            repository.awaitLoaded()
            TransferRecord(UUID.randomUUID().toString(), nextJobId(repository.state.value.records.map { it.jobId }.toSet()), TransferKind.DOWNLOAD,
                FileRules.name(file.name), FileRules.mime(file.mime), file.size, destinationUri = destination,
                shareToken = token, shareUrl = api.webUrls.shareUrl(token), senderName = file.sender_name, oneTimeShare = file.one_time, shareExpiresAt = file.expires_at,
                privateCloudFileId = file.cloud_file_id, cloudProfileId = if (file.cloud_file_id != null) repository.state.value.cloudIdentity?.id else null).also { repository.add(listOf(it)) }
        }
        schedule(record)
    }
    private suspend fun schedule(record: TransferRecord) {
        val wifi = repository.state.value.preferences.wifiOnly
        val success = withContext(Dispatchers.Main) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 34) {
                    val extras = PersistableBundle().apply { putString("id", record.id); putLong("epoch", record.epoch) }
                    val job = JobInfo.Builder(record.jobId, ComponentName(context, TransferJobService::class.java))
                        .setUserInitiated(true).setRequiredNetworkType(if (wifi) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                        .setRequiresStorageNotLow(true).setExtras(extras)
                        .setEstimatedNetworkBytes(if (record.kind == TransferKind.DOWNLOAD) record.size.coerceAtLeast(-1) else 0,
                            if (record.kind == TransferKind.UPLOAD) record.size.coerceAtLeast(-1) else 0).build()
                    context.getSystemService(JobScheduler::class.java).schedule(job) == JobScheduler.RESULT_SUCCESS
                } else {
                    val work = OneTimeWorkRequestBuilder<TransferWorker>()
                        .setInputData(workDataOf("id" to record.id, "epoch" to record.epoch))
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifi) NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresStorageNotLow(true).build()).build()
                    WorkManager.getInstance(context).enqueueUniqueWork("transfer:${record.id}", ExistingWorkPolicy.REPLACE, work)
                    true
                }
            }.getOrDefault(false)
        }
        if (!success) repository.update(record.id, record.epoch) { it.copy(status = TransferStatus.PAUSED, error = "Android could not start this transfer. Keep the app open and tap Resume.", errorCode = "SCHEDULING_FAILED") }
    }
    private fun stop(record: TransferRecord) {
        engine.interrupt(record.id, record.epoch)
        // A delayed scheduler callback is harmless once its epoch is obsolete.
        // A platform error must not prevent the server cleanup from running.
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) context.getSystemService(JobScheduler::class.java).cancel(record.jobId)
            else WorkManager.getInstance(context).cancelUniqueWork("transfer:${record.id}")
        }
        runCatching { notifications.dismiss(record) }
    }
    suspend fun pause(id: String, expectedEpoch: Long? = null) = withContext(Dispatchers.IO) {
        controls.withLock {
            repository.awaitLoaded()
            val old = repository.record(id) ?: return@withLock
            if (!old.status.pending || old.status == TransferStatus.CANCELLING || expectedEpoch != null && old.epoch != expectedEpoch) return@withLock
            repository.update(id, old.epoch) {
                if (!it.status.pending || it.status == TransferStatus.CANCELLING) it
                else it.copy(status = TransferStatus.PAUSED, epoch = it.epoch + 1, error = null, errorCode = null)
            }?.takeIf { it.epoch != old.epoch } ?: return@withLock
            stop(old)
        }
    }
    suspend fun resume(id: String) = withContext(Dispatchers.IO) {
        val row = controls.withLock {
            repository.awaitLoaded()
            val old = repository.record(id) ?: return@withLock null
            if (!old.canResume) return@withLock null
            stop(old)
            repository.update(id, old.epoch) { it.copy(status = TransferStatus.QUEUED, epoch = it.epoch + 1, error = null, errorCode = null) }
        }
        if (row != null) schedule(row)
    }
    suspend fun saveElsewhere(id: String, destination: String) = withContext(Dispatchers.IO) {
        require(Uri.parse(destination).scheme == "content")
        val row = controls.withLock {
            repository.awaitLoaded()
            val old = repository.record(id) ?: return@withLock null
            require(old.kind == TransferKind.DOWNLOAD && !old.status.pending && old.status != TransferStatus.COMPLETE)
            stop(old)
            repository.update(id, old.epoch) { it.copy(destinationUri = destination, status = TransferStatus.QUEUED, epoch = it.epoch + 1, error = null, errorCode = null) }
        }
        if (row != null) schedule(row)
    }
    suspend fun cancel(id: String): Unit = withContext(Dispatchers.IO) {
        val item = controls.withLock {
            repository.awaitLoaded()
            val old = repository.record(id) ?: return@withLock null
            // Check the latest state inside the write lock. A verified completion
            // racing with a tap on Cancel must never lose its link or saved file.
            val row = repository.update(id, old.epoch) {
                when (it.status) {
                    TransferStatus.COMPLETE, TransferStatus.CANCELLED, TransferStatus.CANCELLING -> it
                    else -> it.copy(status = TransferStatus.CANCELLING, epoch = it.epoch + 1, error = null, errorCode = null)
                }
            }?.takeIf { it.epoch != old.epoch } ?: return@withLock null
            stop(old)
            row
        } ?: return@withContext
        try {
            // The worker is already stopped locally. Bound both the wait for its
            // writer lock and the remote cleanup, including a stalled connection.
            val confirmed = withTimeoutOrNull(12_000) {
                engine.locked(id) { confirmCancellation(item) }
                true
            }
            if (confirmed == null) {
                cancellationPending(item, "Transfer stopped. Cleanup timed out. Try cancelling again when connected.")
            } else if (item.batchId != null || repository.record(id)?.status == TransferStatus.COMPLETE) {
                // The cancelled member may have been the last pending file in a collection.
                scope.launch(Dispatchers.IO) {
                    try { CloudPublishing.sync(repository, api, refreshCloudIdentity) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Completed rows retain their retry state. */ }
                }
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                cancellationPending(item, "Cancellation was interrupted. Cancel again to confirm cleanup, or resume when you are ready.")
            }
            throw cancelled
        } catch (error: Exception) {
            cancellationPending(item, when {
                error is ApiException && error.code == "UPLOAD_BUSY" ->
                    "Verification is already running. Resume to retrieve the link, or cancel again later."
                error is TransferFailure && error.message != null -> checkNotNull(error.message)
                else -> "Transfer stopped. Cleanup could not be confirmed. Try cancelling again when connected."
            })
        }
        Unit
    }

    private suspend fun cancellationPending(item: TransferRecord, message: String) {
        repository.update(item.id, item.epoch) {
            if (it.status != TransferStatus.CANCELLING) it
            else it.copy(status = TransferStatus.PAUSED, error = message, errorCode = "CANCEL_UNCONFIRMED")
        }
    }

    private suspend fun confirmCancellation(item: TransferRecord) {
        if (item.uploadId == null || item.uploadToken == null) return finishCancellation(item)
        val state = try {
            api.abort(item.uploadId, item.uploadToken)
            api.uploadState(item.uploadId, item.uploadToken)
        } catch (error: ApiException) {
            if (error.status in setOf(401, 404, 410)) return finishCancellation(item)
            throw error
        }
        if (state.state == "aborted") return finishCancellation(item)
        if (state.state != "completed") throw TransferFailure("CANCEL_UNCONFIRMED", "Cancellation could not be confirmed. Try cancelling again.")

        val completed = api.complete(item.uploadId, item.uploadToken)
        if (completed !is Completion.Published || completed.value.file.size != item.size)
            throw TransferFailure("CANCEL_UNCONFIRMED", "This upload has already finished. Resume to retrieve its share link.")
        val metadata = if (completed.value.file.sha256 == null) api.head(completed.value.share.token) else null
        if (metadata?.size?.let { it != item.size } == true || (completed.value.file.sha256 ?: metadata?.sha256) != item.sha256)
            throw TransferFailure("HASH_MISMATCH", "This file could not be verified. Contact support.")
        repository.update(item.id, item.epoch) {
            val retain = it.saveToCloud && it.cloudProfileId != null || it.batchId != null
            it.copy(status = TransferStatus.COMPLETE, shareToken = completed.value.share.token, shareUrl = completed.value.share.url,
                shortUrl = completed.value.share.short_url, fileId = completed.value.file.id, shareExpiresAt = completed.value.share.expires_at, oneTimeShare = completed.value.share.one_time,
                uploadId = if (retain) it.uploadId else null, uploadToken = if (retain) it.uploadToken else null,
                cacheReady = false, cachedBytes = 0, progressBytes = it.size, error = "This upload finished before cancellation.")
        }
        cache.delete(item.id)
    }
    private suspend fun finishCancellation(item: TransferRecord) {
        val deleted = if (item.kind == TransferKind.DOWNLOAD && item.destinationUri != null) content.deleteDestination(item.destinationUri) else true
        repository.update(item.id, item.epoch) { it.copy(status = TransferStatus.CANCELLED, uploadId = null, uploadToken = null, sourceUri = null,
            localUri = null, cacheReady = false, cachedBytes = 0, downloadSession = null, downloadSessionExpiresAt = null, error = if (!deleted) "A partial file may remain in the folder you selected." else null) }
        listOfNotNull(item.sourceUri, item.localUri).distinct().forEach(content::releaseSource); cache.delete(item.id)
    }
    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        controls.withLock {
            repository.awaitLoaded()
            val item = repository.record(id) ?: return@withLock
            // Failed uploads retain a capability: cancel first so the server can clean up.
            require(!item.status.pending && (item.kind == TransferKind.DOWNLOAD || item.status in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED)))
            repository.remove(id); notifications.dismiss(item); cache.delete(id); listOfNotNull(item.sourceUri, item.localUri).distinct().forEach(content::releaseSource)
        }
    }
    suspend fun wifiOnly(value: Boolean) = withContext(Dispatchers.IO) {
        repository.preferences { it.copy(wifiOnly = value) }
        val pending = repository.state.value.records.filter { it.status.pending && it.status != TransferStatus.CANCELLING }
        pending.forEach { pause(it.id); resume(it.id) }
    }
    suspend fun resetLocal() = withContext(Dispatchers.IO) {
        controls.withLock {
            repository.awaitLoaded(); require(repository.state.value.records.none { it.status.pending })
            // Retained unfinished uploads must be cancelled rather than silently losing their capabilities.
            require(repository.error.value != null || repository.state.value.records.none { it.kind == TransferKind.UPLOAD && it.status !in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED) })
            repository.state.value.records.forEach { stop(it); runCatching { cache.delete(it.id) }; listOfNotNull(it.sourceUri, it.localUri).distinct().forEach(content::releaseSource) }
            cache.clear()
            repository.reset(keepPreferences = true)
        }
    }
    suspend fun recoverQueued() = withContext(Dispatchers.IO) {
        repository.awaitLoaded()
        val queued = repository.state.value.records.filter { it.status == TransferStatus.QUEUED }
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = context.getSystemService(JobScheduler::class.java).allPendingJobs.map { it.id }.toSet()
            queued.filter { it.jobId !in pending }.forEach { repository.update(it.id, it.epoch) { row -> row.copy(status = TransferStatus.PAUSED, error = "Transfer interrupted. Tap Resume to continue.") } }
        } else {
            queued.forEach { item ->
                val live = WorkManager.getInstance(context).getWorkInfosForUniqueWork("transfer:${item.id}").get().any { !it.state.isFinished }
                if (!live) repository.update(item.id, item.epoch) { it.copy(status = TransferStatus.PAUSED, error = "Transfer interrupted. Tap Resume to continue.") }
            }
        }
        repository.state.value.records.filter { it.status in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED) }.forEach { runCatching { cache.delete(it.id) } }
    }
}

val TransferRecord.canResume: Boolean get() = status in setOf(TransferStatus.PAUSED, TransferStatus.FAILED) &&
    errorCode !in setOf("LOCAL_INTEGRITY", "HASH_MISMATCH", "FILE_CHANGED", "CONTENT_BLOCKED")
