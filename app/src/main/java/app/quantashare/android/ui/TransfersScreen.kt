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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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
        TransferStatus.QUEUED -> "Queued"
        TransferStatus.PREPARING -> "Preparing a private copy"
        TransferStatus.UPLOADING -> "Uploading securely"
        TransferStatus.VERIFYING ->
            if (kind == TransferKind.UPLOAD) "Finishing your upload" else "Verifying download"
        TransferStatus.DOWNLOADING -> "Downloading securely"
        TransferStatus.SAVING -> "Saving to your folder"
        TransferStatus.PAUSED -> if (errorCode == "CANCEL_UNCONFIRMED") "Cleanup pending" else "Paused"
        TransferStatus.FAILED -> "Needs your attention"
        TransferStatus.CANCELLING -> "Confirming cancellation"
        TransferStatus.CANCELLED -> "Cancelled"
        TransferStatus.COMPLETE ->
            if (kind == TransferKind.UPLOAD && batchId != null && collectionUrl == null)
                "Waiting for collection link"
            else if (awaitingCloud) "Link ready · Cloud sync pending"
            else if (collectionUrl != null) "Collection link ready"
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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

private val TransferRecord.awaitingCloud: Boolean
    get() = status == TransferStatus.COMPLETE && kind == TransferKind.UPLOAD &&
        saveToCloud && !cloudSaved && cloudProfileId != null && uploadToken != null

private val TransferRecord.awaitingCollection: Boolean
    get() = status == TransferStatus.COMPLETE && batchId != null && collectionUrl == null

internal val TransferRecord.appearsStalled: Boolean
    get() = (status == TransferStatus.UPLOADING || status == TransferStatus.DOWNLOADING) &&
        idleMillis >= 30_000 && errorCode != "UPLOAD_RETRY" && (size < 0 || progressBytes < size)

private val TransferRecord.needsAttention: Boolean
    get() = status == TransferStatus.PAUSED || status == TransferStatus.FAILED || appearsStalled ||
        (status == TransferStatus.COMPLETE && error != null && (awaitingCloud || awaitingCollection))

internal enum class QueueFilter(val label: String) {
    ALL("All"), ACTIVE("Active"), ATTENTION("Needs attention"), FINISHED("Finished");

