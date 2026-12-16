@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.codelink.app

import android.app.Activity
import android.content.Intent
import android.hardware.Camera
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

class ScanActivity : Activity(), SurfaceHolder.Callback, Camera.PreviewCallback {
    private var camera: Camera? = null
    @Volatile private var busy = false
    @Volatile private var finished = false
    @Volatile private var destroyed = false
    private var last = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xff192d27.toInt())
            }
        root.addView(
            TextView(this).apply {
                text = "扫描电脑 Code Link 的连接二维码"
                setTextColor(-1)
                setPadding(22, 30, 22, 30)
                textSize = 19f
            }
        )
        val surface = SurfaceView(this)
        root.addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
        surface.holder.addCallback(this)
        setContentView(root)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        try {
            val opened = Camera.open()
            camera = opened
            opened.setDisplayOrientation(90)
            val parameters = opened.parameters
            if (Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE in parameters.supportedFocusModes) {
                parameters.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            }
            opened.parameters = parameters
            opened.setPreviewDisplay(holder)
            opened.setPreviewCallback(this)
            opened.startPreview()
        } catch (error: Exception) {
            Toast.makeText(this, "相机不可用：" + error.message, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        release()
    }

    private fun release() {
        camera?.let {
            it.setPreviewCallback(null)
            it.stopPreview()
            it.release()
        }
        camera = null
    }

    override fun onPreviewFrame(bytes: ByteArray, source: Camera) {
        if (busy || finished || destroyed || System.currentTimeMillis() - last < 250) return
        busy = true
        last = System.currentTimeMillis()
        val size = source.parameters.previewSize
        val copy = bytes.clone()
        Thread {
                try {
                    val luminance =
                        PlanarYUVLuminanceSource(
                            copy,
                            size.width,
                            size.height,
                            0,
                            0,
                            size.width,
                            size.height,
                            false,
                        )
                    val result =
                        MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(luminance)))
                    if (!destroyed && result.text.startsWith("codelink:")) {
                        finished = true
                        runOnUiThread {
                            if (!destroyed && !isFinishing) {
                                setResult(RESULT_OK, Intent().putExtra("invite", result.text))
                                finish()
                            }
                        }
                    }
                } catch (_: Exception) {} finally {
                    busy = false
                }
            }
            .start()
    }

    override fun onDestroy() {
        destroyed = true
        release()
        super.onDestroy()
    }
}
