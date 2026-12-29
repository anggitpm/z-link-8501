package com.myair.manager.domain.model

enum class SignalMetricRating(val label: String) {
    BAGUS("Bagus"),
    CUKUP("Cukup"),
    BURUK("Buruk"),
    UNAVAILABLE("Tidak tersedia");

    companion object {
        fun fromRsrp(rsrpDbm: Int?): SignalMetricRating = when {
            rsrpDbm == null -> UNAVAILABLE
            rsrpDbm >= -90 -> BAGUS
            rsrpDbm >= -105 -> CUKUP
            else -> BURUK
        }

        fun fromRsrq(rsrqDb: Int?): SignalMetricRating = when {
            rsrqDb == null -> UNAVAILABLE
            rsrqDb >= -10 -> BAGUS
            rsrqDb >= -15 -> CUKUP
            else -> BURUK
        }

        fun fromSinr(sinrDb: Double?): SignalMetricRating = when {
            sinrDb == null -> UNAVAILABLE
            sinrDb >= 13.0 -> BAGUS
            sinrDb >= 0.0 -> CUKUP
            else -> BURUK
        }

        fun fromRssi(rssiDbm: Int?): SignalMetricRating = when {
            rssiDbm == null -> UNAVAILABLE
            rssiDbm >= -65 -> BAGUS
            rssiDbm >= -85 -> CUKUP
            else -> BURUK
        }

        fun fromPingMs(pingMs: Long?): SignalMetricRating = when {
            pingMs == null -> BURUK
            pingMs <= 50L -> BAGUS
            pingMs <= 100L -> CUKUP
            else -> BURUK
        }
    }
}

data class PingLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val targetHost: String = "1.1.1.1",
    val latencyMs: Long?
)

data class RadioCellMetrics(
    val technologyLabel: String,
    val band: String?,
    val bandwidthMhz: String?,
    val pci: Int?,
    val cellId: String?,
    val arfcn: Int?,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Double?,
    val rssiDbm: Int?
)

data class SignalSnapshot(
    val timestampMillis: Long,
    val networkTypeLabel: String?,
    val rawNetworkType: String?,
    val netSelect: String?,
    val signalBars: Int?,
    val signalQuality: SignalQuality,
    val nr5g: RadioCellMetrics?,
    val lte: RadioCellMetrics?,
    val activeBand: String?,
    val primaryRsrpDbm: Int?,
    val primaryRsrqDb: Int?,
    val primarySinrDb: Double?,
    val primaryRssiDbm: Int?,
    val primaryPci: Int?,
    val primaryCellId: String?,
    val primaryArfcn: Int?,
    val pingMs: Long?,
    val isConnected: Boolean,
    val nrNeighborCell: String?,
    val lteNeighborCell: String?
)

enum class HistoryRange(val label: String, val durationMillis: Long) {
    LIVE("Real-Time", 0L),
    ONE_HOUR("1 Jam", 60 * 60 * 1000L),
    TWENTY_FOUR_HOURS("24 Jam", 24 * 60 * 60 * 1000L),
    SEVEN_DAYS("7 Hari", 7 * 24 * 60 * 60 * 1000L)
}

enum class SignalChartMetric(val label: String, val unit: String) {
    RSRP("RSRP", "dBm"),
    RSRQ("RSRQ", "dB"),
    SINR("SINR", "dB"),
    PING("Ping", "ms")
}
