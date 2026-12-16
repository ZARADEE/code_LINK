package com.codelink.app

import java.io.IOException
import java.io.StringReader
import java.io.StringWriter
import java.util.Properties

/** Deterministic notification state, independent of Activity, sockets and Android. */
class ReminderState {
    class Item(
        @JvmField val id: String,
        @JvmField val group: String,
        @JvmField val status: String,
        @JvmField val turn: String,
        @JvmField val requests: String,
    )

    class Notice(@JvmField val id: String, @JvmField val kind: String, @JvmField val key: String)

    private class Seen {
        var status = ""
        var turn = ""
        var request = ""
        var completedToken = ""
        var sequence = 0L
    }

    private val seen = linkedMapOf<String, Seen>()
    private val unread = linkedMapOf<String, Notice>()
    private val batch = linkedSetOf<String>()
    private val batchUnread = linkedSetOf<String>()
    private var batchNumber = 0L
    private var batchDone = 0
    private var batchTotal = 0

    fun update(items: List<Item>, online: Boolean): List<Notice> {
        val events = arrayListOf<Notice>()
        if (!online) return events
        val current = linkedMapOf<String, Item>()
        var finishedNow = false
        for (item in items) {
            current[item.id] = item
            val first = item.id !in seen
            val prior = seen.getOrPut(item.id) { Seen() }
            val active = isActive(item.status)
            val started =
                active &&
                    ((!isActive(prior.status) &&
                        prior.status != "unknown" &&
                        prior.status != "disconnected") ||
                        (item.turn.isNotEmpty() && item.turn != prior.turn))
            if (started || first && active) prior.sequence++
            if (item.group == "B" && active) {
                batch.add(item.id)
                batchUnread.clear()
            }
            if (item.group == "B" && unread[item.id]?.kind == "completed") unread.remove(item.id)
            val request =
                item.requests.ifEmpty {
                    if (item.status == "approval" || item.status == "input")
                        item.status + ":" + item.turn
                    else ""
                }
            val uncertain = item.status == "unknown" || item.status == "disconnected"
            val oldRequest = unread[item.id]
            if (request.isEmpty() && !uncertain && oldRequest?.kind in setOf("approval", "input")) {
                unread.remove(item.id)
            }
            if (request.isNotEmpty() && request != prior.request) {
                prior.sequence++
                val kind = if (item.status == "input") "input" else "approval"
                val note = Notice(item.id, kind, item.id + ":" + request + ":" + prior.sequence)
                unread[item.id] = note
                events.add(note)
            }
            val complete = item.status == "completed"
            val completionToken = item.turn.ifEmpty { "run:" + prior.sequence }
            val completion = complete && !first && completionToken != prior.completedToken
            if (complete) prior.completedToken = completionToken
            if (completion) {
                finishedNow = true
                if (item.group == "A") {
                    val note =
                        Notice(
                            item.id,
                            "completed",
                            item.id + ":done:" + item.turn + ":" + prior.sequence,
                        )
                    unread[item.id] = note
                    events.add(note)
                } else {
                    // A new completed turn can arrive without its short running snapshot.
                    batch.add(item.id)
                }
            }
            if (
                (item.status == "failed" || item.status == "interrupted") &&
                    item.status != prior.status
            ) {
                val note =
                    Notice(
                        item.id,
                        item.status,
                        item.id + ":" + item.status + ":" + item.turn + ":" + prior.sequence,
                    )
                unread[item.id] = note
                events.add(note)
            }
            prior.status = item.status
            prior.turn = item.turn
            if (!uncertain || request.isNotEmpty()) prior.request = request
        }

        // Removal/movement cannot itself announce that the whole batch completed.
        batch.removeAll { current[it]?.group != "B" }
        batchUnread.removeAll { current[it]?.group != "B" }
        unread.keys.retainAll(current.keys)
        seen.keys.retainAll(current.keys)
        batchTotal = batch.size
        batchDone = batch.count { current[it]?.status == "completed" }
        if (finishedNow && batchTotal > 0 && batchDone == batchTotal) {
            batchNumber++
            batchUnread.addAll(batch)
            events.add(Notice("@B", "batch", "batch:" + batchNumber))
            batch.clear()
        }
        return events
    }

    private fun isActive(status: String): Boolean =
        status == "running" || status == "approval" || status == "input"

    // The member dots and aggregate dot always represent the same unread set.
    fun unread(id: String): Notice? =
        unread[id]
            ?: if (id in batchUnread) {
                Notice(id, "completed", "batch:" + batchNumber + ":" + id)
            } else null

    fun batchUnread(): Boolean = batchUnread.isNotEmpty()

    fun batchNoticeKey(): String = if (batchUnread()) "batch:" + batchNumber else ""

    fun batchDone(): Int = batchDone

    fun batchTotal(): Int = batchTotal

    fun acknowledge(id: String) {
        unread.remove(id)
        batchUnread.remove(id)
    }

    fun acknowledgeBatch() {
        for (id in batchUnread) {
            if (unread[id]?.kind == "completed") unread.remove(id)
        }
        batchUnread.clear()
    }

    fun save(): String {
        val properties = Properties()
        for ((id, state) in seen) {
            properties.setProperty("s." + id, state.status)
            properties.setProperty("t." + id, state.turn)
            properties.setProperty("r." + id, state.request)
            properties.setProperty("c." + id, state.completedToken)
            properties.setProperty("q." + id, state.sequence.toString())
        }
        for (notice in unread.values) {
            properties.setProperty("u." + notice.id, notice.kind)
            properties.setProperty("k." + notice.id, notice.key)
        }
        properties.setProperty("batch", batch.joinToString(","))
        properties.setProperty("batchUnread", batchUnread.joinToString(","))
        properties.setProperty("batchNumber", batchNumber.toString())
        return try {
            StringWriter().also { properties.store(it, null) }.toString()
        } catch (_: IOException) {
            ""
        }
    }

    fun restore(value: String?) {
        if (value.isNullOrEmpty()) return
        try {
            val properties = Properties().apply { load(StringReader(value)) }
            for (key in properties.stringPropertyNames()) {
                if (!key.startsWith("s.")) continue
                val id = key.substring(2)
                val state =
                    Seen().apply {
                        status = properties.getProperty(key, "")
                        turn = properties.getProperty("t." + id, "")
                        request = properties.getProperty("r." + id, "")
                        completedToken = properties.getProperty("c." + id, "")
                        sequence = properties.getProperty("q." + id, "0").toLong()
                    }
                seen[id] = state
            }
            for (key in properties.stringPropertyNames()) {
                if (!key.startsWith("u.")) continue
                val id = key.substring(2)
                unread[id] =
                    Notice(id, properties.getProperty(key), properties.getProperty("k." + id, ""))
            }
            batch.addAll(properties.getProperty("batch", "").split(',').filter { it.isNotEmpty() })
            batchUnread.addAll(
                properties.getProperty("batchUnread", "").split(',').filter { it.isNotEmpty() }
            )
            batchNumber = properties.getProperty("batchNumber", "0").toLong()
        } catch (_: IOException) {
            // Keep the previous behavior for unreadable/partial legacy state.
        } catch (_: IllegalArgumentException) {}
    }
}
