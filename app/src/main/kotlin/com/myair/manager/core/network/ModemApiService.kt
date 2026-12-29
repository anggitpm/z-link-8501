package com.myair.manager.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

data class UbusCallSpec(
    val service: String,
    val method: String,
    val params: JsonObject = JsonObject(emptyMap())
) {
    val zTag: String
        get() = if (service == "uci") {
            params.optString("config") ?: method
        } else {
            method
        }
}

data class DashboardRawBatch(
    val routerStatus: JsonObject? = null,
    val wwanStats: JsonObject? = null,
    val netInfo: JsonObject? = null,
    val simInfo: JsonObject? = null,
    val userListNum: JsonObject? = null,
    val wwanIface: JsonObject? = null,
    val wlanReport: JsonObject? = null,
    val lanConfig: JsonObject? = null,
    val commonConfig: JsonObject? = null
)

/**
 * Low-level OpenWrt ubus JSON-RPC 2.0 client for the ZTE MC8501 (/ubus/).
 */
class ModemApiService(
    private val connectionManager: ModemConnectionManager
) {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val requestId = AtomicInteger(1)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun getLoginInfo(): JsonObject =
        callSingle(
            stok = UNAUTH_STOK,
            spec = UbusCallSpec("zwrt_web", "web_login_info"),
            zMode = "0"
        )

    suspend fun login(hashedPassword: String): JsonObject =
        callSingle(
            stok = UNAUTH_STOK,
            spec = UbusCallSpec(
                service = "zwrt_web",
                method = "web_login",
                params = JsonObject(mapOf("password" to JsonPrimitive(hashedPassword)))
            ),
            zMode = "0"
        )

    suspend fun logout(stok: String): Result<JsonObject> =
        callBatch(
            stok = stok,
            specs = listOf(UbusCallSpec("zwrt_web", "web_logout")),
            zMode = "1"
        ).first()

    suspend fun getPublicKey(stok: String): JsonObject =
        callSingle(
            stok = stok,
            spec = UbusCallSpec("zwrt_web", "web_crt_get"),
            zMode = "0"
        )

    suspend fun setEncryptedAesKey(stok: String, rsaEncryptedHexKey: String): JsonObject =
        callSingle(
            stok = stok,
            spec = UbusCallSpec(
                service = "zwrt_web",
                method = "web_http_enstr_set",
                params = JsonObject(mapOf("web_enstr" to JsonPrimitive(rsaEncryptedHexKey)))
            ),
            zMode = "1"
        )

    suspend fun fetchPublicStatusSummary(): Pair<JsonObject?, JsonObject?> {
        val specs = listOf(
            UbusCallSpec("zwrt_router.api", "router_get_status_no_auth"),
            UbusCallSpec("zte_nwinfo_api", "nwinfo_get_netinfo")
        )
        val results = callBatch(UNAUTH_STOK, specs, zMode = "0")
        return results[0].getOrNull() to results[1].getOrNull()
    }

    /**
     * Fetches the verified Phase 2 Dashboard data in a single batched /ubus/ request.
     * Note: zwrt_wms calls are intentionally omitted because MyRepublic Air firmware returns -32000.
     */
    suspend fun fetchDashboardBatch(stok: String): DashboardRawBatch {
        val specs = listOf(
            UbusCallSpec("zwrt_router.api", "router_get_status"),
            UbusCallSpec(
                "zwrt_data",
                "get_wwandst",
                JsonObject(
                    mapOf(
                        "source_module" to JsonPrimitive("web"),
                        "cid" to JsonPrimitive(1),
                        "type" to JsonPrimitive(4)
                    )
                )
            ),
            UbusCallSpec("zte_nwinfo_api", "nwinfo_get_netinfo"),
            UbusCallSpec("zwrt_zte_mdm.api", "get_sim_info"),
            UbusCallSpec("zwrt_router.api", "router_get_user_list_num"),
            UbusCallSpec(
                "zwrt_data",
                "get_wwaniface",
                JsonObject(
                    mapOf(
                        "source_module" to JsonPrimitive("web"),
                        "cid" to JsonPrimitive(1),
                        "connect_status" to JsonPrimitive("")
                    )
                )
            ),
            UbusCallSpec("zwrt_wlan", "report"),
            UbusCallSpec(
                "uci",
                "get",
                JsonObject(
                    mapOf(
                        "config" to JsonPrimitive("network"),
                        "section" to JsonPrimitive("lan")
                    )
                )
            ),
            UbusCallSpec(
                "uci",
                "get",
                JsonObject(
                    mapOf(
                        "config" to JsonPrimitive("zwrt_common_info"),
                        "section" to JsonPrimitive("common_config")
                    )
                )
            )
        )

        val results = callBatch(stok = stok, specs = specs, zMode = "0")

        // If any core authenticated call fails with SessionExpired, surface it immediately for auto-reauth.
        results.forEach { res ->
            val err = res.exceptionOrNull()
            if (err is ModemException.SessionExpired) throw err
        }

        return DashboardRawBatch(
            routerStatus = results[0].getOrNull(),
            wwanStats = results[1].getOrNull(),
            netInfo = results[2].getOrNull(),
            simInfo = results[3].getOrNull(),
            userListNum = results[4].getOrNull(),
            wwanIface = results[5].getOrNull(),
            wlanReport = results[6].getOrNull(),
            lanConfig = results[7].getOrNull()?.get("values")?.jsonObject,
            commonConfig = results[8].getOrNull()?.get("values")?.jsonObject
        )
    }

    suspend fun callSingle(
        stok: String,
        spec: UbusCallSpec,
        zMode: String = "0"
    ): JsonObject = callBatch(stok, listOf(spec), zMode).first().getOrThrow()

    suspend fun callBatch(
        stok: String,
        specs: List<UbusCallSpec>,
        zMode: String = "0"
    ): List<Result<JsonObject>> = withContext(Dispatchers.IO) {
        val baseUrl = connectionManager.baseUrl.value.trimEnd('/')
        val host = connectionManager.currentHostDisplay().substringBefore(':')
        val isLoopback = host == "127.0.0.1" || host.equals("localhost", ignoreCase = true)

        if (!isLoopback && !connectionManager.isWifiOrLocalConnected()) {
            throw ModemException.WifiDisconnected()
        }

        val rpcRequests = specs.map { spec ->
            UbusCallRequest(
                id = requestId.getAndIncrement(),
                params = buildJsonArray {
                    add(JsonPrimitive(stok))
                    add(JsonPrimitive(spec.service))
                    add(JsonPrimitive(spec.method))
                    add(spec.params)
                }
            )
        }

        val payloadString = json.encodeToString(rpcRequests)
        val url = "$baseUrl/ubus/?t=${System.currentTimeMillis()}"
        val zTag = specs.firstOrNull()?.zTag.orEmpty()

        val request = Request.Builder()
            .url(url)
            .post(payloadString.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .header("Referer", "$baseUrl/")
            .header("Origin", baseUrl)
            .header("Z-Mode", zMode)
            .header("Z-Tag", zTag)
            .build()

        val responseBody = try {
            connectionManager.httpClient.newCall(request).execute().use { resp ->
                if (resp.code == 307 || resp.code == 302) {
                    throw ModemException.InvalidResponse(
                        "Modem mengalihkan request (HTTP ${resp.code}). Periksa header Referer/Origin."
                    )
                }
                if (!resp.isSuccessful) {
                    throw ModemException.InvalidResponse("HTTP ${resp.code}")
                }
                resp.body?.string()
                    ?: throw ModemException.InvalidResponse("Body respons kosong")
            }
        } catch (e: ModemException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw ModemException.Timeout(e)
        } catch (e: ConnectException) {
            throw ModemException.ModemNotFound(baseUrl, e)
        } catch (e: UnknownHostException) {
            throw ModemException.ModemNotFound(baseUrl, e)
        } catch (e: IOException) {
            throw ModemException.ModemNotFound(baseUrl, e)
        }

        val items = try {
            json.decodeFromString<List<UbusResponseItem>>(responseBody)
        } catch (e: Exception) {
            throw ModemException.InvalidResponse("Format JSON ubus tidak sesuai", e)
        }

        val byId = items.associateBy { it.id }

        rpcRequests.zip(specs).map { (req, spec) ->
            val item = byId[req.id]
                ?: return@map Result.failure(
                    ModemException.InvalidResponse("Respons untuk ${spec.method} tidak ditemukan")
                )

            val err = item.error
            if (err != null) {
                return@map Result.failure(
                    when (err.code) {
                        UBUS_ERR_ACCESS_DENIED -> ModemException.SessionExpired()
                        UBUS_ERR_NOT_FOUND -> ModemException.EndpointNotFound(spec.method)
                        else -> ModemException.InvalidResponse("${err.code}: ${err.message}")
                    }
                )
            }

            val resArray = item.result
                ?: return@map Result.failure(
                    ModemException.InvalidResponse("Field result kosong pada ${spec.method}")
                )

            val statusCode = resArray.getOrNull(0)?.asPrimitiveIntOrNull()
            if (statusCode != 0) {
                return@map Result.failure(
                    ModemException.InvalidResponse("ubus status=$statusCode pada ${spec.method}")
                )
            }

            val payloadObj = resArray.getOrNull(1) as? JsonObject ?: JsonObject(emptyMap())
            Result.success(payloadObj)
        }
    }

    /**
     * Measures actual TCP connect RTT in milliseconds (returns null if unreachable/timeout).
     */
    suspend fun measureTcpLatencyMs(
        host: String,
        port: Int,
        timeoutMs: Int = 1500
    ): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val startNs = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        }.getOrNull()
    }

    companion object {
        const val UNAUTH_STOK = "00000000000000000000000000000000"
        const val UBUS_ERR_ACCESS_DENIED = -32002
        const val UBUS_ERR_NOT_FOUND = -32000
    }
}
