package com.myair.manager.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
data class UbusCallRequest(
    val jsonrpc: String = "2.0",
    val id: Int,
    val method: String = "call",
    val params: JsonArray
)

@Serializable
data class UbusRpcError(
    val code: Int,
    val message: String = ""
)

@Serializable
data class UbusResponseItem(
    val jsonrpc: String = "2.0",
    val id: Int = 0,
    val result: JsonArray? = null,
    val error: UbusRpcError? = null
)

/**
 * Tolerant JSON extractors: ZTE MC8501 ubus responses mix numbers, numeric strings,
 * empty strings, and -32768 sentinel values for unavailable RF metrics.
 */
private const val UNAVAILABLE_RF_SENTINEL = -32768

fun JsonObject.optString(key: String): String? {
    val prim = this[key] as? JsonPrimitive ?: return null
    val raw = prim.content.trim()
    if (raw.isEmpty() || raw == UNAVAILABLE_RF_SENTINEL.toString()) return null
    return raw
}

fun JsonObject.optInt(key: String): Int? {
    val prim = this[key] as? JsonPrimitive ?: return null
    val parsed = prim.intOrNull ?: prim.content.trim().toIntOrNull() ?: return null
    return if (parsed == UNAVAILABLE_RF_SENTINEL) null else parsed
}

fun JsonObject.optLong(key: String): Long? {
    val prim = this[key] as? JsonPrimitive ?: return null
    val parsed = prim.longOrNull ?: prim.content.trim().toLongOrNull() ?: return null
    return if (parsed == UNAVAILABLE_RF_SENTINEL.toLong()) null else parsed
}

fun JsonObject.optDouble(key: String): Double? {
    val prim = this[key] as? JsonPrimitive ?: return null
    val parsed = prim.doubleOrNull ?: prim.content.trim().toDoubleOrNull() ?: return null
    return if (parsed == UNAVAILABLE_RF_SENTINEL.toDouble()) null else parsed
}

fun JsonElement.asPrimitiveIntOrNull(): Int? =
    runCatching { jsonPrimitive.intOrNull ?: jsonPrimitive.content.toIntOrNull() }.getOrNull()
