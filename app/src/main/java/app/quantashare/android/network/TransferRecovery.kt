package app.quantashare.android.network

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Recovery belongs only to replay-safe transfers, never to creating a new upload. */
internal suspend fun <T> recoverTransfer(
    onRetry: suspend (IOException, Long) -> Unit = { _, _ -> },
    elapsedMillis: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
    block: suspend (retrying: Boolean) -> T,
): T {
    val started = elapsedMillis()
    var retries = 0
    var waited = 0L
    while (true) {
        try { return block(retries > 0) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: IOException) {
            if (error is ProtocolException || error is javax.net.ssl.SSLHandshakeException ||
                error is javax.net.ssl.SSLPeerUnverifiedException ||
                error is ApiException && !error.retryable || retries >= 64) throw error
            val seconds = maxOf(minOf(1L shl minOf(retries, 5), 30L), (error as? ApiException)?.retryAfterSeconds ?: 0)
            val wait = seconds * 1000
            // Cover the server's 15-minute abandoned-part lease without retrying
            // forever during an outage. A user pause cancels both sockets and waits.
            if (maxOf(elapsedMillis() - started, waited) + wait > 20 * 60_000L) throw error
            onRetry(error, seconds)
            delay(wait)
            waited += wait
            retries++
        }
    }
}
