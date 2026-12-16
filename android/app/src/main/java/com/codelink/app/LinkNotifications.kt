package com.codelink.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log

/** System notifications are independent of the terminal Activity. */
class LinkNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannel(
            NotificationChannel(CONNECTION, "后台连接", NotificationManager.IMPORTANCE_LOW).apply {
                description = "保持与电脑连接；任务提醒使用独立横幅"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(COMPLETED, "任务完成横幅", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "A 组逐个完成、B 组全部完成时提醒"
                enableVibration(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(REQUESTS, "需要处理", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
            }
        )
    }

    private fun open(target: String, key: String): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java)
                .setAction("com.codelink.OPEN." + key)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (target.isNotEmpty()) intent.putExtra("notice-session", target)
        return PendingIntent.getActivity(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun connection(text: String): Notification {
        val stop =
            PendingIntent.getService(
                context,
                0,
                Intent(context, LinkService::class.java).setAction(LinkService.STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val builder =
            Notification.Builder(context, CONNECTION)
                .setSmallIcon(R.drawable.notification_link)
                .setContentTitle("Code Link · 后台连接")
                .setContentText(text)
                .setContentIntent(open("", "connection"))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(Notification.Action.Builder(null, "断开连接", stop).build())
        if (Build.VERSION.SDK_INT >= 31)
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return builder.build()
    }

    fun updateConnection(text: String) {
        manager.notify(SERVICE_ID, connection(text))
    }

    fun show(note: ReminderState.Notice, name: String) {
        if (
            Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0
        )
            return
        val complete = note.kind == "completed" || note.kind == "batch"
        val data =
            Bundle().apply {
                putString("codelink.event", note.key)
                putString("codelink.target", note.id)
                putString("codelink.kind", note.kind)
            }
        val notification =
            Notification.Builder(context, if (complete) COMPLETED else REQUESTS)
                .setSmallIcon(R.drawable.notification_link)
                .setContentTitle(name)
                .setContentText(label(note.kind))
                .setContentIntent(open(note.id, note.key))
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setCategory(
                    if (complete) Notification.CATEGORY_STATUS else Notification.CATEGORY_REMINDER
                )
                .addExtras(data)
                .build()
        manager.notify(TAG, note.key.hashCode(), notification)
        Log.i("CodeLinkNotice", "posted " + note.kind + " target=" + note.id)
    }

    fun cancel(key: String) {
        if (key.isNotEmpty()) {
            manager.cancel(TAG, key.hashCode())
            manager.cancel(key.hashCode())
        }
    }

    fun prune(reminders: ReminderState) {
        for (notification in manager.activeNotifications) {
            val target = notification.notification.extras.getString("codelink.target", "").orEmpty()
            if (target.isEmpty()) continue
            val key = notification.notification.extras.getString("codelink.event", "").orEmpty()
            val unread = reminders.unread(target)
            val obsolete =
                if (target == "@B") key != reminders.batchNoticeKey()
                else unread == null || unread.key != key
            if (obsolete) manager.cancel(notification.tag, notification.id)
        }
    }

    companion object {
        const val CONNECTION = "connection"
        const val COMPLETED = "completed_banner_v2"
        const val REQUESTS = "requests"
        const val TAG = "task"
        const val SERVICE_ID = 47632

        @JvmStatic
        fun label(kind: String): String =
            when (kind) {
                "batch" -> "本轮任务全部完成"
                "completed" -> "本轮完成"
                "approval" -> "等待你的授权"
                "input" -> "等待你的回答"
                "failed" -> "执行失败"
                "interrupted" -> "任务已中断"
                else -> kind
            }
    }
}
