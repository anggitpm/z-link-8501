package com.myair.manager.core.network

/**
 * Typed domain exceptions covering all modem communication and firmware failure modes.
 */
sealed class ModemException(
    val userMessage: String,
    cause: Throwable? = null
) : Exception(userMessage, cause) {

    class WifiDisconnected : ModemException(
        "Wi-Fi tidak terhubung. Hubungkan ponsel ke jaringan Wi-Fi modem ZTE MC8501 terlebih dahulu."
    )

    class InvalidModemIp(ip: String) : ModemException(
        "Alamat IP modem tidak valid atau bukan jaringan lokal: $ip"
    )

    class ModemNotFound(host: String, cause: Throwable? = null) : ModemException(
        "Modem tidak ditemukan di $host. Pastikan IP benar dan Anda terhubung ke Wi-Fi modem.",
        cause
    )

    class Timeout(cause: Throwable? = null) : ModemException(
        "Koneksi ke modem timeout. Periksa sinyal Wi-Fi atau coba muat ulang.",
        cause
    )

    class LoginFailed(val remainingAttempts: Int? = null) : ModemException(
        if (remainingAttempts != null) {
            "Password admin salah. Sisa percobaan: $remainingAttempts."
        } else {
            "Password admin salah atau login ditolak oleh modem."
        }
    )

    class AccountLocked(val lockSeconds: Int) : ModemException(
        "Terlalu banyak percobaan gagal. Coba lagi dalam $lockSeconds detik."
    )

    class LcdLoginConflict : ModemException(
        "Sesi login sedang aktif pada layar LCD modem. Tutup prompt di modem lalu coba lagi."
    )

    class SessionExpired : ModemException(
        "Sesi login telah berakhir. Silakan login ulang."
    )

    class EndpointNotFound(method: String) : ModemException(
        "Fitur atau endpoint tidak tersedia pada firmware ini ($method)."
    )

    class UnsupportedFeature(feature: String) : ModemException(
        "Firmware modem tidak mendukung fitur: $feature"
    )

    class InvalidResponse(detail: String, cause: Throwable? = null) : ModemException(
        "Respons API modem tidak valid: $detail",
        cause
    )
}
