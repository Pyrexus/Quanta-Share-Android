package app.quantashare.android.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.AppTheme
import app.quantashare.android.ui.theme.AppFont
import app.quantashare.android.ui.theme.Appearance
import app.quantashare.android.ui.theme.LocalAppearance
import app.quantashare.android.ui.theme.LocalOled
import app.quantashare.android.ui.theme.LocalSetAppearance
import app.quantashare.android.ui.theme.Palette
import app.quantashare.android.ui.theme.family
import app.quantashare.android.ui.theme.paletteColors

@Composable
internal fun AppearanceLink(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("settings.appearance"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = settingsCardColor()),
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PaletteSample(LocalAppearance.current.palette)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Theme, colours and font",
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = settingsCardColor(),
            ) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Made for sharing",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            look.font.label + " · " + look.palette.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (LocalDensity.current.fontScale < 1.5f) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            UploadEmblem(Modifier.widthIn(max = 108.dp).fillMaxWidth().aspectRatio(1.2f))
                        }
                    }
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
            OptionGroup("Colours", swatches = true) {
                Palette.entries.forEach { palette ->
                    if (palette != Palette.WALLPAPER || Build.VERSION.SDK_INT >= 31) {
                        Option(
                            palette.label, look.palette == palette, "palette." + palette.name.lowercase(),
                            Modifier.weight(1f), { update(look.copy(palette = palette)) },
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                PaletteSample(palette)
                                if (look.palette == palette) {
                                    Icon(
                                        QuantaIcons.Check, null,
                                        Modifier.align(Alignment.TopEnd).size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            FontMenu(look.font) { update(look.copy(font = it)) }
        }
    }
}

@Composable
private fun FontMenu(font: AppFont, select: (AppFont) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Font", Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Box {
            Surface(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().testTag("settings.fontMenu").semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                },
                color = settingsCardColor(),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Aa",
                        Modifier.clearAndSetSemantics {},
                        fontFamily = font.family(),
                        color = colors.primary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        font.label,
                        Modifier.weight(1f),
                        fontFamily = font.family(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(QuantaIcons.Chevron, null, Modifier.size(22.dp).rotate(if (expanded) -90f else 90f))
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.widthIn(min = 260.dp).heightIn(max = 340.dp),
                shape = MaterialTheme.shapes.large,
                containerColor = colors.surfaceContainer,
            ) {
                AppFont.entries.forEach { choice ->
                    val checked = choice == font
                    DropdownMenuItem(
                        modifier = Modifier.testTag("settings.font." + choice.name.lowercase())
                            .semantics { selected = checked }
                            .background(if (checked) colors.primaryContainer else Color.Transparent),
                        text = { Text(choice.label, fontFamily = choice.family(),
                            color = if (checked) colors.onPrimaryContainer else colors.onSurface) },
                        leadingIcon = {
                            Text("Aa", Modifier.clearAndSetSemantics {}, fontFamily = choice.family(),
                                color = if (checked) colors.onPrimaryContainer else colors.primary,
                                style = MaterialTheme.typography.titleLarge)
                        },
                        trailingIcon = if (checked) {
                            { Icon(QuantaIcons.Check, null, Modifier.size(20.dp), tint = colors.onPrimaryContainer) }
                        } else null,
                        onClick = {
                            expanded = false
                            select(choice)
                        },
                    )
                }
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
    swatches: Boolean = false,
    content: @Composable FlowRowScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 6.dp
            val minWidth =
                (if (swatches) 92.dp else 76.dp) * LocalDensity.current.fontScale.coerceAtLeast(1f)
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                maxItemsInEachRow = ((maxWidth + gap) / (minWidth + gap)).toInt().coerceIn(1, 3),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
                content = content,
            )
        }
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
            .background(if (selected) colors.primaryContainer else settingsCardColor())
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
                Text(
                    label,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
