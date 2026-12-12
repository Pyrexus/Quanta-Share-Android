package app.quantashare.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.ServiceStatus
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus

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
    RefreshableContent(service.checking, refresh, Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    "Share",
                    Modifier.padding(top = 8.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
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
                    Modifier.fillMaxWidth(),
                    RoundedCornerShape(32.dp),
                    color = colors.surfaceContainerLow,
                ) {
                    Column(
                        Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        UploadEmblem(Modifier.fillMaxWidth())
                        Text("Share files", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Select files to create a share link.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = choose,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("home.choose"),
                            enabled = service.available != false,
                            contentPadding = PaddingValues(horizontal = 22.dp),
                        ) {
                            Icon(QuantaIcons.Upload, null, Modifier.size(20.dp))
                            Spacer(Modifier.size(10.dp))
                            Text("Choose files")
                            Spacer(Modifier.weight(1f))
                            Icon(QuantaIcons.Arrow, null, Modifier.size(19.dp))
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Card(
                        onClick = receive,
                        Modifier.fillMaxWidth().testTag("home.receive"),
                        shape =
                            RoundedCornerShape(
                                topStart = 28.dp,
                                topEnd = 28.dp,
                                bottomEnd = 8.dp,
                                bottomStart = 8.dp,
                            ),
                        colors =
                            CardDefaults.cardColors(containerColor = colors.secondaryContainer),
                    ) {
                        Row(
                            Modifier.padding(20.dp),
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
                                    tint = colors.onSecondaryContainer,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Open a shared link",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSecondaryContainer,
                                )
                                Text(
                                    "Preview a file or save a verified copy.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSecondaryContainer,
                                )
                            }
                            Icon(
                                QuantaIcons.Arrow,
                                null,
                                Modifier.size(20.dp),
                                tint = colors.onSecondaryContainer,
                            )
                        }
                    }
                    Card(
                        onClick = library,
                        Modifier.fillMaxWidth(),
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
                            Modifier.padding(20.dp),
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
                                    style = MaterialTheme.typography.bodySmall,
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
                    EmptyState(
                        "No recent links",
                        "Shared file links will appear here.",
                        QuantaIcons.Link,
                    )
                }
            else
                items(recent, key = { it.id }) { record ->
                    CompactTransfer(record, onClick = { details(record.id) })
                }
        }
    }
}
