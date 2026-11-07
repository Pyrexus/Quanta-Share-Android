package app.quantashare.android

import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.lifecycle.Lifecycle
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.core.content.FileProvider
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppProtectionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Before fun cleanLocalFixture() {
        val graph = (compose.activity.application as QuantaApplication).graph
        runBlocking {
            graph.repository.awaitLoaded(); graph.repository.reset()
            graph.repository.preferences { it.copy(theme = AppTheme.LIGHT, protectScreens = false, reduceMotion = true) }
        }
        compose.waitUntil(15_000) { compose.onAllNodes(hasTestTag("home.choose")).fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun appLockCannotBeBypassedAndScreenshotsRemainAvailable() {
        val graph = (compose.activity.application as QuantaApplication).graph
        val launchIntent = compose.activity.intent
        runBlocking { graph.repository.preferences { it.copy(appLock = true) } }
        compose.onNodeWithTag("lock.unlock").assertIsDisplayed()
        compose.runOnUiThread {
            assertEquals(0, compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
            compose.activity.startActivity(Intent(compose.activity, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse("https://evil.example/s/" + "a".repeat(43)))
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        compose.waitUntil(10_000) { compose.activity.intent.action == Intent.ACTION_VIEW }
        compose.runOnUiThread { compose.activity.intent = launchIntent }
        compose.onNodeWithTag("lock.unlock").assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasTestTag("home.choose")).fetchSemanticsNodes().isEmpty())
        // Re-sync ActivityScenario after onNewIntent changed the intent it matches.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("lock.unlock").assertIsDisplayed()
        compose.runOnUiThread { assertEquals(0, compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) }
        assertEquals(0, graph.repository.state.value.records.size)
    }
    @Test fun malformedSharePayloadCannotStartATransfer() {
        val graph = (compose.activity.application as QuantaApplication).graph
        val launchIntent = compose.activity.intent
        compose.runOnUiThread {
            compose.activity.startActivity(Intent(compose.activity, MainActivity::class.java).setAction(Intent.ACTION_SEND)
                .putExtra(Intent.EXTRA_STREAM, "not-a-content-uri")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        compose.waitUntil(10_000) { compose.activity.intent.action == Intent.ACTION_SEND }
        compose.runOnUiThread { compose.activity.intent = launchIntent }
        compose.onNodeWithTag("home.choose").assertIsDisplayed()
        assertEquals(0, graph.repository.state.value.records.size)
    }
    @Test fun updaterOnlyGrantsAccessToItsPrivateApkDirectory() {
        val context = compose.activity.applicationContext
        val directory = File(context.filesDir, "updates").apply { mkdirs() }
        val file = File(directory, "provider-fixture.apk")
        try {
            file.writeText("Synthetic provider boundary fixture")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            assertEquals("content", uri.scheme)
            assertEquals("${context.packageName}.updates", uri.authority)
            assertTrue(runCatching { FileProvider.getUriForFile(context, "${context.packageName}.updates", File(context.noBackupFilesDir, "vault/history.vault")) }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { FileProvider.getUriForFile(context, "${context.packageName}.updates", File(context.getExternalFilesDir(null), "unverified.apk")) }.exceptionOrNull() is IllegalArgumentException)
        } finally { file.delete() }
    }
    @Test fun interruptedCancellationRetainsItsCapabilityAndDoesNotStayStuck() = runBlocking {
        val graph = (compose.activity.application as QuantaApplication).graph
        val id = UUID.randomUUID().toString()
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val holder = launch(Dispatchers.Default) { graph.engine.locked(id) { entered.complete(Unit); release.await() } }
        try {
            entered.await()
            graph.repository.add(listOf(TransferRecord(id, jobId = 7001, kind = TransferKind.UPLOAD, name = "cancel-fixture.bin",
                status = TransferStatus.PAUSED, uploadId = UUID.randomUUID().toString(), uploadToken = "a".repeat(43))))
            val cancellation = launch(Dispatchers.Default) { graph.transfers.cancel(id) }
            withTimeout(10_000) { graph.repository.state.first { value -> value.records.any { it.id == id && it.status == TransferStatus.CANCELLING } } }
            cancellation.cancelAndJoin()
            assertEquals(TransferStatus.PAUSED, graph.repository.record(id)?.status)
            assertEquals("CANCEL_UNCONFIRMED", graph.repository.record(id)?.errorCode)
            assertEquals("a".repeat(43), graph.repository.record(id)?.uploadToken)
        } finally { release.complete(Unit); holder.cancelAndJoin() }
    }
}
