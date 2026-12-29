package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemCrypto
import com.myair.manager.core.network.ModemException
import com.myair.manager.core.network.UbusCallSpec
import com.myair.manager.core.network.optInt
import com.myair.manager.core.network.optString
import com.myair.manager.domain.model.WifiBandConfig
import com.myair.manager.domain.model.WifiBandType
import com.myair.manager.domain.model.WifiManagementConfig
import com.myair.manager.domain.model.WifiSaveOutcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Base64

/**
 * Reads and applies real Wi-Fi settings on ZTE MC8501 via verified OpenWrt ubus endpoints:
 * - Read: zwrt_wlan :: iface_report, wlan_uci_get_section (radio2, radio5, zte_mbb), wlan_get_key
 * - Write: zwrt_wlan :: set (Z-Mode: "1"), encrypting passwords via AES-256-GCM(Base64(password))
 */
class WifiManagementRepository(
    private val apiService: ModemApiService,
    private val authManager: ModemAuthenticationManager
) {

    suspend fun fetchWifiConfig(): Result<WifiManagementConfig> = runCatching {
        authManager.executeAuthenticated { stok ->
            val aesKeyHex = authManager.ensureAesKeyHex(stok)
            val results = apiService.callBatch(
                stok = stok,
                specs = listOf(
                    UbusCallSpec("zwrt_wlan", "iface_report"),
                    UbusCallSpec(
                        "zwrt_wlan",
                        "wlan_uci_get_section",
                        JsonObject(mapOf("section" to JsonPrimitive("radio2")))
                    ),
                    UbusCallSpec(
                        "zwrt_wlan",
                        "wlan_uci_get_section",
                        JsonObject(mapOf("section" to JsonPrimitive("radio5")))
                    ),
                    UbusCallSpec(
                        "zwrt_wlan",
                        "wlan_uci_get_section",
                        JsonObject(mapOf("section" to JsonPrimitive("zte_mbb")))
                    ),
                    UbusCallSpec("zwrt_wlan", "wlan_get_key")
                ),
                zMode = "0"
            )

            mapToConfig(
                ifaceReport = results[0].getOrNull(),
                radio2 = results[1].getOrNull(),
                radio5 = results[2].getOrNull(),
                zteMbb = results[3].getOrNull(),
                keysReport = results[4].getOrNull(),
                aesKeyHex = aesKeyHex
            )
        }
    }

    suspend fun applyBandChanges(
        original: WifiBandConfig,
        updated: WifiBandConfig
    ): Result<WifiSaveOutcome> = runCatching {
        val apChanged = original.enabled != updated.enabled ||
            original.ssid != updated.ssid ||
            original.password != updated.password ||
            original.hidden != updated.hidden ||
            original.isolate != updated.isolate

        val radioChanged = original.channel != updated.channel ||
            original.htmode != updated.htmode ||
            original.hwmode != updated.hwmode ||
            original.txPowerPercent != updated.txPowerPercent

        if (!apChanged && !radioChanged) {
            return@runCatching WifiSaveOutcome(
                disconnectedAfterApply = false,
                message = "Tidak ada perubahan yang perlu disimpan."
            )
        }

        val payloadMap = linkedMapOf<String, kotlinx.serialization.json.JsonElement>()
        var willLikelyDisconnect = false

        val stokResult = runCatching {
            authManager.executeAuthenticated { stok ->
                if (apChanged) {
                    val apFields = linkedMapOf<String, kotlinx.serialization.json.JsonElement>()
                    apFields["disabled"] = JsonPrimitive(if (updated.enabled) "0" else "1")
                    apFields["ssid"] = JsonPrimitive(updated.ssid)
                    apFields["hidden"] = JsonPrimitive(if (updated.hidden) "1" else "0")
                    apFields["isolate"] = JsonPrimitive(if (updated.isolate) "1" else "0")

                    val encryption = updated.encryption.ifBlank { "sae-mixed" }
                    apFields["encryption"] = JsonPrimitive(encryption)
                    if (!encryption.equals("none", ignoreCase = true) && updated.password.isNotEmpty()) {
                        val aesKey = authManager.ensureAesKeyHex(stok)
                            ?: throw ModemException.InvalidResponse(
                                "Pertukaran kunci enkripsi (AES) gagal. Silakan login ulang untuk mengubah password Wi-Fi."
                            )
                        val b64Pwd = Base64.getEncoder()
                            .encodeToString(updated.password.toByteArray(Charsets.UTF_8))
                        val encryptedKey = ModemCrypto.encryptAesGcmBase64(b64Pwd, aesKey)
                        apFields["key"] = JsonPrimitive(encryptedKey)
                    }
                    payloadMap[updated.bandType.ifaceSection] = JsonObject(apFields)
                    if (original.ssid != updated.ssid ||
                        original.password != updated.password ||
                        (original.enabled && !updated.enabled)
                    ) {
                        willLikelyDisconnect = true
                    }
                }

                if (radioChanged) {
                    val radioFields = linkedMapOf<String, kotlinx.serialization.json.JsonElement>()
                    if (updated.channel != null && updated.channel != original.channel) {
                        radioFields["channel"] = JsonPrimitive(updated.channel)
                    }
                    if (updated.htmode != null && updated.htmode != original.htmode) {
                        radioFields["htmode"] = JsonPrimitive(updated.htmode)
                    }
                    if (updated.hwmode != null && updated.hwmode != original.hwmode) {
                        radioFields["hwmode"] = JsonPrimitive(updated.hwmode)
                    }
                    if (updated.txPowerPercent != null && updated.txPowerPercent != original.txPowerPercent) {
                        radioFields["txpowerpercent"] = JsonPrimitive(updated.txPowerPercent)
                    }
                    if (radioFields.isNotEmpty()) {
                        payloadMap[updated.bandType.radioSection] = JsonObject(radioFields)
                    }
                    if (original.channel != updated.channel || original.htmode != updated.htmode) {
                        willLikelyDisconnect = true
                    }
                }

                payloadMap["source_module"] = JsonPrimitive("web")

                apiService.callSingle(
                    stok = stok,
                    spec = UbusCallSpec(
                        service = "zwrt_wlan",
                        method = "set",
                        params = JsonObject(payloadMap)
                    ),
                    zMode = "1"
                )
            }
        }

        val err = stokResult.exceptionOrNull()
        if (err == null) {
            return@runCatching WifiSaveOutcome(
                disconnectedAfterApply = false,
                message = "Pengaturan Wi-Fi ${updated.bandType.label} berhasil diterapkan ke modem."
            )
        }

        // Changing SSID, password, or radio channel can tear down the Wi-Fi link before the HTTP reply completes.
        if (willLikelyDisconnect && (err is ModemException.Timeout || err is ModemException.ModemNotFound)) {
            return@runCatching WifiSaveOutcome(
                disconnectedAfterApply = true,
                message = "Perintah telah dikirim. Koneksi Wi-Fi terputus karena pengaturan berubah — silakan sambungkan ulang ke jaringan Wi-Fi ${updated.ssid}."
            )
        }

        throw err
    }

    internal fun mapToConfig(
        ifaceReport: JsonObject?,
        radio2: JsonObject?,
        radio5: JsonObject?,
        zteMbb: JsonObject?,
        keysReport: JsonObject?,
        aesKeyHex: String?
    ): WifiManagementConfig {
        val ifacesMap = mutableMapOf<String, JsonObject>()
        val ifacesArray = ifaceReport?.get("ifaces") as? JsonArray
        ifacesArray?.forEach { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@forEach
            val name = obj.optString("section_name") ?: return@forEach
            ifacesMap[name] = obj
        }

        val keyMap = mutableMapOf<String, String>()
        val keysArray = keysReport?.get("wlan_keys") as? JsonArray
        keysArray?.forEach { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@forEach
            val name = obj.optString("section_name") ?: return@forEach
            val enc = obj.optString("key_encode") ?: return@forEach
            keyMap[name] = enc
        }

        val band24 = buildBandConfig(
            bandType = WifiBandType.BAND_24G,
            iface = ifacesMap[WifiBandType.BAND_24G.ifaceSection],
            radio = radio2,
            keyEncode = keyMap[WifiBandType.BAND_24G.ifaceSection]
                ?: ifacesMap[WifiBandType.BAND_24G.ifaceSection]?.optString("key_encode"),
            aesKeyHex = aesKeyHex
        )

        val band5 = buildBandConfig(
            bandType = WifiBandType.BAND_5G,
            iface = ifacesMap[WifiBandType.BAND_5G.ifaceSection],
            radio = radio5,
            keyEncode = keyMap[WifiBandType.BAND_5G.ifaceSection]
                ?: ifacesMap[WifiBandType.BAND_5G.ifaceSection]?.optString("key_encode"),
            aesKeyHex = aesKeyHex
        )

        return WifiManagementConfig(
            band24 = band24,
            band5 = band5,
            globalWifiEnabled = zteMbb?.optString("wifi_onoff")?.let { it == "1" },
            bandSteeringEnabled = zteMbb?.optString("lbd")?.let { it == "1" },
            wifi6SwitchEnabled = zteMbb?.optString("wifi6_switch")?.let { it == "1" }
        )
    }

    private fun buildBandConfig(
        bandType: WifiBandType,
        iface: JsonObject?,
        radio: JsonObject?,
        keyEncode: String?,
        aesKeyHex: String?
    ): WifiBandConfig {
        if (iface == null && radio == null) {
            return WifiBandConfig(bandType = bandType, isAvailable = false)
        }

        val decodedPassword = decodeWifiKey(keyEncode, aesKeyHex)
        val encryption = iface?.optString("encryption") ?: "sae-mixed"
        val isOpen = encryption.equals("none", ignoreCase = true)

        return WifiBandConfig(
            bandType = bandType,
            isAvailable = true,
            enabled = iface?.optString("disabled") != "1",
            ssid = iface?.optString("ssid").orEmpty(),
            password = decodedPassword ?: "",
            passwordReadable = isOpen || decodedPassword != null || keyEncode.isNullOrBlank(),
            encryption = encryption,
            hidden = iface?.optString("hidden") == "1",
            isolate = iface?.optString("isolate") == "1",
            channel = radio?.optString("channel")?.let {
                if (it == "0") "auto" else it
            },
            htmode = radio?.optString("htmode"),
            hwmode = radio?.optString("hwmode"),
            txPowerPercent = radio?.optString("txpowerpercent"),
            country = radio?.optString("country"),
            maxAssoc = iface?.optInt("maxassoc") ?: radio?.optInt("maxassoc")
        )
    }

    private fun decodeWifiKey(keyEncode: String?, aesKeyHex: String?): String? {
        if (keyEncode.isNullOrBlank() || aesKeyHex.isNullOrBlank()) return null
        return runCatching {
            val b64 = ModemCrypto.decryptAesGcmBase64(keyEncode, aesKeyHex)
            if (b64.isBlank()) return null
            String(Base64.getDecoder().decode(b64), Charsets.UTF_8)
        }.getOrNull()
    }
}
