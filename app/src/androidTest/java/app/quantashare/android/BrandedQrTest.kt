package app.quantashare.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.quantashare.android.util.BrandedQr
import app.quantashare.android.util.QrImageReader
import app.quantashare.android.network.UrlPolicy
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import kotlinx.coroutines.runBlocking
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BrandedQrTest {
    @Test fun galleryReaderHandlesRotatedPostersAndRejectsForeignQrLinks() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val urls = UrlPolicy("https://quanta-share.100coldice.workers.dev")
        val url = urls.collectionUrl("Qr123456")
        val poster = BrandedQr.create(url, poster = true)
        val rotated = Bitmap.createBitmap(poster, 0, 0, poster.width, poster.height, Matrix().apply { postRotate(90f) }, true)
        val file = File.createTempFile("gallery-qr", ".png", context.cacheDir)
        try {
            file.outputStream().use { rotated.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertEquals(url, QrImageReader.read(context.contentResolver, Uri.fromFile(file), urls))
            val foreign = BrandedQr.create("https://example.org/s/Qr123456")
            try { assertTrue(runCatching { QrImageReader.decode(foreign, urls) }.exceptionOrNull()?.message?.contains("not a Quanta Share link") == true) }
            finally { foreign.recycle() }
            val empty = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
            try { assertTrue(runCatching { QrImageReader.decode(empty, urls) }.exceptionOrNull()?.message?.contains("No QR code found") == true) }
            finally { empty.recycle() }
        } finally { rotated.recycle(); poster.recycle(); file.delete() }
    }
    @Test fun companionAndBrandingPreserveScannableFileAndBatchLinks() {
        for (prefix in listOf("s", "c")) for (length in listOf(8, 22, 43)) for (poster in listOf(false, true)) {
            val url = "https://quanta-share.100coldice.workers.dev/$prefix/${"q".repeat(length)}"
            val seed = if (prefix == "s") length.toLong() else -length.toLong()
            val bitmap = BrandedQr.create(url, poster, seed)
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
