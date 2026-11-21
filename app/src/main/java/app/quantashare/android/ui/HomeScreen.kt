package app.quantashare.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.ServiceStatus
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.theme.LocalAurora

@Composable fun HomeScreen(records: List<TransferRecord>, service: ServiceStatus, choose: () -> Unit, receive: () -> Unit,
    transfers: () -> Unit, library: () -> Unit, details: (String) -> Unit, refresh: () -> Unit) {
    val a = LocalAurora.current
    val active = records.filter { it.status.pending || it.status == TransferStatus.PAUSED || it.status == TransferStatus.FAILED }
    val recent = records.filter { it.status == TransferStatus.COMPLETE && it.kind == TransferKind.UPLOAD }.distinctBy { it.batchId ?: it.id }.take(3)
    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp + LocalDockInset.current), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(Modifier.padding(top = 10.dp, bottom = 10.dp).arrive(0), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Big files.\nSmall effort.", style = MaterialTheme.typography.displayMedium, color = a.ink)
                Text("Share any file with a short link. Save your files in Quanta Cloud and find them on any device.", style = MaterialTheme.typography.bodyLarge, color = a.inkMuted)
            }
        }
        if (service.available == false || service.message != null) item {
            NoticeCard(service.message ?: "Sharing is temporarily unavailable. Your saved links are still here.", action = { QuietButton("Retry", refresh, color = a.sky) })
        }
        item {
            GlassCard(Modifier.fillMaxWidth().arrive(1), shape = RoundedCornerShape(32.dp)) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransferOrb()
                    Spacer(Modifier.height(4.dp))
                    Text("Share files", style = MaterialTheme.typography.headlineSmall, color = a.ink)
                    Text("Any file format. No account needed.", style = MaterialTheme.typography.bodyMedium, color = a.inkMuted, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    AuroraButton("Choose files", choose, Modifier.fillMaxWidth().testTag("home.choose"), icon = QuantaIcons.Upload, trailing = QuantaIcons.Arrow, enabled = service.available != false, height = 58.dp)
                    Spacer(Modifier.height(6.dp))
                    Text("One file or a collection. One compact link.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().arrive(2), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutTile("Open a shared link", "Preview a file or save a verified copy.", QuantaIcons.Link, a.magenta, receive, Modifier.weight(1f).testTag("home.receive"))
                ShortcutTile("Your cloud library", "All your uploads, together and within reach.", QuantaIcons.Cloud, a.sky, library, Modifier.weight(1f))
            }
        }
        if (active.isNotEmpty()) {
            item { SectionTitle("On the move", "${active.size} transfer${if (active.size == 1) "" else "s"}", action = { QuietButton("View all", transfers, color = a.mint) }) }
            item { CompactTransfer(active.first(), onClick = transfers) }
        }
        item { SectionTitle("Your latest links", "Ready to share again.", action = { QuietButton("Cloud", library, color = a.sky) }) }
        if (recent.isEmpty()) item {
            GlassCard(Modifier.fillMaxWidth(), elevated = false) {
                EmptyState("Your first link starts here", "Choose a file above. We’ll keep its link on this device so you can share it again.", QuantaIcons.Link)
            }
        } else items(recent, key = { it.id }) { record -> CompactTransfer(record, onClick = { details(record.id) }) }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlowIcon(QuantaIcons.Shield, a.mint, size = 38.dp, iconSize = 18.dp, corner = 13.dp)
                Text("Encrypted storage. Secure connections.\nShare your link with people you trust.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
            }
        }
    }
}

/** Half-width shortcut: colour identifies the destination before the words do. */
@Composable private fun ShortcutTile(title: String, caption: String, icon: ImageVector, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val a = LocalAurora.current
    GlassCard(modifier.heightIn(min = 156.dp), onClick = onClick, tint = accent, shape = RoundedCornerShape(26.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                GlowIcon(icon, accent, size = 44.dp, iconSize = 21.dp)
                Spacer(Modifier.weight(1f))
                Icon(QuantaIcons.Arrow, null, Modifier.size(18.dp), tint = accent)
            }
            Spacer(Modifier.height(2.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = a.ink)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
        }
    }
}
