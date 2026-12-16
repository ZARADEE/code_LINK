package com.codelink.app

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import java.io.FileDescriptor
import java.io.PrintWriter

/** User-visible device connection, independent of Activity lifecycle. */
class LinkService : Service() {
    private lateinit var runtime: LinkRuntime
    private var wake: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        runtime = LinkRuntime.get(this)
        val notices = LinkNotifications(this)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                LinkNotifications.SERVICE_ID,
                notices.connection("正在连接电脑"),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else startForeground(LinkNotifications.SERVICE_ID, notices.connection("正在连接电脑"))
        // Held only for explicitly enabled continuous connection. The visible
        // notification offers a stop action; destruction releases this lock.
        wake =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CodeLink:LocalConnection")
                .apply {
                    setReferenceCounted(false)
                    acquire()
                }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            runtime.disconnect()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!runtime.requested()) {
            stopSelf()
            return START_NOT_STICKY
        }
        runtime.activate(this, intent?.action == CONNECT)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun dump(fd: FileDescriptor?, writer: PrintWriter, args: Array<out String>?) {
        runtime.dump(writer)
    }

    override fun onDestroy() {
        runtime.detached(this)
        wake?.let { if (it.isHeld) it.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val CONNECT = "com.codelink.CONNECT"
        const val STOP = "com.codelink.STOP"
    }
}
