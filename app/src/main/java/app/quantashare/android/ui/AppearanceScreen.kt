package app.quantashare.android.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.AppTheme
import app.quantashare.android.ui.theme.AppFont
import app.quantashare.android.ui.theme.Appearance
import app.quantashare.android.ui.theme.Glass
import app.quantashare.android.ui.theme.LocalAppearance
import app.quantashare.android.ui.theme.LocalOled
import app.quantashare.android.ui.theme.LocalSetAppearance
import app.quantashare.android.ui.theme.Palette
import app.quantashare.android.ui.theme.family
import app.quantashare.android.ui.theme.paletteColors

@Composable
internal fun AppearanceLink(onClick: () -> Unit) {
    GlassPanel(
        Modifier.fillMaxWidth().testTag("settings.appearance")
            .clip(MaterialTheme.shapes.extraLarge).clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PaletteSample(LocalAppearance.current.palette)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Theme, colours, fonts and Liquid Glass",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(QuantaIcons.Chevron, null, Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun AppearanceScreen(theme: AppTheme, onTheme: (AppTheme) -> Unit, onBack: () -> Unit) {
    val look = LocalAppearance.current
    val update = LocalSetAppearance.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, Modifier.testTag("appearance.back")) {
                Icon(QuantaIcons.Back, "Back to profile")
            }
            Text(
                "Appearance",
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            val reset = {
                update(Appearance())
                onTheme(AppTheme.SYSTEM)
            }
            if (LocalDensity.current.fontScale > 1.2f) {
                IconButton(reset, Modifier.testTag("appearance.reset")) {
                    Icon(QuantaIcons.Refresh, "Reset appearance")
                }
            } else {
                TextButton(reset, Modifier.testTag("appearance.reset")) { Text("Reset") }
            }
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassPanel(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Share files", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            look.font.label + " · " + look.palette.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (LocalDensity.current.fontScale < 1.5f) UploadEmblem(Modifier.size(100.dp, 80.dp))
                }
            }
            OptionGroup("Theme") {
                AppTheme.entries.forEach { option ->
                    val (name, icon) = when (option) {
                        AppTheme.SYSTEM -> "Device" to QuantaIcons.System
                        AppTheme.LIGHT -> "Light" to QuantaIcons.Sun
                        AppTheme.OLED -> "OLED" to QuantaIcons.Moon
                    }
                    Option(
                        name, theme == option, "theme.${option.name.lowercase()}",
                        Modifier.weight(1f), { onTheme(option) },
                    ) { Icon(icon, null, Modifier.size(24.dp)) }
                }
            }
            OptionGroup("Colours", look.palette.label, swatches = true) {
                Palette.entries.forEach { palette ->
                    if (palette != Palette.WALLPAPER || Build.VERSION.SDK_INT >= 31) {
                        val selected = look.palette == palette
                        Box(
                            Modifier.weight(1f).heightIn(min = 54.dp).clip(CircleShape)
                                .testTag("settings.palette.${palette.name.lowercase()}")
                                .semantics { contentDescription = palette.label }
                                .selectable(selected, role = Role.RadioButton) {
                                    update(look.copy(palette = palette))
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(50.dp).border(
                                    2.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    CircleShape,
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                PaletteSample(palette)
                                if (selected) {
                                    Icon(
                                        QuantaIcons.Check, null,
                                        Modifier.size(22.dp).background(MaterialTheme.colorScheme.surface, CircleShape).padding(2.dp),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            OptionGroup("Fonts", look.font.label) {
                AppFont.entries.forEach { font ->
                    Option(
                        if (font == AppFont.FLEX) "Flex" else font.label,
                        look.font == font, "font.${font.name.lowercase()}", Modifier.weight(1f),
                        { update(look.copy(font = font)) },
                    ) {
                        Text(
                            "Aa", Modifier.clearAndSetSemantics {},
                            fontFamily = font.family(), style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            }
            OptionGroup("Liquid Glass") {
                Glass.entries.forEach { glass ->
                    Option(
                        glass.label, look.glass == glass, "glass.${glass.name.lowercase()}",
                        Modifier.weight(1f), { update(look.copy(glass = glass)) },
                    )
                }
            }
            Box(Modifier.clip(MaterialTheme.shapes.large)) {
                SettingSwitch(
                    "Reduce motion", "Minimise transitions and animated effects.", QuantaIcons.Motion,
                    look.reduceMotion, { update(look.copy(reduceMotion = it)) },
                    tag = "settings.motion",
                )
            }
        }
    }
}

@Composable
private fun PaletteSample(palette: Palette) {
    val colors = paletteColors(palette, LocalOled.current)
    Canvas(Modifier.size(40.dp)) {
        drawArc(colors.primary, 135f, 180f, useCenter = true)
        drawArc(colors.tertiary, -45f, 90f, useCenter = true)
        drawArc(colors.primaryContainer, 45f, 90f, useCenter = true)
    }
}

@Composable
private fun OptionGroup(
    title: String,
    value: String? = null,
    swatches: Boolean = false,
    content: @Composable FlowRowScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (value != null) Text(
                value, Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            maxItemsInEachRow = if (!swatches && LocalDensity.current.fontScale > 1.5f) 1 else Int.MAX_VALUE,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
private fun Option(
    label: String,
    selected: Boolean,
    tag: String,
    modifier: Modifier,
    onClick: () -> Unit,
    sample: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.heightIn(min = 52.dp).clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
            .border(1.5.dp, if (selected) colors.primary else Color.Transparent, shape)
            .testTag("settings.$tag").selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (selected) colors.onPrimaryContainer else colors.onSurface
        CompositionLocalProvider(LocalContentColor provides ink) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                sample?.invoke()
                Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
