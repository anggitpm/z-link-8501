package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.UbusCallSpec
import com.myair.manager.core.network.optDouble
import com.myair.manager.core.network.optInt
import com.myair.manager.core.network.optString
import com.myair.manager.data.local.SignalHistoryDao
import com.myair.manager.data.local.SignalHistoryEntity
import com.myair.manager.domain.model.HistoryRange
import com.myair.manager.domain.model.RadioCellMetrics
import com.myair.manager.domain.model.SignalQuality
import com.myair.manager.domain.model.SignalSnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject

class SignalMonitoringRepository(
    private val apiService: ModemApiService,
    private val authManager: ModemAuthenticationManager,
    private val historyDao: SignalHistoryDao? = null
) {

    private var lastPruneMillis = 0L

    suspend fun measureCloudflarePingMs(): Long? =
        apiService.measureTcpLatencyMs("1.1.1.1", 53, timeoutMs = 1200)

    suspend fun fetchAndRecordSignal(): Result<SignalSnapshot> = runCatching {
        coroutineScope {
            val pingDeferred = async {
                apiService.measureTcpLatencyMs("1.1.1.1", 53, timeoutMs = 1200)
            }

            val results = authManager.executeAuthenticated { stok ->
                apiService.callBatch(
                    stok = stok,
                    specs = listOf(
                        UbusCallSpec("zte_nwinfo_api", "nwinfo_get_netinfo"),
                        UbusCallSpec("zwrt_router.api", "router_get_status_no_auth")
                    ),
                    zMode = "0"
                )
            }

            val netObj = results[0].getOrThrow()
            val statusObj = results[1].getOrNull()
            val pingMs = pingDeferred.await()

            val snapshot = mapToSignalSnapshot(
                netObj = netObj,
                statusObj = statusObj,
                pingMs = pingMs
            )

            historyDao?.let { dao ->
                dao.insert(
                    SignalHistoryEntity(
                        timestampMillis = snapshot.timestampMillis,
                        rsrpDbm = snapshot.primaryRsrpDbm,
                        rsrqDb = snapshot.primaryRsrqDb,
                        sinrDb = snapshot.primarySinrDb,
                        rssiDbm = snapshot.primaryRssiDbm,
                        pingMs = snapshot.pingMs,
                        isConnected = snapshot.isConnected,
                        networkType = snapshot.networkTypeLabel,
                        band = snapshot.activeBand
                    )
                )
                val now = snapshot.timestampMillis
                if (now - lastPruneMillis > PRUNE_INTERVAL_MS) {
                    lastPruneMillis = now
                    dao.deleteOlderThan(now - RETENTION_MS)
                }
            }

            snapshot
        }
    }

    fun observeHistory(range: HistoryRange): Flow<List<SignalHistoryEntity>>? {
        val dao = historyDao ?: return null
        val since = System.currentTimeMillis() - range.durationMillis
        return dao.observeSince(since).map { rows -> downsample(rows, MAX_CHART_POINTS) }
    }

    suspend fun clearHistory() {
        historyDao?.clearAll()
    }

    internal fun mapToSignalSnapshot(
        netObj: JsonObject,
        statusObj: JsonObject?,
        pingMs: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): SignalSnapshot {
        val rawType = netObj.optString("network_type")
        val upperType = rawType?.uppercase().orEmpty()
        val is5g = upperType.contains("5G") || upperType == "SA" || upperType == "NSA" || upperType.contains("ENDC")

        val nrRsrp = netObj.optInt("nr5g_rsrp")?.takeIf { it != 0 }
        val nrRsrq = netObj.optInt("nr5g_rsrq")?.takeIf { it != 0 }
        val nrSinr = netObj.optDouble("nr5g_snr")
        val nrRssi = netObj.optInt("nr5g_rssi")?.takeIf { it != 0 }
        val nrBand = netObj.optString("nr5g_action_band")
        val nrBandwidth = netObj.optString("nr5g_bandwidth")
        val nrPci = netObj.optInt("nr5g_pci")?.takeIf { it >= 0 }
        val nrCellId = netObj.optString("nr5g_cell_id")?.takeIf { it != "0" }
        val nrArfcn = netObj.optInt("nr5g_action_channel")?.takeIf { it > 0 }

        val hasNr = nrBand != null || nrRsrp != null || nrCellId != null
        val nrMetrics = if (hasNr) {
            RadioCellMetrics(
                technologyLabel = "5G NR",
                band = nrBand,
                bandwidthMhz = nrBandwidth,
                pci = nrPci,
                cellId = nrCellId,
                arfcn = nrArfcn,
                rsrpDbm = nrRsrp,
                rsrqDb = nrRsrq,
                sinrDb = nrSinr,
                rssiDbm = nrRssi
            )
        } else {
            null
        }

        val lteRsrp = netObj.optInt("lte_rsrp")?.takeIf { it != 0 }
        val lteRsrq = netObj.optInt("lte_rsrq")?.takeIf { it != 0 }
        val lteSinr = netObj.optDouble("lte_snr")
        val lteRssi = netObj.optInt("lte_rssi")?.takeIf { it != 0 }
            ?: netObj.optInt("rssi")?.takeIf { it != 0 }
        val lteBand = netObj.optString("wan_active_band")?.takeIf { !it.startsWith("n", ignoreCase = true) }
        val lteBandwidth = netObj.optString("bandwidth")
        val ltePci = netObj.optInt("lte_pci")?.takeIf { it >= 0 }
        val lteCellId = netObj.optString("cell_id")?.takeIf { it != "0" }
        val lteEarfcn = netObj.optInt("wan_active_channel")?.takeIf { it > 0 }

        val hasLte = lteRsrp != null || lteBand != null || lteCellId != null
        val lteMetrics = if (hasLte) {
            RadioCellMetrics(
                technologyLabel = "4G LTE",
                band = lteBand,
                bandwidthMhz = lteBandwidth,
                pci = ltePci,
                cellId = lteCellId,
                arfcn = lteEarfcn,
                rsrpDbm = lteRsrp,
                rsrqDb = lteRsrq,
                sinrDb = lteSinr,
                rssiDbm = lteRssi
            )
        } else {
            null
        }

        val primary = if (is5g) (nrMetrics ?: lteMetrics) else (lteMetrics ?: nrMetrics)
        val wanStatus = statusObj?.optString("current_wan_status")
        val isConnected = wanStatus in setOf("ipv4_connected", "ipv6_connected", "ipv4_ipv6_connected")

        return SignalSnapshot(
            timestampMillis = nowMillis,
            networkTypeLabel = formatNetworkType(rawType),
            rawNetworkType = rawType,
            netSelect = netObj.optString("net_select"),
            signalBars = netObj.optInt("signalbar"),
            signalQuality = SignalQuality.fromRsrp(primary?.rsrpDbm),
            nr5g = nrMetrics,
            lte = lteMetrics,
            activeBand = primary?.band ?: netObj.optString("wan_active_band"),
            primaryRsrpDbm = primary?.rsrpDbm,
            primaryRsrqDb = primary?.rsrqDb,
            primarySinrDb = primary?.sinrDb,
            primaryRssiDbm = primary?.rssiDbm,
            primaryPci = primary?.pci,
            primaryCellId = primary?.cellId,
            primaryArfcn = primary?.arfcn,
            pingMs = pingMs,
            isConnected = isConnected,
            nrNeighborCell = netObj.optString("nr_neighbor_cell"),
            lteNeighborCell = netObj.optString("lte_neighbor_cell")
        )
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
        private const val RETENTION_MS = 8L * 24 * 60 * 60 * 1000L
        private const val PRUNE_INTERVAL_MS = 60L * 60 * 1000L
        private const val MAX_CHART_POINTS = 90

        internal fun downsample(
            items: List<SignalHistoryEntity>,
            maxPoints: Int
        ): List<SignalHistoryEntity> {
            if (items.size <= maxPoints || maxPoints <= 2) return items
            val step = (items.size - 1).toDouble() / (maxPoints - 1).toDouble()
            return List(maxPoints) { idx ->
                val pos = (idx * step).toInt().coerceIn(0, items.lastIndex)
                items[pos]
            }
        }
    }
}
