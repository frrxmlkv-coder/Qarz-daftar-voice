package uz.qarzdaftar.pro.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PIN ochiq saqlanmaydi: tuz (salt) bilan PBKDF2 xeshi. */
object PinHasher {
    data class Hashed(val salt: String, val hash: String)

    fun hash(pin: String): Hashed {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return Hashed(enc(salt), enc(derive(pin, salt)))
    }

    fun verify(pin: String, salt: String, hash: String): Boolean =
        runCatching { MessageDigest.isEqual(derive(pin, dec(salt)), dec(hash)) }.getOrDefault(false)

    private fun derive(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)).encoded

    private fun enc(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun dec(s: String) = Base64.getDecoder().decode(s)
}
