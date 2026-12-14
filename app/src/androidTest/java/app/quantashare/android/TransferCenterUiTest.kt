package app.quantashare.android

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.quantashare.android.data.Preferences
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.TransfersScreen
import app.quantashare.android.ui.theme.QuantaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferCenterUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun batchActionsTargetOnlyTheChosenFileAndDownloadsCanRetrySeparately() {
        val upload = TransferRecord("first", kind = TransferKind.UPLOAD, name = "first.zip",
            status = TransferStatus.UPLOADING, batchId = "collection", size = 80_000_000, progressBytes = 40_000_000,
            bytesPerSecond = 2_000_000)
        val paused = upload.copy(id = "second", name = "second.zip", status = TransferStatus.PAUSED, bytesPerSecond = 0)
        val download = TransferRecord("third", kind = TransferKind.DOWNLOAD, name = "third.mp4",
            status = TransferStatus.FAILED, error = "Connection lost")
        val calls = mutableListOf<String>()
        compose.setContent {
            QuantaTheme(Preferences(reduceMotion = true)) {
                Surface(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 32.dp)) {
                    TransfersScreen(
                        listOf(upload, paused, download),
                        pause = { calls.add("pause $it") }, resume = { calls.add("resume $it") },
                        cancel = { calls.add("cancel $it") }, details = {}, saveElsewhere = {}, remove = {}, choose = {},
                    )
                }
            }
        }
        fun press(tag: String) {
            compose.onNodeWithTag("transfers.list").performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performScrollTo().performClick()
        }
        compose.screenshot("transfers-queue")
        press("pause.first")
        press("cancel.first")
        press("resume.second")
        press("resume.third")
        compose.runOnIdle { assertEquals(listOf("pause first", "cancel first", "resume second", "resume third"), calls) }
    }

    @Test fun onlyTheCurrentProfileCanRetryItsPendingCloudSave() {
        val waiting = TransferRecord("upload", kind = TransferKind.UPLOAD, name = "book.pdf", cloudProfileId = "owner",
            status = TransferStatus.COMPLETE, error = "Saving failed", uploadToken = "test", saveToCloud = true)
        var retried = 0
        val currentProfile = mutableStateOf("different")
        compose.setContent {
            QuantaTheme(Preferences(reduceMotion = true)) {
                TransfersScreen(listOf(waiting), {}, {}, {}, {}, {}, {}, {},
                    retrySync = { retried++ }, signedIn = true, profileId = currentProfile.value)
            }
        }
        compose.onNodeWithText("Retry sync").assertDoesNotExist()
        compose.runOnIdle { currentProfile.value = "owner" }
        compose.onNodeWithText("Retry sync").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, retried) }
    }
}
