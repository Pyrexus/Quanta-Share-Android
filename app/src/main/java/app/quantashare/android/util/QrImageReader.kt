package app.quantashare.android.util

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.quantashare.android.network.UrlPolicy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

/** Decode locally, with bounded image memory. QR payloads use the same origin policy as pasted links. */
object QrImageReader {
    private const val MAX_DIMENSION = 2048

    suspend fun read(resolver: ContentResolver, uri: Uri, urls: UrlPolicy): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("This image could not be opened. Choose a photo or screenshot of the QR code.")
        var sample = 1
        while (bounds.outWidth / sample > MAX_DIMENSION || bounds.outHeight / sample > MAX_DIMENSION) sample *= 2
        ensureActive()
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("This image could not be opened. Try another photo.")
        try {
            ensureActive()
            decode(bitmap, urls)
        } finally { bitmap.recycle() }
    }

    fun decode(bitmap: Bitmap, urls: UrlPolicy): String {
        require(bitmap.width <= MAX_DIMENSION && bitmap.height <= MAX_DIMENSION) { "QR image is too large" }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)
        val reader = MultiFormatReader()
        for (luminance in listOf(source, source.invert())) for (hybrid in listOf(true, false)) {
            try {
                val result = reader.decode(BinaryBitmap(if (hybrid) HybridBinarizer(luminance) else GlobalHistogramBinarizer(luminance)), hints)
                return urls.normalizeIncomingShare(result.text)
                    ?: throw IOException("This QR code is not a Quanta Share link. Choose a Quanta Share QR image.")
            } catch (_: ReaderException) {
                // Low-contrast and inverted gallery images need different thresholding.
            } finally { reader.reset() }
        }
        throw IOException("No QR code found. Choose a clear photo or screenshot showing the whole code.")
    }
}
