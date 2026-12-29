package com.myair.manager.data.repository

import com.myair.manager.domain.model.SpeedTestProgress
import com.myair.manager.domain.model.SpeedTestStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class SpeedTestRepository(
    private val baseUrl: String = CLOUDFLARE_BASE_URL
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    fun runSpeedTest(): Flow<SpeedTestProgress> = flow {
        var current = SpeedTestProgress(stage = SpeedTestStage.PING, progressFraction = 0.05f)
        emit(current)

        try {
            // 1. Ping & Jitter (1 warm-up + 8 measured HTTPS RTT probes)
            val rtts = mutableListOf<Double>()
            for (i in 0 until 9) {
                currentCoroutineContext().ensureActive()
                val req = Request.Builder()
                    .url("$baseUrl/__down?bytes=0&r=${System.nanoTime()}")
                    .header("Cache-Control", "no-store")
                    .get()
                    .build()

                val startNs = System.nanoTime()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    resp.body?.bytes()
                }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                if (i > 0) { // Skip TLS handshake warm-up
                    rtts.add(elapsedMs)
                }
                current = current.copy(
                    progressFraction = 0.05f + (i / 9f) * 0.20f
                )
                emit(current)
            }

            val sortedRtts = rtts.sorted()
            val medianPingMs = sortedRtts[sortedRtts.size / 2].toLong().coerceAtLeast(1L)
            val jitterMs = if (rtts.size >= 2) {
                var diffSum = 0.0
                for (j in 1 until rtts.size) {
                    diffSum += abs(rtts[j] - rtts[j - 1])
                }
                diffSum / (rtts.size - 1)
            } else {
                0.0
            }

            current = current.copy(
                stage = SpeedTestStage.DOWNLOAD,
                progressFraction = 0.25f,
                pingMs = medianPingMs,
                jitterMs = jitterMs
            )
            emit(current)

            // 2. Download Speed (stream up to 25 MB or 7 seconds)
            val dlReq = Request.Builder()
                .url("$baseUrl/__down?bytes=$DOWNLOAD_BYTES&r=${System.nanoTime()}")
                .header("Cache-Control", "no-store")
                .get()
                .build()

            var dlTotalBytes = 0L
            val dlStartNs = System.nanoTime()
            var lastEmitNs = dlStartNs
            client.newCall(dlReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Download HTTP ${resp.code}")
                val stream = resp.body?.byteStream() ?: throw IOException("Stream kosong")
                val buffer = ByteArray(16 * 1024)
                stream.use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        dlTotalBytes += read
                        val nowNs = System.nanoTime()
                        val elapsedSec = (nowNs - dlStartNs) / 1_000_000_000.0
                        if (elapsedSec >= MAX_PHASE_SECONDS) break
                        if ((nowNs - lastEmitNs) >= 200_000_000L && elapsedSec > 0.1) {
                            lastEmitNs = nowNs
                            val mbps = (dlTotalBytes * 8.0) / elapsedSec / 1_000_000.0
                            val phaseProgress = (elapsedSec / MAX_PHASE_SECONDS).toFloat().coerceIn(0f, 1f)
                            current = current.copy(
                                progressFraction = 0.25f + phaseProgress * 0.35f,
                                downloadMbps = mbps
                            )
                            emit(current)
                        }
                    }
                }
            }
            val dlElapsedSec = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            val finalDownloadMbps = (dlTotalBytes * 8.0) / dlElapsedSec / 1_000_000.0

            current = current.copy(
                stage = SpeedTestStage.UPLOAD,
                progressFraction = 0.60f,
                downloadMbps = finalDownloadMbps
            )
            emit(current)

            // 3. Upload Speed (stream 6 MB payload)
            val ulStartNs = System.nanoTime()
            var ulSentBytes = 0L
            val chunk = ByteArray(16 * 1024) { (it and 0x7F).toByte() }
            val body = object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun contentLength() = UPLOAD_BYTES
                override fun writeTo(sink: BufferedSink) {
                    var remaining = UPLOAD_BYTES
                    while (remaining > 0) {
                        val toWrite = minOf(remaining, chunk.size.toLong()).toInt()
                        sink.write(chunk, 0, toWrite)
                        ulSentBytes += toWrite
                        remaining -= toWrite
                    }
                }
            }

            val ulReq = Request.Builder()
                .url("$baseUrl/__up")
                .header("Cache-Control", "no-store")
                .post(body)
                .build()

            client.newCall(ulReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Upload HTTP ${resp.code}")
                resp.body?.close()
            }
            val ulElapsedSec = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            val finalUploadMbps = (ulSentBytes * 8.0) / ulElapsedSec / 1_000_000.0

            emit(
                current.copy(
                    stage = SpeedTestStage.COMPLETED,
                    progressFraction = 1f,
                    uploadMbps = finalUploadMbps
                )
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            emit(
                current.copy(
                    stage = SpeedTestStage.FAILED,
                    errorMessage = "Pengujian gagal (${e.message ?: "koneksi terputus"}). Pastikan internet aktif melalui modem."
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        const val CLOUDFLARE_BASE_URL = "https://speed.cloudflare.com"
        private const val DOWNLOAD_BYTES = 25_000_000L
        private const val UPLOAD_BYTES = 6_000_000L
        private const val MAX_PHASE_SECONDS = 7.0
    }
}
