package app.quantashare.android.security

import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Version + 96-bit nonce + ciphertext/tag. Context prevents cross-record substitution. */
class VaultCipher(private val key: () -> SecretKey) {
    companion object { const val SEALED_OVERHEAD_BYTES = 29 }
    fun encrypt(plain: ByteArray, context: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        // Android Keystore requires the provider to generate IVs for randomized encryption.
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val nonce = cipher.iv.also { require(it.size == 12) }
        cipher.updateAAD(context.toByteArray(StandardCharsets.UTF_8))
        return byteArrayOf(1) + nonce + cipher.doFinal(plain)
    }
    fun decrypt(sealed: ByteArray, context: String): ByteArray {
        require(sealed.size >= SEALED_OVERHEAD_BYTES && sealed[0] == 1.toByte()) { "Invalid encrypted record" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed.copyOfRange(1, 13)))
        cipher.updateAAD(context.toByteArray(StandardCharsets.UTF_8))
        return cipher.doFinal(sealed, 13, sealed.size - 13)
    }
}