    fun includes(row: TransferRecord): Boolean = when (this) {
        ALL -> true
        ACTIVE -> row.status.pending || row.awaitingCloud || row.awaitingCollection
        ATTENTION -> row.needsAttention
        FINISHED -> row.status == TransferStatus.CANCELLED ||
            row.status == TransferStatus.COMPLETE && !row.awaitingCloud && !row.awaitingCollection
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
    retrySync: () -> Unit = {},
    syncing: Boolean = false,
    syncError: String? = null,
    signedIn: Boolean = false,
    profileId: String? = null,
    cancelConfirmed: (String) -> Unit = cancel,
) {
    var filter by rememberSaveable { mutableStateOf(QueueFilter.ALL) }
    var direction by rememberSaveable { mutableStateOf<TransferKind?>(null) }
    var showCancelAll by rememberSaveable { mutableStateOf(false) }
    if (showCancelAll) {
        CancelTransfersDialog(
            records = records.filter { it.status.running || it.status == TransferStatus.QUEUED },
            cancel = cancelConfirmed,
            dismiss = { showCancelAll = false },
        )
    }
    val visible = remember(records, direction, filter) {
        records.filter { (direction == null || it.kind == direction) && filter.includes(it) }
            .sortedBy { if (it.status.pending || it.needsAttention) 0 else 1 }
    }
    LazyColumn(
        modifier = Modifier.testTag("transfers.list"),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "Transfer center",
                style = if (LocalDensity.current.fontScale > 1.2f) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.headlineLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (records.isNotEmpty()) {
            item {
                SyncStatus(records, retrySync, syncing, syncError, signedIn, profileId) { showCancelAll = true }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val kinds = listOf(null, TransferKind.UPLOAD, TransferKind.DOWNLOAD)
                        kinds.forEachIndexed { index, kind ->
                            SegmentedButton(
                                selected = direction == kind,
                                onClick = { direction = kind },
                                shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                                label = {
                                    Text(
                                        when (kind) {
                                            TransferKind.UPLOAD -> "Uploads"
                                            TransferKind.DOWNLOAD -> "Downloads"
                                            null -> "Both"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                    FileFilterRow(QueueFilter.entries.map { it.label }, filter.label) { label ->
                        filter = QueueFilter.entries.first { it.label == label }
                    }
                }
            }
        }
        if (records.isEmpty()) item {
            EmptyState(
                "No transfers",
                "Your uploads and downloads will appear here.",
                QuantaIcons.Transfers,
                action = { TextButton(choose) { Text("Share a file") } },
            )
        } else if (visible.isEmpty()) item {
            EmptyState(
                "No matching transfers",
                "Choose a different direction or status to see more files.",
                QuantaIcons.Transfers,
                action = { TextButton({ direction = null; filter = QueueFilter.ALL }) { Text("Show all") } },
            )
        }
        // Each action must refer to one real record. A collection can contain
        // finished, paused, failed and still-running transfers at the same time.
        items(visible, key = { it.id }) { record ->
            TransferCard(
                record, pause, resume, cancel, details, saveElsewhere, remove,
                modifier = if (LocalMotion.current == 0) Modifier else Modifier.animateItem(),
            )
        }
        if (visible.isNotEmpty())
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

@Composable
private fun CancelTransfersDialog(
    records: List<TransferRecord>,
    cancel: (String) -> Unit,
    dismiss: () -> Unit,
) {
    val ids = records.map { it.id }
    var selection by rememberSaveable { mutableStateOf(ids) }
    val selected = ids.intersect(selection.toSet())
    val allSelected = selected.size == ids.size
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Cancel transfers?") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                item {
                    if (records.isEmpty()) {
                        Text("No active or queued transfers remain.")
                    } else {
                        Text("We’ll request cleanup of unfinished copies. Your original files are kept.")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${selected.size} of ${ids.size} selected", Modifier.weight(1f))
                            TextButton({ selection = if (allSelected) emptyList() else ids }) {
                                Text(if (allSelected) "Clear all" else "Select all")
                            }
                        }
                    }
                }
                items(records, key = { it.id }) { record ->
                    val checked = record.id in selected
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(checked, role = Role.Checkbox) { include ->
                                selection = if (include) selection + record.id else selection - record.id
                            }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked, onCheckedChange = null)
                        Column(Modifier.weight(1f)) {
                            Text(record.name, style = MaterialTheme.typography.titleSmall)
                            val direction = if (record.kind == TransferKind.UPLOAD) "Upload" else "Download"
                            Text("$direction · ${FileRules.size(record.size)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    dismiss()
                    selected.forEach(cancel)
                },
                enabled = selected.isNotEmpty(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Cancel (${selected.size})") }
        },
        dismissButton = { TextButton(dismiss) { Text("Keep transfers") } },
    )
}

@Composable
private fun SyncStatus(
    records: List<TransferRecord>,
    retrySync: () -> Unit,
    syncing: Boolean,
    syncError: String?,
    signedIn: Boolean,
    profileId: String?,
    onCancelAll: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val running = records.count { it.status.running }
    val queued = records.count { it.status == TransferStatus.QUEUED }
    val stopping = records.count { it.status == TransferStatus.CANCELLING }
    val attention = records.count { it.needsAttention }
    val waiting = records.count { it.awaitingCloud || it.awaitingCollection }
    val unfinishedBatches = records.asSequence().filter {
        it.status != TransferStatus.COMPLETE && it.status != TransferStatus.CANCELLED
    }.mapNotNull { it.batchId }.toSet()
    val canRetry = records.any {
        profileId != null && profileId == it.cloudProfileId &&
            (it.awaitingCloud && signedIn || it.awaitingCollection && it.batchId !in unfinishedBatches)
    }
    val uploadSpeed = records.sumOf { if (it.status == TransferStatus.UPLOADING) it.bytesPerSecond else 0L }
    val downloadSpeed = records.sumOf { if (it.status == TransferStatus.DOWNLOADING) it.bytesPerSecond else 0L }
    val label = when {
        attention > 0 -> if (attention == 1) "1 transfer needs attention" else "$attention transfers need attention"
        running > 0 -> if (running == 1) "1 transfer active" else "${running} transfers active"
        queued > 0 -> "Waiting to start"
        stopping > 0 -> "Stopping transfer"
        syncing -> "Syncing with Cloud…"
        waiting > 0 -> "Waiting to sync"
        syncError != null -> "Cloud sync interrupted"
        else -> "Queue clear"
    }
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().testTag("transfers.summary"),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (attention > 0) QuantaIcons.Info else QuantaIcons.Transfers, null, Modifier.size(24.dp))
                Text(
                    label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (running + queued > 0) {
                    TextButton(onCancelAll, colors = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer)) {
                        Text("Cancel all")
                    }
                }
            }
            val details = buildList {
                if (attention > 0 && running > 0) add("$running active")
                if (queued > 0) add("$queued queued")
                if (waiting > 0) add("$waiting pending sync")
                if (running + queued + attention + waiting + stopping == 0) {
                    val completed = records.count { it.status == TransferStatus.COMPLETE }
                    add("$completed completed")
                    if (records.size > completed) add("${records.size - completed} cancelled")
                }
            }
            if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            if (uploadSpeed > 0 || downloadSpeed > 0) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (uploadSpeed > 0) Speed(TransferKind.UPLOAD, uploadSpeed)
                    if (downloadSpeed > 0) Speed(TransferKind.DOWNLOAD, downloadSpeed)
                }
            }
            if (syncError != null) Text(syncError, style = MaterialTheme.typography.bodySmall)
            if (records.any { it.awaitingCloud && (!signedIn || profileId != it.cloudProfileId) ||
                    it.awaitingCollection && profileId != it.cloudProfileId })
                Text("Sign in to the original account to sync those uploads.", style = MaterialTheme.typography.bodySmall)
            if (canRetry || (signedIn && syncError != null)) {
                FilledTonalButton(onClick = retrySync, enabled = !syncing) {
                    Icon(QuantaIcons.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (syncing) "Syncing…" else "Retry sync")
                }
            }
        }
    }
}

