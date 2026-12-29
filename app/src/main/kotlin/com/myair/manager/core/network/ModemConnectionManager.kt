package com.myair.manager.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Manages modem host/gateway discovery, local network checks, cookie persistence,
 * and OkHttp client configuration with the mandatory Referer/Origin headers.
 */
class ModemConnectionManager(
    private val context: Context? = null,
    initialBaseUrl: String = DEFAULT_BASE_URL
) {

    private val _baseUrl = MutableStateFlow(initialBaseUrl)
    val baseUrl: StateFlow<String> = _baseUrl.asStateFlow()

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val existing = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
            for (cookie in cookies) {
                existing[cookie.name] = cookie
            }
            cookieStore[url.host] = existing.values.toList()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            return cookieStore[url.host].orEmpty().filter { it.expiresAt >= now }
        }
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    fun setModemIpOrUrl(rawInput: String): String {
        val normalized = normalizeAndValidateBaseUrl(rawInput)
        if (normalized != _baseUrl.value) {
            cookieStore.clear()
            _baseUrl.value = normalized
        }
        return normalized
    }

    fun clearCookies() {
        cookieStore.clear()
    }

    fun isWifiOrLocalConnected(): Boolean {
        val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /**
     * Detects the default IPv4 gateway of the active Wi-Fi network, returning null if unavailable.
     */
    fun detectGatewayIp(): String? {
        val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null

        val candidateNetworks = buildList {
            cm.activeNetwork?.let { add(it) }
            cm.allNetworks.forEach { if (it !in this) add(it) }
        }

        for (network in candidateNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            ) {
                continue
            }
            val linkProps = cm.getLinkProperties(network) ?: continue
            val gateway = linkProps.routes
                .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                ?.gateway as? Inet4Address
            val host = gateway?.hostAddress
            if (!host.isNullOrBlank() && host != "0.0.0.0") {
                return host
            }
        }
        return null
    }

    fun detectAndApplyGatewayIfValid(): String? {
        val gateway = detectGatewayIp() ?: return null
        return runCatching { setModemIpOrUrl(gateway) }.getOrNull()
    }

    fun currentHostDisplay(): String =
        _baseUrl.value.removePrefix("http://").removePrefix("https://").trimEnd('/')

    companion object {
        const val DEFAULT_IP = "192.168.0.1"
        const val DEFAULT_BASE_URL = "http://$DEFAULT_IP"

        private val IPV4_REGEX = Regex(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
        )

        /**
         * Normalizes user input (e.g. "192.168.0.1" or "http://192.168.0.1/") and restricts
         * cleartext HTTP to private/local IPv4 ranges (or loopback/localhost for testing).
         */
        fun normalizeAndValidateBaseUrl(rawInput: String): String {
            val trimmed = rawInput.trim().trimEnd('/')
            if (trimmed.isEmpty()) throw ModemException.InvalidModemIp(rawInput)

            val withoutScheme = trimmed
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')

            val host = withoutScheme.substringBefore(':')
            val portPart = withoutScheme.substringAfter(':', "")
            if (portPart.isNotEmpty()) {
                val port = portPart.toIntOrNull()
                    ?: throw ModemException.InvalidModemIp(rawInput)
                if (port !in 1..65535) throw ModemException.InvalidModemIp(rawInput)
            }

            val isValidLocal = isAllowedLocalHost(host)
            if (!isValidLocal) {
                throw ModemException.InvalidModemIp(rawInput)
            }

            return if (portPart.isEmpty()) "http://$host" else "http://$host:$portPart"
        }

        fun isAllowedLocalHost(host: String): Boolean {
            if (host.equals("localhost", ignoreCase = true)) return true
            if (!IPV4_REGEX.matches(host)) return false
            val octets = host.split('.').map { it.toInt() }
            val a = octets[0]
            val b = octets[1]
            return a == 10 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 127) ||
                (a == 169 && b == 254)
        }
    }
}
