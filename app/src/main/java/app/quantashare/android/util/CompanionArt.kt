package app.quantashare.android.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import app.quantashare.android.data.CloudIdentity
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.random.Random

/** Names, photos and rotating tokens never become part of the design. */
internal fun companionSeed(context: Context, identity: CloudIdentity?): Long {
    val owner = identity?.firebaseUid?.takeIf { it.isNotBlank() } ?: identity?.id
    if (!owner.isNullOrBlank()) {
        val digest = MessageDigest.getInstance("SHA-256").digest("quanta-companion/$owner".toByteArray())
        return ByteBuffer.wrap(digest).long
    }
    val store = context.getSharedPreferences("quanta.ui", Context.MODE_PRIVATE)
    val key = "guest_companion_seed"
    if (store.contains(key)) return store.getLong(key, 0L)
    // Guests upgrading from the original six companions keep their colour family.
    val old = store.getInt("profile_companion_seed", -1)
    val random = Random.nextLong(Long.MAX_VALUE - 6L)
    val seed = if (old in 0..5) random - random % 6 + old else random
    store.edit().putLong(key, seed).apply()
    return seed
}

internal enum class Expression(val description: String) {
    SMILE("Smiling"), LAUGH("Laughing"), WINK("Winking"), WOW("Surprised"),
}

/** One vector drawing for the profile and exported QR. Each renderer owns its drawing tools. */
internal class CompanionArt(seed: Long) {
    private val random = Random(seed)
    private val hue = listOf(164, 211, 331, 35, 94, 263)[Math.floorMod(seed, 6L).toInt()] + random.nextInt(-13, 14)
    private fun tone(saturation: Float, value: Float, shift: Int = 0) =
        Color.HSVToColor(floatArrayOf((hue + shift).toFloat(), saturation, value))

    private val ink = tone(.60f, .27f)
    private val rim = tone(.62f, .68f)
    private val luminous = tone(.24f, 1f, -12)
    private val pigment = tone(.42f + random.nextFloat() * .18f, .97f, 8)
    private val jelly = LinearGradient(42f, 19f, 64f, 106f, luminous, pigment, Shader.TileMode.CLAMP)
    private val ears = random.nextInt(3)
    private val earTilt = random.nextInt(6, 22).toFloat()
    private val eyeGap = 14f + random.nextFloat() * 5f
    private val eyeSize = 5.2f + random.nextFloat() * 1.4f
    private val freckles = random.nextBoolean()
    private val mark = random.nextInt(3)
    private val blush = Color.rgb(255, 139, 151)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val sides = intArrayOf(-1, 1)
    private val tuft = Path().apply {
        moveTo(-15f, 2f)
        quadTo(-3f, -29f, 3f, -19f)
        quadTo(14f, -2f, 14f, 14f)
        close()
    }
    private val silhouette = Path().apply {
        moveTo(60f, 19f)
        cubicTo(91f, 19f, 98f, 37f, 105f, 63f)
        cubicTo(114f, 99f, 93f, 105f, 60f, 105f)
        cubicTo(27f, 105f, 6f, 99f, 15f, 63f)
        cubicTo(22f, 37f, 29f, 19f, 60f, 19f)
        close()
    }

