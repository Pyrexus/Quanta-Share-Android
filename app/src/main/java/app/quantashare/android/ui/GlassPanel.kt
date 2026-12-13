package app.quantashare.android.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.quantashare.android.ui.theme.Glass
import app.quantashare.android.ui.theme.LocalAppearance
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.ui.theme.LocalOled

/** The lens only samples the decorative colour field. Controls stay on a separate, sharp layer. */
@Composable
internal fun GlassPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 32.dp,
    focus: Float = .32f,
    content: @Composable () -> Unit,
) {
    val glass = LocalAppearance.current.glass
    val dark = LocalOled.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(radius)
    val edge = if (glass == Glass.OFF) Modifier else {
        val rim = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (dark) .48f else .98f),
                colors.primary.copy(alpha = .15f),
                colors.tertiary.copy(alpha = .28f),
                Color.White.copy(alpha = if (dark) .32f else .88f),
            ),
        )
        Modifier.border(1.dp, rim, shape)
    }
    Box(modifier.clip(shape).background(colors.surfaceContainerLow).then(edge)) {
        if (glass != Glass.OFF) {
            val soft = glass == Glass.SOFT
            val light = animateFloatAsState(focus, tween(LocalMotion.current), label = "Glass light")
            val lens = if (Build.VERSION.SDK_INT >= 33 && LocalView.current.isHardwareAccelerated) {
                Modifier.refract(radius)
            } else Modifier
            val frost = if (soft && Build.VERSION.SDK_INT >= 31) Modifier.blur(7.dp) else Modifier
            // Tint with container colours in daylight to keep the reflections bright.
            val primary = if (dark) colors.primary else lerp(colors.primaryContainer, colors.primary, .24f)
            val accent = if (dark) colors.tertiary else lerp(colors.tertiaryContainer, colors.tertiary, .24f)
            Canvas(Modifier.matchParentSize().then(lens).then(frost)) {
                val w = size.width
                val h = size.height
                val opacity = if (soft) .16f else .23f
                val intensity = if (dark) opacity else opacity * 2.6f
                drawRect(
                    Brush.radialGradient(
                        listOf(primary.copy(alpha = intensity), primary.copy(alpha = 0f)),
                        center = Offset(w * light.value, h * .14f), radius = w * .65f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = intensity), accent.copy(alpha = 0f)),
                        center = Offset(w * .95f, h * .8f), radius = w * .55f,
                    ),
                )
                val wave = Path().apply {
                    moveTo(0f, .66f * h)
                    cubicTo(.29f * w, h, .66f * w, -.18f * h, w, .22f * h)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    wave,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) .10f else .52f),
                            colors.surface.copy(alpha = if (dark) .46f else .65f),
                        ),
                    ),
                )
            }
        }
        content()
    }
}

// Bend samples along the inward normal of a rounded rectangle, fading to zero beyond its rim.
private const val LENS = """
    uniform shader backdrop;
    uniform float2 bounds;
    uniform float radius;
    half4 main(float2 pos) {
        float2 p = pos - bounds * 0.5;
        float2 q = abs(p) - bounds * 0.5 + radius;
        float2 n = max(q, float2(0.0));
        float len = max(length(n), 0.001);
        float depth = radius - len;
        float rim = 1.0 - smoothstep(0.0, radius * 0.55, depth);
        float2 normal = sign(p) * n / len;
        float2 samplePoint = pos - normal * radius * rim * 0.32;
        half4 color = backdrop.eval(samplePoint);
        float glint = abs(dot(normal, float2(0.6, 0.8))) * rim;
        return mix(color, half4(1.0), half(glint * glint * 0.20));
    }
"""

@RequiresApi(33)
@Composable
private fun Modifier.refract(radius: Dp): Modifier {
    val lens = remember { runCatching { RuntimeShader(LENS) }.getOrNull() } ?: return this
    return graphicsLayer {
        if (size.width > 0f && size.height > 0f) {
            lens.setFloatUniform("bounds", size.width, size.height)
            lens.setFloatUniform("radius", minOf(radius.toPx(), size.minDimension / 2))
            renderEffect = RenderEffect.createRuntimeShaderEffect(lens, "backdrop").asComposeRenderEffect()
        }
    }
}
