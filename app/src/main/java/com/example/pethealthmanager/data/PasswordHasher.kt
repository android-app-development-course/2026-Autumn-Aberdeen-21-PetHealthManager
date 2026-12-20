package com.example.pethealthmanager.data

import android.os.Build
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2 password hashing with a random per-account salt.
 * SHA-256 is used on API 26+; older devices fall back to SHA-1 because
 * PBKDF2withHmacSHA256 was added in Android 8.0 (minSdk here is 24).
 */
class PasswordHasher {

    data class HashedPassword(
        val hash: String,
        val salt: String,
        val iterations: Int,
        val algorithm: String
    )

    private fun preferredAlgorithm(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            "PBKDF2WithHmacSHA256"
        } else {
            "PBKDF2WithHmacSHA1"
        }

    fun hash(password: String): HashedPassword {
        val algorithm = preferredAlgorithm()
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val derived = derive(password, salt, ITERATIONS, algorithm, KEY_BITS)
        return HashedPassword(
            hash = Base64.encodeToString(derived, Base64.NO_WRAP),
            salt = Base64.encodeToString(salt, Base64.NO_WRAP),
            iterations = ITERATIONS,
            algorithm = algorithm
        )
    }

    fun verify(
        password: String,
        expectedHash: String,
        salt: String,
        iterations: Int,
        algorithm: String
    ): Boolean {
        return try {
            val saltBytes = Base64.decode(salt, Base64.NO_WRAP)
            val expected = Base64.decode(expectedHash, Base64.NO_WRAP)
            val actual = derive(password, saltBytes, iterations, algorithm, expected.size * 8)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(
        password: String,
        salt: ByteArray,
        iterations: Int,
        algorithm: String,
        keyBits: Int
    ): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, keyBits)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        const val ITERATIONS = 120_000
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
    }
}
