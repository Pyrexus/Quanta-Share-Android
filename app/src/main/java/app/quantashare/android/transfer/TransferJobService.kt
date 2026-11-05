package app.quantashare.android.transfer

import android.app.job.JobParameters
import android.app.job.JobService
import androidx.annotation.RequiresApi
import app.quantashare.android.QuantaApplication
import app.quantashare.android.data.TransferStatus
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

@RequiresApi(34)
class TransferJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = ConcurrentHashMap<Int, Job>()
    private val graph get() = (application as QuantaApplication).graph
    override fun onStartJob(params: JobParameters): Boolean {
        val id = params.extras.getString("id") ?: return false
        val epoch = params.extras.getLong("epoch")
        // UIDT requires a notification immediately, even before encrypted history has loaded.
        setNotification(params, params.jobId, graph.notifications.build(jobId = params.jobId), JOB_END_NOTIFICATION_POLICY_REMOVE)
        running[params.jobId]?.cancel()
        running[params.jobId] = scope.launch {
            try { graph.engine.run(id, epoch) { graph.notifications.update(it) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                graph.repository.record(id)?.let { graph.notifications.finished(it.copy(status = TransferStatus.FAILED, error = "Check device storage, then resume.")) }
            }
            finally {
                running.remove(params.jobId, coroutineContext[Job])
                if (coroutineContext[Job]?.isActive == true) {
                    jobFinished(params, false)
                    graph.repository.record(id)?.takeIf { it.epoch == epoch }?.let { graph.notifications.finished(it) }
                }
            }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        val record = graph.repository.record(params.extras.getString("id").orEmpty())
        return record != null && record.epoch == params.extras.getLong("epoch") &&
            record.status !in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED, TransferStatus.CANCELLING, TransferStatus.FAILED)
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
