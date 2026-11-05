package app.quantashare.android.transfer

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.quantashare.android.QuantaApplication

/** Android 8–13 fallback. Android 14+ uses user-initiated jobs rather than long-running worker quotas. */
class TransferWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val graph get() = (applicationContext as QuantaApplication).graph
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.failure()
        val epoch = inputData.getLong("epoch", -1)
        graph.repository.awaitLoaded()
        val record = graph.repository.record(id)?.takeIf { it.epoch == epoch } ?: return Result.success()
        setForeground(ForegroundInfo(record.jobId, graph.notifications.build(record), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0))
        graph.engine.run(id, epoch) { graph.notifications.update(it) }
        graph.repository.record(id)?.takeIf { it.epoch == epoch }?.let { graph.notifications.finished(it) }
        // Errors remain in the app with explicit Resume; no uncontrolled background retry loop.
        return Result.success()
    }
}
