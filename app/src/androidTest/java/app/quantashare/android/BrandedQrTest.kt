package app.quantashare.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.quantashare.android.util.BrandedQr
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BrandedQrTest {
    @Test fun logoAndPosterStylingPreserveScanableFileAndBatchLinks() {
        for (prefix in listOf("s", "c")) for (length in listOf(8, 22, 43)) for (poster in listOf(false, true)) {
            val url = "https://quanta-share.100coldice.workers.dev/$prefix/${"q".repeat(length)}"
            val bitmap = BrandedQr.create(url, poster)
            try {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val decoded = try { MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))) }
                    catch (failure: Exception) {
                        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "qr-failure.png")
                        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                        throw AssertionError("QR could not decode: path=$prefix, tokenLength=$length, poster=$poster", failure)
                    }
                assertEquals(url, decoded.text)
            } finally { bitmap.recycle() }
        }
    }
}
