package app.quantashare.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.transfer.canResume
import app.quantashare.android.ui.theme.Aurora
import app.quantashare.android.ui.theme.LocalAurora
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules

fun TransferRecord.statusLabel(): String = when (status) {
    TransferStatus.QUEUED -> "Waiting for network"
    TransferStatus.PREPARING -> "Preparing a private copy"
    TransferStatus.UPLOADING -> "Uploading securely"
    TransferStatus.VERIFYING -> if (kind == TransferKind.UPLOAD) "Finishing your upload" else "Verifying download"
    TransferStatus.DOWNLOADING -> "Downloading securely"
    TransferStatus.SAVING -> "Saving to your folder"
    TransferStatus.PAUSED -> "Paused · ready when you are"
    TransferStatus.FAILED -> "Needs your attention"
    TransferStatus.CANCELLING -> "Confirming cancellation"
    TransferStatus.CANCELLED -> "Cancelled"
    TransferStatus.COMPLETE -> if (kind == TransferKind.UPLOAD && batchId != null && collectionUrl == null) "Creating your batch link" else if (kind == TransferKind.UPLOAD) "Link ready · no scheduled expiry" else "Verified and saved"
}

/** Meaning, in colour: iris moving, amber waiting, mint done, error needs you. */
@Composable private fun TransferRecord.statusColor(a: Aurora): Color = when (status) {
    TransferStatus.COMPLETE -> a.mint
    TransferStatus.FAILED -> MaterialTheme.colorScheme.error
    TransferStatus.PAUSED, TransferStatus.QUEUED, TransferStatus.CANCELLING -> a.amber
    TransferStatus.CANCELLED -> a.inkFaint
    else -> if (kind == TransferKind.DOWNLOAD) a.sky else a.iris
}

@Composable fun CompactTransfer(record: TransferRecord, onClick: () -> Unit) {
    val a = LocalAurora.current
    val tone = record.statusColor(a)
    val fraction = if (record.size > 0) (record.progressBytes.toDouble() / record.size).toFloat().coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(fraction, tween(LocalMotion.current.coerceAtLeast(1) * 2), label = "Compact progress")
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                FileBadge(record.name, record.mime)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(record.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = a.ink)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusDot(tone, pulse = record.status.running)
                        Text("${FileRules.size(record.size)} · ${record.statusLabel()}", maxLines = 2, style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                    }
                }
                Icon(if (record.status == TransferStatus.COMPLETE) QuantaIcons.Link else QuantaIcons.Chevron, null, Modifier.size(19.dp), tint = tone)
            }
            if (record.status.running || record.status == TransferStatus.QUEUED) LiquidProgress(if (record.size > 0 && record.status !in setOf(TransferStatus.VERIFYING, TransferStatus.QUEUED)) progress else null, height = 6.dp)
        }
    }
}

@Composable fun TransfersScreen(records: List<TransferRecord>, pause: (String) -> Unit, resume: (String) -> Unit,
    cancel: (String) -> Unit, details: (String) -> Unit, saveElsewhere: (TransferRecord) -> Unit, remove: (String) -> Unit, choose: () -> Unit) {
    val a = LocalAurora.current
    var filter by rememberSaveable { mutableStateOf("All") }
    val visible = records.filter { when (filter) { "In progress" -> it.status != TransferStatus.COMPLETE && it.status != TransferStatus.CANCELLED; "Finished" -> it.status == TransferStatus.COMPLETE || it.status == TransferStatus.CANCELLED; else -> true } }
    val moving = records.count { it.status.running }
    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp + LocalDockInset.current), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            ScreenHeader("On the move.", if (moving > 0) "$moving moving now. Real progress, easy pause, pick up where you left off." else "Real progress. Easy pause. Pick up where you left off.", Modifier.arrive(0))
        }
        item {
            LazyRow(Modifier.arrive(1), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "In progress", "Finished")) { label -> AuroraChip(filter == label, { filter = label }, label, accent = a.mint) }
            }
        }
        if (visible.isEmpty()) item {
            GlassCard(Modifier.fillMaxWidth(), elevated = false) {
                AuroraEmpty("Nothing on the move", "Your uploads and downloads will appear here, with controls that keep you in charge.", QuantaIcons.Transfers, a.mint,
                    action = { SoftButton("Share a file", choose, icon = QuantaIcons.Upload, accent = a.mint) })
            }
        }
        items(visible.groupBy { it.batchId ?: it.id }.values.toList(), key = { it.first().batchId ?: it.first().id }) { rows ->
            val source = rows.firstOrNull { it.collectionUrl != null } ?: rows.first()
            val record = if (rows.size == 1) source else source.copy(name = "${rows.size} files in one collection", mime = "application/x-quanta-collection",
                size = rows.sumOf { it.size.coerceAtLeast(0) }, progressBytes = rows.sumOf { it.progressBytes }, bytesPerSecond = rows.sumOf { it.bytesPerSecond },
                status = rows.firstOrNull { it.status.running }?.status ?: rows.firstOrNull { it.status == TransferStatus.QUEUED }?.status
                    ?: rows.firstOrNull { it.status == TransferStatus.FAILED }?.status ?: if (rows.all { it.status == TransferStatus.COMPLETE }) TransferStatus.COMPLETE else source.status)
            TransferCard(record, { rows.forEach { row -> pause(row.id) } }, { rows.forEach { row -> resume(row.id) } }, { rows.forEach { row -> cancel(row.id) } },
                details, saveElsewhere, { rows.forEach { row -> remove(row.id) } }, Modifier.animateItem())
        }
        if (records.isNotEmpty()) item { Text("Android may pause transfers to protect battery or storage. Unfinished uploads can expire; your published links have no scheduled expiry.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) }
    }
}

