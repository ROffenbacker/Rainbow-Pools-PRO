package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Enterprise cryptographic credential hasher for technician and administrator PINs.
 *
 * Implements PBKDF2WithHmacSHA256 with 10,000 iterations and a 16-byte CSPRNG salt.
 * Supports zero-downtime backward-compatible legacy plaintext PIN verification and
 * seamless in-place credential upgrades.
 *
 * Format: `$pbkdf2$10000$<saltHex>$<hashHex>`
 */
object CredentialHasher {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val DEFAULT_ITERATIONS = 10_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH_BYTES = 16
    private const val HASH_PREFIX = "\$pbkdf2\$"

    private val secureRandom = SecureRandom()

    /**
     * Hashes a raw PIN using PBKDF2WithHmacSHA256 with a unique 16-byte random salt.
     * If [rawPin] is already a PBKDF2 hash, it is returned unchanged.
     */
    fun hashPin(rawPin: String, iterations: Int = DEFAULT_ITERATIONS): String {
        val trimmed = rawPin.trim()
        if (isHashed(trimmed)) return trimmed
        if (trimmed.isEmpty()) return ""

        val salt = ByteArray(SALT_LENGTH_BYTES)
        secureRandom.nextBytes(salt)

        val spec = PBEKeySpec(trimmed.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        val hash = factory.generateSecret(spec).encoded

        val saltHex = bytesToHex(salt)
        val hashHex = bytesToHex(hash)
        return "$HASH_PREFIX$iterations\$$saltHex\$$hashHex"
    }

    /**
     * Verifies a candidate PIN against a stored credential.
     *
     * Handles both modern PBKDF2 hashes and legacy unmigrated plaintext PINs (e.g. "1234")
     * using constant-time equality to prevent timing attacks.
     */
    fun verifyPin(candidatePin: String, storedHashOrPlaintext: String): Boolean {
        val candidate = candidatePin.trim()
        val stored = storedHashOrPlaintext.trim()
        if (candidate.isEmpty() || stored.isEmpty()) return false

        return if (isHashed(stored)) {
            verifyPbkdf2(candidate, stored)
        } else {
            // Legacy plaintext fallback with constant-time equality
            constantTimeEquals(candidate, stored)
        }
    }

    /**
     * Returns true if [credential] is formatted as a PBKDF2 hash.
     */
    fun isHashed(credential: String): Boolean {
        return credential.startsWith(HASH_PREFIX)
    }

    private fun verifyPbkdf2(candidatePin: String, pbkdf2String: String): Boolean {
        return try {
            val parts = pbkdf2String.removePrefix(HASH_PREFIX).split('$')
            if (parts.size != 3) return false

            val iterations = parts[0].toIntOrNull() ?: return false
            if (iterations < 1000 || iterations > 100_000) return false

            val salt = hexToBytes(parts[1]) ?: return false
            val expectedHash = hexToBytes(parts[2]) ?: return false

            val spec = PBEKeySpec(candidatePin.toCharArray(), salt, iterations, expectedHash.size * 8)
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            val computedHash = factory.generateSecret(spec).encoded

            MessageDigest.isEqual(computedHash, expectedHash)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Constant-time string equality check to prevent side-channel timing leaks.
     */
    fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(Charsets.UTF_8)
        val bBytes = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(aBytes, bBytes)
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        val bytes = ByteArray(hex.length / 2)
        for (i in bytes.indices) {
            val idx = i * 2
            val byteVal = hex.substring(idx, idx + 2).toIntOrNull(16) ?: return null
            bytes[i] = byteVal.toByte()
        }
        return bytes
    }
}
