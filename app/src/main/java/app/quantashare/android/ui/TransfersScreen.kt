package app.quantashare.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.transfer.canResume
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules

fun TransferRecord.statusLabel(): String =
    when (status) {
        TransferStatus.QUEUED -> "Waiting for network"
        TransferStatus.PREPARING -> "Preparing a private copy"
        TransferStatus.UPLOADING -> "Uploading securely"
        TransferStatus.VERIFYING ->
            if (kind == TransferKind.UPLOAD) "Finishing your upload" else "Verifying download"
        TransferStatus.DOWNLOADING -> "Downloading securely"
        TransferStatus.SAVING -> "Saving to your folder"
        TransferStatus.PAUSED -> "Paused"
        TransferStatus.FAILED -> "Needs your attention"
        TransferStatus.CANCELLING -> "Confirming cancellation"
        TransferStatus.CANCELLED -> "Cancelled"
        TransferStatus.COMPLETE ->
            if (kind == TransferKind.UPLOAD && batchId != null && collectionUrl == null)
                "Creating your batch link"
            else if (kind == TransferKind.UPLOAD) "Link ready"
            else "Verified and saved"
    }

@Composable
fun CompactTransfer(record: TransferRecord, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            FileBadge(record.name, record.mime)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    record.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "${FileRules.size(record.size)} · ${record.statusLabel()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(
                when {
                    record.status != TransferStatus.COMPLETE -> QuantaIcons.Chevron
                    record.kind == TransferKind.UPLOAD -> QuantaIcons.Link
                    else -> QuantaIcons.Check
                },
                null,
                Modifier.size(20.dp),
                tint = colors.primary,
            )
        }
    }
}

