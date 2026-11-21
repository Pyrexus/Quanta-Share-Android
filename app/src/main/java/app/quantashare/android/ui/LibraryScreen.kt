package app.quantashare.android.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.theme.LocalAurora
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.BrandedQr
import app.quantashare.android.util.FileRules
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun LibraryScreen(records: List<TransferRecord>, details: (String) -> Unit, favorite: (String) -> Unit, choose: () -> Unit, view: String = "grid", changeView: (String) -> Unit = {}) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All files") }
    val complete = records.filter { it.status == TransferStatus.COMPLETE }
    val visible = complete.filter { record ->
        record.name.contains(search.trim(), ignoreCase = true) && when (filter) {
            "Favorites" -> record.favorite; "Images" -> FileRules.kind(record.name, record.mime) == "Image"
            "Videos" -> FileRules.kind(record.name, record.mime) == "Video"; "Documents" -> FileRules.kind(record.name, record.mime) == "Document"; else -> true
        }
    }
    val a = LocalAurora.current
    val chipAccent = mapOf("Favorites" to a.amber, "Images" to a.coral, "Videos" to a.magenta, "Documents" to a.mint)
    LazyVerticalGrid(if (view == "grid") GridCells.Adaptive(150.dp) else GridCells.Fixed(1), contentPadding = PaddingValues(bottom = 28.dp + LocalDockInset.current), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ScreenHeader("Keep the good stuff.", "${complete.size} saved file${if (complete.size == 1) "" else "s"}. Private to this device.", Modifier.arrive(0))
                SearchField(search, { search = it.take(220) }, accent = a.coral)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("All files", "Favorites", "Images", "Videos", "Documents")) { label -> AuroraChip(filter == label, { filter = label }, label, accent = chipAccent[label] ?: a.coral) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${visible.size} file${if (visible.size == 1) "" else "s"}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                    FileViewMenu(view, changeView)
                }
            }
        }
        if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            GlassCard(Modifier.fillMaxWidth(), elevated = false) {
                AuroraEmpty(if (complete.isEmpty()) "A fresh start" else "No matching files", if (complete.isEmpty()) "Share your first file and its link will be waiting here next time." else "Try another name or choose a different filter.", QuantaIcons.Library, a.coral,
                    action = if (complete.isEmpty()) { { SoftButton("Choose files", choose, icon = QuantaIcons.Upload, accent = a.coral) } } else null)
            }
        }
        items(visible, key = { it.id }) { record ->
            GlassCard(Modifier.fillMaxWidth().testTag("library.file.${record.id}").animateItem(), onClick = { details(record.id) }, shape = RoundedCornerShape(22.dp)) {
                if (view == "grid") Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        FileBadge(record.name, record.mime)
                        FavoriteToggle(record, favorite)
                    }
                    Text(record.name, style = MaterialTheme.typography.titleSmall, color = a.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${FileRules.size(record.size)} · ${FileRules.kind(record.name, record.mime)}", style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                    ReadyTag(record)
                } else Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FileBadge(record.name, record.mime, Modifier.size(48.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(record.name, style = MaterialTheme.typography.titleSmall, color = a.ink, maxLines = if (view == "details") 2 else 1, overflow = TextOverflow.Ellipsis)
                        Text("${FileRules.size(record.size)} · ${FileRules.kind(record.name, record.mime)}", style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                        if (view == "details") Text("${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(record.createdAt))} · ${if (record.kind == TransferKind.UPLOAD) "Ready to share" else "Saved to device"}", style = MaterialTheme.typography.labelSmall, color = a.inkMuted)
                    }
                    FavoriteToggle(record, favorite)
                }
            }
        }
    }
}

/** Star with a spring pop when it turns on. */
@Composable private fun FavoriteToggle(record: TransferRecord, favorite: (String) -> Unit) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val pop by animateFloatAsState(if (record.favorite) 1f else .86f, if (motion == 0) tween(0) else spring(dampingRatio = .38f, stiffness = 520f), label = "Favorite pop")
    IconButton({ favorite(record.id) }, Modifier.size(44.dp)) {
        Icon(QuantaIcons.Star, if (record.favorite) "Unfavorite ${record.name}" else "Favorite ${record.name}", Modifier.size(20.dp).graphicsLayer { scaleX = pop; scaleY = pop },
            tint = if (record.favorite) a.amber else a.inkFaint)
    }
}

@Composable private fun ReadyTag(record: TransferRecord) {
    val a = LocalAurora.current
    val upload = record.kind == TransferKind.UPLOAD
    val tone = if (upload) a.iris else a.mint
    Row(Modifier.clip(PillShape).background(tone.copy(alpha = if (a.dark) .16f else .10f)).padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(if (upload) QuantaIcons.Link else QuantaIcons.Check, null, Modifier.size(12.dp), tint = tone)
        Text(if (upload) "Ready to share" else "Saved to device", style = MaterialTheme.typography.labelSmall, color = tone)
    }
}

