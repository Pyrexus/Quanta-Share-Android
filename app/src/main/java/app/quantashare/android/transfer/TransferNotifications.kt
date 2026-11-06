package app.quantashare.android.transfer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.quantashare.android.MainActivity
import app.quantashare.android.R
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.util.FileRules
import java.util.concurrent.ConcurrentHashMap

class TransferNotifications(private val context: Context, private val repository: TransferRepository) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val timestamps = ConcurrentHashMap<String, Long>()
    fun createChannel() {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "File transfers", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Transfer progress and completion. Private links are never included."
            setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
    }
    private fun open(id: Int): PendingIntent = PendingIntent.getActivity(context, id,
        Intent(context, MainActivity::class.java).putExtra("open_transfers", true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun build(record: TransferRecord? = null, jobId: Int = 1): Notification {
        val id = record?.jobId ?: jobId
        val statusDescription = when (record?.status) {
            TransferStatus.PREPARING -> "Preparing a private copy"
            TransferStatus.UPLOADING -> "Uploading securely"
            TransferStatus.VERIFYING -> "Checking file integrity"
            TransferStatus.DOWNLOADING -> "Downloading securely"
            TransferStatus.SAVING -> "Saving your verified file"
            TransferStatus.COMPLETE -> if (record.kind == TransferKind.UPLOAD) "Your share link is ready" else "Your file is saved"
            TransferStatus.FAILED -> "Transfer needs your attention"
            TransferStatus.PAUSED -> "Transfer paused"
            else -> "Waiting to transfer"
        }
        val description = if (record?.status == TransferStatus.UPLOADING && record.error != null) record.error
        else if (record != null && record.status in setOf(TransferStatus.UPLOADING, TransferStatus.DOWNLOADING)) {
            val progress = if (record.size > 0) "${(record.progressBytes.toDouble() / record.size * 100).toInt().coerceIn(0, 100)}%" else FileRules.size(record.progressBytes)
            val speed = if (record.bytesPerSecond > 0) "${FileRules.size(record.bytesPerSecond)}/s" else "Measuring speed"
            val seconds = if (record.bytesPerSecond > 0 && record.size >= 0) (record.size - record.progressBytes).coerceAtLeast(0) / record.bytesPerSecond else -1
            val eta = when {
                seconds < 0 -> "Estimating time"
                seconds < 60 -> "~${seconds.coerceAtLeast(1)}s left"
                seconds < 3600 -> "~${(seconds + 59) / 60}m left"
                else -> "~${seconds / 3600}h ${(seconds % 3600) / 60}m left"
            }
            "$progress · $speed · $eta"
        } else statusDescription
        val private = repository.state.value.preferences.appLock
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(if (private || record == null) "Quanta Share" else record.name)
            .setContentText(description).setStyle(NotificationCompat.BigTextStyle().bigText(description)).setContentIntent(open(id)).setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setGroup("quanta.transfers")
            .setCategory(NotificationCompat.CATEGORY_PROGRESS).setOngoing(record == null || record.status.pending)
            .setAutoCancel(record?.status?.pending == false)
        if (record == null || record.status.running || record.status == TransferStatus.QUEUED) {
            val indeterminate = record == null || record.size <= 0 || record.status in setOf(TransferStatus.QUEUED, TransferStatus.VERIFYING)
            val progress = if (record != null && record.size > 0) (record.progressBytes.toDouble() / record.size * 1000).toInt().coerceIn(0, 1000) else 0
            builder.setProgress(1000, progress, indeterminate)
        }
        if (record != null && record.status.pending && record.status != TransferStatus.CANCELLING) {
            val pause = PendingIntent.getBroadcast(context, id, Intent(context, TransferActionReceiver::class.java)
                .setAction(ACTION_PAUSE).putExtra("id", record.id).putExtra("epoch", record.epoch),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(R.drawable.ic_notification, "Pause", pause)
        }
        return builder.build()
    }
    fun update(record: TransferRecord, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        val previous = timestamps[record.id] ?: 0
        if (!force && record.status.running && now - previous < 700) return
        timestamps[record.id] = now
        if (allowed()) runCatching { manager.notify(record.jobId, build(record)) }
    }
    fun finished(record: TransferRecord) {
        timestamps.remove(record.id)
        if (allowed() && record.status in setOf(TransferStatus.COMPLETE, TransferStatus.FAILED)) runCatching {
            manager.notify(record.jobId xor 0x40000000, build(record))
        }
    }
    fun dismiss(record: TransferRecord) {
        manager.cancel(record.jobId); manager.cancel(record.jobId xor 0x40000000); timestamps.remove(record.id)
    }
    private fun allowed(): Boolean = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    companion object {
        const val CHANNEL = "quanta.transfers.v1"
        const val ACTION_PAUSE = "app.quantashare.android.PAUSE_TRANSFER"
    }
}
