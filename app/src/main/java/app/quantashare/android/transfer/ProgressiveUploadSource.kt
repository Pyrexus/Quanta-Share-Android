package app.quantashare.android.transfer

import app.quantashare.android.security.EncryptedFileCache
import app.quantashare.android.util.ENCRYPTED_RECORD_BYTES
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** Reads a selected file only as the network asks for bytes. Every first-read
 * record is encrypted and synced before sending, preserving identical retries
 * without requiring a complete local copy before the upload begins. */
class ProgressiveUploadSource(
    private val cache: EncryptedFileCache,
    private val id: String,
    private val size: Long,
    private val source: () -> InputStream,
    private val checkActive: () -> Unit = {},
) : Closeable {
    private val digest = MessageDigest.getInstance("SHA-256")
    private var records = 0L
    private var active: InputStream? = null
    private var closed = false
    var cachedBytes = 0L
        private set
    var sha256: String? = null
        private set
    val completed: Boolean get() = cachedBytes == size && sha256 != null

    init {
        require(size >= 0)
        checkActive()
        if (cache.exists(id)) {
            val prefix = cache.recoverPrefix(id, size) { checkActive(); digest.update(it) }
            cachedBytes = prefix.bytes; records = prefix.records
        } else cache.create(id)
        if (size == 0L) source().use { if (it.read() != -1) changed() }
        if (cachedBytes == size) sha256 = digest.digest().hex()
    }

    fun open(offset: Long): InputStream {
        check(!closed)
        checkActive()
        if (offset !in 0..cachedBytes) throw TransferFailure("SOURCE_UNAVAILABLE", "The saved upload bytes are no longer available. Choose the file again.")
        active?.close()
        val replayEnd = cachedBytes
        return object : InputStream() {
            private var position = offset
            private var replay: InputStream? = if (offset < replayEnd) cache.open(id, offset) else null
            @Volatile private var input: InputStream? = null
            private var pending = ByteArray(0)
            private var pendingPosition = 0
            @Volatile private var readerClosed = false

            private fun original(): InputStream {
                input?.let { return it }
                val opened = source()
                input = opened
                try {
                    // Reconnects and process restarts may reopen a mutable picker
                    // URI. Compare the already-sent prefix before using its tail.
                    if (cachedBytes > 0) cache.open(id).use { previous ->
                        val actual = ByteArray(ENCRYPTED_RECORD_BYTES)
                        val expected = ByteArray(ENCRYPTED_RECORD_BYTES)
                        try {
                            var compared = 0L
                            while (compared < cachedBytes) {
                                checkActive(); ensureOpen()
                                val count = minOf(actual.size.toLong(), cachedBytes - compared).toInt()
                                readExact(previous, expected, count)
                                readExact(opened, actual, count)
                                for (index in 0 until count) if (actual[index] != expected[index]) changed()
                                compared += count
                            }
                        } finally { actual.fill(0); expected.fill(0) }
                    }
                    return opened
                } catch (error: Throwable) { opened.close(); input = null; throw error }
            }

            private fun fill(): Boolean {
                pending.fill(0); pending = ByteArray(0); pendingPosition = 0
                if (cachedBytes == size) return false
                checkActive(); ensureOpen()
                val count = minOf(ENCRYPTED_RECORD_BYTES.toLong(), size - cachedBytes).toInt()
                if (cache.usableSpace() < count + 3L * ENCRYPTED_RECORD_BYTES)
                    throw TransferFailure("STORAGE_FULL", "Device storage is full. Free some space, then resume.")
                val bytes = ByteArray(count)
                try {
                    val original = original()
                    readExact(original, bytes, count)
                    if (cachedBytes + count == size && original.read() != -1) changed()
                    checkActive(); ensureOpen()
                    records = cache.append(id, bytes, records)
                    digest.update(bytes); cachedBytes += count
                    if (cachedBytes == size) sha256 = digest.digest().hex()
                    pending = bytes
                    return true
                } catch (error: Throwable) { bytes.fill(0); throw error }
            }

            private fun ensureOpen() { if (readerClosed || closed) throw IOException("Upload source closed") }
            override fun read(): Int {
                val single = ByteArray(1)
                return if (read(single, 0, 1) == -1) -1 else single[0].toInt() and 0xff
            }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                require(offset >= 0 && length >= 0 && length <= buffer.size - offset)
                ensureOpen(); checkActive()
                if (length == 0) return 0
                if (position >= size) return -1
                if (position < replayEnd) {
                    val count = checkNotNull(replay).read(buffer, offset, minOf(length.toLong(), replayEnd - position).toInt())
                    if (count <= 0) throw TransferFailure("SOURCE_UNAVAILABLE", "The saved upload bytes are incomplete. Choose the file again.")
                    position += count
                    if (position == replayEnd) { replay?.close(); replay = null }
                    return count
                }
                if (pendingPosition == pending.size && !fill()) return -1
                val count = minOf(length, pending.size - pendingPosition)
                pending.copyInto(buffer, offset, pendingPosition, pendingPosition + count)
                pendingPosition += count; position += count
                return count
            }
            override fun close() {
                if (!readerClosed) {
                    readerClosed = true
                    input?.close(); input = null
                    replay?.close(); replay = null
                    pending.fill(0); pending = ByteArray(0)
                }
            }
        }.also { active = it }
    }

    private fun readExact(input: InputStream, bytes: ByteArray, size: Int) {
        var offset = 0
        while (offset < size) {
            checkActive()
            val count = input.read(bytes, offset, size - offset)
            if (count < 0) changed()
            if (count == 0) { val value = input.read(); if (value < 0) changed(); bytes[offset++] = value.toByte() }
            else offset += count
        }
    }
    private fun changed(): Nothing = throw TransferFailure("FILE_CHANGED", "The selected file changed during upload. Choose it again to send the current file.")
    override fun close() { if (!closed) { closed = true; active?.close(); active = null } }
}
