package com.example.grounding.core.database.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Field-level authenticated encryption for sensitive Room payloads (ADR 0006,
 * docs/safety-and-privacy.md #22).
 */
interface FieldCipher {
    fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray

    fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray
}

fun interface SecretKeyProvider {
    fun getOrCreateKey(): SecretKey
}

class FieldDecryptionException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * AES-256-GCM field cipher using platform-generated random 96-bit IVs and 128-bit auth tags.
 * Wire format: `[version: 1 byte][iv: 12 bytes][ciphertext + 16-byte GCM tag]`.
 */
class AesGcmFieldCipher(
    private val keyProvider: SecretKeyProvider,
) : FieldCipher {
    override fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // Let the provider (AndroidKeyStore / JCA) generate a fresh random IV per write.
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey())
        val iv = cipher.iv
        check(iv != null && iv.size == IV_LENGTH_BYTES) {
            "Expected $IV_LENGTH_BYTES-byte GCM IV, got ${iv?.size}"
        }
        cipher.updateAAD(associatedData)
        val encrypted = cipher.doFinal(plaintext)

        val output = ByteArray(1 + IV_LENGTH_BYTES + encrypted.size)
        output[0] = FORMAT_VERSION_V1
        iv.copyInto(output, destinationOffset = 1)
        encrypted.copyInto(output, destinationOffset = 1 + IV_LENGTH_BYTES)
        return output
    }

    override fun decrypt(
        ciphertext: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        if (ciphertext.size < MIN_CIPHERTEXT_LENGTH) {
            throw FieldDecryptionException("Encrypted payload is truncated")
        }
        if (ciphertext[0] != FORMAT_VERSION_V1) {
            throw FieldDecryptionException("Unsupported cipher format version: ${ciphertext[0]}")
        }
        val iv = ciphertext.copyOfRange(1, 1 + IV_LENGTH_BYTES)
        val encrypted = ciphertext.copyOfRange(1 + IV_LENGTH_BYTES, ciphertext.size)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                keyProvider.getOrCreateKey(),
                GCMParameterSpec(TAG_LENGTH_BITS, iv),
            )
            cipher.updateAAD(associatedData)
            cipher.doFinal(encrypted)
        } catch (e: GeneralSecurityException) {
            throw FieldDecryptionException("Failed to decrypt or authenticate payload", e)
        }
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION_V1: Byte = 1
        private const val IV_LENGTH_BYTES = 12
        private const val TAG_LENGTH_BYTES = 16
        private const val TAG_LENGTH_BITS = TAG_LENGTH_BYTES * 8
        private const val MIN_CIPHERTEXT_LENGTH = 1 + IV_LENGTH_BYTES + TAG_LENGTH_BYTES
    }
}

/**
 * Hardware-backed Android Keystore key provider for AES-256-GCM field encryption (API 29+).
 */
class AndroidKeyStoreKeyProvider(
    private val alias: String = DEFAULT_KEY_ALIAS,
) : SecretKeyProvider {
    private val lock = Any()

    override fun getOrCreateKey(): SecretKey =
        synchronized(lock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
            if (existing != null) {
                return@synchronized existing.secretKey
            }
            val spec =
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(spec)
            generator.generateKey()
        }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_SIZE_BITS = 256
        const val DEFAULT_KEY_ALIAS = "com.example.grounding.db.field_key.v1"
    }
}