@Composable private fun TransferCard(record: TransferRecord, pause: (String) -> Unit, resume: (String) -> Unit,
    cancel: (String) -> Unit, details: (String) -> Unit, saveElsewhere: (TransferRecord) -> Unit, remove: (String) -> Unit, modifier: Modifier = Modifier) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val tone = record.statusColor(a)
    val target = if (record.size > 0) (record.progressBytes.toDouble() / record.size).toFloat().coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(target, tween(motion.coerceAtLeast(1) * 2), label = "Transfer progress")
    val showPercent = record.status.running && record.status != TransferStatus.VERIFYING && record.size > 0
    GlassCard(modifier.fillMaxWidth().testTag("transfer.${record.id}").animateContentSize(tween(if (motion == 0) 0 else 320, easing = EaseOutExpo)), shape = RoundedCornerShape(28.dp),
        tint = if (record.status == TransferStatus.FAILED) MaterialTheme.colorScheme.error else null) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                FileBadge(record.name, record.mime)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(record.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = a.ink)
                    Text("${if (record.kind == TransferKind.UPLOAD) "Upload" else "Download"} · ${FileRules.size(record.size)}", style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                }
                if (showPercent) Text("${(target * 100).toInt()}%", style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), color = tone)
                else if (record.status == TransferStatus.COMPLETE) GlowIcon(QuantaIcons.Check, a.mint, size = 34.dp, iconSize = 17.dp, corner = 12.dp)
            }
            AnimatedVisibility(record.status.running || record.status == TransferStatus.QUEUED, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                LiquidProgress(if (record.status in setOf(TransferStatus.VERIFYING, TransferStatus.QUEUED) || record.size <= 0) null else progress, height = 9.dp,
                    colors = if (record.kind == TransferKind.DOWNLOAD) listOf(a.sky, a.iris, a.magenta) else null)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.clip(CircleShape).background(tone.copy(alpha = if (a.dark) .16f else .10f)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusDot(tone, pulse = record.status.running)
                    Text(record.statusLabel(), style = MaterialTheme.typography.labelMedium, color = if (record.status == TransferStatus.FAILED) tone else a.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (record.status in setOf(TransferStatus.UPLOADING, TransferStatus.DOWNLOADING) && record.error == null) {
                val seconds = if (record.bytesPerSecond > 0) ((record.size - record.progressBytes).coerceAtLeast(0) / record.bytesPerSecond) else -1
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (record.bytesPerSecond > 0) "${FileRules.size(record.bytesPerSecond)}/s" else "Measuring speed…", style = MaterialTheme.typography.labelLarge, color = tone)
                    Text(if (seconds < 0) "Estimating time" else if (seconds < 60) "~${seconds.coerceAtLeast(1)}s left" else if (seconds < 3600) "~${(seconds + 59) / 60}m left" else "~${seconds / 3600}h ${(seconds % 3600) / 60}m left", style = MaterialTheme.typography.labelLarge, color = a.inkMuted)
                }
            }
            record.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (record.status == TransferStatus.FAILED) MaterialTheme.colorScheme.error else a.inkMuted) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (record.status.pending && record.status != TransferStatus.CANCELLING) item { SoftButton("Pause", { pause(record.id) }, icon = QuantaIcons.Pause, accent = a.amber, height = 44.dp) }
                if (record.canResume) item { SoftButton("Resume", { resume(record.id) }, Modifier.testTag("resume.${record.id}"), icon = QuantaIcons.Play, accent = a.iris, height = 44.dp) }
                if (record.kind == TransferKind.DOWNLOAD && record.status in setOf(TransferStatus.FAILED, TransferStatus.PAUSED) && record.cacheReady) item { SoftButton("Save elsewhere", { saveElsewhere(record) }, icon = QuantaIcons.Download, accent = a.sky, height = 44.dp) }
                if (record.status == TransferStatus.COMPLETE) item { SoftButton(if (record.kind == TransferKind.UPLOAD) "Share link" else "View file", { details(record.id) }, icon = QuantaIcons.Link, accent = a.mint, enabled = record.batchId == null || record.collectionUrl != null, height = 44.dp) }
                if (record.status !in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED)) item { QuietButton("Cancel", { cancel(record.id) }, color = MaterialTheme.colorScheme.error, enabled = record.status != TransferStatus.CANCELLING) }
                if (record.status in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED)) item { QuietButton("Remove", { remove(record.id) }, color = a.inkMuted) }
            }
        }
    }
}
