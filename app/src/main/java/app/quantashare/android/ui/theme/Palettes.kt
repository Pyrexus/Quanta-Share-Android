package app.quantashare.android.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Each row runs from dark ink to pale fill. The same tones back both brightness modes
// so that the swatches in Appearance also match the actual buttons and cards.
private class Tones(ink: Long, deep: Long, base: Long, bright: Long, pale: Long) {
    val ink = Color(ink)
    val deep = Color(deep)
    val base = Color(base)
    val bright = Color(bright)
    val pale = Color(pale)
}

private data class Accents(val primary: Tones, val secondary: Tones, val tertiary: Tones)

internal fun ColorScheme.withPalette(palette: Palette, dark: Boolean): ColorScheme {
    val (p, s, t) =
        when (palette) {
            Palette.WALLPAPER, Palette.QUANTA -> return this
            Palette.LAGOON ->
                Accents(
                    Tones(0xFF003732, 0xFF004F48, 0xFF00665D, 0xFF6FE0CD, 0xFFA0F5E2),
                    Tones(0xFF003357, 0xFF134D73, 0xFF1E5B88, 0xFF91CEFF, 0xFFD4EAFF),
                    Tones(0xFF1A2964, 0xFF314486, 0xFF4558A4, 0xFFB6C4FF, 0xFFE1E5FF),
                )
            Palette.ORCHID ->
                Accents(
                    Tones(0xFF401074, 0xFF582199, 0xFF7137BA, 0xFFD7B8FF, 0xFFEFDEFF),
                    Tones(0xFF601335, 0xFF7A254A, 0xFF95345F, 0xFFFFADCC, 0xFFFFD9E6),
                    Tones(0xFF003640, 0xFF004E5D, 0xFF006576, 0xFF75D5E7, 0xFFB9F3FE),
                )
            Palette.SUNSET ->
                Accents(
                    Tones(0xFF651900, 0xFF862B11, 0xFFA83A23, 0xFFFFB59F, 0xFFFFDBCE),
                    Tones(0xFF492900, 0xFF684000, 0xFF80500D, 0xFFFAC071, 0xFFFFE3B6),
                    Tones(0xFF003B38, 0xFF00534E, 0xFF006662, 0xFF70DAD0, 0xFFA1F5EB),
                )
        }
    fun tint(surface: Color) = lerp(surface, if (dark) p.ink else p.pale, 0.16f)
    val canvas = if (dark) Color.Black else tint(surface)
    return copy(
        primary = if (dark) p.bright else p.base,
        onPrimary = if (dark) p.ink else Color.White,
        primaryContainer = if (dark) p.deep else p.pale,
        onPrimaryContainer = if (dark) p.pale else p.ink,
        secondary = if (dark) s.bright else s.base,
        onSecondary = if (dark) s.ink else Color.White,
        secondaryContainer = if (dark) s.deep else s.pale,
        onSecondaryContainer = if (dark) s.pale else s.ink,
        tertiary = if (dark) t.bright else t.base,
        onTertiary = if (dark) t.ink else Color.White,
        tertiaryContainer = if (dark) t.deep else t.pale,
        onTertiaryContainer = if (dark) t.pale else t.ink,
        background = canvas,
        surface = canvas,
        surfaceBright = tint(surfaceBright),
        surfaceDim = if (dark) Color.Black else tint(surfaceDim),
        surfaceVariant = tint(surfaceVariant),
        surfaceContainerLowest = if (dark) tint(surfaceContainerLowest) else Color.White,
        surfaceContainerLow = tint(surfaceContainerLow),
        surfaceContainer = tint(surfaceContainer),
        surfaceContainerHigh = tint(surfaceContainerHigh),
        surfaceContainerHighest = tint(surfaceContainerHighest),
        surfaceTint = if (dark) p.bright else p.base,
        inversePrimary = if (dark) p.base else p.bright,
        primaryFixed = p.pale,
        primaryFixedDim = p.bright,
        onPrimaryFixed = p.ink,
        onPrimaryFixedVariant = p.deep,
        secondaryFixed = s.pale,
        secondaryFixedDim = s.bright,
        onSecondaryFixed = s.ink,
        onSecondaryFixedVariant = s.deep,
        tertiaryFixed = t.pale,
        tertiaryFixedDim = t.bright,
        onTertiaryFixed = t.ink,
        onTertiaryFixedVariant = t.deep,
    )
}
