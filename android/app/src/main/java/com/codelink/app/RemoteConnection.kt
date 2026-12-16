package com.codelink.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.SystemClock
import java.io.Closeable
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/** Owns one connection generation, its native endpoint and its network callback. */
internal class RemoteConnection
@Throws(IOException::class)
constructor(context: Context, identity: String, peer: String, relays: String) : Closeable {
    private val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val network = manager.activeNetwork
    private val dns = dns(manager.getLinkProperties(network)).toString()
    private var handle = 0L
    private var closed = false
    private var registered = false
    private var socket: Closeable? = null
    private val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(next: Network) {
                if (next != network) close() else changed()
            }

            override fun onLost(lost: Network) {
                if (lost == network) close()
            }

            override fun onLinkPropertiesChanged(next: Network, properties: LinkProperties) {
                if (next == network && dns(properties).toString() != dns) close() else changed()
            }
        }

    init {
        try {
            val config =
                JSONObject()
                    .put("role", "client")
                    .put("secret", identity)
                    .put("peer", peer)
                    .put("relays", JSONArray(relays))
                    .put("dnsServers", JSONArray(dns))
            handle = RemoteNative.start(config.toString())
            if (handle == 0L) throw IOException("Remote transport configuration failed")
            synchronized(this) {
                manager.registerDefaultNetworkCallback(callback)
                registered = true
            }
        } catch (error: LinkageError) {
            close()
            throw IOException("This APK does not include a remote library for this device", error)
        } catch (error: Exception) {
            close()
            throw IOException(error.message, error)
        }
    }

    @Synchronized
    private fun changed() {
        if (!closed && handle != 0L) RemoteNative.networkChanged(handle)
    }

    @Synchronized
    @Throws(IOException::class)
    fun attach(value: Closeable): Closeable {
        if (closed) {
            value.close()
            throw IOException("Remote connection closed")
        }
        socket = value
        return this
    }

    @Throws(Exception::class)
    fun port(): Int {
        val until = SystemClock.elapsedRealtime() + 35_000
        while (SystemClock.elapsedRealtime() < until) {
            val state =
                synchronized(this) {
                    if (closed) throw IOException("Network changed; reconnecting")
                    JSONObject(RemoteNative.status(handle))
                }
            if (state.optString("state") == "error") throw IOException(state.optString("error"))
            if (state.optInt("port") > 0) return state.getInt("port")
            Thread.sleep(100)
        }
        throw IOException("Remote transport startup timed out")
    }

    @Synchronized
    fun snapshot(): JSONObject =
        try {
            JSONObject(if (closed) "{\"state\":\"stopped\"}" else RemoteNative.status(handle))
        } catch (_: Exception) {
            JSONObject()
        }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        try {
            socket?.close()
        } catch (_: IOException) {}
        if (handle != 0L) {
            RemoteNative.stop(handle)
            handle = 0
        }
        if (registered) {
            manager.unregisterNetworkCallback(callback)
            registered = false
        }
    }

    private fun dns(properties: LinkProperties?): JSONArray =
        JSONArray().apply { properties?.dnsServers?.forEach { put(it.hostAddress) } }
}
