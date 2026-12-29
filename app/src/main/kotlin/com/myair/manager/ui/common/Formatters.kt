package com.myair.manager.ui.common

import com.myair.manager.domain.model.SignalQuality
import java.util.Locale

object Formatters {

    const val UNAVAILABLE = "Tidak tersedia"

    fun formatSpeedBps(bps: Long?): String {
        if (bps == null) return UNAVAILABLE
        val v = bps.coerceAtLeast(0L).toDouble()
        return when {
            v >= 1_000_000_000.0 -> String.format(Locale.US, "%.2f Gbps", v / 1_000_000_000.0)
            v >= 1_000_000.0 -> String.format(Locale.US, "%.2f Mbps", v / 1_000_000.0)
            v >= 1_000.0 -> String.format(Locale.US, "%.1f Kbps", v / 1_000.0)
            else -> "${bps.coerceAtLeast(0L)} bps"
        }
    }

    fun formatBytes(bytes: Long?): String {
        if (bytes == null) return UNAVAILABLE
        val v = bytes.coerceAtLeast(0L).toDouble()
        return when {
            v >= 1_099_511_627_776.0 -> String.format(Locale.US, "%.2f TB", v / 1_099_511_627_776.0)
            v >= 1_073_741_824.0 -> String.format(Locale.US, "%.2f GB", v / 1_073_741_824.0)
            v >= 1_048_576.0 -> String.format(Locale.US, "%.1f MB", v / 1_048_576.0)
            v >= 1_024.0 -> String.format(Locale.US, "%.1f KB", v / 1_024.0)
            else -> "$bytes B"
        }
    }

    fun formatDurationSeconds(totalSeconds: Long?): String {
        if (totalSeconds == null || totalSeconds < 0) return UNAVAILABLE
        val days = totalSeconds / 86_400
        val hours = (totalSeconds % 86_400) / 3_600
        val minutes = (totalSeconds % 3_600) / 60
        val seconds = totalSeconds % 60
        return if (days > 0) {
            String.format(Locale.US, "%dh %02dj %02dm", days, hours, minutes)
        } else {
            String.format(Locale.US, "%02dj %02dm %02dd", hours, minutes, seconds)
        }
    }

    fun formatLatency(ms: Long?): String = if (ms == null) UNAVAILABLE else "$ms ms"

    fun signalQualityLabel(quality: SignalQuality): String = when (quality) {
        SignalQuality.EXCELLENT -> "Excellent"
        SignalQuality.GOOD -> "Good"
        SignalQuality.FAIR -> "Fair"
        SignalQuality.POOR -> "Poor"
        SignalQuality.UNAVAILABLE -> UNAVAILABLE
    }

    fun formatConnectionStatus(raw: String?): String = when (raw) {
        "ipv4_ipv6_connected" -> "Terhubung (IPv4 & IPv6)"
        "ipv4_connected" -> "Terhubung (IPv4)"
        "ipv6_connected" -> "Terhubung (IPv6)"
        "ppp_connecting", "connecting" -> "Menghubungkan..."
        "ppp_disconnected", "disconnected" -> "Terputus"
        null -> UNAVAILABLE
        else -> raw
    }
}
