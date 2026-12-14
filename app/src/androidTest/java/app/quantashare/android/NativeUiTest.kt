package app.quantashare.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.quantashare.android.data.AppTheme
import app.quantashare.android.ui.theme.AppFont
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
        compose.activity.getSharedPreferences("quanta.appearance", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        compose.waitUntil(15_000) { compose.onAllNodes(hasTestTag("home.choose")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("nav.search").assertIsDisplayed()
        compose.onNodeWithTag("theme.toggle").assertDoesNotExist()
    }

    private fun openAppearance() {
        compose.onNodeWithTag("nav.settings").performClick()
        compose.onNodeWithTag("settings.list").performScrollToNode(hasTestTag("settings.appearance"))
        compose.onNodeWithTag("settings.appearance").performScrollTo().performClick()
        compose.onNodeWithTag("appearance.back").assertIsDisplayed()
        compose.onNodeWithText("Liquid Glass").assertDoesNotExist()
        compose.onNodeWithText("Reduce motion").assertDoesNotExist()
    }

    @Test fun navigationAndThemeControlsPersistAcrossActivityRecreation() {
        val graph = (compose.activity.application as QuantaApplication).graph
        compose.screenshot("home-soft")
        openAppearance()
        compose.screenshot("appearance")
        compose.onNodeWithTag("settings.theme.oled").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("settings.palette.lagoon").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("settings.font.rubik").assertDoesNotExist()
        assertEquals(10, AppFont.entries.size)
        AppFont.entries.forEach { font ->
            compose.onNodeWithTag("settings.fontMenu").performScrollTo().performClick()
            if (font == AppFont.FLEX) compose.screenshot("font-menu", includeOverlay = true)
            compose.onNodeWithTag("settings.font." + font.name.lowercase()).performScrollTo().performClick()
            compose.onNodeWithTag("settings.fontMenu").assertTextContains(font.label)
        }
        compose.waitUntil(5_000) { graph.repository.state.value.preferences.theme == AppTheme.OLED }
        compose.screenshot("appearance-custom")
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("appearance.back")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Quanta Share").assertIsDisplayed()
        assertEquals(AppTheme.OLED, graph.repository.state.value.preferences.theme)
        compose.onNodeWithTag("settings.palette.lagoon").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("settings.fontMenu").performScrollTo().assertTextContains("Rubik")
        compose.onNodeWithTag("appearance.back").performClick()
        compose.onNodeWithTag("settings.list").assertIsDisplayed()
        compose.onNodeWithTag("nav.home").performClick()
        compose.onNodeWithTag("home.choose").assertIsDisplayed()
        compose.screenshot("home-custom")

        openAppearance()
        compose.onNodeWithTag("appearance.reset").performClick()
        compose.waitUntil(5_000) { graph.repository.state.value.preferences.theme == AppTheme.SYSTEM }
        compose.onNodeWithTag("settings.theme.system").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("settings.fontMenu").performScrollTo().assertTextContains("Google Sans Flex")
    }

    @Test fun goldPaletteFollowsBrightnessAndNavigationSelection() {
        openAppearance()
        compose.onNodeWithTag("settings.palette.gold").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("settings.theme.light").performScrollTo().performClick().assertIsSelected()
        compose.screenshot("appearance-gold-light")
        compose.onNodeWithTag("settings.theme.oled").performClick().assertIsSelected()
        compose.onNodeWithTag("nav.home").performClick().assertIsSelected()
        compose.screenshot("home-gold-oled")
        compose.onNodeWithTag("nav.transfers").performClick().assertIsSelected()
        compose.screenshot("transfers-gold-oled")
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
        compose.onNodeWithTag("nav.settings").performClick()
        compose.onNodeWithText("Hi, guest!").assertIsDisplayed()
        compose.screenshot("profile-guest")
        compose.onNodeWithTag("nav.home").performClick()
        compose.onNodeWithTag("home.choose").performClick()
        compose.onNodeWithTag("profile.signIn").assertIsDisplayed()
        val graph = (compose.activity.application as QuantaApplication).graph
        assertEquals(0, graph.repository.state.value.records.size)
    }
}
