package app.quantashare.android.security

import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Version + 96-bit nonce + ciphertext/tag. Context prevents cross-record substitution. */
class VaultCipher(private val key: () -> SecretKey) {
    private val random = SecureRandom()
    fun encrypt(plain: ByteArray, context: String): ByteArray {
        val nonce = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, nonce))
        cipher.updateAAD(context.toByteArray(StandardCharsets.UTF_8))
        return byteArrayOf(1) + nonce + cipher.doFinal(plain)
    }
    fun decrypt(sealed: ByteArray, context: String): ByteArray {
        require(sealed.size >= 29 && sealed[0] == 1.toByte()) { "Invalid encrypted record" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed.copyOfRange(1, 13)))
        cipher.updateAAD(context.toByteArray(StandardCharsets.UTF_8))
        return cipher.doFinal(sealed, 13, sealed.size - 13)
    }
}
