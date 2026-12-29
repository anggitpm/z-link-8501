package com.myair.manager.data.repository

import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.network.optDouble
import com.myair.manager.core.network.optInt
import com.myair.manager.core.network.optString
import com.myair.manager.domain.model.DiagnosticCheckItem
import com.myair.manager.domain.model.DiagnosticReport
import com.myair.manager.domain.model.DiagnosticStatus
import com.myair.manager.domain.model.SignalQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress

class DiagnosticRepository(
    private val connectionManager: ModemConnectionManager,
    private val apiService: ModemApiService
) {

    suspend fun runDiagnostics(): DiagnosticReport = withContext(Dispatchers.IO) {
        val checks = mutableListOf<DiagnosticCheckItem>()
        val host = connectionManager.currentHostDisplay().substringBefore(':')
        val wifiConnected = connectionManager.isWifiOrLocalConnected()

        // 1. Gateway Availability
        val detectedGateway = connectionManager.detectGatewayIp()
        val gatewayRtt = if (wifiConnected) {
            apiService.measureTcpLatencyMs(host, 80, timeoutMs = 1500)
        } else {
            null
        }
        checks += if (!wifiConnected) {
            DiagnosticCheckItem(
                id = "gateway",
                title = "Ketersediaan Gateway",
                status = DiagnosticStatus.FAIL,
                measuredValue = "Wi-Fi Terputus",
                explanation = "Ponsel tidak terhubung ke Wi-Fi/LAN. Hubungkan ke Wi-Fi modem terlebih dahulu."
            )
        } else if (gatewayRtt != null) {
            DiagnosticCheckItem(
                id = "gateway",
                title = "Ketersediaan Gateway",
                status = DiagnosticStatus.PASS,
                measuredValue = "$host ($gatewayRtt ms)",
                explanation = if (detectedGateway != null) {
                    "Gateway lokal $detectedGateway merespons normal."
                } else {
                    "Gateway target $host merespons normal."
                }
            )
        } else {
            DiagnosticCheckItem(
                id = "gateway",
                title = "Ketersediaan Gateway",
                status = DiagnosticStatus.FAIL,
                measuredValue = "$host (Timeout)",
                explanation = "Gateway $host tidak merespons. Periksa IP modem atau pastikan Anda berada di Wi-Fi modem ZTE MC8501."
            )
        }

        // 2. Modem Connectivity & 3. Signal Quality
        val publicStatus = runCatching { apiService.fetchPublicStatusSummary() }.getOrNull()
        val statusObj = publicStatus?.first
        val netObj = publicStatus?.second

        checks += if (statusObj != null || netObj != null) {
            val wanStatus = statusObj?.optString("current_wan_status") ?: "Terhubung"
            DiagnosticCheckItem(
                id = "modem",
                title = "Konektivitas API Modem",
                status = DiagnosticStatus.PASS,
                measuredValue = "HTTP 200 • $wanStatus",
                explanation = "Endpoint ubus ZTE MC8501 aktif dan merespons dengan normal."
            )
        } else {
            DiagnosticCheckItem(
                id = "modem",
                title = "Konektivitas API Modem",
                status = DiagnosticStatus.FAIL,
                measuredValue = "Tidak Terjangkau",
                explanation = "Tidak dapat menghubungi API /ubus/ pada modem. Periksa IP gateway."
            )
        }

        checks += evaluateSignalCheck(netObj)

        // 4. Internet Connectivity
        val internetReachableMs = apiService.measureTcpLatencyMs("1.1.1.1", 443, timeoutMs = 2000)
        val wanConnected = statusObj?.optString("current_wan_status") in setOf(
            "ipv4_connected", "ipv6_connected", "ipv4_ipv6_connected"
        )
        checks += if (internetReachableMs != null) {
            DiagnosticCheckItem(
                id = "internet",
                title = "Konektivitas Internet",
                status = DiagnosticStatus.PASS,
                measuredValue = "Terhubung ($internetReachableMs ms)",
                explanation = "Koneksi internet menuju jaringan eksternal berjalan normal."
            )
        } else {
            DiagnosticCheckItem(
                id = "internet",
                title = "Konektivitas Internet",
                status = DiagnosticStatus.FAIL,
                measuredValue = "Offline",
                explanation = if (wanConnected) {
                    "Modem melaporkan WAN terhubung, namun trafik internet keluar gagal. Periksa kuota/paket atau DNS."
                } else {
                    "Tidak ada koneksi internet aktif melalui modem. Periksa status SIM dan koneksi seluler."
                }
            )
        }

        // 5. DNS Resolution
        val dnsStartNs = System.nanoTime()
        val resolvedDns = runCatching {
            InetAddress.getAllByName("one.one.one.one").firstOrNull()?.hostAddress
        }.getOrNull()
        val dnsMs = ((System.nanoTime() - dnsStartNs) / 1_000_000L).coerceAtLeast(1L)

        checks += if (resolvedDns != null) {
            DiagnosticCheckItem(
                id = "dns",
                title = "Resolusi DNS",
                status = if (dnsMs > 300) DiagnosticStatus.WARN else DiagnosticStatus.PASS,
                measuredValue = "$resolvedDns ($dnsMs ms)",
                explanation = if (dnsMs > 300) {
                    "Resolusi DNS berhasil namun lambat ($dnsMs ms). Pertimbangkan DNS manual seperti 1.1.1.1 atau 8.8.8.8."
                } else {
                    "Resolusi nama domain berjalan cepat dan normal."
                }
            )
        } else {
            DiagnosticCheckItem(
                id = "dns",
                title = "Resolusi DNS",
                status = DiagnosticStatus.FAIL,
                measuredValue = "Gagal",
                explanation = "Gagal menerjemahkan nama domain (DNS). Periksa koneksi internet atau pengaturan DNS modem."
            )
        }

        // 6. Network Latency
        val samples = (1..4).mapNotNull {
            apiService.measureTcpLatencyMs("1.1.1.1", 53, timeoutMs = 1500)
        }
        checks += if (samples.isNotEmpty()) {
            val avg = samples.average().toLong()
            val min = samples.min()
            val max = samples.max()
            val latencyStatus = when {
                avg <= 60 -> DiagnosticStatus.PASS
                avg <= 120 -> DiagnosticStatus.WARN
                else -> DiagnosticStatus.FAIL
            }
            val explanation = when (latencyStatus) {
                DiagnosticStatus.PASS -> "Latensi jaringan rendah dan stabil untuk browsing, streaming, maupun meeting."
                DiagnosticStatus.WARN -> "Latensi sedikit tinggi ($avg ms). Game online atau video call mungkin sesekali terasa delay."
                DiagnosticStatus.FAIL -> "Latensi tinggi ($avg ms). Kemungkinan kepadatan sel atau sinyal seluler lemah."
            }
            DiagnosticCheckItem(
                id = "latency",
                title = "Latensi Jaringan",
                status = latencyStatus,
                measuredValue = "Rata-rata $avg ms ($min–$max ms)",
                explanation = explanation
            )
        } else {
            DiagnosticCheckItem(
                id = "latency",
                title = "Latensi Jaringan",
                status = DiagnosticStatus.FAIL,
                measuredValue = "Timeout",
                explanation = "Tidak dapat mengukur latensi jaringan karena koneksi internet tidak merespons."
            )
        }

        val overall = when {
            checks.any { it.status == DiagnosticStatus.FAIL } -> DiagnosticStatus.FAIL
            checks.any { it.status == DiagnosticStatus.WARN } -> DiagnosticStatus.WARN
            else -> DiagnosticStatus.PASS
        }
        val summary = when (overall) {
            DiagnosticStatus.PASS -> "Seluruh pemeriksaan jaringan dan modem berada dalam kondisi sehat."
            DiagnosticStatus.WARN -> "Koneksi berjalan, namun ada beberapa metrik yang dapat dioptimalkan."
            DiagnosticStatus.FAIL -> "Ditemukan masalah pada koneksi modem atau internet. Lihat rincian di bawah."
        }

        DiagnosticReport(
            checks = checks,
            overallStatus = overall,
            summaryMessage = summary,
            generatedAtMillis = System.currentTimeMillis()
        )
    }

    private fun evaluateSignalCheck(netObj: kotlinx.serialization.json.JsonObject?): DiagnosticCheckItem {
        if (netObj == null) {
            return DiagnosticCheckItem(
                id = "signal",
                title = "Kualitas Sinyal Seluler",
                status = DiagnosticStatus.FAIL,
                measuredValue = "Tidak tersedia",
                explanation = "Data sinyal tidak dapat dibaca dari modem."
            )
        }

        val rawType = netObj.optString("network_type").orEmpty()
        val is5g = rawType.equals("SA", true) || rawType.contains("5G", true) || rawType.equals("NSA", true)
        val rsrp = if (is5g) {
            netObj.optInt("nr5g_rsrp")?.takeIf { it < 0 } ?: netObj.optInt("lte_rsrp")?.takeIf { it < 0 }
        } else {
            netObj.optInt("lte_rsrp")?.takeIf { it < 0 }
        }
        val sinr = if (is5g) {
            netObj.optDouble("nr5g_snr") ?: netObj.optDouble("lte_snr")
        } else {
            netObj.optDouble("lte_snr")
        }
        val quality = SignalQuality.fromRsrp(rsrp)

        val status = when (quality) {
            SignalQuality.EXCELLENT, SignalQuality.GOOD -> DiagnosticStatus.PASS
            SignalQuality.FAIR -> if ((sinr ?: 10.0) < 3.0) DiagnosticStatus.WARN else DiagnosticStatus.PASS
            SignalQuality.POOR, SignalQuality.UNAVAILABLE -> DiagnosticStatus.WARN
        }

        val valueStr = buildString {
            append(quality.name)
            rsrp?.let { append(" • RSRP $it dBm") }
            sinr?.let { append(" • SINR $it dB") }
        }

        val explanation = when {
            quality == SignalQuality.UNAVAILABLE ->
                "Sinyal seluler belum terbaca. Periksa pemasangan SIM card pada modem."
            quality == SignalQuality.POOR ->
                "Sinyal lemah (RSRP $rsrp dBm). Coba pindahkan modem lebih dekat ke jendela atau area terbuka."
            (sinr != null && sinr < 3.0) ->
                "Sinyal cukup namun SINR rendah ($sinr dB) menandakan interferensi. Mengubah posisi/orientasi modem dapat meningkatkan kecepatan."
            else ->
                "Kualitas sinyal baik dan memadai untuk koneksi 4G/5G."
        }

        return DiagnosticCheckItem(
            id = "signal",
            title = "Kualitas Sinyal Seluler",
            status = status,
            measuredValue = valueStr,
            explanation = explanation
        )
    }
}
