package app.quantashare.android.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.ServiceStatus
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.theme.LocalMotion

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    records: List<TransferRecord>,
    service: ServiceStatus,
    choose: () -> Unit,
    receive: () -> Unit,
    transfers: () -> Unit,
    library: () -> Unit,
    details: (String) -> Unit,
    refresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val choosePress = remember { MutableInteractionSource() }
    val pressed by choosePress.collectIsPressedAsState()
    val active = records.filter {
        it.status.pending ||
            it.status == TransferStatus.PAUSED ||
            it.status == TransferStatus.FAILED
    }
    val recent =
        records
            .filter { it.status == TransferStatus.COMPLETE && it.kind == TransferKind.UPLOAD }
            .distinctBy { it.batchId ?: it.id }
            .take(3)
    // The initial availability check runs in the background. Reserve the overlay for refreshes.
    val refreshing = service.checking && (service.available != null || service.message != null)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Use the space left by Scaffold. Give up artwork and whitespace before shrinking tap targets.
        val available = maxHeight / LocalDensity.current.fontScale.coerceAtLeast(1f)
        val gap = (available * .03f - 5.dp).coerceIn(6.dp, 16.dp)
        val compact = available < 480.dp
        val sideBySide = maxWidth >= 500.dp && maxHeight < 400.dp
        val showDescriptions = available >= 360.dp && !sideBySide
        val illustration = ((available - 240.dp) * .31f).coerceIn(36.dp, 136.dp)
        val share: @Composable (Modifier) -> Unit = { modifier ->
            Surface(
                modifier.pressFeedback(choosePress),
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.surfaceContainerLow,
            ) {
                Column(
                    Modifier.padding(horizontal = if (compact) 14.dp else 24.dp, vertical = gap * 1.6f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(gap * .67f),
                ) {
                    if (available >= 300.dp && !sideBySide) {
                        UploadEmblem(
                            Modifier.heightIn(max = illustration).aspectRatio(2f),
                            animate = true,
                            pressed = pressed,
                        )
                    }
                    Text(
                        "Share files",
                        style = if (compact) MaterialTheme.typography.headlineMedium
                            else MaterialTheme.typography.headlineLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showDescriptions) {
                        Text(
                            "Create a link to one file or a collection.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = choose,
                        interactionSource = choosePress,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().padding(top = gap * .6f)
                            .heightIn(min = if (compact) 48.dp else 60.dp).testTag("home.choose"),
                        enabled = service.available != false,
                        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 20.dp, vertical = 8.dp),
                    ) {
                        Icon(QuantaIcons.Upload, null, Modifier.size(20.dp))
                        Spacer(Modifier.size(10.dp))
                        Text(
                            "Choose files",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.size(8.dp))
                        Icon(QuantaIcons.Arrow, null, Modifier.size(19.dp))
                    }
                }
            }
        }
        val shortcuts: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HomeShortcut(
                    "Open a shared link", "Preview or save a verified copy.", QuantaIcons.Link,
                    colors.tertiaryContainer, RoundedCornerShape(28.dp, 28.dp, 8.dp, 8.dp),
                    gap, showDescriptions, receive, Modifier.testTag("home.receive"),
                )
                HomeShortcut(
                    "Quanta Cloud", "Browse your saved uploads.", QuantaIcons.Cloud,
                    colors.primaryContainer, RoundedCornerShape(8.dp, 8.dp, 28.dp, 28.dp),
                    gap, showDescriptions, library,
                )
            }
        }
        RefreshableContent(refreshing, refresh, Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                if (service.available == false || service.message != null)
                    item {
                        NoticeCard(
                            service.message
                                ?: "Sharing is temporarily unavailable. Your saved links are still here.",
                            action = { TextButton(onClick = refresh) { Text("Retry") } },
                        )
                    }
                if (sideBySide) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            share(Modifier.weight(1f))
                            shortcuts(Modifier.weight(1f))
                        }
                    }
                } else {
                    item { share(Modifier.fillMaxWidth()) }
                    item { shortcuts(Modifier.fillMaxWidth()) }
                }
                if (active.isNotEmpty()) {
                    item {
                        SectionTitle(
                            "Active transfers",
                            "${active.size} transfer${if (active.size == 1) "" else "s"}",
                            action = { TextButton(transfers) { Text("View all") } },
                        )
                    }
                    item { CompactTransfer(active.first(), onClick = transfers) }
                }
                item {
                    SectionTitle("Recent links", action = { TextButton(library) { Text("Cloud") } })
                }
                if (recent.isEmpty())
                    item {
                        Surface(
                            Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = colors.surfaceContainerLow,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(QuantaIcons.Link, null, Modifier.size(24.dp), tint = colors.primary)
                                Text(
                                    "Links you create will appear here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                else
                    items(recent, key = { it.id }) { record ->
                        CompactTransfer(record, onClick = { details(record.id) })
                    }
            }
        }
    }
}

@Composable
private fun HomeShortcut(
    title: String,
    description: String,
    icon: ImageVector,
    container: Color,
    shape: RoundedCornerShape,
    gap: Dp,
    showDescription: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val press = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().pressFeedback(press),
        interactionSource = press,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .padding(horizontal = gap + 6.dp, vertical = gap * 1.15f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap + 2.dp),
        ) {
            Icon(icon, null, Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = if (showDescription) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showDescription) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(QuantaIcons.Arrow, null, Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Modifier.pressFeedback(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .975f else 1f,
        animationSpec = if (LocalMotion.current == 0) tween(0) else spring(dampingRatio = .64f, stiffness = 640f),
        label = "Home card press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}
