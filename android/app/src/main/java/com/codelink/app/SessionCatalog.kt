package com.codelink.app

import org.json.JSONArray
import org.json.JSONObject

/** Shared catalogue identity for UI and background reminders. */
object SessionCatalog {
    @JvmStatic
    fun session(lastState: JSONObject?, id: String?): JSONObject? {
        val all = lastState?.optJSONArray("sessions") ?: return null
        for (index in 0 until all.length()) {
            val session = all.optJSONObject(index) ?: continue
            if (session.optString("id") == id) return session
        }
        return null
    }

    @JvmStatic
    fun reminderId(session: JSONObject): String =
        if (session.optString("kind") == "observer") {
            "window:" +
                session.optInt("observedProcessId") +
                ":" +
                session.optLong("observedWindowHandle")
        } else session.optString("id")

    @JvmStatic
    fun visible(lastState: JSONObject?): JSONArray {
        val result = JSONArray()
        val known = hashSetOf<String>()
        val all = lastState?.optJSONArray("sessions")
        val commands = lastState?.optJSONArray("commands")
        if (commands != null) {
            for (index in 0 until commands.length()) {
                val command = commands.optJSONObject(index) ?: continue
                val mapped = session(lastState, command.optString("sessionId"))
                if (mapped != null) {
                    try {
                        val view = JSONObject(mapped.toString())
                        if (command.optString("kind") == "observer") {
                            view
                                .put("activityCycle", command.optLong("activityCycle"))
                                .put("status", command.optString("status", "unknown"))
                        }
                        result.put(view)
                    } catch (_: Exception) {
                        result.put(mapped)
                    }
                    known.add(mapped.optString("id"))
                } else {
                    try {
                        result.put(
                            JSONObject()
                                .put(
                                    "id",
                                    if (command.optString("kind") == "observer") {
                                        "catalog:" + command.optString("key")
                                    } else command.optString("sessionId"),
                                )
                                .put("catalogKey", command.optString("key"))
                                .put("name", command.optString("name"))
                                .put("kind", command.optString("kind"))
                                .put("status", command.optString("status", "unknown"))
                                .put("activityCycle", command.optLong("activityCycle"))
                                .put("observedWindowHandle", command.optLong("windowHandle"))
                                .put("observedProcessId", command.optInt("processId"))
                        )
                    } catch (_: Exception) {}
                }
            }
        }
        if (all != null) {
            for (index in 0 until all.length()) {
                val session = all.optJSONObject(index) ?: continue
                if (session.optString("id") !in known) result.put(session)
            }
        }
        return result
    }
}
