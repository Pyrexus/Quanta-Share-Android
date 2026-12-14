package app.quantashare.android.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object BrandedQr {
    private val ink = Color.rgb(28, 42, 88)

    /** Preview and export use the same artwork. The encoded data is always just the share URL. */
    fun create(url: String, poster: Boolean = false, seed: Long = 0L): Bitmap {
        val matrix = MultiFormatWriter().encode(
            url, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H, EncodeHintType.MARGIN to 0),
        )
        val width = if (poster) 1080 else 720
        val bitmap = Bitmap.createBitmap(width, width * 23 / 20, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint()
        // Integer pixels per cell, four quiet modules per edge and undisturbed finder squares.
        val module = (width / (matrix.width + 8)).toFloat()
        val margin = ((width - matrix.width * module.toInt()) / 2).toFloat()
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (!matrix[x, y]) continue
            val left = margin + x * module
            val top = margin + y * module
            val finder = (x < 7 && y < 7) || (x >= matrix.width - 7 && y < 7) || (x < 7 && y >= matrix.height - 7)
            paint.color = if (finder) Color.BLACK else ink
            paint.isAntiAlias = !finder
            if (finder) canvas.drawRect(left, top, left + module, top + module, paint)
            else canvas.drawRoundRect(left, top, left + module, top + module, module * .2f, module * .2f, paint)
        }
        val center = width / 2f
        val radius = width * .066f
        paint.isAntiAlias = true
        paint.color = Color.WHITE
        canvas.drawCircle(center, center, radius + module, paint)
        canvas.save()
        canvas.translate(center - radius, center - radius)
        CompanionArt(seed).draw(canvas, radius * 2f)
        canvas.restore()
        drawBrand(canvas, width, paint)
        return bitmap
    }

    private fun drawBrand(canvas: Canvas, width: Int, paint: Paint) {
        canvas.save()
        canvas.scale(width / 720f, width / 720f)
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        paint.textSize = 48f
        val brand = "Quanta Share"
        val start = (720f - paint.measureText(brand) - 80f) / 2
        paint.color = ink
        canvas.drawText(brand, start + 80f, 777f, paint)
        canvas.translate(start, 727f)
        paint.color = Color.rgb(63, 98, 232)
        canvas.drawRoundRect(0f, 0f, 64f, 64f, 16f, 16f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.7f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.WHITE
        val cloud = Path().apply {
            moveTo(20f, 39f)
            cubicTo(13f, 39f, 9f, 34f, 9f, 29f)
            cubicTo(9f, 23f, 13f, 19f, 19f, 19f)
            cubicTo(20f, 11f, 25f, 7f, 32f, 7f)
            cubicTo(40f, 7f, 46f, 13f, 46f, 21f)
            cubicTo(53f, 21f, 58f, 26f, 58f, 32f)
            cubicTo(58f, 39f, 53f, 43f, 46f, 43f)
        }
        canvas.drawPath(cloud, paint)
        paint.color = Color.rgb(134, 226, 248)
        val page = Path().apply {
            moveTo(25f, 24f)
            lineTo(36f, 24f)
            lineTo(43f, 31f)
            lineTo(43f, 55f)
            lineTo(25f, 55f)
            close()
            moveTo(36f, 24f)
            lineTo(36f, 31f)
            lineTo(43f, 31f)
            moveTo(30f, 39f)
            lineTo(38f, 39f)
            moveTo(30f, 46f)
            lineTo(36f, 46f)
        }
        canvas.drawPath(page, paint)
        canvas.restore()
    }
}
