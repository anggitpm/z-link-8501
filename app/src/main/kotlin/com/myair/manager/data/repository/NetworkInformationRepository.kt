package com.myair.manager.data.repository

import com.myair.manager.core.network.DashboardRawBatch
import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.network.ModemCrypto
import com.myair.manager.core.network.optDouble
import com.myair.manager.core.network.optInt
import com.myair.manager.core.network.optLong
import com.myair.manager.core.network.optString
import com.myair.manager.data.local.SignalHistoryDao
import com.myair.manager.data.local.SignalHistoryEntity
import com.myair.manager.domain.model.DashboardSnapshot
import com.myair.manager.domain.model.PreLoginModemPreview
import com.myair.manager.domain.model.SignalQuality
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject

class NetworkInformationRepository(
    private val apiService: ModemApiService,
    private val authManager: ModemAuthenticationManager,
    private val connectionManager: ModemConnectionManager,
    private val historyDao: SignalHistoryDao? = null
) {

    suspend fun fetchPreLoginPreview(): Result<PreLoginModemPreview> = runCatching {
        val (statusObj, netObj) = apiService.fetchPublicStatusSummary()
        val rawType = netObj?.optString("network_type")
        val operator = netObj?.optString("network_provider_fullname")
            ?: netObj?.optString("network_provider")
        val rsrp = extractPrimaryRsrp(netObj, rawType)
        PreLoginModemPreview(
            reachabilityOk = statusObj != null || netObj != null,
            wanStatus = statusObj?.optString("current_wan_status"),
            networkType = formatNetworkType(rawType),
            operatorName = operator,
            signalBars = netObj?.optInt("signalbar"),
            activeBand = netObj?.optString("nr5g_action_band") ?: netObj?.optString("wan_active_band"),
            rsrpDbm = rsrp
        )
    }

    suspend fun fetchDashboardSnapshot(): Result<DashboardSnapshot> = runCatching {
        coroutineScope {
            val modemHost = connectionManager.currentHostDisplay().substringBefore(':')
            val gatewayLatencyDeferred = async {
                apiService.measureTcpLatencyMs(modemHost, 80, timeoutMs = 1200)
            }
            val internetLatencyDeferred = async {
                apiService.measureTcpLatencyMs("1.1.1.1", 53, timeoutMs = 1500)
            }

            val rawBatch = authManager.executeAuthenticated { stok ->
                apiService.fetchDashboardBatch(stok)
            }

            val snapshot = mapToSnapshot(
                batch = rawBatch,
                gatewayLatencyMs = gatewayLatencyDeferred.await(),
                internetLatencyMs = internetLatencyDeferred.await()
            )
            historyDao?.insert(
                SignalHistoryEntity(
                    timestampMillis = snapshot.updatedAtMillis,
                    rsrpDbm = snapshot.rsrpDbm,
                    rsrqDb = snapshot.rsrqDb,
                    sinrDb = snapshot.sinrDb,
                    rssiDbm = rawBatch.netInfo?.optInt("nr5g_rssi")?.takeIf { it != 0 }
                        ?: rawBatch.netInfo?.optInt("lte_rssi")?.takeIf { it != 0 },
                    pingMs = snapshot.internetLatencyMs,
                    isConnected = snapshot.isConnected,
                    networkType = snapshot.networkTypeLabel,
                    band = snapshot.activeBand
                )
            )
            snapshot
        }
    }

    internal fun mapToSnapshot(
        batch: DashboardRawBatch,
        gatewayLatencyMs: Long?,
        internetLatencyMs: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): DashboardSnapshot {
        val router = batch.routerStatus
        val stats = batch.wwanStats
        val net = batch.netInfo
        val sim = batch.simInfo
        val users = batch.userListNum
        val iface = batch.wwanIface
        val wlan = batch.wlanReport
        val lan = batch.lanConfig
        val common = batch.commonConfig

        val rawConnStatus = iface?.optString("connect_status")
            ?: router?.optString("current_wan_status")
        val isConnected = rawConnStatus in CONNECTED_STATUSES

        val rawNetType = net?.optString("network_type")
        val networkTypeLabel = formatNetworkType(rawNetType)

        val decodedSpn = sim?.optString("spn_name_data")
            ?.let { ModemCrypto.decodeUtf16BeHex(it) }
            ?.ifBlank { null }
        val operatorName = net?.optString("network_provider_fullname")
            ?: net?.optString("network_provider")
            ?: decodedSpn

        val rxSpeedBytes = stats?.optLong("real_rx_speed")
        val txSpeedBytes = stats?.optLong("real_tx_speed")

        val is5g = is5gType(rawNetType)
        val rsrp = extractPrimaryRsrp(net, rawNetType)
        val rsrq = if (is5g) {
            net?.optInt("nr5g_rsrq")?.takeIf { it != 0 } ?: net?.optInt("lte_rsrq")?.takeIf { it != 0 }
        } else {
            net?.optInt("lte_rsrq")?.takeIf { it != 0 }
        }
        val sinr = if (is5g) {
            net?.optDouble("nr5g_snr") ?: net?.optDouble("lte_snr")
        } else {
            net?.optDouble("lte_snr")
        }

        val activeBand = if (is5g) {
            net?.optString("nr5g_action_band") ?: net?.optString("wan_active_band")
        } else {
            net?.optString("wan_active_band")
        }
        val bandwidth = if (is5g) {
            net?.optString("nr5g_bandwidth") ?: net?.optString("bandwidth")
        } else {
            net?.optString("bandwidth")
        }

        val wanIpv4 = iface?.optString("ipv4_address")
            ?: router?.optString("mwan_wanlan1_wan_ipaddr")
        val wanIpv6 = iface?.optString("ipv6_address")?.takeIf { it != "::" }
            ?: router?.optString("mwan_wanlan1_ipv6_wan_ipaddr")?.takeIf { it != "::" }

        return DashboardSnapshot(
            isConnected = isConnected,
            rawConnectionStatus = rawConnStatus,
            networkTypeLabel = networkTypeLabel,
            rawNetworkType = rawNetType,
            operatorName = operatorName,
            downloadSpeedBps = rxSpeedBytes?.times(8L),
            uploadSpeedBps = txSpeedBytes?.times(8L),
            gatewayLatencyMs = gatewayLatencyMs,
            internetLatencyMs = internetLatencyMs,
            modemIp = lan?.optString("ipaddr") ?: connectionManager.currentHostDisplay(),
            wanIpV4 = wanIpv4,
            wanIpV6 = wanIpv6,
            wanGateway = iface?.optString("ipv4_gateway")
                ?: router?.optString("mwan_wanlan1_wan_gateway"),
            dnsPrimary = iface?.optString("ipv4_dns_prefer")
                ?: router?.optString("mwan_wanlan1_prefer_dns_auto"),
            dnsSecondary = iface?.optString("ipv4_dns_standby")
                ?: router?.optString("mwan_wanlan1_standby_dns_auto"),
            connectionDurationSeconds = stats?.optLong("real_time"),
            connectedDevicesCount = users?.optInt("access_total_num"),
            wirelessDevicesCount = users?.optInt("wireless_num"),
            lanDevicesCount = users?.optInt("lan_num"),
            dailyRxBytes = stats?.optLong("day_rx_bytes"),
            dailyTxBytes = stats?.optLong("day_tx_bytes"),
            monthlyRxBytes = stats?.optLong("month_rx_bytes"),
            monthlyTxBytes = stats?.optLong("month_tx_bytes"),
            signalBars = net?.optInt("signalbar"),
            activeBand = activeBand,
            bandwidthMhz = bandwidth,
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = sinr,
            signalQuality = SignalQuality.fromRsrp(rsrp),
            wifiEnabled = wlan?.optString("wifi_onoff")?.let { it == "1" },
            wifi24Ssid = wlan?.optString("main2g_ssid"),
            wifi5Ssid = wlan?.optString("main5g_ssid"),
            deviceModel = common?.optString("device_market_name")
                ?: common?.optString("model_name"),
            firmwareVersion = common?.optString("wa_inner_version")
                ?: common?.optString("web_red_version"),
            updatedAtMillis = nowMillis
        )
    }

    private fun extractPrimaryRsrp(net: JsonObject?, rawType: String?): Int? {
        if (net == null) return null
        val nrRsrp = net.optInt("nr5g_rsrp")?.takeIf { it < 0 }
        val lteRsrp = net.optInt("lte_rsrp")?.takeIf { it < 0 }
        return if (is5gType(rawType)) {
            nrRsrp ?: lteRsrp
        } else {
            lteRsrp ?: nrRsrp
        }
    }

    private fun is5gType(rawType: String?): Boolean {
        val upper = rawType?.uppercase().orEmpty()
        return upper.contains("5G") || upper == "SA" || upper == "NSA" || upper.contains("ENDC")
    }

    private fun formatNetworkType(rawType: String?): String? {
        val raw = rawType?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (raw.uppercase()) {
            "SA", "NR5G-SA" -> "5G SA"
            "NSA", "NR5G-NSA", "ENDC", "EN-DC", "5G" -> "5G NSA"
            "LTE", "LTE_CA", "4G" -> "4G LTE"
            "NO_SERVICE", "NO SERVICE" -> "Tidak ada layanan"
            "LIMITED_SERVICE", "LIMITED SERVICE" -> "Layanan terbatas"
            else -> raw
        }
    }

    companion object {
        private val CONNECTED_STATUSES = setOf(
            "ipv4_connected",
            "ipv6_connected",
            "ipv4_ipv6_connected"
        )
    }
}
