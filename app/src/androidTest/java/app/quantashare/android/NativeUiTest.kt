package app.quantashare.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.lifecycle.ViewModelProvider
import app.quantashare.android.data.AppTheme
import app.quantashare.android.ui.QuantaViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Before fun cleanLocalFixture() {
        val graph = (compose.activity.application as QuantaApplication).graph
        runBlocking {
            graph.repository.awaitLoaded()
            graph.repository.reset()
            graph.repository.preferences { it.copy(theme = AppTheme.LIGHT, protectScreens = false, reduceMotion = true) }
        }
        compose.waitUntil(15_000) { compose.onAllNodes(androidx.compose.ui.test.hasTestTag("home.choose")).fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun navigationAndThemeControlsPersistAcrossActivityRecreation() {
        compose.onNodeWithTag("nav.settings").performClick()
        compose.onNodeWithTag("settings.theme.oled").performScrollTo().performClick()
        val graph = (compose.activity.application as QuantaApplication).graph
        compose.waitUntil(5_000) { graph.repository.state.value.preferences.theme == AppTheme.OLED }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { graph.repository.ready.value }
        compose.onNodeWithText("Quanta Share").assertIsDisplayed()
        assertEquals(AppTheme.OLED, graph.repository.state.value.preferences.theme)
    }
    @Test fun continuousTypingAndCursorEditsNeverLoseFocus() {
        compose.onNodeWithTag("nav.library").performClick()
        val input = compose.onNodeWithTag("library.search")
        "summer-project-report".forEach { input.performTextInput(it.toString()) }
        input.assertTextContains("summer-project-report")
        input.performTextInputSelection(TextRange(6))
        input.performTextInput("-edited")
        input.assertTextContains("summer-edited-project-report")
    }
    @Test fun linkFieldSupportsContinuousKeyboardInputAndBlocksForeignOrigins() {
        compose.onNodeWithTag("home.receive").performClick()
        val link = "https://evil.example/s/" + "a".repeat(43)
        val input = compose.onNodeWithTag("receive.input")
        link.forEach { input.performTextInput(it.toString()) }
        input.assertTextContains(link)
        compose.onNodeWithTag("receive.inspect").performClick()
        compose.onNodeWithText("Use a full Quanta Share link. Other links can’t be opened here.").assertIsDisplayed()
    }
    @Test fun signedOutCloudUploadOpensGoogleSignInWithoutSchedulingFiles() {
        val graph = (compose.activity.application as QuantaApplication).graph
        runBlocking { graph.repository.preferences { it.copy(saveToCloud = true) } }
        compose.onNodeWithTag("home.choose").performClick()
        compose.onNodeWithTag("profile.signIn").assertIsDisplayed()
        assertEquals(0, graph.repository.state.value.records.size)
    }
    @Test fun signedOutDefaultAllowsChoosingAnonymousFiles() {
        val graph = (compose.activity.application as QuantaApplication).graph
        compose.runOnUiThread {
            val model = ViewModelProvider(compose.activity)[QuantaViewModel::class.java]
            assertEquals(false, graph.repository.state.value.preferences.saveToCloud)
            assertEquals(true, model.canChooseFiles())
        }
    }
    @Test fun signedOutCloudToggleDoesNotChangeAnonymousUploadPreference() {
        val graph = (compose.activity.application as QuantaApplication).graph
        graph.accounts.clearSession()
        runBlocking { graph.repository.preferences { it.copy(saveToCloud = false) } }
        lateinit var change: kotlinx.coroutines.Job
        compose.runOnUiThread {
            val model = ViewModelProvider(compose.activity)[QuantaViewModel::class.java]
            change = model.preferences { it.copy(saveToCloud = true) }
        }
        runBlocking { change.join() }
        assertEquals(false, graph.repository.state.value.preferences.saveToCloud)
        compose.onNodeWithTag("profile.signIn").assertIsDisplayed()
    }
}
