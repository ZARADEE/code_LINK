package com.codelink.app

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.io.PrintWriter
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * One connection/reminder state per process. Activities subscribe while visible; the service owns
 * its lifetime and state changes run on the main thread.
 */
class LinkRuntime private constructor(private val context: Context) : LinkConnection.Listener {
    private val settings = context.getSharedPreferences("connection", 0)
    @JvmField val presentation = context.getSharedPreferences("terminal-presentation", 0)
    @JvmField
    val reminders = ReminderState().apply { restore(presentation.getString("reminders", "")) }
    @JvmField val link = LinkConnection(context, this)
    private val main = Handler(Looper.getMainLooper())
    private val notices = LinkNotifications(context)
    private val listeners = linkedSetOf<LinkConnection.Listener>()
    private val output = OutputCache()
    private var state: JSONObject? = null
    private var signature = ""
    private var statusText = "尚未连接"
    private var connectionSummary = ""
    private var online = false
    private var started = false
    private var service: LinkService? = null

    fun requested(): Boolean =
        settings.getBoolean("backgroundEnabled", true) && link.pin.isNotEmpty()

    fun start() {
        settings.edit().putBoolean("backgroundEnabled", true).apply()
        context.startForegroundService(
            Intent(context, LinkService::class.java).setAction(LinkService.CONNECT)
        )
    }

    fun ensureStarted() {
        if (requested()) context.startForegroundService(Intent(context, LinkService::class.java))
    }

    fun disconnect() {
        settings.edit().putBoolean("backgroundEnabled", false).apply()
        suspend()
        context.stopService(Intent(context, LinkService::class.java))
    }

    fun activate(owner: LinkService, reconnect: Boolean) {
        service = owner
        connectionSummary = ""
        if (!started || reconnect) {
            started = true
            link.start()
        }
        updateConnection()
    }

    fun detached(owner: LinkService) {
        if (service === owner) {
            service = null
            suspend()
        }
    }

    private fun suspend() {
        started = false
        link.stop()
        online = false
        statusText = "未连接"
        signature = ""
        save()
        for (listener in listeners.toList()) listener.status(statusText, false)
    }

    fun attach(listener: LinkConnection.Listener) {
        listeners.add(listener)
        listener.status(statusText, online)
        snapshot()?.let { listener.message(it) }
    }

    fun detach(listener: LinkConnection.Listener) {
        listeners.remove(listener)
    }

