package com.myair.manager.domain.model

enum class SignalQuality {
    EXCELLENT,
    GOOD,
    FAIR,
    POOR,
    UNAVAILABLE;

    companion object {
        fun fromRsrp(rsrpDbm: Int?): SignalQuality = when {
            rsrpDbm == null -> UNAVAILABLE
            rsrpDbm >= -85 -> EXCELLENT
            rsrpDbm >= -95 -> GOOD
            rsrpDbm >= -105 -> FAIR
            else -> POOR
        }
    }
}

data class PreLoginModemPreview(
    val reachabilityOk: Boolean,
    val wanStatus: String?,
    val networkType: String?,
    val operatorName: String?,
    val signalBars: Int?,
    val activeBand: String?,
    val rsrpDbm: Int?
)

data class DashboardSnapshot(
    val isConnected: Boolean,
    val rawConnectionStatus: String?,
    val networkTypeLabel: String?,
    val rawNetworkType: String?,
    val operatorName: String?,
    val downloadSpeedBps: Long?,
    val uploadSpeedBps: Long?,
    val gatewayLatencyMs: Long?,
    val internetLatencyMs: Long?,
    val modemIp: String?,
    val wanIpV4: String?,
    val wanIpV6: String?,
    val wanGateway: String?,
    val dnsPrimary: String?,
    val dnsSecondary: String?,
    val connectionDurationSeconds: Long?,
    val connectedDevicesCount: Int?,
    val wirelessDevicesCount: Int?,
    val lanDevicesCount: Int?,
    val dailyRxBytes: Long?,
    val dailyTxBytes: Long?,
    val monthlyRxBytes: Long?,
    val monthlyTxBytes: Long?,
    val signalBars: Int?,
    val activeBand: String?,
    val bandwidthMhz: String?,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Double?,
    val signalQuality: SignalQuality,
    val wifiEnabled: Boolean?,
    val wifi24Ssid: String?,
    val wifi5Ssid: String?,
    val deviceModel: String?,
    val firmwareVersion: String?,
    val updatedAtMillis: Long
)
