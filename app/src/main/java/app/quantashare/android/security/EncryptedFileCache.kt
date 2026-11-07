package app.quantashare.android.security

import app.quantashare.android.util.ENCRYPTED_RECORD_BYTES
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Private encrypted snapshots; no source filenames are used as filesystem paths. */
class EncryptedFileCache(private val root: File, private val vault: VaultCipher) {
    data class CachedPrefix(val bytes: Long, val records: Long)
    private val random = SecureRandom()
    private val magic = 0x51534831
    private fun file(id: String): File {
        require(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}").matches(id))
        root.mkdirs()
        return File(root, "$id.qsf").also { require(it.canonicalFile.parentFile == root.canonicalFile) }
    }
    fun delete(id: String) { file(id).delete() }
    fun exists(id: String): Boolean = file(id).exists()
    fun clear() {
        root.listFiles()?.filter { Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}\\.qsf").matches(it.name) }
            ?.forEach { require(it.canonicalFile.parentFile == root.canonicalFile); it.delete() }
    }
    fun usableSpace(): Long = root.apply { mkdirs() }.usableSpace

    fun create(id: String) {
        val rawKey = ByteArray(32).also(random::nextBytes)
        try {
            val sealedKey = vault.encrypt(rawKey, "quanta:file-key:v1:$id")
            FileOutputStream(file(id), false).use { output ->
                DataOutputStream(output).apply { writeInt(magic); writeInt(sealedKey.size); write(sealedKey); flush() }
                output.fd.sync()
            }
        } finally { rawKey.fill(0) }
    }
    private fun header(input: DataInputStream, id: String): SecretKey {
        require(input.readInt() == magic) { "Invalid snapshot" }
        val count = input.readInt()
        require(count == 61) { "Invalid snapshot key" }
        val sealed = ByteArray(count).also(input::readFully)
        val plain = vault.decrypt(sealed, "quanta:file-key:v1:$id")
        try { require(plain.size == 32); return SecretKeySpec(plain, "AES") }
        finally { plain.fill(0) }
    }
    private fun crypt(mode: Int, key: SecretKey, nonce: ByteArray, bytes: ByteArray, id: String, index: Long, size: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, key, GCMParameterSpec(128, nonce))
        cipher.updateAAD("quanta:file-record:v1:$id:$index:$size".toByteArray(Charsets.UTF_8))
        return cipher.doFinal(bytes)
    }
    /** Truncates only at an authenticated-metadata checkpoint, removing a crash's uncommitted tail. */
    fun truncate(id: String, plainBytes: Long): Long {
        require(plainBytes >= 0)
        val target = file(id)
        if (!target.exists()) { require(plainBytes == 0L); create(id) }
        RandomAccessFile(target, "rw").use { data ->
            require(data.readInt() == magic && data.readInt() == 61)
            data.seek(69)
            var total = 0L
            var records = 0L
            while (total < plainBytes) {
                val length = data.readInt()
                require(length in 1..ENCRYPTED_RECORD_BYTES && total + length <= plainBytes)
                val end = data.filePointer + 12 + length + 16
                require(end <= data.length())
                data.seek(end); total += length; records++
            }
            require(total == plainBytes)
            data.setLength(data.filePointer); data.fd.sync()
            return records
        }
    }
    fun append(id: String, bytes: ByteArray, recordIndex: Long): Long {
        val key = DataInputStream(FileInputStream(file(id))).use { header(it, id) }
        var index = recordIndex
        FileOutputStream(file(id), true).use { stream ->
            val output = DataOutputStream(stream)
            var offset = 0
            while (offset < bytes.size) {
                require(usableSpace() > 2L * ENCRYPTED_RECORD_BYTES) { "Not enough local storage" }
                val count = minOf(ENCRYPTED_RECORD_BYTES, bytes.size - offset)
                val nonce = ByteArray(12).also(random::nextBytes)
                val plain = bytes.copyOfRange(offset, offset + count)
                try {
                    val sealed = crypt(Cipher.ENCRYPT_MODE, key, nonce, plain, id, index, count)
                    output.writeInt(count); output.write(nonce); output.write(sealed)
                } finally { plain.fill(0) }
                offset += count; index++
            }
            output.flush(); stream.fd.sync()
        }
        return index
    }
    /** Recover only authenticated complete records. A process can die after a
     * record is durable but before transfer metadata is saved, so the encrypted
     * journal itself is authoritative. A torn final record was never sent. */
    fun recoverPrefix(id: String, maximumBytes: Long, onRecord: (ByteArray) -> Unit = {}): CachedPrefix {
        require(maximumBytes >= 0)
        val target = file(id)
        val key = DataInputStream(FileInputStream(target)).use { header(it, id) }
        RandomAccessFile(target, "rw").use { data ->
            data.seek(69)
            var total = 0L
            var index = 0L
            while (data.filePointer < data.length()) {
                val start = data.filePointer
                if (data.length() - start < 4) { data.setLength(start); data.fd.sync(); break }
                val count = data.readInt()
                require(count in 1..ENCRYPTED_RECORD_BYTES && count <= maximumBytes - total) { "Invalid cached source size" }
                if (data.length() - data.filePointer < 12L + count + 16) { data.setLength(start); data.fd.sync(); break }
                val nonce = ByteArray(12).also(data::readFully)
                val sealed = ByteArray(count + 16).also(data::readFully)
                val plain = crypt(Cipher.DECRYPT_MODE, key, nonce, sealed, id, index, count)
                try { onRecord(plain) } finally { plain.fill(0) }
                total += count; index++
            }
            return CachedPrefix(total, index)
        }
    }
    fun open(id: String, offset: Long = 0): InputStream {
        require(offset >= 0)
        val source = DataInputStream(FileInputStream(file(id)))
        val key = try { header(source, id) } catch (error: Throwable) { source.close(); throw error }
        var initialIndex = 0L
        var skipped = 0L
        var initial = ByteArray(0)
        var initialPosition = 0
        try {
            while (skipped < offset) {
                val count = source.readInt()
                require(count in 1..ENCRYPTED_RECORD_BYTES)
                if (skipped + count <= offset) {
                    var left = 12L + count + 16
                    while (left > 0) {
                        val step = source.skip(left)
                        if (step == 0L) { require(source.read() != -1) { "Incomplete snapshot" }; left-- } else left -= step
                    }
                } else {
                    val nonce = ByteArray(12).also(source::readFully)
                    val sealed = ByteArray(count + 16).also(source::readFully)
                    initial = crypt(Cipher.DECRYPT_MODE, key, nonce, sealed, id, initialIndex, count)
                    initialPosition = (offset - skipped).toInt()
                }
                skipped += count; initialIndex++
            }
        } catch (error: Throwable) { source.close(); initial.fill(0); throw error }
        return object : InputStream() {
            var index = initialIndex
            var current = initial
            var position = initialPosition
            var closed = false
            private fun ensureRecord(): Boolean {
                check(!closed)
                if (position < current.size) return true
                current.fill(0)
                val first = source.read()
                if (first < 0) return false
                val count = (first shl 24) or (source.readUnsignedByte() shl 16) or (source.readUnsignedByte() shl 8) or source.readUnsignedByte()
                require(count in 1..ENCRYPTED_RECORD_BYTES)
                val nonce = ByteArray(12).also(source::readFully)
                val sealed = ByteArray(count + 16).also(source::readFully)
                current = crypt(Cipher.DECRYPT_MODE, key, nonce, sealed, id, index++, count)
                position = 0
                return true
            }
            override fun read(): Int = if (ensureRecord()) current[position++].toInt() and 0xff else -1
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                require(offset >= 0 && length >= 0 && length <= buffer.size - offset)
                if (length == 0) return 0
                if (!ensureRecord()) return -1
                val count = minOf(length, current.size - position)
                current.copyInto(buffer, offset, position, position + count); position += count
                return count
            }
            override fun close() { if (!closed) { closed = true; current.fill(0); source.close() } }
        }
    }
}
