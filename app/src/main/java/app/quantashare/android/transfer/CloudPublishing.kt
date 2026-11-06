package app.quantashare.android.transfer

import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.network.QuantaApi
import app.quantashare.android.network.UploadCapability
import app.quantashare.android.util.FileRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Publication is resumable. Capabilities stay in the encrypted vault until every requested action succeeds. */
object CloudPublishing {
    private val mutex = Mutex()
    suspend fun sync(repository: TransferRepository, api: QuantaApi, refreshCloudIdentity: (suspend () -> CloudIdentity?)? = null) = mutex.withLock {
        try { refreshCloudIdentity?.invoke() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { return@withLock }
        val identity = repository.state.value.cloudIdentity ?: return@withLock
        if (identity.firebaseUid != null && identity.expiresAt <= System.currentTimeMillis()) return@withLock
        val complete = repository.state.value.records.filter { it.kind == TransferKind.UPLOAD && it.status == TransferStatus.COMPLETE &&
            it.cloudProfileId == identity.id && it.uploadId != null && it.uploadToken != null }
        for (row in complete.filter { it.saveToCloud && !it.cloudSaved && identity.firebaseUid != null }) {
            try {
                val saved = api.saveCloud(identity.token, checkNotNull(row.uploadId), checkNotNull(row.uploadToken), row.cloudFolderId)
                repository.update(row.id) { it.copy(cloudSaved = true, fileId = saved.id, name = FileRules.name(saved.name), error = null) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { repository.update(row.id) { it.copy(error = "File uploaded. Cloud sync is waiting for a connection; open Cloud to retry.") } }
        }
        val batches = repository.state.value.records.filter { it.kind == TransferKind.UPLOAD && it.batchId != null &&
            it.cloudProfileId == identity.id && it.status != TransferStatus.CANCELLED }.groupBy { it.batchId }
        for ((batchId, rows) in batches) {
            if (rows.any { it.status != TransferStatus.COMPLETE } || rows.all { it.collectionUrl != null }) continue
            if (rows.any { it.uploadId == null || it.uploadToken == null }) continue
            try {
                val collection = api.createCollection(identity.token, rows.sortedBy { it.createdAt }.map { UploadCapability(checkNotNull(it.uploadId), checkNotNull(it.uploadToken)) },
                    "${rows.size} files", rows.all { it.senderName == null }, checkNotNull(batchId))
                rows.forEach { row -> repository.update(row.id) { it.copy(collectionUrl = collection.url, collectionToken = collection.token, collectionShortUrl = collection.short_url, error = null) } }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { rows.forEach { row -> repository.update(row.id) { it.copy(error = "Files uploaded. Your batch link is waiting for a connection; open Cloud to retry.") } } }
        }
        repository.state.value.records.filter { it.kind == TransferKind.UPLOAD && it.status == TransferStatus.COMPLETE && it.uploadToken != null &&
            (!it.saveToCloud || it.cloudSaved) && (it.batchId == null || it.collectionUrl != null) }.forEach { row ->
            repository.update(row.id) { it.copy(uploadId = null, uploadToken = null) }
        }
    }
}
