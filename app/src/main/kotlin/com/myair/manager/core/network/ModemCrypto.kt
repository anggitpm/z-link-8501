package com.myair.manager.core.network

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Implements the exact cryptographic primitives used by the ZTE MC8501 OpenWrt web UI
 * (verified from util.js and service_rpc.js):
 * - Uppercase SHA-256 hex for login challenge-response (paswordAlgorithmsCookie)
 * - RSA/ECB/PKCS1Padding for encrypting the 256-bit AES session key (web_http_enstr_set)
 * - AES-256-GCM decryption for encrypted fields (12-byte IV + 16-byte tag + ciphertext)
 */
object ModemCrypto {

    private val secureRandom = SecureRandom()

    fun sha256Upper(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02X".format(it) }
    }

    fun computeLoginPasswordHash(rawPassword: String, salt: String): String {
        val firstPass = sha256Upper(rawPassword)
        return sha256Upper(firstPass + salt)
    }

    fun generateAesKeyHex(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun encryptAesKeyWithRsaPem(aesKeyHex: String, publicKeyPem: String): String {
        val cleanedPem = publicKeyPem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\\s".toRegex(), "")
        val derBytes = Base64.getDecoder().decode(cleanedPem)
        val publicKey = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(derBytes))

        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        val encrypted = cipher.doFinal(aesKeyHex.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted)
    }

    /**
     * Encrypts plaintext using AES-256-GCM matching ZTE MC8501 service_rpc.js p(e):
     * wire format = Base64([12-byte IV][16-byte GCM tag][ciphertext]).
     */
    fun encryptAesGcmBase64(plaintext: String, aesKeyHex: String): String {
        require(aesKeyHex.length == 64) { "Invalid AES-256 key hex length" }
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val keySpec = SecretKeySpec(hexToBytes(aesKeyHex), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        val output = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        // JCA returns [ciphertext][16-byte tag]; reorder to [IV][tag][ciphertext]
        val ciphertext = output.copyOfRange(0, output.size - 16)
        val tag = output.copyOfRange(output.size - 16, output.size)
        val packed = ByteArray(iv.size + tag.size + ciphertext.size)
        System.arraycopy(iv, 0, packed, 0, iv.size)
        System.arraycopy(tag, 0, packed, iv.size, tag.size)
        System.arraycopy(ciphertext, 0, packed, iv.size + tag.size, ciphertext.size)
        return Base64.getEncoder().encodeToString(packed)
    }

    fun decryptAesGcmBase64(encryptedBase64: String, aesKeyHex: String): String {
        if (encryptedBase64.isBlank() || aesKeyHex.length != 64) return ""
        val raw = Base64.getDecoder().decode(encryptedBase64)
        // Layout from service_rpc.js: [12-byte IV][16-byte GCM tag][ciphertext]
        if (raw.size <= 28) return ""

        val iv = raw.copyOfRange(0, 12)
        val tag = raw.copyOfRange(12, 28)
        val ciphertext = raw.copyOfRange(28, raw.size)

        // JCA AES/GCM expects ciphertext followed by the 16-byte authentication tag.
        val combined = ByteArray(ciphertext.size + tag.size)
        System.arraycopy(ciphertext, 0, combined, 0, ciphertext.size)
        System.arraycopy(tag, 0, combined, ciphertext.size, tag.size)

        val keySpec = SecretKeySpec(hexToBytes(aesKeyHex), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(combined), Charsets.UTF_8)
    }

    fun decodeUtf16BeHex(hex: String): String {
        val clean = hex.trim()
        if (clean.isEmpty() || clean.length % 4 != 0) return ""
        return runCatching {
            val bytes = hexToBytes(clean)
            String(bytes, Charsets.UTF_16BE).trimEnd('\u0000')
        }.getOrDefault("")
    }

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length
        require(len % 2 == 0) { "Invalid hex length" }
        return ByteArray(len / 2) { index ->
            val hi = hex[index * 2].digitToInt(16)
            val lo = hex[index * 2 + 1].digitToInt(16)
            ((hi shl 4) or lo).toByte()
        }
    }
}
