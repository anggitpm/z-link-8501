package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.UbusCallSpec
import com.myair.manager.core.network.optInt
import com.myair.manager.core.network.optLong
import com.myair.manager.core.network.optString
import com.myair.manager.domain.model.ConnectedDevice
import com.myair.manager.domain.model.ConnectedDevicesSummary
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class DeviceRepository(
    private val apiService: ModemApiService,
    private val authManager: ModemAuthenticationManager
) {

    suspend fun fetchConnectedDevices(): Result<ConnectedDevicesSummary> = runCatching {
        val results = authManager.executeAuthenticated { stok ->
            apiService.callBatch(
                stok = stok,
                specs = listOf(
                    UbusCallSpec("zwrt_router.api", "router_get_user_list_num"),
                    UbusCallSpec(
                        "zwrt_router.api",
                        "router_wireless_access_list",
                        JsonObject(
                            mapOf(
                                "start_id" to JsonPrimitive(1),
                                "end_id" to JsonPrimitive(64)
                            )
                        )
                    ),
                    UbusCallSpec("zwrt_router.api", "router_lan_access_list")
                ),
                zMode = "0"
            )
        }

        val countObj = results[0].getOrNull()
        val wirelessObj = results[1].getOrNull()
        val lanObj = results[2].getOrNull()

        mapToSummary(countObj, wirelessObj, lanObj)
    }

    internal fun mapToSummary(
        countObj: JsonObject?,
        wirelessObj: JsonObject?,
        lanObj: JsonObject?
    ): ConnectedDevicesSummary {
        val wirelessDevices = parseDeviceArray(
            array = wirelessObj?.get("wireless_access_list_info") as? JsonArray,
            defaultConnectionType = "Wi-Fi"
        )
        val lanDevices = parseDeviceArray(
            array = lanObj?.get("lan_access_list_info") as? JsonArray,
            defaultConnectionType = "LAN Kabel"
        )

        val merged = (wirelessDevices + lanDevices)
            .distinctBy { it.macAddress.uppercase() }
            .sortedBy { it.hostname.lowercase() }

        val total = countObj?.optInt("access_total_num") ?: merged.size
        val wireless = countObj?.optInt("wireless_num") ?: wirelessDevices.size
        val lan = countObj?.optInt("lan_num") ?: lanDevices.size
        val count24 = countObj?.optInt("total_num_24g")
            ?: wirelessDevices.count { it.connectionType.contains("2.4") }
        val count5 = countObj?.optInt("total_num_5g")
            ?: wirelessDevices.count { it.connectionType.contains("5") }
        val offline = countObj?.optInt("offline_num") ?: 0

        return ConnectedDevicesSummary(
            totalCount = total,
            wirelessCount = wireless,
            wireless24Count = count24,
            wireless5Count = count5,
            lanCount = lan,
            offlineCount = offline,
            devices = merged
        )
    }

    private fun parseDeviceArray(
        array: JsonArray?,
        defaultConnectionType: String
    ): List<ConnectedDevice> {
        if (array == null) return emptyList()
        return array.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val mac = obj.optString("mac_address")?.uppercase() ?: return@mapNotNull null
            val rawHost = obj.optString("hostname")
            val rawInterface = obj.optString("interface_type")
            val connLabel = when {
                defaultConnectionType == "LAN Kabel" -> "LAN Kabel"
                rawInterface.equals("5G", ignoreCase = true) -> "Wi-Fi 5 GHz"
                rawInterface.equals("2.4G", ignoreCase = true) || rawInterface.equals("2G", ignoreCase = true) -> "Wi-Fi 2.4 GHz"
                rawInterface.equals("6G", ignoreCase = true) -> "Wi-Fi 6 GHz"
                !rawInterface.isNullOrBlank() -> "Wi-Fi $rawInterface"
                else -> defaultConnectionType
            }

            ConnectedDevice(
                hostname = rawHost ?: "Perangkat Tidak Dikenal",
                ipAddress = obj.optString("ip_address") ?: "Tidak tersedia",
                ipv6Address = obj.optString("ipv6_address")?.takeIf { it != "::" },
                macAddress = mac,
                connectionType = connLabel,
                addressSource = obj.optString("address_source") ?: "DHCP",
                accessTime = obj.optString("access_time"),
                durationSeconds = obj.optLong("duration_time"),
                dhcpRemainSeconds = obj.optLong("dhcp_remain_time"),
                isOnline = true
            )
        }
    }
}
