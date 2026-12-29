package com.myair.manager.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class ModemCryptoTest {

    @Test
    fun sha256Upper_producesUppercaseHex() {
        val actual = ModemCrypto.sha256Upper("abc")
        assertEquals(
            "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD",
            actual
        )
    }

    @Test
    fun computeLoginPasswordHash_matchesDoubleSha256WithSalt() {
        val raw = "admin123"
        val salt = "DFE0BBB1EA471824"
        val expected = ModemCrypto.sha256Upper(ModemCrypto.sha256Upper(raw) + salt)
        assertEquals(expected, ModemCrypto.computeLoginPasswordHash(raw, salt))
    }

    @Test
    fun decryptAesGcmBase64_decryptsIvTagCiphertextLayout() {
        val aesKeyHex = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        val keyBytes = ByteArray(32) { i -> aesKeyHex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        val iv = ByteArray(12) { (it + 1).toByte() }
        val plaintext = "451234567890123"

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val out = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ciphertext = out.copyOfRange(0, out.size - 16)
        val tag = out.copyOfRange(out.size - 16, out.size)

        val wireBytes = iv + tag + ciphertext
        val wireB64 = Base64.getEncoder().encodeToString(wireBytes)

        assertEquals(plaintext, ModemCrypto.decryptAesGcmBase64(wireB64, aesKeyHex))
        val reEncrypted = ModemCrypto.encryptAesGcmBase64(plaintext, aesKeyHex)
        assertEquals(plaintext, ModemCrypto.decryptAesGcmBase64(reEncrypted, aesKeyHex))
    }

    @Test
    fun decodeUtf16BeHex_decodesMyRepublicSpn() {
        val decoded = ModemCrypto.decodeUtf16BeHex("004D007900520065007000750062006C00690063")
        assertEquals("MyRepublic", decoded)
    }

    @Test
    fun connectionManager_allowsPrivateIpsAndRejectsPublicIps() {
        assertEquals("http://192.168.0.1", ModemConnectionManager.normalizeAndValidateBaseUrl("192.168.0.1"))
        assertEquals("http://192.168.0.1", ModemConnectionManager.normalizeAndValidateBaseUrl("http://192.168.0.1/"))
        assertEquals("http://10.0.0.1:8080", ModemConnectionManager.normalizeAndValidateBaseUrl("10.0.0.1:8080"))
        assertThrows(ModemException.InvalidModemIp::class.java) {
            ModemConnectionManager.normalizeAndValidateBaseUrl("8.8.8.8")
        }
        assertThrows(ModemException.InvalidModemIp::class.java) {
            ModemConnectionManager.normalizeAndValidateBaseUrl("not-an-ip")
        }
    }
}
