package app.quantashare.android.ui

import app.quantashare.android.data.Preferences
import app.quantashare.android.data.SelectedFile
import app.quantashare.android.data.ServiceStatus
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.network.SharedFile
import app.quantashare.android.network.SharedCollection
import app.quantashare.android.network.CloudListing
import app.quantashare.android.util.UploadNameConflict

data class ReceiveState(val open: Boolean = false, val input: String = "", val loading: Boolean = false,
    val error: String? = null, val file: SharedFile? = null, val token: String? = null, val collection: SharedCollection? = null)
data class DuplicateUploadPrompt(val conflicts: List<UploadNameConflict>, val remainingCount: Int)
data class TransientState(val receive: ReceiveState = ReceiveState(), val incomingFiles: List<SelectedFile> = emptyList(),
    val service: ServiceStatus = ServiceStatus(), val route: String? = null, val cloud: CloudListing = CloudListing(), val cloudLoading: Boolean = false,
    val cloudError: String? = null, val cloudFolderId: String? = null, val cloudFolderName: String = "My Cloud", val incomingSubmitting: Boolean = false,
    val authSignedIn: Boolean = false, val authLoading: Boolean = false, val authError: String? = null, val cloudSort: String = "latest",
    val duplicateUpload: DuplicateUploadPrompt? = null, val update: app.quantashare.android.update.UpdateState = app.quantashare.android.update.UpdateState())

/** Platform actions stay out of the composables so the real screens can be tested independently. */
data class AppActions(
    val chooseFiles: () -> Unit = {},
    val chooseCloudFiles: () -> Unit = {},
    val openReceive: (String) -> Unit = {},
    val editReceive: (String) -> Unit = {},
    val inspectLink: () -> Unit = {},
    val dismissReceive: () -> Unit = {},
    val pasteLink: () -> Unit = {},
    val download: (String, SharedFile) -> Unit = { _, _ -> },
    val pause: (String) -> Unit = {},
    val resume: (String) -> Unit = {},
    val cancel: (String) -> Unit = {},
    val remove: (String) -> Unit = {},
    val saveElsewhere: (TransferRecord) -> Unit = {},
    val favorite: (String) -> Unit = {},
    val copy: (String) -> Unit = {},
    val share: (String) -> Unit = {},
    val openFile: (TransferRecord) -> Unit = {},
    val preferences: ((Preferences) -> Preferences) -> Unit = {},
    val appLock: (Boolean) -> Unit = {},
    val reset: () -> Unit = {},
    val refreshService: () -> Unit = {},
    val docs: (String) -> Unit = {},
    val report: (String?) -> Unit = {},
    val confirmIncoming: () -> Unit = {},
    val dismissIncoming: () -> Unit = {},
    val resolveDuplicates: (Boolean) -> Unit = {},
    val dismissDuplicates: () -> Unit = {},
    val routeConsumed: () -> Unit = {},
    val refreshCloud: () -> Unit = {},
    val retrySync: () -> Unit = {},
    val searchCloud: (suspend () -> CloudSearchResult)? = null,
    val requestMediaAccess: ((automatic: Boolean) -> Unit)? = null,
    val openSearchDocument: (android.net.Uri, String) -> Unit = { _, _ -> },
    val browseCloud: (String?, String) -> Unit = { _, _ -> },
    val createFolder: (String) -> Unit = {},
    val renameCloud: (String, String) -> Unit = { _, _ -> },
    val moveCloud: (String, String?) -> Unit = { _, _ -> },
    val removeCloud: (String) -> Unit = {},
    val saveProfile: (String) -> Unit = {},
    val restoreProfile: (String) -> Unit = {},
    val copyRecovery: (String) -> Unit = {},
    val saveQr: (String) -> Unit = {},
    val signIn: () -> Unit = {},
    val signOut: () -> Unit = {},
    val openSettings: () -> Unit = {},
    val sortCloud: (String) -> Unit = {},
    val checkUpdate: () -> Unit = {},
    val downloadUpdate: () -> Unit = {},
    val installUpdate: () -> Unit = {},
    val updateNotifications: () -> Unit = {},
    val openRepository: () -> Unit = {},
    val supportDevelopment: () -> Unit = {},
)