@Composable
fun TransfersScreen(
    records: List<TransferRecord>,
    pause: (String) -> Unit,
    resume: (String) -> Unit,
    cancel: (String) -> Unit,
    details: (String) -> Unit,
    saveElsewhere: (TransferRecord) -> Unit,
    remove: (String) -> Unit,
    choose: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("All") }
    val visible = records.filter {
        when (filter) {
            "In progress" ->
                it.status != TransferStatus.COMPLETE && it.status != TransferStatus.CANCELLED
            "Finished" ->
                it.status == TransferStatus.COMPLETE || it.status == TransferStatus.CANCELLED
            else -> true
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Transfers", style = MaterialTheme.typography.headlineLarge)
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val filters = listOf("All", "In progress", "Finished")
                filters.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = filter == label,
                        onClick = { filter = label },
                        shape = SegmentedButtonDefaults.itemShape(index, filters.size),
                        label = { Text(if (label == "In progress") "Active" else label) },
                    )
                }
            }
        }
        if (visible.isEmpty())
            item {
                EmptyState(
                    "No transfers",
                    "Your uploads and downloads will appear here.",
                    QuantaIcons.Transfers,
                    action = { TextButton(choose) { Text("Share a file") } },
                )
            }
        items(
            visible.groupBy { it.batchId ?: it.id }.values.toList(),
            key = { it.first().batchId ?: it.first().id },
        ) { rows ->
            val source = rows.firstOrNull { it.collectionUrl != null } ?: rows.first()
            val record =
                if (rows.size == 1) source
                else
                    source.copy(
                        name = "${rows.size} files in one collection",
                        mime = "application/x-quanta-collection",
                        size = rows.sumOf { it.size.coerceAtLeast(0) },
                        progressBytes = rows.sumOf { it.progressBytes },
                        bytesPerSecond = rows.sumOf { it.bytesPerSecond },
                        status =
                            rows.firstOrNull { it.status.running }?.status
                                ?: rows.firstOrNull { it.status == TransferStatus.QUEUED }?.status
                                ?: rows.firstOrNull { it.status == TransferStatus.FAILED }?.status
                                ?: if (rows.all { it.status == TransferStatus.COMPLETE })
                                    TransferStatus.COMPLETE
                                else source.status,
                    )
            TransferCard(
                record,
                { rows.forEach { row -> pause(row.id) } },
                { rows.forEach { row -> resume(row.id) } },
                { rows.forEach { row -> cancel(row.id) } },
                details,
                saveElsewhere,
                { rows.forEach { row -> remove(row.id) } },
                modifier = Modifier.animateItem(),
            )
        }
        if (records.isNotEmpty())
            item {
                Text(
                    "Android may pause transfers to protect battery or storage. Unfinished uploads can expire.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TransferCard(
    record: TransferRecord,
    pause: (String) -> Unit,
    resume: (String) -> Unit,
    cancel: (String) -> Unit,
    details: (String) -> Unit,
    saveElsewhere: (TransferRecord) -> Unit,
    remove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val failed = record.status == TransferStatus.FAILED
    val detailColor = if (failed) colors.onErrorContainer else colors.onSurfaceVariant
    val target =
        if (record.size > 0)
            (record.progressBytes.toDouble() / record.size).toFloat().coerceIn(0f, 1f)
        else 0f
    val motion = LocalMotion.current
    val progress by animateFloatAsState(target, tween(motion), label = "Transfer progress")
    Card(
        modifier
            .fillMaxWidth()
            .animateContentSize(tween(LocalMotion.current))
            .testTag("transfer.${record.id}"),
        shape = RoundedCornerShape(28.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = if (failed) colors.errorContainer else colors.surfaceContainerLow,
            ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                FileBadge(record.name, record.mime)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        record.name,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "${if (record.kind == TransferKind.UPLOAD) "Upload" else "Download"} · ${FileRules.size(record.size)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = detailColor,
                    )
                }
                if (record.status == TransferStatus.COMPLETE)
                    Icon(
                        QuantaIcons.Check,
                        "Complete",
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp),
                    )
            }
            if (record.status.running || record.status == TransferStatus.QUEUED) {
                if (
                    record.status in setOf(TransferStatus.VERIFYING, TransferStatus.QUEUED) ||
                        record.size <= 0
                )
                    LinearWavyProgressIndicator(
                        Modifier.fillMaxWidth(),
                        amplitude = if (LocalMotion.current == 0) 0f else 1f,
                        waveSpeed = if (LocalMotion.current == 0) 0.dp else 28.dp,
                    )
                else
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        amplitude = { if (motion == 0) 0f else 1f },
                        waveSpeed = if (LocalMotion.current == 0) 0.dp else 28.dp,
                    )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    record.statusLabel(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = detailColor,
                )
                if (
                    record.status.running &&
                        record.status != TransferStatus.VERIFYING &&
                        record.size > 0
                )
                    Text(
                        "${(target * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                    )
            }
            if (
                record.status in setOf(TransferStatus.UPLOADING, TransferStatus.DOWNLOADING) &&
                    record.error == null
            ) {
                val seconds =
                    if (record.bytesPerSecond > 0)
                        ((record.size - record.progressBytes).coerceAtLeast(0) /
                            record.bytesPerSecond)
                    else -1
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        if (record.bytesPerSecond > 0) "${FileRules.size(record.bytesPerSecond)}/s"
                        else "Measuring speed…",
                        modifier = Modifier.padding(end = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                    )
                    Text(
                        if (seconds < 0) "Estimating time"
                        else if (seconds < 60) "~${seconds.coerceAtLeast(1)}s left"
                        else if (seconds < 3600) "~${(seconds + 59) / 60}m left"
                        else "~${seconds / 3600}h ${(seconds % 3600) / 60}m left",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            record.error?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = detailColor,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (record.status.pending && record.status != TransferStatus.CANCELLING)
                    FilledTonalButton({ pause(record.id) }) {
                        Icon(QuantaIcons.Pause, null, Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Pause")
                    }
                if (record.canResume)
                    FilledTonalButton(
                        { resume(record.id) },
                        Modifier.testTag("resume.${record.id}"),
                    ) {
                        Icon(QuantaIcons.Play, null, Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Resume")
                    }
                if (
                    record.kind == TransferKind.DOWNLOAD &&
                        record.status in setOf(TransferStatus.FAILED, TransferStatus.PAUSED) &&
                        record.cacheReady
                )
                    TextButton({ saveElsewhere(record) }) {
                        Text(
                            "Save elsewhere",
                            color = if (failed) colors.onErrorContainer else colors.primary,
                        )
                    }
                if (record.status == TransferStatus.COMPLETE)
                    FilledTonalButton(
                        { details(record.id) },
                        enabled = record.batchId == null || record.collectionUrl != null,
                    ) {
                        val upload = record.kind == TransferKind.UPLOAD
                        Icon(
                            if (upload) QuantaIcons.Link else QuantaIcons.File,
                            null,
                            Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (upload) "Share link" else "View file")
                    }
                if (record.status !in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED))
                    TextButton(
                        { cancel(record.id) },
                        enabled = record.status != TransferStatus.CANCELLING,
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = if (failed) colors.onErrorContainer else colors.error,
                            ),
                    ) {
                        Text("Cancel")
                    }
                if (record.status in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED))
                    TextButton({ remove(record.id) }) {
                        Text("Remove", color = colors.onSurfaceVariant)
                    }
            }
        }
    }
}
