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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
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

val LocalMotion = staticCompositionLocalOf { 300 }
val LocalOled = staticCompositionLocalOf { false }
private val Sora = FontFamily(Font(R.font.sora), Font(R.font.sora, FontWeight.SemiBold), Font(R.font.sora, FontWeight.Bold))
private val Inter = FontFamily(Font(R.font.inter), Font(R.font.inter, FontWeight.Medium), Font(R.font.inter, FontWeight.SemiBold))
private val Type = Typography(
    displaySmall = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 47.sp, letterSpacing = (-1.6).sp),
    headlineLarge = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 34.sp, letterSpacing = (-0.7).sp),
    headlineSmall = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 29.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = Sora, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
)
private val Light = lightColorScheme(
    primary = Color(0xFF176B48), onPrimary = Color.White, primaryContainer = Color(0xFFD9EEC7), onPrimaryContainer = Color(0xFF18391F),
    secondary = Color(0xFF4D6250), onSecondary = Color.White, secondaryContainer = Color(0xFFE6EDDE), onSecondaryContainer = Color(0xFF283B28),
    tertiary = Color(0xFF796044), tertiaryContainer = Color(0xFFF4E8D5), onTertiaryContainer = Color(0xFF4A351B),
    background = Color(0xFFF7F9F4), onBackground = Color(0xFF17251B), surface = Color(0xFFF7F9F4), onSurface = Color(0xFF17251B),
    surfaceVariant = Color(0xFFE8EDE3), onSurfaceVariant = Color(0xFF536050), outline = Color(0xFF808D7D), outlineVariant = Color(0xFFDDE4D7),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFFFF), surfaceContainer = Color(0xFFF0F4EB),
    surfaceContainerHigh = Color(0xFFEAF0E4), surfaceContainerHighest = Color(0xFFE4EBDE), error = Color(0xFFAE302E), errorContainer = Color(0xFFFFEAE8), onErrorContainer = Color(0xFF7C2220),
)
private val Oled = darkColorScheme(
    primary = Color(0xFFC0EF8A), onPrimary = Color(0xFF152509), primaryContainer = Color(0xFF26371E), onPrimaryContainer = Color(0xFFD6EEC0),
    secondary = Color(0xFFB8C9AB), onSecondary = Color(0xFF1B2515), secondaryContainer = Color(0xFF242C20), onSecondaryContainer = Color(0xFFDFE8D6),
    tertiary = Color(0xFFE7C79B), tertiaryContainer = Color(0xFF34291D), onTertiaryContainer = Color(0xFFF4DEBD),
    background = Color.Black, onBackground = Color(0xFFF1F4ED), surface = Color.Black, onSurface = Color(0xFFF1F4ED),
    surfaceVariant = Color(0xFF232721), onSurfaceVariant = Color(0xFFAFB8A7), outline = Color(0xFF747E6C), outlineVariant = Color(0xFF2B3126),
    surfaceContainerLowest = Color(0xFF090A09), surfaceContainerLow = Color(0xFF111310), surfaceContainer = Color(0xFF191C16),
    surfaceContainerHigh = Color(0xFF21251D), surfaceContainerHighest = Color(0xFF2B3026), error = Color(0xFFFFB4AA), errorContainer = Color(0xFF3E1917), onErrorContainer = Color(0xFFFFDAD6),
)

@Composable fun QuantaTheme(preferences: Preferences = Preferences(), content: @Composable () -> Unit) {
    val dark = when (preferences.theme) { AppTheme.SYSTEM -> isSystemInDarkTheme(); AppTheme.OLED -> true; AppTheme.LIGHT -> false }
    val duration = if (preferences.reduceMotion) 0 else 400
    val target = if (dark) Oled else Light
    @Composable fun smooth(color: Color): Color {
        val value by animateColorAsState(color, tween(duration, easing = FastOutSlowInEasing), label = "Theme color")
        return value
    }
    val colors = target.copy(
        primary = smooth(target.primary), onPrimary = smooth(target.onPrimary), primaryContainer = smooth(target.primaryContainer), onPrimaryContainer = smooth(target.onPrimaryContainer),
        secondary = smooth(target.secondary), secondaryContainer = smooth(target.secondaryContainer), onSecondaryContainer = smooth(target.onSecondaryContainer),
        tertiaryContainer = smooth(target.tertiaryContainer), onTertiaryContainer = smooth(target.onTertiaryContainer),
        background = smooth(target.background), onBackground = smooth(target.onBackground), surface = smooth(target.surface), onSurface = smooth(target.onSurface),
        surfaceVariant = smooth(target.surfaceVariant), onSurfaceVariant = smooth(target.onSurfaceVariant), outline = smooth(target.outline), outlineVariant = smooth(target.outlineVariant),
        surfaceContainerLowest = smooth(target.surfaceContainerLowest), surfaceContainerLow = smooth(target.surfaceContainerLow), surfaceContainer = smooth(target.surfaceContainer),
        surfaceContainerHigh = smooth(target.surfaceContainerHigh), surfaceContainerHighest = smooth(target.surfaceContainerHighest),
    )
    CompositionLocalProvider(LocalMotion provides if (preferences.reduceMotion) 0 else 300, LocalOled provides dark) {
        MaterialTheme(colorScheme = colors, shapes = Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(18.dp), RoundedCornerShape(24.dp), RoundedCornerShape(30.dp)), typography = Type, content = content)
    }
}