    /** The feet stay planted as the face and ears rebound at different angles. */
    fun draw(
        canvas: Canvas,
        side: Float,
        blink: Float = 1f,
        expression: Expression = Expression.SMILE,
        squash: Float = 0f,
        lean: Float = 0f,
        lift: Float = 0f,
    ) = with(canvas) {
        save()
        scale(side / 120f, side / 120f)
        translate(0f, -lift)
        for (direction in sides) {
            val x = 60f + direction * 20f
            paint.color = rim
            drawOval(x - 12f, 96f, x + 12f, 112f, paint)
            paint.color = pigment
            drawOval(x - 11f, 96f, x + 11f, 109f, paint)
        }
        scale(1f + squash * .09f, 1f - squash * .16f, 60f, 104f)
        rotate(lean * 6f, 60f, 98f)
        for (direction in sides) ear(direction, squash)
        paint.color = rim
        drawPath(silhouette, paint)
        save()
        scale(.955f, .945f, 60f, 56f)
        paint.shader = jelly
        drawPath(silhouette, paint)
        paint.shader = null
        restore()
        paint.color = 0xAFFFFFFF.toInt()
        drawArc(27f, 28f, 88f, 81f, 213f, 32f, false, stroke(4.5f))
        paint.style = Paint.Style.FILL
        drawCircle(30f, 48f, 1.9f, paint)
        paint.color = 0x80FFFFFF.toInt()
        for (i in 0..mark) {
            val x = 77f + i * 5f
            val y = 34f + i * 3f
            drawRoundRect(x, y, x + 3.8f, y + 9f, 2f, 2f, paint)
        }
        save()
        translate(lean * 4f, squash * 4f)
        for (direction in sides) {
            val cx = 60f + direction * (eyeGap + 10f)
            paint.color = blush
            drawOval(cx - 7f, 69f, cx + 7f, 77f, paint)
            if (freckles) {
                paint.color = 0xB0FFFFFF.toInt()
                drawCircle(cx - 2.6f, 72.5f, 1.2f, paint)
                drawCircle(cx + 2.6f, 72.5f, 1.2f, paint)
            }
            eye(direction, blink, expression)
        }
        mouth(expression)
        restore()
        restore()
    }

    private fun Canvas.ear(direction: Int, squash: Float) {
        save()
        translate(60f + direction * 25f, 29f)
        rotate(direction * (earTilt + squash * 17f))
        val top = if (ears == 0) -26f else -21f
        if (ears == 2) {
            paint.color = rim
            drawPath(tuft, paint)
            scale(.76f, .8f)
            paint.color = luminous
            drawPath(tuft, paint)
        } else {
            val width = if (ears == 0) 11f else 16f
            paint.color = rim
            drawOval(-width, top, width, 15f, paint)
            paint.color = luminous
            drawOval(-width + 2f, top + 2f, width - 2f, 13f, paint)
            paint.color = 0xFFFFB9BD.toInt()
            drawOval(-width * .57f, top + 6f, width * .57f, 9f, paint)
        }
        restore()
    }

    private fun Canvas.eye(direction: Int, blink: Float, expression: Expression) {
        val x = 60f + direction * eyeGap
        val wink = expression == Expression.WINK && direction > 0
        paint.color = ink
        if (expression == Expression.LAUGH || wink) {
            drawArc(x - 6f, 58f, x + 6f, 71f, 200f, 140f, false, stroke(3.4f))
            paint.style = Paint.Style.FILL
        } else {
            save()
            scale(1f, blink, x, 61f)
            val r = if (expression == Expression.WOW) eyeSize + 1.4f else eyeSize
            drawOval(x - r, 61f - r * 1.35f, x + r, 61f + r * 1.35f, paint)
            paint.color = Color.WHITE
            drawCircle(x - 1.8f, 58f, 2.2f, paint)
            drawCircle(x + 2.3f, 63f, 1f, paint)
            restore()
        }
    }

    private fun Canvas.mouth(expression: Expression) {
        paint.color = ink
        when (expression) {
            Expression.WOW -> drawOval(55f, 71f, 65f, 83f, paint)
            Expression.LAUGH -> {
                drawRoundRect(49f, 70f, 71f, 86f, 8f, 8f, paint)
                paint.color = blush
                drawOval(53f, 78f, 67f, 84f, paint)
            }
            else -> {
                drawArc(51f, 62f, 69f, 78f, 18f, 144f, false, stroke(3.1f))
                paint.style = Paint.Style.FILL
            }
        }
    }

    private fun stroke(width: Float) = paint.apply {
        style = Paint.Style.STROKE
        strokeWidth = width
    }
}
