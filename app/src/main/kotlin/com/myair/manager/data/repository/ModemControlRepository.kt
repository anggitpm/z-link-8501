package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.UbusCallSpec
import com.myair.manager.core.network.optString
import com.myair.manager.domain.model.ModemControlInfo
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class ModemControlRepository(
    private val apiService: ModemApiService,
    private val authManager: ModemAuthenticationManager
) {

    suspend fun fetchModemControlInfo(): Result<ModemControlInfo> = runCatching {
        val results = authManager.executeAuthenticated { stok ->
            apiService.callBatch(
                stok = stok,
                specs = listOf(
                    UbusCallSpec(
                        "uci",
                        "get",
                        JsonObject(
                            mapOf(
                                "config" to JsonPrimitive("zwrt_common_info"),
                                "section" to JsonPrimitive("common_config")
                            )
                        )
                    ),
                    UbusCallSpec(
                        "uci",
                        "get",
                        JsonObject(
                            mapOf(
                                "config" to JsonPrimitive("zwrt_zte_mdm"),
                                "section" to JsonPrimitive("device_info")
                            )
                        )
                    ),
                    UbusCallSpec(
                        "uci",
                        "get",
                        JsonObject(
                            mapOf(
                                "config" to JsonPrimitive("network"),
                                "section" to JsonPrimitive("lan")
                            )
                        )
                    ),
                    UbusCallSpec("zte_nwinfo_api", "nwinfo_get_netinfo"),
                    UbusCallSpec("zwrt_wlan", "report")
                ),
                zMode = "0"
            )
        }

        val common = results[0].getOrNull()?.get("values")?.jsonObject
        val devInfo = results[1].getOrNull()?.get("values")?.jsonObject
        val lan = results[2].getOrNull()?.get("values")?.jsonObject
        val net = results[3].getOrNull()
        val wlan = results[4].getOrNull()

        ModemControlInfo(
            modelName = common?.optString("model_name"),
            marketName = common?.optString("device_market_name"),
            hardwareVersion = common?.optString("hardware_version"),
            firmwareVersion = common?.optString("wa_inner_version"),
            webVersion = common?.optString("web_red_version"),
            wlanMacAddress = devInfo?.optString("wlan_mac_address"),
            lanIp = lan?.optString("ipaddr"),
            lanNetmask = lan?.optString("netmask"),
            netSelect = net?.optString("net_select"),
            netSelectMode = net?.optString("net_select_mode"),
            saBandLock = net?.optString("nr5g_sa_band_lock"),
            lteBandLock = net?.optString("lte_band_lock"),
            wifiEnabled = wlan?.optString("wifi_onoff")?.let { it == "1" },
            wifi24Ssid = wlan?.optString("main2g_ssid"),
            wifi5Ssid = wlan?.optString("main5g_ssid"),
            bandSteeringEnabled = wlan?.optString("lbd_enable")?.let { it == "1" }
        )
    }

    suspend fun restartModem(): Result<Unit> = runCatching {
        authManager.executeAuthenticated { stok ->
            apiService.callSingle(
                stok = stok,
                spec = UbusCallSpec(
                    service = "zwrt_mc.device.manager",
                    method = "device_reboot",
                    params = JsonObject(mapOf("moduleName" to JsonPrimitive("web")))
                ),
                zMode = "1"
            )
        }
        authManager.invalidateSession()
    }

    suspend fun reconnectCellularNetwork(): Result<Unit> = runCatching {
        authManager.executeAuthenticated { stok ->
            apiService.callSingle(
                stok = stok,
                spec = UbusCallSpec(
                    service = "zwrt_data",
                    method = "set_wwaniface",
                    params = JsonObject(
                        mapOf(
                            "source_module" to JsonPrimitive("web"),
                            "cid" to JsonPrimitive(1),
                            "enable" to JsonPrimitive(0)
                        )
                    )
                ),
                zMode = "1"
            )
            delay(1500)
            apiService.callSingle(
                stok = stok,
                spec = UbusCallSpec(
                    service = "zwrt_data",
                    method = "set_wwaniface",
                    params = JsonObject(
                        mapOf(
                            "source_module" to JsonPrimitive("web"),
                            "cid" to JsonPrimitive(1),
                            "enable" to JsonPrimitive(1)
                        )
                    )
                ),
                zMode = "1"
            )
        }
    }

    suspend fun setWifiEnabled(enabled: Boolean): Result<Unit> = runCatching {
        authManager.executeAuthenticated { stok ->
            apiService.callSingle(
                stok = stok,
                spec = UbusCallSpec(
                    service = "zwrt_wlan",
                    method = "set",
                    params = JsonObject(
                        mapOf(
                            "zte_mbb" to JsonObject(
                                mapOf("wifi_onoff" to JsonPrimitive(if (enabled) "1" else "0"))
                            )
                        )
                    )
                ),
                zMode = "1"
            )
        }
    }
}
