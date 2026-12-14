package app.quantashare.android.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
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
    val receivePress = remember { MutableInteractionSource() }
    val cloudPress = remember { MutableInteractionSource() }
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
    RefreshableContent(refreshing, refresh, Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (service.available == false || service.message != null)
                item {
                    NoticeCard(
                        service.message
                            ?: "Sharing is temporarily unavailable. Your saved links are still here.",
                        action = { TextButton(onClick = refresh) { Text("Retry") } },
                    )
                }
            item {
                Surface(
                    Modifier.fillMaxWidth().pressFeedback(choosePress),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = colors.surfaceContainerLow,
                ) {
                    Column(
                        Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        UploadEmblem(Modifier.fillMaxWidth().height(136.dp), animate = true, pressed = pressed)
                        Text(
                            "Share files",
                            style = MaterialTheme.typography.headlineLarge,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "Create a link to one file or a collection.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Button(
                            onClick = choose,
                            interactionSource = choosePress,
                            shapes = ButtonDefaults.shapes(),
                            modifier =
                                Modifier.fillMaxWidth().padding(top = 10.dp)
                                    .heightIn(min = 60.dp).testTag("home.choose"),
                            enabled = service.available != false,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Icon(QuantaIcons.Upload, null, Modifier.size(20.dp))
                            Spacer(Modifier.size(10.dp))
                            Text(
                                "Choose files",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.size(8.dp))
                            Icon(QuantaIcons.Arrow, null, Modifier.size(19.dp))
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Card(
                        onClick = receive,
                        modifier = Modifier.fillMaxWidth().pressFeedback(receivePress).testTag("home.receive"),
                        interactionSource = receivePress,
                        shape =
                            RoundedCornerShape(
                                topStart = 28.dp,
                                topEnd = 28.dp,
                                bottomEnd = 8.dp,
                                bottomStart = 8.dp,
                            ),
                        colors =
                            CardDefaults.cardColors(containerColor = colors.tertiaryContainer),
                    ) {
                        Row(
                            Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = colors.surface.copy(alpha = .5f),
                            ) {
                                Icon(
                                    QuantaIcons.Link,
                                    null,
                                    Modifier.padding(12.dp).size(26.dp),
                                    tint = colors.onTertiaryContainer,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Open a shared link",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onTertiaryContainer,
                                )
                                Text(
                                    "Preview or save a verified copy.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onTertiaryContainer,
                                )
                            }
                            Icon(
                                QuantaIcons.Arrow,
                                null,
                                Modifier.size(20.dp),
                                tint = colors.onTertiaryContainer,
                            )
                        }
                    }
                    Card(
                        onClick = library,
                        modifier = Modifier.fillMaxWidth().pressFeedback(cloudPress),
                        interactionSource = cloudPress,
                        shape =
                            RoundedCornerShape(
                                topStart = 8.dp,
                                topEnd = 8.dp,
                                bottomEnd = 28.dp,
                                bottomStart = 28.dp,
                            ),
                        colors = CardDefaults.cardColors(containerColor = colors.primaryContainer),
                    ) {
                        Row(
                            Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = colors.surface.copy(alpha = .5f),
                            ) {
                                Icon(
                                    QuantaIcons.Cloud,
                                    null,
                                    Modifier.padding(12.dp).size(26.dp),
                                    tint = colors.onPrimaryContainer,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Quanta Cloud",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onPrimaryContainer,
                                )
                                Text(
                                    "Browse your saved uploads.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onPrimaryContainer,
                                )
                            }
                            Icon(
                                QuantaIcons.Arrow,
                                null,
                                Modifier.size(20.dp),
                                tint = colors.onPrimaryContainer,
                            )
                        }
                    }
                }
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
