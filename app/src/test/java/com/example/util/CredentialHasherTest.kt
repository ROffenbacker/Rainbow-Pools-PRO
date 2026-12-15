package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialHasherTest {

    @Test
    fun `hashPin generates valid PBKDF2 string with unique salt`() {
        val pin = "9142"
        val hash1 = CredentialHasher.hashPin(pin)
        val hash2 = CredentialHasher.hashPin(pin)

        assertTrue("Hash must start with \$pbkdf2\$10000\$", hash1.startsWith("\$pbkdf2\$10000\$"))
        assertTrue("Hash must be recognized by isHashed", CredentialHasher.isHashed(hash1))
        assertNotEquals("Each hash must have a unique random salt", hash1, hash2)
    }

    @Test
    fun `hashPin is idempotent on already hashed strings`() {
        val pin = "1234"
        val hash = CredentialHasher.hashPin(pin)
        val rehash = CredentialHasher.hashPin(hash)
        assertEquals("Already hashed strings should be returned unchanged", hash, rehash)
    }

    @Test
    fun `verifyPin correctly verifies valid and invalid candidates against hash`() {
        val pin = "5678"
        val hash = CredentialHasher.hashPin(pin)

        assertTrue("Correct PIN must verify successfully", CredentialHasher.verifyPin("5678", hash))
        assertTrue("Whitespace-trimmed candidate must verify", CredentialHasher.verifyPin(" 5678 ", hash))
        assertFalse("Wrong PIN must be rejected", CredentialHasher.verifyPin("0000", hash))
        assertFalse("Empty candidate must be rejected", CredentialHasher.verifyPin("", hash))
    }

    @Test
    fun `verifyPin verifies legacy plaintext credentials seamlessly`() {
        val legacyPlaintext = "1234"
        assertFalse("Legacy PIN should not be recognized as hashed", CredentialHasher.isHashed(legacyPlaintext))
        assertTrue("Legacy plaintext PIN must verify successfully", CredentialHasher.verifyPin("1234", legacyPlaintext))
        assertFalse("Incorrect candidate against legacy PIN must fail", CredentialHasher.verifyPin("9999", legacyPlaintext))
    }

    @Test
    fun `constantTimeEquals safely checks equality`() {
        assertTrue(CredentialHasher.constantTimeEquals("admin_secret", "admin_secret"))
        assertFalse(CredentialHasher.constantTimeEquals("admin_secret", "wrong_secret"))
        assertFalse(CredentialHasher.constantTimeEquals("short", "longer_secret"))
    }
}
