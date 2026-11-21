package app.quantashare.android.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi

@Serializable enum class TransferKind { UPLOAD, DOWNLOAD }
@Serializable enum class TransferStatus {
    QUEUED, PREPARING, UPLOADING, VERIFYING, DOWNLOADING, SAVING,
    PAUSED, FAILED, CANCELLING, CANCELLED, COMPLETE;

    val running: Boolean get() = this in setOf(PREPARING, UPLOADING, VERIFYING, DOWNLOADING, SAVING)
    val pending: Boolean get() = running || this == QUEUED || this == CANCELLING
}
@Serializable enum class AppTheme { SYSTEM, LIGHT, OLED }
@OptIn(ExperimentalSerializationApi::class)
@Serializable data class Preferences(
    val theme: AppTheme = AppTheme.SYSTEM,
    val protectScreens: Boolean = false,
    val wifiOnly: Boolean = false,
    val reduceMotion: Boolean = false,
    val appLock: Boolean = false,
    val batchUpload: Boolean = true,
    val shortUrls: Boolean = true,
    val shareWithName: Boolean = false,
    @EncodeDefault val saveToCloud: Boolean = false,
    val displayName: String = "",
    val cloudView: String = "grid",
    val shareExpiresIn: Long? = null,
    val oneTimeShare: Boolean = false,
)
@OptIn(ExperimentalSerializationApi::class)
@Serializable data class TransferRecord(
    val id: String,
    val jobId: Int = 0,
    val kind: TransferKind,
    val name: String,
    val mime: String = "application/octet-stream",
    val size: Long = -1,
    @EncodeDefault val createdAt: Long = System.currentTimeMillis(),
    val status: TransferStatus = TransferStatus.QUEUED,
    val epoch: Long = 0,
    val sourceUri: String? = null,
    // The upload snapshot is immutable; this retained picker URI is only a local preview hint.
    val localUri: String? = null,
    val destinationUri: String? = null,
    val cacheReady: Boolean = false,
    val cachedBytes: Long = 0,
    val progressBytes: Long = 0,
    val sha256: String? = null,
    val etag: String? = null,
    val uploadId: String? = null,
    val uploadToken: String? = null,
    val uploadTransport: String? = null,
    val partSize: Long = 0,
    val nextPart: Long = 0,
    val shareToken: String? = null,
    val shareUrl: String? = null,
    val error: String? = null,
    val errorCode: String? = null,
    val favorite: Boolean = false,
    val fileId: String? = null,
    val shortUrl: String? = null,
    val batchId: String? = null,
    val collectionUrl: String? = null,
    val collectionToken: String? = null,
    val collectionShortUrl: String? = null,
    val senderName: String? = null,
    val saveToCloud: Boolean = true,
    val cloudSaved: Boolean = false,
    val cloudFolderId: String? = null,
    val cloudProfileId: String? = null,
    val shareExpiresIn: Long? = null,
    val shareExpiresAt: Long? = null,
    val oneTimeShare: Boolean = false,
    val downloadSession: String? = null,
    val downloadSessionExpiresAt: Long? = null,
    val privateCloudFileId: String? = null,
    val bytesPerSecond: Long = 0,
    val sampleAt: Long = 0,
    val sampleBytes: Long = 0,
)
@Serializable data class CloudIdentity(val token: String, val id: String, val name: String = "", val firebaseUid: String? = null, val photoUrl: String? = null, val expiresAt: Long = 0)
@OptIn(ExperimentalSerializationApi::class)
@Serializable data class AppState(@EncodeDefault val preferences: Preferences = Preferences(), val records: List<TransferRecord> = emptyList(), val cloudIdentity: CloudIdentity? = null, val legacyCloudToken: String? = null)

data class SelectedFile(val uri: String, val name: String, val size: Long, val mime: String)
data class ServiceStatus(val available: Boolean? = null, val checking: Boolean = true, val message: String? = null)
