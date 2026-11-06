package app.quantashare.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.ServiceStatus
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus

@Composable fun HomeScreen(records: List<TransferRecord>, service: ServiceStatus, choose: () -> Unit, receive: () -> Unit,
    transfers: () -> Unit, library: () -> Unit, details: (String) -> Unit, refresh: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val active = records.filter { it.status.pending || it.status == TransferStatus.PAUSED || it.status == TransferStatus.FAILED }
    val recent = records.filter { it.status == TransferStatus.COMPLETE && it.kind == TransferKind.UPLOAD }.distinctBy { it.batchId ?: it.id }.take(3)
    LazyColumn(contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Eyebrow("A LITTLE LESS EFFORT. A LOT MORE SHARING.")
                Text("Big files.\nSmall effort.", style = MaterialTheme.typography.displaySmall)
                Text("Photos, projects, and everything in between. Share one link. Keep your world in Quanta Cloud.", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
        }
        if (service.available == false || service.message != null) item {
            NoticeCard(service.message ?: "Sharing is temporarily unavailable. Your saved links are still here.", action = { TextButton(onClick = refresh) { Text("Retry") } })
        }
        item {
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(30.dp), color = colors.surfaceContainerLow, border = BorderStroke(1.dp, colors.outlineVariant)) {
                Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PaperArt(Modifier.fillMaxWidth())
                    Text("Good things are worth sharing.", style = MaterialTheme.typography.titleLarge)
                    Text("Any file format. No account needed.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = choose, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("home.choose"), shape = RoundedCornerShape(18.dp), enabled = service.available != false,
                        contentPadding = PaddingValues(horizontal = 22.dp)) {
                        Icon(QuantaIcons.Upload, null, Modifier.size(20.dp)); Spacer(Modifier.size(10.dp)); Text("Choose files"); Spacer(Modifier.weight(1f)); Icon(QuantaIcons.Arrow, null, Modifier.size(19.dp))
                    }
                    Text("One file or an entire collection. Always easy.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        item {
            Card(onClick = library, Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.primaryContainer)) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(QuantaIcons.Cloud, null, Modifier.size(32.dp), tint = colors.onPrimaryContainer)
                    Column(Modifier.weight(1f)) { Text("Your world, in Quanta Cloud.", style = MaterialTheme.typography.titleMedium, color = colors.onPrimaryContainer); Text("Save. Organize. Come back anytime.", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer) }
                    Icon(QuantaIcons.Arrow, null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
                }
            }
        }
        item {
            Card(onClick = receive, Modifier.fillMaxWidth().testTag("home.receive"), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.secondaryContainer)) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(QuantaIcons.Link, null, Modifier.size(29.dp), tint = colors.onSecondaryContainer)
                    Column(Modifier.weight(1f)) {
                        Text("Have a Quanta link?", style = MaterialTheme.typography.titleMedium, color = colors.onSecondaryContainer)
                        Text("Open it. Make it yours.", style = MaterialTheme.typography.bodySmall, color = colors.onSecondaryContainer)
                    }
                    Icon(QuantaIcons.Arrow, null, Modifier.size(20.dp), tint = colors.onSecondaryContainer)
                }
            }
        }
        if (active.isNotEmpty()) {
            item { SectionTitle("On the move", "${active.size} transfer${if (active.size == 1) "" else "s"}", action = { TextButton(transfers) { Text("View all") } }) }
            item { CompactTransfer(active.first(), onClick = transfers) }
        }
        item { SectionTitle("Your latest links", "The good stuff, ready to go.", action = { TextButton(library) { Text("Cloud") } }) }
        if (recent.isEmpty()) item {
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = colors.surfaceContainerLow, border = BorderStroke(1.dp, colors.outlineVariant)) {
                EmptyState("Your first link starts here", "Choose a file above. We’ll keep its link on this device so you can share it again.", QuantaIcons.Link)
            }
        } else items(recent, key = { it.id }) { record -> CompactTransfer(record, onClick = { details(record.id) }) }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(QuantaIcons.Shield, null, Modifier.size(21.dp), tint = colors.primary)
                Text("Encrypted storage. Secure connections.\nShare your link with people you trust.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
