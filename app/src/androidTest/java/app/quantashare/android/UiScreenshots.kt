package app.quantashare.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Read the Compose root after layout. Sheets, dialogs and menus need the additional window. */
internal fun ComposeTestRule.screenshot(name: String, includeOverlay: Boolean = false) {
    waitForIdle()
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "ui-validation").apply { mkdirs() }
    val bitmap = if (includeOverlay) checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        else onRoot().captureToImage().asAndroidBitmap()
    try {
        File(directory, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally {
        bitmap.recycle()
    }
}