    fun dump(writer: PrintWriter) {
        val ready = CountDownLatch(1)
        val value = arrayOf("{}")
        val read = Runnable {
            try {
                val items = JSONArray()
                val all = visible()
                for (index in 0 until all.length()) {
                    val session = all.optJSONObject(index) ?: continue
                    items.put(
                        JSONObject()
                            .put("id", session.optString("id"))
                            .put("group", groupOf(session))
                            .put("status", session.optString("status"))
                            .put(
                                "unread",
                                reminders.unread(SessionCatalog.reminderId(session)) != null,
                            )
                    )
                }
                value[0] =
                    JSONObject()
                        .put("online", online)
                        .put("started", started)
                        .put("status", statusText)
                        .put("remoteAddressSaved", link.remotePeer.isNotEmpty())
                        .put("visibleActivities", listeners.size)
                        .put("selected", state?.optString("selected") ?: "")
                        .put("cachedOutputLength", output.text().length)
                        .put(
                            "cachedOutputSha256",
                            LinkConnection.hex(
                                MessageDigest.getInstance("SHA-256")
                                    .digest(output.text().toByteArray(Charsets.UTF_8))
                            ),
                        )
                        .put("batchUnread", reminders.batchUnread())
                        .put("batchNoticeKey", reminders.batchNoticeKey())
                        .put("terminals", items)
                        .put("transport", link.mode)
                        .put("activeTransport", link.activeTransport())
                        .put("policy", JSONObject(link.policy.save()))
                        .put("attempts", JSONArray(link.attempts))
                        .put("remote", link.remoteStatus())
                        .toString()
            } catch (_: Exception) {} finally {
                ready.countDown()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) read.run() else main.post(read)
        try {
            ready.await(3, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        writer.println("CodeLinkRuntime=" + value[0])
    }

    fun snapshot(): JSONObject? {
        val cached = state ?: return null
        return try {
            JSONObject(cached.toString()).put("reset", true).put("output", output.text())
        } catch (_: JSONException) {
            null
        }
    }

    override fun status(text: String, connected: Boolean) {
        main.post {
            if (!started) return@post
            statusText = text
            online = connected
            if (!connected) signature = ""
            updateConnection()
            for (listener in listeners.toList()) listener.status(text, connected)
        }
    }

    override fun message(msg: JSONObject) {
        main.post {
            if (!started) return@post
            if (msg.optString("type") == "state") {
                state = msg
                output.accept(
                    msg.optString("selected"),
                    msg.optString("output"),
                    msg.optBoolean("reset"),
                )
                refreshReminders()
                updateConnection()
            }
            for (listener in listeners.toList()) listener.message(msg)
        }
    }

    fun visible(): JSONArray = SessionCatalog.visible(state)

    fun prefKey(session: JSONObject): String =
        link.pin +
            ":" +
            if (session.optString("kind") == "observer") {
                "window:" +
                    session.optLong("observedWindowHandle") +
                    ":" +
                    session.optInt("observedProcessId")
            } else session.optString("id")

    fun groupOf(session: JSONObject): String =
        presentation.getString("group:" + prefKey(session), "B") ?: "B"

    fun displayName(session: JSONObject): String =
        presentation.getString("name:" + prefKey(session), "").orEmpty().ifEmpty {
            session.optString("name")
        }

    fun presentationChanged() {
        signature = ""
        refreshReminders()
        updateConnection()
    }

    private fun refreshReminders() {
        if (!online || state == null) return
        val sessions = visible()
        val items = arrayListOf<ReminderState.Item>()
        val nextSignature = JSONArray()
        val targets = hashMapOf<String, JSONObject>()
        for (index in 0 until sessions.length()) {
            val session = sessions.optJSONObject(index) ?: continue
            val id = SessionCatalog.reminderId(session)
            targets[id] = session
            val requests = session.optJSONArray("approvals")
            val ids = arrayListOf<String>()
            if (requests != null) {
                for (requestIndex in 0 until requests.length()) requests
                    .optJSONObject(requestIndex)
                    ?.let { ids.add(it.optString("id")) }
            }
            ids.sort()
            val token =
                if (session.optString("kind") == "observer")
                    session.optLong("activityCycle").toString()
                else session.optString("turnId")
            val group = groupOf(session)
            val status = session.optString("status")
            val request = ids.joinToString(",")
            items.add(ReminderState.Item(id, group, status, token, request))
            nextSignature.put(JSONArray(listOf(id, group, status, token, request)))
        }
        if (nextSignature.toString() == signature) return
        signature = nextSignature.toString()
        val oldBatch = reminders.batchNoticeKey()
        val events = reminders.update(items, true)
        save()
        if (oldBatch != reminders.batchNoticeKey()) notices.cancel(oldBatch)
        notices.prune(reminders)
        for (notice in events) {
            val target = targets[notice.id]
            val name =
                if (notice.id == "@B") "B 组" else if (target == null) "命令行" else displayName(target)
            notices.show(notice, name)
            try {
                val event =
                    JSONObject()
                        .put("type", "notice")
                        .put("sessionId", notice.id)
                        .put("noticeKey", notice.key)
                        .put("text", name + " · " + LinkNotifications.label(notice.kind))
                for (listener in listeners.toList()) listener.message(event)
            } catch (_: JSONException) {}
        }
    }

    fun acknowledge(id: String) {
        val session = SessionCatalog.session(state, id)
        val target = if (session == null) id else SessionCatalog.reminderId(session)
        val oldBatch = reminders.batchNoticeKey()
        reminders.unread(target)?.let { notices.cancel(it.key) }
        reminders.acknowledge(target)
        afterAcknowledgement(oldBatch)
    }

    fun acknowledgeBatch() {
        val oldBatch = reminders.batchNoticeKey()
        reminders.acknowledgeBatch()
        afterAcknowledgement(oldBatch)
    }

    private fun afterAcknowledgement(oldBatch: String) {
        if (oldBatch != reminders.batchNoticeKey()) notices.cancel(oldBatch)
        notices.prune(reminders)
        save()
    }

    private fun save() {
        presentation.edit().putString("reminders", reminders.save()).apply()
    }

    private fun updateConnection() {
        if (service == null) return
        var running = 0
        var waiting = 0
        val all = visible()
        for (index in 0 until all.length()) {
            val session = all.optJSONObject(index) ?: continue
            when (session.optString("status")) {
                "running" -> running++
                "approval",
                "input" -> waiting++
            }
        }
        val text =
            if (online) link.modeLabel() + " 已连接 · " + running + " 个运行中 · " + waiting + " 个待处理"
            else statusText
        if (text != connectionSummary) {
            connectionSummary = text
            notices.updateConnection(text)
        }
    }

    companion object {
        private var instance: LinkRuntime? = null

        @JvmStatic
        fun get(context: Context): LinkRuntime =
            synchronized(LinkRuntime::class.java) {
                instance ?: LinkRuntime(context.applicationContext).also { instance = it }
            }
    }
}
