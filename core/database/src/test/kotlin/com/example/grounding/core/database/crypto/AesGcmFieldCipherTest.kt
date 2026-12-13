package com.example.grounding.core.database.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.KeyGenerator

class AesGcmFieldCipherTest {
    private val key =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cipher = AesGcmFieldCipher { key }

    @Test
    fun `encrypts and decrypts round trip with unique IV per write`() {
        val plaintext = "MORE_CONNECTED:NEEDED".toByteArray()
        val aad = "session_feedback:s-1:payload".toByteArray()

        val first = cipher.encrypt(plaintext, aad)
        val second = cipher.encrypt(plaintext, aad)

        assertFalse(first.contentEquals(second))
        assertArrayEquals(plaintext, cipher.decrypt(first, aad))
        assertArrayEquals(plaintext, cipher.decrypt(second, aad))
    }

    @Test
    fun `rejects tampered ciphertext`() {
        val plaintext = "LESS_COMFORTABLE".toByteArray()
        val aad = "session_feedback:s-1:payload".toByteArray()
        val encrypted = cipher.encrypt(plaintext, aad)

        encrypted[encrypted.lastIndex] = (encrypted[encrypted.lastIndex].toInt() xor 0xFF).toByte()

        assertThrows(FieldDecryptionException::class.java) {
            cipher.decrypt(encrypted, aad)
        }
    }

    @Test
    fun `rejects ciphertext transplanted to a different row AAD`() {
        val plaintext = "MORE_CONNECTED".toByteArray()
        val encryptedForRow1 = cipher.encrypt(plaintext, "session_feedback:s-1:payload".toByteArray())

        assertThrows(FieldDecryptionException::class.java) {
            cipher.decrypt(encryptedForRow1, "session_feedback:s-2:payload".toByteArray())
        }
    }

    @Test
    fun `rejects truncated or unsupported version payloads`() {
        val aad = "grounding_session:s-1:payload".toByteArray()

        assertThrows(FieldDecryptionException::class.java) {
            cipher.decrypt(byteArrayOf(1, 2, 3), aad)
        }

        val badVersion = ByteArray(40)
        badVersion[0] = 99
        assertThrows(FieldDecryptionException::class.java) {
            cipher.decrypt(badVersion, aad)
        }
    }
}
