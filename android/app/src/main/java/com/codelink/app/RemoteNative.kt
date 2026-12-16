package com.codelink.app

/** Native byte stream. TLS identity and device authorization stay in LinkConnection. */
object RemoteNative {
    init {
        System.loadLibrary("codelink_remote")
    }

    @JvmStatic external fun start(config: String): Long

    @JvmStatic external fun status(handle: Long): String

    @JvmStatic external fun stop(handle: Long)

    @JvmStatic external fun networkChanged(handle: Long)
}
