package app.quantashare.android.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quantashare.android.R
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.Preferences

/** Base motion duration in ms. 0 means the person asked for reduced motion. */
val LocalMotion = staticCompositionLocalOf { 300 }
val LocalOled = staticCompositionLocalOf { false }

/**
 * Aurora: the Quanta Share colour world. Iris leads, magenta and coral carry energy,
 * mint confirms, amber warns. Every file kind and every screen owns one hue.
 */
@Immutable data class Aurora(
    val iris: Color, val magenta: Color, val coral: Color, val mint: Color, val amber: Color, val sky: Color,
    /** Surfaces layered over the canvas. */
    val glass: Color, val glassStrong: Color, val hairline: Color, val hairlineBright: Color,
    /** Soft background glows. */
    val glowA: Color, val glowB: Color, val glowC: Color,
    val ink: Color, val inkMuted: Color, val inkFaint: Color, val canvas: Color,
    val shadow: Color, val dark: Boolean,
) {
    /** The signature sweep: iris to magenta to coral. Used for primary actions and progress only. */
    val signature: Brush get() = Brush.linearGradient(listOf(iris, magenta, coral))
    val signatureColors: List<Color> get() = listOf(iris, magenta, coral)

    /** One accent per file kind, so a list of files reads at a glance. */
    fun kind(kind: String, collection: Boolean = false): Color = when {
        collection -> iris
        kind == "Image" -> coral
        kind == "Video" -> magenta
        kind == "Audio" -> sky
        kind == "Document" -> mint
        else -> amber
    }
}

private val DarkAurora = Aurora(
    iris = Color(0xFF8B7DFF), magenta = Color(0xFFF25CA8), coral = Color(0xFFFF9466), mint = Color(0xFF3EDDA8), amber = Color(0xFFFFC857), sky = Color(0xFF5CC8FF),
    glass = Color(0xFF15131D).copy(alpha = .78f), glassStrong = Color(0xFF1C1927).copy(alpha = .94f), hairline = Color.White.copy(alpha = .09f), hairlineBright = Color.White.copy(alpha = .20f),
    glowA = Color(0xFF6A55FF), glowB = Color(0xFFE2408F), glowC = Color(0xFFFF7A45),
    ink = Color(0xFFF5F2FB), inkMuted = Color(0xFFB4ADC6), inkFaint = Color(0xFF7D768F), canvas = Color.Black,
    shadow = Color.Black, dark = true,
)
private val LightAurora = Aurora(
    iris = Color(0xFF5A48E6), magenta = Color(0xFFC92F7E), coral = Color(0xFFD9532A), mint = Color(0xFF0B8F66), amber = Color(0xFFA86F00), sky = Color(0xFF0B7FC0),
    glass = Color.White.copy(alpha = .74f), glassStrong = Color.White.copy(alpha = .95f), hairline = Color(0xFF2A1F4D).copy(alpha = .09f), hairlineBright = Color.White,
    glowA = Color(0xFFB9AEFF), glowB = Color(0xFFFFB3D6), glowC = Color(0xFFFFCDB2),
    ink = Color(0xFF16121F), inkMuted = Color(0xFF5B5568), inkFaint = Color(0xFF8D879A), canvas = Color(0xFFF7F5F2),
    shadow = Color(0xFF3A2A7A), dark = false,
)
val LocalAurora = staticCompositionLocalOf { DarkAurora }

private val Sora = FontFamily(Font(R.font.sora), Font(R.font.sora, FontWeight.SemiBold), Font(R.font.sora, FontWeight.Bold))
private val Inter = FontFamily(Font(R.font.inter), Font(R.font.inter, FontWeight.Medium), Font(R.font.inter, FontWeight.SemiBold))
private val Hero = FontFamily(Font(R.font.sora_extrabold, FontWeight.ExtraBold))
private val Type = Typography(
    displayMedium = TextStyle(fontFamily = Hero, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1.7).sp),
    displaySmall = TextStyle(fontFamily = Hero, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 41.sp, letterSpacing = (-1.4).sp),
    headlineLarge = TextStyle(fontFamily = Hero, fontWeight = FontWeight.ExtraBold, fontSize = 31.sp, lineHeight = 37.sp, letterSpacing = (-1.1).sp),
    headlineMedium = TextStyle(fontFamily = Sora, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontFamily = Sora, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = Sora, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.35).sp),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 17.sp, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp, fontFeatureSettings = "tnum"),
)

