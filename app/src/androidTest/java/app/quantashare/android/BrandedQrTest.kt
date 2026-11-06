package app.quantashare.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.quantashare.android.util.BrandedQr
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrandedQrTest {
    @Test fun logoAndPosterStylingPreserveScanableFileAndBatchLinks() {
        for (prefix in listOf("s", "c")) for (length in listOf(22, 43)) for (poster in listOf(false, true)) {
            val url = "https://quanta-share.100coldice.workers.dev/$prefix/${"q".repeat(length)}"
            val bitmap = BrandedQr.create(url, poster)
            try {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels))))
                assertEquals(url, decoded.text)
            } finally { bitmap.recycle() }
        }
    }
}
