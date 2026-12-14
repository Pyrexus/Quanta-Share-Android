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
                    Tones(0xFF1B3B34, 0xFF35564C, 0xFF4B6C60, 0xFFB3CBBE, 0xFFE0EAE3),
                    Tones(0xFF20384B, 0xFF2D4E61, 0xFF587489, 0xFFB4CAD6, 0xFFE2EBF0),
                    Tones(0xFF4A3927, 0xFF584A33, 0xFF796A50, 0xFFD6C8A9, 0xFFEFE8DA),
                )
            Palette.ORCHID ->
                Accents(
                    Tones(0xFF352B46, 0xFF4D4362, 0xFF645A79, 0xFFC3B7D6, 0xFFE8E2F0),
                    Tones(0xFF4B2D3A, 0xFF5A3548, 0xFF80586A, 0xFFD6B6BE, 0xFFF1E2E6),
                    Tones(0xFF263F51, 0xFF334E60, 0xFF5A778A, 0xFFB8CDD8, 0xFFE3ECEF),
                )
            Palette.SUNSET ->
                Accents(
                    Tones(0xFF472D27, 0xFF5B3E37, 0xFF78584E, 0xFFD2B7AD, 0xFFEDE0DA),
                    Tones(0xFF493825, 0xFF57452F, 0xFF796A50, 0xFFD6C7A8, 0xFFEFE7D7),
                    Tones(0xFF203B39, 0xFF344F4A, 0xFF58736E, 0xFFB6CBC6, 0xFFE2EBE7),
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
