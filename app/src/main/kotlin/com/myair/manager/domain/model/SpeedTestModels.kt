package com.myair.manager.domain.model

enum class SpeedTestStage {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    COMPLETED,
    FAILED
}

data class SpeedTestProgress(
    val stage: SpeedTestStage = SpeedTestStage.IDLE,
    val progressFraction: Float = 0f,
    val pingMs: Long? = null,
    val jitterMs: Double? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val serverLabel: String = "Cloudflare Edge (speed.cloudflare.com)",
    val measurementScopeNote: String = "Diukur dari koneksi perangkat Android menuju server Cloudflare Edge melalui modem.",
    val errorMessage: String? = null
)