@Composable fun FileDetailsSheet(record: TransferRecord, dismiss: () -> Unit, actions: AppActions, remove: (String) -> Unit) {
    var preview by remember(record.id) { mutableStateOf(false) }
    val a = LocalAurora.current
    val accent = a.kind(FileRules.kind(record.name, record.mime), record.collectionUrl != null)
    AuroraSheet(dismiss, accent = accent, horizontalAlignment = Alignment.CenterHorizontally) {
        val source = remember { MutableInteractionSource() }
        Box(Modifier.pressSpring(source).clip(RoundedCornerShape(26.dp)).clickable(source, ripple(color = accent), role = Role.Button, onClickLabel = if (preview) "Close preview" else "Preview file") { preview = !preview }) { FileBadge(record.name, record.mime, large = true) }
        Text(record.name, style = MaterialTheme.typography.headlineSmall, color = a.ink, textAlign = TextAlign.Center, modifier = Modifier.testTag("details.name"))
        Text("${FileRules.size(record.size)} · ${FileRules.kind(record.name, record.mime)} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(record.createdAt))}", style = MaterialTheme.typography.labelMedium, color = a.inkMuted, textAlign = TextAlign.Center)
        SoftButton(if (preview) "Close preview" else "Preview file", { preview = !preview }, Modifier.fillMaxWidth(), icon = if (preview) QuantaIcons.Close else QuantaIcons.Play, accent = accent)
        AnimatedVisibility(preview, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            MediaPreview(record.name, record.mime, record.size, record.shareToken, if (record.kind == TransferKind.DOWNLOAD) record.destinationUri else record.localUri)
        }
        val shareUrl = if (record.batchId != null && record.collectionUrl == null) null else if (record.collectionUrl != null) record.collectionShortUrl ?: record.collectionUrl
            else record.shortUrl ?: record.shareUrl
        if (record.batchId != null && record.collectionUrl == null) NoticeCard("Your file is uploaded. The collection link appears when every file is ready.", action = { QuietButton("Refresh", actions.refreshCloud, color = a.sky) })
        shareUrl?.let { url ->
            if (record.collectionUrl != null) Text("One link for your collection", style = MaterialTheme.typography.titleMedium, color = a.ink)
            GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), elevated = false, tint = a.iris) {
                Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlowIcon(QuantaIcons.Link, a.iris, size = 34.dp, iconSize = 17.dp, corner = 11.dp)
                    Text(url, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = a.ink)
                    IconButton({ actions.copy(url) }) { Icon(QuantaIcons.Copy, "Copy private share link", tint = a.iris) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FileAction("Share link", QuantaIcons.Share, { actions.share(url) }, Modifier.weight(1f), accent = a.magenta)
                FileAction("Copy link", QuantaIcons.Copy, { actions.copy(url) }, Modifier.weight(1f), accent = a.iris)
            }
            QrShareCard(url) { actions.saveQr(url) }
            if (record.collectionUrl != null) QuietButton("View collection", { dismiss(); actions.openReceive(url) }, color = a.iris)
            Text("Anyone with this link or QR code can download the file. Share it thoughtfully.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted, textAlign = TextAlign.Center)
            if (record.kind == TransferKind.UPLOAD) SoftButton("Download a copy", { dismiss(); actions.openReceive(record.shareUrl ?: url) }, Modifier.fillMaxWidth(), icon = QuantaIcons.Download, accent = a.sky)
        }
        if (record.kind == TransferKind.DOWNLOAD && record.destinationUri != null) AuroraButton("Open saved file", { actions.openFile(record) }, Modifier.fillMaxWidth(), icon = QuantaIcons.External, height = 52.dp)
        record.sha256?.let { sha ->
            GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), elevated = false, tint = a.mint) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlowIcon(QuantaIcons.Shield, a.mint, size = 34.dp, iconSize = 17.dp, corner = 11.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Verified with SHA-256", style = MaterialTheme.typography.titleSmall, color = a.ink)
                        Text(sha, style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = a.inkMuted)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FileAction(if (record.favorite) "Unfavorite" else "Favorite", QuantaIcons.Star, { actions.favorite(record.id) }, Modifier.weight(1f), accent = a.amber)
            FileAction("Remove from library", QuantaIcons.Delete, { dismiss(); remove(record.id) }, Modifier.weight(1f), destructive = true)
        }
    }
}

/** QR in a white plate (scanners need contrast) framed by a slow gradient ring. */
@Composable fun QrShareCard(url: String, save: () -> Unit) {
    val a = LocalAurora.current
    GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), elevated = false) {
        Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Scan to open", style = MaterialTheme.typography.titleSmall, color = a.ink)
            Box(Modifier.clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(a.signatureColors)).padding(3.dp)) { QrCode(url) }
            SoftButton("Save QR image", save, Modifier.fillMaxWidth(), icon = QuantaIcons.Download, accent = a.iris, height = 48.dp)
        }
    }
}
@Composable fun QrCode(url: String) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.Default) {
            BrandedQr.create(url)
        }
    }
    val motion = LocalMotion.current
    AnimatedVisibility(bitmap != null, enter = if (motion == 0) fadeIn(tween(0)) else fadeIn(tween(260)) + scaleIn(tween(420, easing = EaseOutExpo), initialScale = .9f)) {
        bitmap?.let { Image(it.asImageBitmap(), "QR code for this private file link", Modifier.size(196.dp).clip(RoundedCornerShape(23.dp)).background(Color.White).padding(6.dp)) }
    }
}
