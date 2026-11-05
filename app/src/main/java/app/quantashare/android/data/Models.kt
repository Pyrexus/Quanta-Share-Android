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
@Serializable data class Preferences(
    val theme: AppTheme = AppTheme.SYSTEM,
    val protectScreens: Boolean = true,
    val wifiOnly: Boolean = false,
    val reduceMotion: Boolean = false,
    val appLock: Boolean = false,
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
    val destinationUri: String? = null,
    val cacheReady: Boolean = false,
    val cachedBytes: Long = 0,
    val progressBytes: Long = 0,
    val sha256: String? = null,
    val etag: String? = null,
    val uploadId: String? = null,
    val uploadToken: String? = null,
    val partSize: Long = 0,
    val nextPart: Long = 0,
    val shareToken: String? = null,
    val shareUrl: String? = null,
    val error: String? = null,
    val errorCode: String? = null,
    val favorite: Boolean = false,
)
@Serializable data class AppState(val preferences: Preferences = Preferences(), val records: List<TransferRecord> = emptyList())

data class SelectedFile(val uri: String, val name: String, val size: Long, val mime: String)
data class ServiceStatus(val available: Boolean? = null, val checking: Boolean = true, val message: String? = null)
