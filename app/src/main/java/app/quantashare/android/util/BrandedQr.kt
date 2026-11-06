package app.quantashare.android.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object BrandedQr {
    private val ink = Color.rgb(34, 55, 139)
    fun create(url: String, poster: Boolean = false): Bitmap {
        val width = if (poster) 1080 else 720
        val height = if (poster) 1360 else 720
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(if (poster) Color.rgb(245, 247, 255) else Color.WHITE)
        if (poster) {
            paint.color = ink; paint.typeface = Typeface.create("sans-serif", Typeface.BOLD); paint.textAlign = Paint.Align.CENTER; paint.textSize = 36f
            canvas.drawText("QUANTA SHARE", width / 2f, 105f, paint)
            paint.textSize = 55f; canvas.drawText("One scan. All yours.", width / 2f, 189f, paint)
            paint.color = Color.WHITE; canvas.drawRoundRect(RectF(60f, 250f, 1020f, 1210f), 56f, 56f, paint)
        }
        val matrix = MultiFormatWriter().encode(url, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H, EncodeHintType.MARGIN to 0))
        val qrSize = if (poster) 980f else 640f
        val qrLeft = (width - qrSize) / 2f
        val qrTop = if (poster) 250f else 40f
        val module = qrSize / (matrix.width + 8)
        paint.color = ink
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (!matrix[x, y]) continue
            val left = qrLeft + (x + 4) * module
            val top = qrTop + (y + 4) * module
            val finder = (x < 7 && y < 7) || (x >= matrix.width - 7 && y < 7) || (x < 7 && y >= matrix.height - 7)
            // Black finder patterns survive local camera thresholding, even in the full-size poster.
            paint.color = if (finder) Color.BLACK else ink
            paint.isAntiAlias = !finder
            if (finder) canvas.drawRect(left, top, left + module + .2f, top + module + .2f, paint)
            else canvas.drawRoundRect(RectF(left, top, left + module + .2f, top + module + .2f), module * .24f, module * .24f, paint)
        }
        val centerX = width / 2f
        val centerY = qrTop + qrSize / 2
        val radius = qrSize * .067f
        paint.isAntiAlias = true
        paint.color = Color.WHITE; canvas.drawCircle(centerX, centerY, radius + module, paint)
        canvas.save()
        canvas.translate(centerX - radius, centerY - radius); canvas.scale(radius / 32f, radius / 32f)
        paint.color = Color.rgb(63, 98, 232); canvas.drawRoundRect(RectF(0f, 0f, 64f, 64f), 16f, 16f, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.7f; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.WHITE
        canvas.drawPath(Path().apply { moveTo(20f, 39f); cubicTo(13f, 39f, 9f, 34f, 9f, 29f); cubicTo(9f, 23f, 13f, 19f, 19f, 19f); cubicTo(20f, 11f, 25f, 7f, 32f, 7f); cubicTo(40f, 7f, 46f, 13f, 46f, 21f); cubicTo(53f, 21f, 58f, 26f, 58f, 32f); cubicTo(58f, 39f, 53f, 43f, 46f, 43f) }, paint)
        paint.color = Color.rgb(134, 226, 248)
        canvas.drawPath(Path().apply { moveTo(25f, 24f); lineTo(36f, 24f); lineTo(43f, 31f); lineTo(43f, 55f); lineTo(25f, 55f); close(); moveTo(36f, 24f); lineTo(36f, 31f); lineTo(43f, 31f); moveTo(30f, 39f); lineTo(38f, 39f); moveTo(30f, 46f); lineTo(36f, 46f) }, paint)
        canvas.restore(); paint.style = Paint.Style.FILL
        if (poster) {
            paint.color = ink; paint.textSize = 30f; paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            canvas.drawText("Your files. Beautifully connected.", width / 2f, 1285f, paint)
        }
        return bitmap
    }
}
