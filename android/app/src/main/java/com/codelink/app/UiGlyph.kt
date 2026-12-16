@file:Suppress("OVERRIDE_DEPRECATION")

package com.codelink.app

import android.graphics.*
import android.graphics.drawable.Drawable

/** Small native line icons, shared by navigation and connection cards. */
internal class UiGlyph(private val name: String, private val color: Int) : Drawable() {
    private val paint = Paint(3)

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        paint.setColor(color)
        paint.setStrokeWidth(1.6f)
        paint.setStyle(Paint.Style.STROKE)
        paint.setStrokeCap(Paint.Cap.ROUND)
        paint.setStrokeJoin(Paint.Join.ROUND)
        when (name) {
            "terminal" -> {
                rect(canvas, 3f, 4f, 21f, 20f, 3f)
                path(canvas, 7f, 9f, 10f, 12f, 7f, 15f)
                line(canvas, 13f, 15f, 17f, 15f)
            }
            "devices",
            "phone" -> {
                rect(canvas, 6f, 2f, 18f, 22f, 3f)
                line(canvas, 10f, 18f, 14f, 18f)
            }
            "monitor" -> {
                rect(canvas, 2f, 3f, 22f, 17f, 2f)
                line(canvas, 12f, 17f, 12f, 21f)
                line(canvas, 8f, 21f, 16f, 21f)
            }
            "workspace" ->
                for (y in intArrayOf(3, 14)) for (x in intArrayOf(3, 14)) rect(
                    canvas,
                    x.toFloat(),
                    y.toFloat(),
                    (x + 7).toFloat(),
                    (y + 7).toFloat(),
                    1.4f,
                )
            "settings" -> {
                canvas.drawCircle(12f, 12f, 4f, paint)
                for (i in 0..7) {
                    val a = i * Math.PI / 4
                    line(
                        canvas,
                        12 + Math.cos(a).toFloat() * 8,
                        12 + Math.sin(a).toFloat() * 8,
                        12 + Math.cos(a).toFloat() * 10,
                        12 + Math.sin(a).toFloat() * 10,
                    )
                }
                canvas.drawCircle(12f, 12f, 8f, paint)
            }
            "messages" -> {
                path(canvas, 5f, 17f, 5f, 9f, 7f, 5f, 12f, 3f, 17f, 5f, 19f, 9f, 19f, 17f, 5f, 17f)
                line(canvas, 10f, 21f, 14f, 21f)
            }
            "link" -> {
                path(canvas, 9f, 15f, 5f, 19f, 2f, 16f, 3f, 12f, 8f, 7f, 12f, 7f)
                path(canvas, 15f, 9f, 19f, 5f, 22f, 8f, 21f, 12f, 16f, 17f, 12f, 17f)
                line(canvas, 8f, 16f, 16f, 8f)
            }
            "scan" -> {
                path(canvas, 8f, 3f, 3f, 3f, 3f, 8f)
                path(canvas, 16f, 3f, 21f, 3f, 21f, 8f)
                path(canvas, 3f, 16f, 3f, 21f, 8f, 21f)
                path(canvas, 16f, 21f, 21f, 21f, 21f, 16f)
                line(canvas, 3f, 12f, 21f, 12f)
            }
            "shield" -> {
                path(canvas, 12f, 2f, 20f, 5f, 19f, 15f, 12f, 22f, 5f, 15f, 4f, 5f, 12f, 2f)
                path(canvas, 8f, 11f, 11f, 14f, 16f, 9f)
            }
            "check" -> path(canvas, 5f, 12f, 10f, 17f, 20f, 6f)
            "back" -> path(canvas, 14f, 5f, 7f, 12f, 14f, 19f)
            "more" ->
                for (x in intArrayOf(5, 12, 19)) canvas.drawCircle(x.toFloat(), 12f, .8f, paint)
            "expand" -> {
                path(canvas, 8f, 3f, 3f, 3f, 3f, 8f)
                path(canvas, 16f, 3f, 21f, 3f, 21f, 8f)
                path(canvas, 3f, 16f, 3f, 21f, 8f, 21f)
                path(canvas, 16f, 21f, 21f, 21f, 21f, 16f)
            }
            "refresh" -> {
                path(canvas, 20f, 5f, 20f, 11f, 14f, 11f)
                path(canvas, 4f, 19f, 4f, 13f, 10f, 13f)
                canvas.drawArc(4f, 4f, 20f, 20f, 205f, 150f, false, paint)
                canvas.drawArc(4f, 4f, 20f, 20f, 25f, 150f, false, paint)
            }
            "send" -> {
                path(canvas, 22f, 2f, 15f, 22f, 11f, 13f, 2f, 9f, 22f, 2f)
                line(canvas, 11f, 13f, 17f, 7f)
            }
            else -> {
                line(canvas, 5f, 12f, 19f, 12f)
                path(canvas, 14f, 7f, 19f, 12f, 14f, 17f)
            }
        }
        canvas.restore()
    }

    private fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float) {
        c.drawRoundRect(l, t, r, b, radius, radius, paint)
    }

    private fun line(c: Canvas, x: Float, y: Float, a: Float, b: Float) {
        c.drawLine(x, y, a, b, paint)
    }

    private fun path(c: Canvas, vararg points: Float) {
        val p = Path()
        p.moveTo(points[0], points[1])
        var i = 2
        while (i < points.size) {
            p.lineTo(points[i], points[i + 1])
            i += 2
        }
        c.drawPath(p, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.setAlpha(alpha)
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.setColorFilter(filter)
    }

    override fun getOpacity(): Int {
        return PixelFormat.TRANSLUCENT
    }
}
