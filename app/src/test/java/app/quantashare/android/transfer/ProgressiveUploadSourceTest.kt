package app.quantashare.android.transfer

import app.quantashare.android.security.EncryptedFileCache
import app.quantashare.android.security.VaultCipher
import app.quantashare.android.util.ENCRYPTED_RECORD_BYTES
import java.io.ByteArrayInputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ProgressiveUploadSourceTest {
    private lateinit var root: java.io.File
    private lateinit var cache: EncryptedFileCache
    private val id = UUID.randomUUID().toString()
    private val record = ENCRYPTED_RECORD_BYTES

    @Before fun setup() {
        root = Files.createTempDirectory("quanta-progressive").toFile()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        cache = EncryptedFileCache(root, VaultCipher { key })
    }
    private fun bytes(size: Int) = ByteArray(size) { ((it * 13 + 17) % 251).toByte() }
    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).hex()

    @Test fun beginsSendingAfterOneBoundedRecordWithoutReadingTheWholeFileFirst() {
        val original = bytes(3 * record + 17)
        var opened = 0; var readBytes = 0
        ProgressiveUploadSource(cache, id, original.size.toLong(), {
            opened++
            object : ByteArrayInputStream(original) {
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int = super.read(bytes, offset, length).also { if (it > 0) readBytes += it }
                override fun read(): Int = super.read().also { if (it >= 0) readBytes++ }
            }
        }).use { source ->
            assertEquals(0, opened); assertEquals(0L, source.cachedBytes); assertNull(source.sha256)
            source.open(0).use { input ->
                val first = ByteArray(64 * 1024)
                assertEquals(first.size, input.read(first))
                assertArrayEquals(original.copyOf(first.size), first)
                assertEquals(record, readBytes); assertEquals(record.toLong(), source.cachedBytes)
                assertFalse(source.completed)
                val rest = input.readBytes()
                assertArrayEquals(original, first + rest)
            }
            assertTrue(source.completed); assertEquals(original.size.toLong(), source.cachedBytes); assertEquals(digest(original), source.sha256)
        }
    }

    @Test fun reconnectReplaysImmutableBytesAndDetectsAReplacedOriginalBeforeAppending() {
        var original = bytes(2 * record + 7)
        val saved = original.copyOf()
        ProgressiveUploadSource(cache, id, original.size.toLong(), { ByteArrayInputStream(original) }).use { source ->
            source.open(0).use { input -> assertEquals(11, input.read(ByteArray(11))) }
            original = original.copyOf().also { it[0] = (it[0] + 1).toByte() }
            source.open(0).use { input -> assertArrayEquals(saved.copyOf(record), input.readNBytes(record)) }
            try {
                source.open(record.toLong()).use { it.read() }
                fail("Changed source prefix must be rejected")
            } catch (failure: TransferFailure) { assertEquals("FILE_CHANGED", failure.code) }
            assertEquals(record.toLong(), source.cachedBytes); assertFalse(source.completed)
        }
    }

    @Test fun processRestartRecoversSyncedRecordsAndDropsOnlyAnIncompleteFinalRecord() {
        val original = bytes(2 * record + 53)
        ProgressiveUploadSource(cache, id, original.size.toLong(), { ByteArrayInputStream(original) }).use { source ->
            source.open(0).use { it.read(ByteArray(1)) }
        }
        val file = root.resolve("$id.qsf")
        val validLength = file.length()
        RandomAccessFile(file, "rw").use { it.seek(it.length()); it.writeInt(record); it.write(ByteArray(19)) }
        ProgressiveUploadSource(cache, id, original.size.toLong(), { ByteArrayInputStream(original) }).use { restored ->
            assertEquals(validLength, file.length()); assertEquals(record.toLong(), restored.cachedBytes)
            restored.open(record.toLong()).use { assertArrayEquals(original.copyOfRange(record, original.size), it.readBytes()) }
            assertTrue(restored.completed); assertEquals(digest(original), restored.sha256)
        }
    }

    @Test fun completedJournalResumesEvenAfterPickerPermissionOrOriginalDisappears() {
        val original = bytes(record + 23)
        ProgressiveUploadSource(cache, id, original.size.toLong(), { ByteArrayInputStream(original) }).use { source -> source.open(0).use { it.readBytes() } }
        ProgressiveUploadSource(cache, id, original.size.toLong(), { throw SecurityException("Original unavailable") }).use { restored ->
            assertTrue(restored.completed); assertEquals(digest(original), restored.sha256)
            restored.open(record.toLong()).use { assertArrayEquals(original.copyOfRange(record, original.size), it.readBytes()) }
        }
    }

    @Test fun rejectsTruncatedOversizedAndIncorrectZeroByteSourcesBeforeTheirFinalRecordIsSent() {
        for ((actual, declared) in listOf(37 to 38, 38 to 37, 1 to 0)) {
            val nextId = UUID.randomUUID().toString()
            try {
                ProgressiveUploadSource(cache, nextId, declared.toLong(), { ByteArrayInputStream(bytes(actual)) }).use { source ->
                    source.open(0).use { it.readBytes() }
                }
                fail("Changed declared size must be rejected")
            } catch (failure: TransferFailure) { assertEquals("FILE_CHANGED", failure.code) }
        }
    }

    @Test fun rejectsModifiedAuthenticatedRecordsInsteadOfTreatingThemAsACrashTail() {
        val original = bytes(2 * record)
        ProgressiveUploadSource(cache, id, original.size.toLong(), { ByteArrayInputStream(original) }).use { source -> source.open(0).use { it.read() } }
        val file = root.resolve("$id.qsf")
        RandomAccessFile(file, "rw").use { data -> data.seek(data.length() - 1); val value = data.read(); data.seek(data.length() - 1); data.write(value xor 1) }
        val length = file.length()
        try {
            ProgressiveUploadSource(cache, id, original.size.toLong(), { ByteArrayInputStream(original) }).close()
            fail("Modified encryption tag must fail authentication")
        } catch (_: java.security.GeneralSecurityException) { assertEquals(length, file.length()) }
    }
}
