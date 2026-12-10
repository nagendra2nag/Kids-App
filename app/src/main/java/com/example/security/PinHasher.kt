package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class SaltedHash(
    val hashHex: String,
    val saltHex: String
)

object PinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..8 && pin.all { it.isDigit() }
    }

    fun hashSecret(secret: String): SaltedHash {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = pbkdf2(secret.toCharArray(), salt)
        return SaltedHash(
            hashHex = hash.toHex(),
            saltHex = salt.toHex()
        )
    }

    fun verifySecret(candidate: String, expectedHashHex: String, saltHex: String): Boolean {
        if (expectedHashHex.isBlank() || saltHex.isBlank()) return false
        return try {
            val salt = saltHex.fromHex()
            val expectedHash = expectedHashHex.fromHex()
            val candidateHash = pbkdf2(candidate.toCharArray(), salt)
            MessageDigest.isEqual(candidateHash, expectedHash)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray {
        require(length % 2 == 0) { "Invalid hex length" }
        return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
