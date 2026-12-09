package org.ivanivorontsov.stroka.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import org.ivanivorontsov.stroka.res.Wire
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Простое превью 3D-модели каркасом: поворот пальцем, медленное вращение само по себе. */
class WireframeView(ctx: Context, private val wire: Wire) : View(ctx) {
    private var yaw = 0.6f
    private var pitch = -0.4f
    private var lastX = 0f
    private var lastY = 0f
    private var touching = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(120, 200, 255); strokeWidth = 1.5f }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.rgb(24, 26, 30))
        drawWire(c, wire, width, height, yaw, pitch, paint)
        if (!touching) { yaw += 0.01f; postInvalidateOnAnimation() }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { touching = true; lastX = e.x; lastY = e.y; parent?.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_MOVE -> { yaw += (e.x - lastX) / 150f; pitch += (e.y - lastY) / 150f; lastX = e.x; lastY = e.y; invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { touching = false; invalidate() }
        }
        return true
    }

    companion object {
        fun drawWire(c: Canvas, w: Wire, width: Int, height: Int, yaw: Float, pitch: Float, paint: Paint) {
            val v = w.vertices
            if (v.size < 3) return
            var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
            for (i in v.indices step 3) {
                minX = minOf(minX, v[i]); maxX = maxOf(maxX, v[i]); minY = minOf(minY, v[i + 1]); maxY = maxOf(maxY, v[i + 1]); minZ = minOf(minZ, v[i + 2]); maxZ = maxOf(maxZ, v[i + 2])
            }
            val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2; val cz = (minZ + maxZ) / 2
            val size = max(max(maxX - minX, maxY - minY), maxZ - minZ).takeIf { it > 0 } ?: 1f
            val scale = minOf(width, height) * 0.8f / size
            val cyw = cos(yaw); val syw = sin(yaw); val cp = cos(pitch); val spt = sin(pitch)
            val n = v.size / 3
            val px = FloatArray(n); val py = FloatArray(n)
            for (i in 0 until n) {
                val x = v[i * 3] - cx; val y = v[i * 3 + 1] - cy; val z = v[i * 3 + 2] - cz
                val x1 = x * cyw + z * syw; val z1 = -x * syw + z * cyw
                val y1 = y * cp - z1 * spt
                px[i] = width / 2f + x1 * scale; py[i] = height / 2f - y1 * scale
            }
            val e = w.edges
            val pts = FloatArray(e.size * 2)
            var k = 0
            for (i in e.indices step 2) {
                val a = e[i]; val b = e[i + 1]
                if (a >= n || b >= n) continue
                pts[k++] = px[a]; pts[k++] = py[a]; pts[k++] = px[b]; pts[k++] = py[b]
            }
            c.drawLines(pts, 0, k, paint)
            if (e.isEmpty()) for (i in 0 until n) c.drawPoint(px[i], py[i], paint)
        }

        fun thumbnail(w: Wire, size: Int): Bitmap {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.rgb(24, 26, 30))
            drawWire(c, w, size, size, 0.6f, -0.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(120, 200, 255); strokeWidth = 1f })
            return bmp
        }
    }
}
