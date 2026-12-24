package app.stackview.reader.ui.prototype

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Web-page wave used by the simulated page turn. Ported (MIT) from AzukiReader-Next's
 * GoogleCurlGeometry / GoogleCurlRenderer, which adapt karankalsi/PlayLikeCurl.
 * See docs/licenses/PlayLikeCurl-MIT.txt for the upstream permission notice.
 *
 * The host renders the sheet page into a Bitmap; this class only computes mesh
 * vertices and draws the curled sheet + trailing shadow onto an Android Canvas.
 */
internal class PageCurlWaveGeometry(private val radiusFraction: Float) {
    private val peakAmplitude = radiusFraction.toDouble() * 2.25
    private val exitTravel: Double
    private var travel = 0.0
    private var amplitude = 0.0
    private var movement = 0.0
    private var columnU = Float.NaN
    private var columnPerspective = 1.0
    private var columnX = 0.0
    private var columnBrightness = 255

    init {
        require(radiusFraction.isFinite() && radiusFraction in 0.005f..0.3f)
        var low = 0.0
        var high = 1.05
        repeat(48) {
            val middle = (low + high) * 0.5
            val a = peakAmplitude * minOf(1.0, middle * 5.0)
            val m = maxOf(0.0, middle - 0.05)
            val z = depth(1.0, middle, a)
            val right = (0.5 - a - m) * 2.0 / (2.0 - z) + 0.5
            if (right > 0.0) low = middle else high = middle
        }
        exitTravel = high
    }

    fun update(controlProgress: Float) {
        travel = exitTravel * controlProgress.coerceIn(0f, 1f)
        amplitude = peakAmplitude * minOf(1.0, travel * 5.0)
        movement = maxOf(0.0, travel - 0.05)
        columnU = Float.NaN
    }

    /** Writes a material point; returns the reference front-face brightness. */
    fun project(u: Float, v: Float, width: Float, height: Float, vertices: FloatArray, offset: Int): Int {
        if (u != columnU) {
            val z = depth(u.toDouble(), travel, amplitude)
            columnPerspective = 2.0 / (2.0 - z)
            columnX = (u * (1.0 - amplitude) - movement - 0.5) * columnPerspective + 0.5
            columnBrightness = (255.0 - z * 90.0).roundToInt().coerceIn(0, 255)
            columnU = u
        }
        vertices[offset] = (columnX * width).toFloat()
        vertices[offset + 1] = (((v - 0.5) * columnPerspective + 0.5) * height).toFloat()
        return columnBrightness
    }

    private fun depth(u: Double, t: Double, a: Double) =
        a * (sin(PI / 0.60 * (u - t)) + 1.1)
}

internal class PageCurlWaveRenderer {
    private val columns = 64
    private val rows = 48
    private val wave = PageCurlWaveGeometry(0.08f)
    private val vertices = FloatArray((columns + 1) * (rows + 1) * 2)
    private val colors = IntArray(vertices.size / 2)
    private val texture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pageRect = RectF()

    fun draw(canvas: Canvas, sheet: Bitmap, forward: Boolean, progress: Float, width: Float, height: Float, density: Float): Boolean {
        val p = progress.coerceIn(0f, 1f)
        if (width <= 0f || height <= 0f) return false
        pageRect.set(0f, 0f, width, height)
        if (p <= 0f) {
            canvas.drawBitmap(sheet, null, pageRect, texture)
            return true
        }
        if (p >= 1f) return true
        wave.update(if (forward) p else 1f - p)
        var edge = Float.NEGATIVE_INFINITY
        for (column in 0..columns) {
            val u = column.toFloat() / columns
            val brightness = wave.project(u, 0f, width, height, vertices, column * 2)
            val color = Color.rgb(brightness, brightness, brightness)
            colors[column] = color
            edge = maxOf(edge, vertices[column * 2])
            for (row in 1..rows) {
                val index = row * (columns + 1) + column
                wave.project(u, row.toFloat() / rows, width, height, vertices, index * 2)
                colors[index] = color
            }
        }
        val shadowWidth = (22f * density).coerceAtLeast(0.001f)
        val alpha = (255 * 0.25f * (edge / width).coerceIn(0f, 1f)).toInt()
        shadow.shader = LinearGradient(edge, 0f, edge + shadowWidth, 0f, Color.argb(alpha, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(edge, 0f, edge + shadowWidth, height, shadow)
        canvas.drawBitmapMesh(sheet, columns, rows, vertices, 0, colors, 0, texture)
        return true
    }
}
