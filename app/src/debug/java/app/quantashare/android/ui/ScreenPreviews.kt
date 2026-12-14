package app.quantashare.android.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.quantashare.android.data.AppState
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.Preferences
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.CloudFile
import app.quantashare.android.network.CloudFolder
import app.quantashare.android.network.CloudListing
import app.quantashare.android.network.CloudStats
import app.quantashare.android.network.RemoteShare
import app.quantashare.android.ui.theme.QuantaTheme

@Preview(name = "Small phone", device = "spec:width=320dp,height=568dp,dpi=120", showSystemUi = true)
@Preview(name = "Phone", device = "spec:width=1080px,height=2408px,dpi=420", showSystemUi = true)
@Preview(
    name = "Large text",
    device = "spec:width=360dp,height=720dp,dpi=320",
    fontScale = 1.3f,
    showSystemUi = true,
)
@Preview(name = "Landscape", device = "spec:width=720dp,height=360dp,dpi=320", showSystemUi = true)
@Preview(name = "Medium", device = "spec:width=700dp,height=960dp,dpi=240", showSystemUi = true)
@Preview(name = "Expanded", device = "spec:width=1024dp,height=768dp,dpi=240", showSystemUi = true)
private annotation class ScreenSizes

private val document = TransferRecord(
    id = "report",
    kind = TransferKind.UPLOAD,
    name = "Community garden annual progress report.pdf",
    mime = "application/pdf",
    size = 1_240_000,
    status = TransferStatus.COMPLETE,
    shareUrl = "https://example.org/report",
    cloudSaved = true,
)
private val sampleState = AppState(
    preferences = Preferences(reduceMotion = true),
    cloudIdentity = CloudIdentity("", "profile", "Alex Morgan", firebaseUid = "preview"),
    records = listOf(
        TransferRecord(
            id = "video",
            kind = TransferKind.UPLOAD,
            name = "Community garden opening weekend highlights.mp4",
            mime = "video/mp4",
            size = 18_700_000,
            status = TransferStatus.PAUSED,
        ),
        document,
    ),
)
private val sampleUi = TransientState(
    authSignedIn = true,
    cloud = CloudListing(
        folders = listOf(CloudFolder("folder", "Project archives", created_at = document.createdAt)),
        files = listOf(
            CloudFile(
                document.id, document.name, document.size, document.mime, "documents",
                created_at = document.createdAt,
                share = RemoteShare("report", document.shareUrl.orEmpty(), ""),
            ),
        ),
        stats = CloudStats(total_files = 1, total_bytes = document.size),
    ),
)
private val actions = AppActions()

@Composable
private fun PreviewPage(tab: Tab, searchOpen: Boolean = false, content: @Composable () -> Unit) {
    QuantaTheme(sampleState.preferences) {
        QuantaScaffold(tab, searchOpen, sampleState, sampleUi, content = content)
    }
}

@ScreenSizes
@Composable
private fun HomePreview() {
    QuantaTheme(sampleState.preferences) { QuantaApp(sampleState, sampleUi) }
}

@ScreenSizes
@Composable
private fun TransfersPreview() {
    PreviewPage(Tab.TRANSFERS) {
        TransfersScreen(
            sampleState.records, actions.pause, actions.resume, actions.cancel, details = {},
            saveElsewhere = actions.saveElsewhere, remove = actions.remove, choose = actions.chooseFiles,
            signedIn = sampleUi.authSignedIn, profileId = sampleState.cloudIdentity?.id,
        )
    }
}

@ScreenSizes
@Composable
private fun SearchPreview() {
    PreviewPage(Tab.HOME, searchOpen = true) {
        SearchScreen(sampleState, sampleUi, "garden", {}, {}, actions) {}
    }
}

@ScreenSizes
@Composable
private fun CloudPreview() {
    PreviewPage(Tab.LIBRARY) { CloudScreen(sampleState, sampleUi, actions) {} }
}

@ScreenSizes
@Composable
private fun LibraryPreview() {
    PreviewPage(Tab.LIBRARY) {
        LibraryScreen(sampleState.records, {}, actions.favorite, actions.chooseFiles)
    }
}

@ScreenSizes
@Composable
private fun ProfilePreview() {
    PreviewPage(Tab.SETTINGS) {
        SettingsScreen(
            sampleState.preferences, actions, canLock = true, canClear = false,
            info = {}, reset = actions.reset, identity = sampleState.cloudIdentity,
        )
    }
}

@ScreenSizes
@Composable
private fun AppearancePreview() {
    PreviewPage(Tab.SETTINGS) { AppearanceScreen(sampleState.preferences.theme, {}, {}) }
}

@ScreenSizes
@Composable
private fun UpdatesPreview() {
    PreviewPage(Tab.SETTINGS) { UpdatesScreen(sampleUi.update, actions) {} }
}

@ScreenSizes
@Composable
private fun AboutPreview() {
    PreviewPage(Tab.SETTINGS) { AboutScreen({}, actions) {} }
}

@ScreenSizes
@Composable
private fun LockPreview() {
    QuantaTheme(sampleState.preferences) { Surface { LockScreen(null, true, {}, {}) } }
}
