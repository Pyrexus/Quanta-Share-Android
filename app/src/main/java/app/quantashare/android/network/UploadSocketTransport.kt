package app.quantashare.android.network

import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString

/** One connection per attempt, with bounded queueing and server-owned resume
 * offsets. Progress is received bytes; only committed bytes become checkpoints. */
internal class UploadSocketTransport(private val client: OkHttpClient, private val handshakeMillis: Long, private val progressMillis: Long) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun send(request: Request, size: Long, expectedPartSize: Long, open: suspend (Long) -> InputStream,
        progress: (Long) -> Unit, checkpoint: suspend (Long) -> Unit, apiError: (Response) -> IOException) = withContext(Dispatchers.IO) {
        val lock = Any()
        val wake = Channel<Unit>(Channel.CONFLATED)
        var ready = false; var completed = false; var finishSent = false
        var offset = 0L; var sent = 0L; var received = 0L; var committed = 0L
        var window = 0L; var frameSize = 0
        var failure: IOException? = null
        var lastActivity = System.nanoTime()
        val activeInput = AtomicReference<InputStream?>()
        fun failed(error: IOException) {
            val interrupt = synchronized(lock) { if (failure == null && !completed) { failure = error; true } else false }
            if (interrupt) runCatching { activeInput.get()?.close() }
            wake.trySend(Unit)
        }
        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (response.header("Sec-WebSocket-Protocol") != PROTOCOL) failed(ProtocolException())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    if (text.length > 4096) throw ProtocolException()
                    val message = json.parseToJsonElement(text).jsonObject
                    fun number(name: String): Long = message[name]?.jsonPrimitive?.longOrNull ?: throw ProtocolException()
                    synchronized(lock) {
                        when (message["type"]?.jsonPrimitive?.content) {
                            "ready" -> {
                                val start = number("offset"); val part = number("part_size"); val credit = number("window_bytes"); val frame = number("frame_bytes")
                                if (ready || number("size") != size || part != expectedPartSize || part !in 1..8L * 1024 * 1024 ||
                                    start !in 0..size || start != size && start % part != 0L || credit !in part..2 * part || frame !in 1..MAX_FRAME.toLong()) throw ProtocolException()
                                ready = true; offset = start; sent = start; received = start; committed = start
                                window = credit; frameSize = frame.toInt(); lastActivity = System.nanoTime()
                            }
                            "ack" -> {
                                val accepted = number("received"); val durable = number("committed")
                                if (!ready || accepted !in received..sent || durable !in committed..accepted || durable != size && durable % expectedPartSize != 0L) throw ProtocolException()
                                if (accepted > received || durable > committed) lastActivity = System.nanoTime()
                                received = accepted; committed = durable
                            }
                            "complete" -> {
                                if (!ready || !finishSent || number("committed") != size || committed != size) throw ProtocolException()
                                completed = true
                            }
                            "pong" -> Unit
                            "error" -> {
                                val code = message["code"]?.jsonPrimitive?.content ?: throw ProtocolException()
                                val status = number("status")
                                if (!Regex("[A-Z0-9_]{1,80}").matches(code) || status !in 400..599) throw ProtocolException()
                                throw ApiException(code, status.toInt())
                            }
                            else -> throw ProtocolException()
                        }
                    }
                    wake.trySend(Unit)
                } catch (error: IOException) { failed(error) }
                catch (_: Exception) { failed(ProtocolException()) }
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { failed(ProtocolException()) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, null)
                synchronized(lock) { if (!completed) failed(IOException("The upload connection closed before confirmation.")) }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                synchronized(lock) { if (!completed) failed(IOException("The upload connection closed before confirmation.")) }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val error = response?.use { apiError(it) } ?: (t as? IOException ?: IOException("The upload connection was interrupted."))
                failed(error)
            }
        })
        var input: InputStream? = null
        val buffer = ByteArray(MAX_FRAME)
        var reported = -1L; var saved = -1L
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val state = synchronized(lock) {
                    failure?.let { throw it }
                    StreamState(ready, completed, finishSent, offset, sent, received, committed, window, frameSize, lastActivity)
                }
                if (state.ready && input == null) {
                    input = open(state.offset)
                    activeInput.set(input)
                    checkpoint(state.offset); saved = state.offset
                    progress(state.offset); reported = state.offset
                }
                if (state.received != reported && state.ready) { progress(state.received); reported = state.received }
                if (state.committed != saved && state.ready) { checkpoint(state.committed); saved = state.committed }
                if (state.completed) break
                val timeout = if (state.ready) progressMillis else handshakeMillis
                if (TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - state.activity) >= timeout) throw SocketTimeoutException("The upload stopped making progress. Reconnect to resume.")
                if (state.ready && !state.finishSent) {
                    if (state.sent == size) {
                        if (readInput(checkNotNull(input), state.activity) { it.read() } != -1) throw ProtocolException("The selected file size changed during upload.")
                        synchronized(lock) { finishSent = true }
                        if (!socket.send("{\"type\":\"finish\"}")) throw IOException("The upload connection was interrupted.")
                        continue
                    }
                    val available = minOf(state.frame.toLong(), state.window - (state.sent - state.committed), MAX_QUEUE - socket.queueSize(), size - state.sent)
                    if (available > 0) {
                        val count = readInput(checkNotNull(input), state.activity) { it.read(buffer, 0, available.toInt()) }
                        if (count < 0) throw IOException("The private file copy is incomplete.")
                        if (count > 0) {
                            val packet = buffer.toByteString(0, count)
                            synchronized(lock) { sent += count }
                            if (!socket.send(packet)) throw IOException("The upload connection was interrupted.")
                            continue
                        }
                    }
                }
                // Queue draining does not emit a callback; poll it with a short,
                // cancellable wait while wakeups respond immediately to credits.
                withTimeoutOrNull(20) { wake.receive() }
            }
        } catch (error: IOException) {
            throw synchronized(lock) { failure } ?: error
        } finally {
            socket.cancel(); wake.close(); activeInput.set(null)
            try { input?.close() } finally { buffer.fill(0) }
        }
    }

    /** A provider can ignore thread interruption. Close its descriptor from the
     * waiting coroutine on cancellation/deadline, which releases a blocked read. */
    private suspend fun readInput(input: InputStream, activity: Long, read: (InputStream) -> Int): Int = coroutineScope {
        val remaining = progressMillis - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - activity)
        if (remaining <= 0) throw SocketTimeoutException("The upload stopped making progress. Reconnect to resume.")
        val reading = async(Dispatchers.IO) { runInterruptible { read(input) } }
        try {
            withTimeoutOrNull(remaining) { reading.await() }
                ?: throw SocketTimeoutException("The upload source stopped responding. Reconnect to resume.")
        } finally {
            if (!reading.isCompleted) {
                runCatching { input.close() }
                reading.cancel()
            }
        }
    }

    private data class StreamState(val ready: Boolean, val completed: Boolean, val finishSent: Boolean, val offset: Long,
        val sent: Long, val received: Long, val committed: Long, val window: Long, val frame: Int, val activity: Long)
    companion object { const val PROTOCOL = "quanta-upload-v1"; private const val MAX_FRAME = 256 * 1024; private const val MAX_QUEUE = 1024L * 1024 }
}