@Composable
private fun Speed(kind: TransferKind, bytesPerSecond: Long) {
    val upload = kind == TransferKind.UPLOAD
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(if (upload) QuantaIcons.Upload else QuantaIcons.Download, if (upload) "Upload" else "Download", Modifier.size(18.dp))
        Text("${FileRules.size(bytesPerSecond)}/s", style = MaterialTheme.typography.labelLarge)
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
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    val size = FileRules.size(record.size)
                    val bytes = if (record.status.running && record.progressBytes > 0 && record.size > 0)
                        "${FileRules.size(record.progressBytes)} of $size" else size
                    Text(
                        "${if (record.kind == TransferKind.UPLOAD) "Upload" else "Download"} · $bytes",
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
            if (record.status.pending) {
                if (
                    record.status in setOf(TransferStatus.VERIFYING, TransferStatus.QUEUED, TransferStatus.CANCELLING) ||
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
            if (record.appearsStalled) {
                Text(
                    "No progress for 30 seconds. Check your connection or pause and resume.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            } else if (
                record.status in setOf(TransferStatus.UPLOADING, TransferStatus.DOWNLOADING) &&
                    record.error == null
            ) {
                val seconds =
                    if (record.bytesPerSecond > 0 && record.size >= 0)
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
                    FilledTonalButton({ pause(record.id) }, Modifier.testTag("pause.${record.id}")) {
                        Icon(QuantaIcons.Pause, null, Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Pause")
                    }
                if (record.canResume)
                    FilledTonalButton(
                        { resume(record.id) },
                        Modifier.testTag("resume.${record.id}"),
                    ) {
                        Icon(if (failed) QuantaIcons.Refresh else QuantaIcons.Play, null, Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (failed) "Retry" else "Resume")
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
                    ) {
                        val upload = record.kind == TransferKind.UPLOAD
                        Icon(
                            if (upload) QuantaIcons.Link else QuantaIcons.File,
                            null,
                            Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(when {
                            record.awaitingCollection -> "Details"
                            record.collectionUrl != null -> "Share collection"
                            upload -> "Share link"
                            else -> "View file"
                        })
                    }
                if (record.status !in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED, TransferStatus.CANCELLING))
                    TextButton(
                        { cancel(record.id) },
                        Modifier.testTag("cancel.${record.id}"),
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = if (failed) colors.onErrorContainer else colors.error,
                            ),
                    ) {
                        Text(if (record.errorCode == "CANCEL_UNCONFIRMED") "Retry cancellation" else "Cancel")
                    }
                if (record.status in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED))
                    TextButton({ remove(record.id) }) {
                        Text("Remove", color = colors.onSurfaceVariant)
                    }
            }
        }
    }
}