private fun scheme(a: Aurora): ColorScheme = if (a.dark) darkColorScheme(
    primary = a.iris, onPrimary = Color.White, primaryContainer = Color(0xFF241D4A), onPrimaryContainer = Color(0xFFE2DCFF),
    secondary = a.magenta, onSecondary = Color.White, secondaryContainer = Color(0xFF3A1730), onSecondaryContainer = Color(0xFFFFD8EA),
    tertiary = a.coral, onTertiary = Color(0xFF2A0E00), tertiaryContainer = Color(0xFF3D2015), onTertiaryContainer = Color(0xFFFFDCCB),
    background = a.canvas, onBackground = a.ink, surface = a.canvas, onSurface = a.ink,
    surfaceVariant = Color(0xFF1E1B28), onSurfaceVariant = a.inkMuted, outline = Color(0xFF6E6880), outlineVariant = Color(0xFF2A2636),
    surfaceContainerLowest = Color(0xFF07060A), surfaceContainerLow = Color(0xFF0F0E15), surfaceContainer = Color(0xFF17151F),
    surfaceContainerHigh = Color(0xFF201D2A), surfaceContainerHighest = Color(0xFF2A2636),
    error = Color(0xFFFF6B7A), onError = Color(0xFF3A0010), errorContainer = Color(0xFF3B1218), onErrorContainer = Color(0xFFFFD9DD),
    inverseSurface = a.ink, inverseOnSurface = Color(0xFF16121F),
) else lightColorScheme(
    primary = a.iris, onPrimary = Color.White, primaryContainer = Color(0xFFE8E4FF), onPrimaryContainer = Color(0xFF241A73),
    secondary = a.magenta, onSecondary = Color.White, secondaryContainer = Color(0xFFFFE2EF), onSecondaryContainer = Color(0xFF5E0F37),
    tertiary = a.coral, onTertiary = Color.White, tertiaryContainer = Color(0xFFFFE6DA), onTertiaryContainer = Color(0xFF5A1F06),
    background = a.canvas, onBackground = a.ink, surface = a.canvas, onSurface = a.ink,
    surfaceVariant = Color(0xFFEDE9F2), onSurfaceVariant = a.inkMuted, outline = Color(0xFF8D879A), outlineVariant = Color(0xFFE0DBE7),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFFFF), surfaceContainer = Color(0xFFF1EEF5),
    surfaceContainerHigh = Color(0xFFEAE6F0), surfaceContainerHighest = Color(0xFFE2DDE9),
    error = Color(0xFFC62F43), onError = Color.White, errorContainer = Color(0xFFFFE4E7), onErrorContainer = Color(0xFF6B0F1C),
    inverseSurface = Color(0xFF231E2E), inverseOnSurface = Color(0xFFF5F2FB),
)

@Composable fun QuantaTheme(preferences: Preferences = Preferences(), content: @Composable () -> Unit) {
    val dark = when (preferences.theme) { AppTheme.SYSTEM -> isSystemInDarkTheme(); AppTheme.OLED -> true; AppTheme.LIGHT -> false }
    val aurora = if (dark) DarkAurora else LightAurora
    val motion = if (preferences.reduceMotion) 0 else 300
    val target = scheme(aurora)
    @Composable fun smooth(color: Color): Color {
        val value by animateColorAsState(color, tween(if (motion == 0) 0 else 420, easing = FastOutSlowInEasing), label = "Theme color")
        return value
    }
    val colors = target.copy(
        primary = smooth(target.primary), primaryContainer = smooth(target.primaryContainer), onPrimaryContainer = smooth(target.onPrimaryContainer),
        secondaryContainer = smooth(target.secondaryContainer), onSecondaryContainer = smooth(target.onSecondaryContainer),
        background = smooth(target.background), onBackground = smooth(target.onBackground), surface = smooth(target.surface), onSurface = smooth(target.onSurface),
        onSurfaceVariant = smooth(target.onSurfaceVariant), outlineVariant = smooth(target.outlineVariant),
        surfaceContainerLow = smooth(target.surfaceContainerLow), surfaceContainer = smooth(target.surfaceContainer), surfaceContainerHigh = smooth(target.surfaceContainerHigh),
    )
    CompositionLocalProvider(LocalMotion provides motion, LocalOled provides dark, LocalAurora provides aurora) {
        MaterialTheme(colorScheme = colors, shapes = Shapes(RoundedCornerShape(10.dp), RoundedCornerShape(14.dp), RoundedCornerShape(20.dp), RoundedCornerShape(26.dp), RoundedCornerShape(32.dp)), typography = Type, content = content)
    }
}
