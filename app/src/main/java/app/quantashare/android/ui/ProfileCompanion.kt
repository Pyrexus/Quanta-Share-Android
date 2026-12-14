package app.quantashare.android.ui

import android.content.Context
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import app.quantashare.android.ui.theme.LocalMotion
import kotlin.random.Random

/** A randomly selected friendly Quanta mascot, saved locally and animated in Profile. */
@Composable
fun ProfileCompanion(modifier: Modifier = Modifier, animated: Boolean = true) {
    val context = LocalContext.current
    val seed = remember(context) {
        val store = context.getSharedPreferences("quanta.ui", Context.MODE_PRIVATE)
        store.getInt("profile_companion_seed", -1).takeIf { it in 0..5 }
            ?: Random.Default.nextInt(6).also { store.edit().putInt("profile_companion_seed", it).apply() }
    }
    val fur = listOf(
        Color(0xFF73CBB8), Color(0xFF94BCEB), Color(0xFFDF9FBE),
        Color(0xFFE3B562), Color(0xFF9FC47D), Color(0xFFB4A4DF),
    )[seed]
    val ink = listOf(
        Color(0xFF19564D), Color(0xFF264D72), Color(0xFF703B59),
        Color(0xFF654515), Color(0xFF3E5E2E), Color(0xFF514174),
    )[seed]
    val motion = LocalMotion.current
    val shouldAnimate = animated && motion > 0
    val transition = rememberInfiniteTransition(label = "Quanta companion")
    val cycleMillis = 3600 + seed * 190
    val blinkState = if (shouldAnimate) transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = cycleMillis
                1f at 0
                1f at cycleMillis - 360
                .08f at cycleMillis - 280
                .08f at cycleMillis - 210
                1f at cycleMillis - 130
                1f at cycleMillis
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "Quanta companion blink",
    ) else remember { mutableFloatStateOf(1f) }
    val blink by blinkState
    val bobState = if (shouldAnimate) transition.animateFloat(
        initialValue = 0f,
        targetValue = -1.2f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = cycleMillis
                0f at 0
                -1.2f at cycleMillis / 2
                0f at cycleMillis
            },
        ),
        label = "Quanta companion float",
    ) else remember { mutableFloatStateOf(0f) }
    val bob by bobState
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.minDimension / 100f
            val offsetX = (size.width - 100f * unit) / 2f
            val offsetY = (size.height - 100f * unit) / 2f + bob * unit
            fun point(x: Float, y: Float) = Offset(offsetX + x * unit, offsetY + y * unit)
            fun oval(left: Float, top: Float, right: Float, bottom: Float, color: Color) {
                drawOval(
                    color = color,
                    topLeft = point(left, top),
                    size = Size((right - left) * unit, (bottom - top) * unit),
                )
            }

            val earWidth = 27f + (seed % 3) * 1.5f
            val earHeight = 33f + (seed % 2) * 3f
            val earTop = 6f + (seed % 2) * 2f
            oval(24f - earWidth / 2, earTop, 24f + earWidth / 2, earTop + earHeight, fur)
            oval(76f - earWidth / 2, earTop, 76f + earWidth / 2, earTop + earHeight, fur)
            oval(24f - earWidth / 4, earTop + 8f, 24f + earWidth / 4, earTop + earHeight - 7f, Color(0xFFFFD5DB))
            oval(76f - earWidth / 4, earTop + 8f, 76f + earWidth / 4, earTop + earHeight - 7f, Color(0xFFFFD5DB))
            drawCircle(ink.copy(alpha = .12f), radius = 39f * unit, center = point(50f, 55f))
            drawCircle(fur, radius = 39f * unit, center = point(50f, 53f))
            oval(29f, 24f, 47f, 31f, Color.White.copy(alpha = .24f))
            if (blink < .4f) {
                drawLine(ink, point(30f, 49f), point(42f, 49f), 2.8f * unit, StrokeCap.Round)
                drawLine(ink, point(58f, 49f), point(70f, 49f), 2.8f * unit, StrokeCap.Round)
            } else {
                oval(31.5f, 41f, 40.5f, 55f, ink)
                oval(59.5f, 41f, 68.5f, 55f, ink)
                drawCircle(Color.White, 1.7f * unit, point(34.5f, 45f))
                drawCircle(Color.White, 1.7f * unit, point(62.5f, 45f))
            }
            drawCircle(Color(0xFFF18F9A).copy(alpha = .72f), 5f * unit, point(25f, 61f))
            drawCircle(Color(0xFFF18F9A).copy(alpha = .72f), 5f * unit, point(75f, 61f))
            drawCircle(ink, 2.4f * unit, point(50f, 58f))
            val smileDrop = 7f + (seed % 3) * 1.2f
            val smile = Path().apply {
                moveTo(point(42f, 64f).x, point(42f, 64f).y)
                quadraticTo(point(50f, 64f + smileDrop).x, point(50f, 64f + smileDrop).y, point(58f, 64f).x, point(58f, 64f).y)
            }
            drawPath(smile, ink, style = Stroke(2.1f * unit, cap = StrokeCap.Round))
            val badge = point(79f, 76f)
            drawCircle(Color.White.copy(alpha = .92f), 10f * unit, badge)
            drawCircle(ink, 7.4f * unit, badge)
            val star = Path().apply {
                moveTo(point(79f, 70f).x, point(79f, 70f).y)
                lineTo(point(80.5f, 74.5f).x, point(80.5f, 74.5f).y)
                lineTo(point(85f, 76f).x, point(85f, 76f).y)
                lineTo(point(80.5f, 77.5f).x, point(80.5f, 77.5f).y)
                lineTo(point(79f, 82f).x, point(79f, 82f).y)
                lineTo(point(77.5f, 77.5f).x, point(77.5f, 77.5f).y)
                lineTo(point(73f, 76f).x, point(73f, 76f).y)
                lineTo(point(77.5f, 74.5f).x, point(77.5f, 74.5f).y)
                close()
            }
            drawPath(star, Color.White)
        }
    }
}
