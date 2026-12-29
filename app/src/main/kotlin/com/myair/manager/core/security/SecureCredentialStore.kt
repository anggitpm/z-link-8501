package com.myair.manager.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CredentialStore {
    fun saveModemIp(ip: String)
    fun getModemIp(): String?
    fun savePassword(password: String)
    fun getPassword(): String?
    fun clearPassword()
    fun setPollingIntervalSeconds(seconds: Int)
    fun getPollingIntervalSeconds(): Int
    fun setThemeModeName(modeName: String)
    fun getThemeModeName(): String
}

/**
 * Encrypts sensitive credentials at rest using an AES-256-GCM key held in AndroidKeyStore.
 * Never persists the modem administrator password in plaintext.
 */
class SecureCredentialStore(context: Context) : CredentialStore {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveModemIp(ip: String) {
        prefs.edit().putString(KEY_MODEM_IP, ip).apply()
    }

    override fun getModemIp(): String? = prefs.getString(KEY_MODEM_IP, null)

    override fun savePassword(password: String) {
        if (password.isEmpty()) {
            clearPassword()
            return
        }
        val encrypted = encryptWithKeystore(password)
        prefs.edit().putString(KEY_ENCRYPTED_PASSWORD, encrypted).apply()
    }

    override fun getPassword(): String? {
        val encoded = prefs.getString(KEY_ENCRYPTED_PASSWORD, null) ?: return null
        return runCatching { decryptWithKeystore(encoded) }.getOrNull()
    }

    override fun clearPassword() {
        prefs.edit().remove(KEY_ENCRYPTED_PASSWORD).apply()
    }

    override fun setPollingIntervalSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_POLL_INTERVAL_SEC, seconds.coerceIn(2, 60)).apply()
    }

    override fun getPollingIntervalSeconds(): Int =
        prefs.getInt(KEY_POLL_INTERVAL_SEC, DEFAULT_POLL_INTERVAL_SEC).coerceIn(2, 60)

    override fun setThemeModeName(modeName: String) {
        prefs.edit().putString(KEY_THEME_MODE, modeName).apply()
    }

    override fun getThemeModeName(): String =
        prefs.getString(KEY_THEME_MODE, "LIGHT") ?: "LIGHT"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptWithKeystore(plaintext: String): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + ciphertext.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ciphertext, 0, packed, 1 + iv.size, ciphertext.size)
        return Base64.getEncoder().encodeToString(packed)
    }

    private fun decryptWithKeystore(encoded: String): String? {
        val packed = Base64.getDecoder().decode(encoded)
        if (packed.size < 2) return null
        val ivLen = packed[0].toInt() and 0xFF
        if (packed.size <= 1 + ivLen) return null
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val ciphertext = packed.copyOfRange(1 + ivLen, packed.size)

        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "myair_manager_modem_cred_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "myair_secure_prefs"
        private const val KEY_MODEM_IP = "modem_ip"
        private const val KEY_ENCRYPTED_PASSWORD = "enc_admin_password"
        private const val KEY_POLL_INTERVAL_SEC = "poll_interval_sec"
        private const val KEY_THEME_MODE = "theme_mode"
        const val DEFAULT_POLL_INTERVAL_SEC = 2
    }
}
