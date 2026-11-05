package app.quantashare.android.security

import java.io.File
import java.nio.file.Files
import java.util.UUID
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class VaultCipherTest {
    private fun cipher(): VaultCipher {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return VaultCipher { key }
    }
    @Test fun encryptsWithFreshNoncesAndBindsContext() {
        val cipher = cipher(); val plain = "private upload capability".toByteArray()
        val first = cipher.encrypt(plain, "a"); val second = cipher.encrypt(plain, "a")
        assertFalse(first.contentEquals(second)); assertFalse(first.toString(Charsets.UTF_8).contains("private upload"))
        assertArrayEquals(plain, cipher.decrypt(first, "a"))
        assertThrows(Exception::class.java) { cipher.decrypt(first, "b") }
    }
    @Test fun rejectsModificationWrongKeyAndTruncation() {
        val cipher = cipher(); val sealed = cipher.encrypt(ByteArray(128) { it.toByte() }, "record")
        val corrupt = sealed.clone().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        assertThrows(Exception::class.java) { cipher.decrypt(corrupt, "record") }
        assertThrows(Exception::class.java) { cipher().decrypt(sealed, "record") }
        assertThrows(Exception::class.java) { cipher.decrypt(sealed.copyOf(15), "record") }
    }
    @Test fun encryptedSnapshotStreamsWithoutPlaintextAndRejectsCrossFileSubstitution() {
        val root = Files.createTempDirectory("quanta-test").toFile()
        val cache = EncryptedFileCache(root, cipher()); val id = UUID.randomUUID().toString()
        val bytes = ByteArray(2 * 1024 * 1024 + 31) { (it % 251).toByte() }
        cache.create(id); cache.append(id, bytes, 0)
        assertArrayEquals(bytes, cache.open(id).use { it.readBytes() })
        assertFalse(File(root, "$id.qsf").readBytes().contentEquals(bytes))
        val other = UUID.randomUUID().toString(); File(root, "$id.qsf").copyTo(File(root, "$other.qsf"))
        assertThrows(Exception::class.java) { cache.open(other).use { it.readBytes() } }
    }
    @Test fun removesAnUncommittedCrashTailBeforeResuming() {
        val root = Files.createTempDirectory("quanta-test").toFile()
        val cache = EncryptedFileCache(root, cipher()); val id = UUID.randomUUID().toString()
        val first = ByteArray(1024 * 1024) { 7 }; val tail = ByteArray(320) { 9 }
        cache.create(id); cache.append(id, first, 0); cache.append(id, tail, 1)
        assertEquals(1L, cache.truncate(id, first.size.toLong()))
        cache.append(id, tail, 1)
        assertArrayEquals(first + tail, cache.open(id).use { it.readBytes() })
    }
    @Test fun detectsSnapshotTamperingAndRejectsUnsafeFilesystemIds() {
        val root = Files.createTempDirectory("quanta-test").toFile()
        val cache = EncryptedFileCache(root, cipher()); val id = UUID.randomUUID().toString()
        cache.create(id); cache.append(id, byteArrayOf(1, 2, 3), 0)
        val file = File(root, "$id.qsf"); val bytes = file.readBytes().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }; file.writeBytes(bytes)
        assertThrows(Exception::class.java) { cache.open(id).use { it.readBytes() } }
        assertThrows(Exception::class.java) { cache.create("../../escape") }
    }
    @Test fun opensAuthenticatedDataAtLargeAndUnalignedOffsets() {
        val root = Files.createTempDirectory("quanta-seek").toFile()
        val cache = EncryptedFileCache(root, cipher()); val id = UUID.randomUUID().toString()
        val bytes = ByteArray(3 * 1024 * 1024 + 17) { (it % 199).toByte() }
        cache.create(id); cache.append(id, bytes, 0)
        for (offset in listOf(0, 7, 1024 * 1024, 2 * 1024 * 1024 + 31, bytes.size)) {
            assertArrayEquals(bytes.copyOfRange(offset, bytes.size), cache.open(id, offset.toLong()).use { it.readBytes() })
        }
        assertThrows(Exception::class.java) { cache.open(id, bytes.size.toLong() + 1).use { it.readBytes() } }
    }
}
