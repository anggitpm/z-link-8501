package com.myair.manager.domain.model

data class WifiOption(
    val value: String,
    val label: String
)

enum class WifiBandType(
    val label: String,
    val ifaceSection: String,
    val radioSection: String
) {
    BAND_24G("2.4 GHz", "main_2g", "radio2"),
    BAND_5G("5 GHz", "main_5g", "radio5")
}

data class WifiBandConfig(
    val bandType: WifiBandType,
    val isAvailable: Boolean = false,
    val enabled: Boolean = false,
    val ssid: String = "",
    val password: String = "",
    val passwordReadable: Boolean = true,
    val encryption: String = "sae-mixed",
    val hidden: Boolean = false,
    val isolate: Boolean = false,
    val channel: String? = null,
    val htmode: String? = null,
    val hwmode: String? = null,
    val txPowerPercent: String? = null,
    val country: String? = null,
    val maxAssoc: Int? = null
)

data class WifiManagementConfig(
    val band24: WifiBandConfig = WifiBandConfig(WifiBandType.BAND_24G),
    val band5: WifiBandConfig = WifiBandConfig(WifiBandType.BAND_5G),
    val globalWifiEnabled: Boolean? = null,
    val bandSteeringEnabled: Boolean? = null,
    val wifi6SwitchEnabled: Boolean? = null
)

data class WifiSaveOutcome(
    val disconnectedAfterApply: Boolean,
    val message: String
)

object WifiOptions {

    val CHANNELS_24G: List<WifiOption> = listOf(WifiOption("auto", "Auto")) +
        (1..13).map { WifiOption(it.toString(), "Ch $it") }

    val CHANNELS_5G: List<WifiOption> = listOf(WifiOption("auto", "Auto")) +
        listOf(36, 40, 44, 48, 52, 56, 60, 64, 149, 153, 157, 161, 165)
            .map { WifiOption(it.toString(), "Ch $it") }

    // Verified directly from ZTE MC8501 config.js (NETWORK_MODES & NETWORK_MODES_BAND)
    val MODES_24G: List<WifiOption> = listOf(
        WifiOption("11ng", "802.11 b/g/n"),
        WifiOption("11axg", "802.11 b/g/n/ax (Wi-Fi 6)")
    )

    val MODES_5G: List<WifiOption> = listOf(
        WifiOption("11a", "802.11 a"),
        WifiOption("11n", "802.11 n"),
        WifiOption("11na", "802.11 a/n"),
        WifiOption("11ac", "802.11 a/n/ac (Wi-Fi 5)"),
        WifiOption("11axa", "802.11 a/n/ac/ax (Wi-Fi 6)")
    )

    // Verified directly from ZTE MC8501 service_rpc.js (Br / Qr)
    val TX_POWER_OPTIONS: List<WifiOption> = listOf(
        WifiOption("100", "Tinggi (100%)"),
        WifiOption("80", "Sedang (80%)"),
        WifiOption("40", "Rendah (40%)")
    )

    /**
     * Derives safe OpenWrt htmode options matching the modem's actual reported prefix
     * so we never send an unsupported bandwidth string to firmware.
     */
    fun bandwidthOptionsFor(bandType: WifiBandType, currentHtmode: String?, currentHwmode: String?): List<WifiOption> {
        val current = currentHtmode?.trim().orEmpty()
        if (current.isEmpty()) return emptyList()

        val upper = current.uppercase()
        val isAx = upper.startsWith("HE") || currentHwmode?.contains("ax", ignoreCase = true) == true
        val isAc = upper.startsWith("VHT") || currentHwmode?.equals("11ac", ignoreCase = true) == true
        val isNumericOnly = current.all { it.isDigit() }

        val options = when {
            bandType == WifiBandType.BAND_24G -> when {
                isNumericOnly -> listOf(WifiOption("20", "20 MHz"), WifiOption("40", "40 MHz"))
                isAx -> listOf(WifiOption("HE20", "20 MHz"), WifiOption("HE40", "40 MHz"))
                else -> listOf(WifiOption("HT20", "20 MHz"), WifiOption("HT40", "40 MHz"))
            }
            else -> when {
                isNumericOnly -> listOf(
                    WifiOption("20", "20 MHz"),
                    WifiOption("40", "40 MHz"),
                    WifiOption("80", "80 MHz"),
                    WifiOption("160", "160 MHz")
                )
                isAx -> listOf(
                    WifiOption("HE20", "20 MHz"),
                    WifiOption("HE40", "40 MHz"),
                    WifiOption("HE80", "80 MHz"),
                    WifiOption("HE160", "160 MHz")
                )
                isAc -> listOf(
                    WifiOption("VHT20", "20 MHz"),
                    WifiOption("VHT40", "40 MHz"),
                    WifiOption("VHT80", "80 MHz"),
                    WifiOption("VHT160", "160 MHz")
                )
                else -> listOf(
                    WifiOption("HT20", "20 MHz"),
                    WifiOption("HT40", "40 MHz")
                )
            }
        }

        return if (options.any { it.value.equals(current, ignoreCase = true) }) {
            options
        } else {
            options + WifiOption(current, current)
        }
    }

    fun modeOptionsFor(bandType: WifiBandType): List<WifiOption> =
        if (bandType == WifiBandType.BAND_24G) MODES_24G else MODES_5G

    fun channelOptionsFor(bandType: WifiBandType, currentChannel: String?): List<WifiOption> {
        val base = if (bandType == WifiBandType.BAND_24G) CHANNELS_24G else CHANNELS_5G
        val cur = currentChannel?.trim().orEmpty()
        if (cur.isEmpty() || cur.equals("auto", ignoreCase = true) || cur == "0") return base
        return if (base.any { it.value == cur }) base else base + WifiOption(cur, "Ch $cur")
    }

    fun formatAuthMode(encryption: String): String = when (encryption.lowercase()) {
        "none", "" -> "Terbuka (Tanpa Password)"
        "psk2+ccmp", "psk2" -> "WPA2 Personal"
        "psk-mixed+tkip+ccmp", "psk-mixed" -> "WPA/WPA2 Personal"
        "sae" -> "WPA3 Personal (SAE)"
        "sae-mixed" -> "WPA2/WPA3 Personal"
        else -> encryption
    }
}
