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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    @Test fun appLockProtectsScreensAndCannotBeBypassedByAnExternalIntentOrRecreation() {
        val graph = (compose.activity.application as QuantaApplication).graph
        val launchIntent = compose.activity.intent
        runBlocking { graph.repository.preferences { it.copy(appLock = true) } }
        compose.onNodeWithTag("lock.unlock").assertIsDisplayed()
        compose.runOnUiThread {
            assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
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
        compose.runOnUiThread { assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) }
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
}
