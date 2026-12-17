package com.codelink.app

import org.json.JSONArray
import org.json.JSONObject

/** User intent, independent of the transport of an individual connection. */
class ConnectionPolicy(saved: String = "") {
    var selection: String = AUTO
        set(value) { field = value.takeIf { it == AUTO || it in DEFAULT_ORDER } ?: AUTO }
    var order: List<String> = DEFAULT_ORDER
        set(value) { field = (value.filter { it in DEFAULT_ORDER } + DEFAULT_ORDER).distinct() }
    var disabled: Set<String> = emptySet()
        set(value) { field = value.intersect(DEFAULT_ORDER.toSet()) }

    init {
        try {
            val value = JSONObject(saved)
            selection = value.optString("selection", AUTO)
            value.optJSONArray("order")?.let { array -> order = (0 until array.length()).map { array.optString(it) } }
            value.optJSONArray("disabled")?.let { array -> disabled = (0 until array.length()).map { array.optString(it) }.toSet() }
        } catch (_: Exception) {}
    }

    fun candidates(): List<String> = if (selection == AUTO) order.filter { it !in disabled } else listOf(selection)

    fun save(): String = JSONObject().put("selection", selection).put("order", JSONArray(order))
        .put("disabled", JSONArray(disabled.sorted())).toString()

    companion object {
        const val AUTO = "Auto"
        @JvmField val DEFAULT_ORDER = listOf("Remote", "USB", "Wi-Fi", "Bluetooth")
        @JvmStatic fun retryDelay(round: Int): Long = minOf(30_000L, 1_000L shl round.coerceIn(0, 5))
        @JvmStatic fun attemptTimeout(transport: String): Long = when (transport) {
            "Remote" -> 15_000L
            "USB" -> 3_000L
            "Wi-Fi" -> 5_000L
            else -> 8_000L
        }
    }
}
