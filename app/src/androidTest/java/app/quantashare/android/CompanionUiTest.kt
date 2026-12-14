package app.quantashare.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.Preferences
import app.quantashare.android.ui.ProfileCompanion
import app.quantashare.android.ui.QrShareCard
import app.quantashare.android.ui.theme.QuantaTheme
import app.quantashare.android.util.companionSeed
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompanionUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun guestAndAccountCompanionsStayStableThroughProfileChanges() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val guest = companionSeed(context, null)
        val profile = CloudIdentity("fixture", "1", "Sam", "abc")
        val original = companionSeed(context, profile)
        assertEquals(original, companionSeed(context, profile.copy(name = "Alex", token = "updated")))
        assertNotEquals(original, companionSeed(context, profile.copy(firebaseUid = "xyz")))
        assertEquals(guest, companionSeed(context, null))
    }

    @Test fun reducedMotionCompanionStillRespondsToTaps() {
        compose.setContent {
            QuantaTheme(Preferences(reduceMotion = true)) {
                ProfileCompanion(Modifier.size(64.dp))
            }
        }
        compose.onNodeWithTag("profile.companion").performClick()
        val companion = compose.onNodeWithTag("companion.play").assertIsDisplayed()
        for (expression in listOf("Laughing", "Winking", "Surprised")) {
            companion.performClick()
            assertEquals(expression, companion.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
            if (expression == "Winking") screenshot("companion-play")
        }
        compose.onNodeWithTag("companion.close").performScrollTo().performClick()
        companion.assertDoesNotExist()
    }

    @Test fun qrImageOnlyAppearsOnDemandAndCanBeSavedAndDismissed() {
        val saves = AtomicInteger()
        compose.setContent {
            QuantaTheme {
                QrShareCard("https://quanta-share.100coldice.workers.dev/s/abcdefgh") { saves.incrementAndGet() }
            }
        }
        compose.onNodeWithTag("qr.image").assertDoesNotExist()
        compose.onNodeWithTag("qr.save").assertDoesNotExist()
        compose.onNodeWithTag("qr.toggle").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("qr.image")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("qr.image").assertIsDisplayed()
        screenshot("qr-preview")
        compose.onNodeWithTag("qr.save").performScrollTo().performClick()
        assertEquals(1, saves.get())
        compose.onNodeWithTag("qr.close").performScrollTo().performClick()
        compose.onNodeWithTag("qr.image").assertDoesNotExist()
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "ui-validation").apply { mkdirs() }
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }
}
