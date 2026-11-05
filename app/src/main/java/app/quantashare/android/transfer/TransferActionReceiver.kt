package app.quantashare.android.transfer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.quantashare.android.QuantaApplication
import kotlinx.coroutines.launch

class TransferActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TransferNotifications.ACTION_PAUSE) return
        val id = intent.getStringExtra("id") ?: return
        val epoch = intent.getLongExtra("epoch", -1)
        val pending = goAsync()
        val graph = (context.applicationContext as QuantaApplication).graph
        graph.scope.launch {
            try { graph.transfers.pause(id, epoch) } catch (_: Exception) { /* The durable checkpoint remains available in the app. */ } finally { pending.finish() }
        }
    }
}
