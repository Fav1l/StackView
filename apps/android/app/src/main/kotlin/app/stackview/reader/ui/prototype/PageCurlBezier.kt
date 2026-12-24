package app.stackview.reader.ui.prototype

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.os.Build
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Clean-room Bezier page-curl (the classic paper-corner model, see docs/research/page-turn-references.md).
 * Independent implementation from the published formulas: no code copied from legado's GPL source.
 * Replaces the iReader-derived cylinder for mode 0 per user's choice ('改用贝塞尔吧').
 *
 * Geometry: touch T drives a quadratic fold (c1/c2), start/end points and vertexes;
 * three paths: cut (page front), reveal (next page), back (lifted back face).
 * Back face is the old page reflected with a Householder matrix about c1.
 */
internal class PageCurlBezierRenderer {
    private val pageRect = RectF()
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mirror = Matrix()

    private data class G(
        val tX: Float, val tY: Float, val cX: Float, val cY: Float,
        val c1x: Float, val c1y: Float, val c2x: Float, val c2y: Float,
        val s1x: Float, val s1y: Float, val s2x: Float, val s2y: Float,
        val e1x: Float, val e1y: Float, val e2x: Float, val e2y: Float,
        val v1x: Float, val v1y: Float, val v2x: Float, val v2y: Float,
        val deg: Float, val foldW: Float, val touchCorner: Float,
    )

    private fun cross(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Pair<Float, Float>? {
        val den = (ax - bx) * (cy - dy) - (ay - by) * (cx - dx)
        if (abs(den) < 1e-5f) return null
        val a = ax * by - ay * bx
        val b = cx * dy - cy * dx
        val x = (a * (cx - dx) - (ax - bx) * b) / den
        val y = (a * (cy - dy) - (ay - by) * b) / den
        if (!x.isFinite() || !y.isFinite()) return null
        return x to y
    }

    private fun geometry(tx: Float, ty: Float, cx: Float, cy: Float, width: Float, height: Float): G? {
        var touchX = tx; var touchY = ty
        val cornerX = cx; val cornerY = cy
        var mx = (touchX + cornerX) * .5f
        var my = (touchY + cornerY) * .5f
        var d1 = cornerX - mx
        if (abs(d1) < .05f) d1 = if (d1 < 0) -.1f else .1f
        var c1x = mx - (cornerY - my) * (cornerY - my) / d1
        var c1y = cornerY
        var d2 = cornerY - my
        if (abs(d2) < .05f) d2 = if (d2 < 0) -.1f else .1f
        var c2x = cornerX
        var c2y = my - (cornerX - mx) * (cornerX - mx) / d2
        var s1x = c1x - (cornerX - c1x) / 2f
        val s1y = cornerY

        // exact boundary re-projection from the classic algorithm: keep s1 on the page
        if (touchX > 0f && touchX < width && (s1x < 0f || s1x > width)) {
            if (s1x < 0f) s1x = width - s1x
            val f1 = abs(cornerX - touchX)
            if (f1 > 1e-4f && s1x > 1e-4f) {
                val f2 = width * f1 / s1x
                touchX = abs(cornerX - f2)
                val f3 = abs(cornerX - touchX) * abs(cornerY - touchY) / f1
                touchY = abs(cornerY - f3)
                mx = (touchX + cornerX) * .5f; my = (touchY + cornerY) * .5f
                d1 = cornerX - mx; if (abs(d1) < .05f) d1 = if (d1 < 0) -.1f else .1f
                c1x = mx - (cornerY - my) * (cornerY - my) / d1; c1y = cornerY
                c2x = cornerX
                d2 = cornerY - my; if (abs(d2) < .05f) d2 = if (d2 < 0) -.1f else .1f
                c2y = my - (cornerX - mx) * (cornerX - mx) / d2
                s1x = c1x - (cornerX - c1x) / 2f
            }
        }
        val s2x = cornerX
        val s2y = c2y - (cornerY - c2y) / 2f
        if (!s1x.isFinite() || !s2y.isFinite()) return null
        val e1 = cross(touchX, touchY, c1x, c1y, s1x, s1y, s2x, s2y) ?: return null
        val e2 = cross(touchX, touchY, c2x, c2y, s1x, s1y, s2x, s2y) ?: return null
        val v1x = (s1x + 2f * c1x + e1.first) / 4f
        val v1y = (2f * c1y + s1y + e1.second) / 4f
        val v2x = (s2x + 2f * c2x + e2.first) / 4f
        val v2y = (2f * c2y + s2y + e2.second) / 4f
        if (!v1x.isFinite() || !v1y.isFinite() || !v2x.isFinite() || !v2y.isFinite()) return null
        val deg = Math.toDegrees(atan2((c1x - cornerX).toDouble(), (c2y - cornerY).toDouble())).toFloat()
        val f1 = abs(((s1x + c1x) / 2f) - c1x)
        val f2 = abs(((s2y + c2y) / 2f) - c2y)
        val fw = min(f1, f2)
        val tc = hypot((touchX - cornerX).toDouble(), (touchY - cornerY).toDouble()).toFloat()
        return G(touchX, touchY, cornerX, cornerY, c1x, c1y, c2x, c2y, s1x, s1y, s2x, s2y, e1.first, e1.second, e2.first, e2.second, v1x, v1y, v2x, v2y, deg, fw, tc)
    }

    private fun clipOut(c: Canvas, p: Path) {
        if (Build.VERSION.SDK_INT >= 26) c.clipOutPath(p)
        else c.clipPath(p, Region.Op.DIFFERENCE)
    }

    fun draw(
        canvas: Canvas, pages: PageCurlBitmaps, progress: Float, forward: Boolean, anchorTop: Boolean,
        width: Float, height: Float, density: Float,
        horizontalDrag: Boolean = false, dragStartX: Float = -1f, paperColor: Int = 0xFFF6F5F3.toInt(),
    ): Boolean {
        val p = progress.coerceIn(0f, 1f)
        if (width <= 0f || height <= 0f) return false
        pageRect.set(0f, 0f, width, height)
        canvas.save(); canvas.clipRect(pageRect)
        if (p <= .002f) { canvas.drawBitmap(pages.base, null, pageRect, null); canvas.restore(); return true }
        if (p >= .998f) { canvas.drawBitmap(pages.reveal, null, pageRect, null); canvas.restore(); return true }
        val cx = if (forward) width else 0f
        val cy = if (anchorTop) 0f else height
        val sx = if (forward) -1f else 1f
        val sy = if (anchorTop) 1f else -1f
        val tx = cx + sx * width * 1.5f * p
        val ty = cy + sy * height * .5f * p
        val g = geometry(tx, ty, cx, cy, width, height)
        if (g == null) { canvas.drawBitmap(pages.base, null, pageRect, null); canvas.restore(); return true }

        val cut = Path().apply {
            moveTo(g.s1x, g.s1y); quadTo(g.c1x, g.c1y, g.e1x, g.e1y)
            lineTo(g.tX, g.tY); lineTo(g.e2x, g.e2y)
            quadTo(g.c2x, g.c2y, g.s2x, g.s2y); lineTo(g.cX, g.cY); close()
        }
        val reveal = Path().apply {
            moveTo(g.s1x, g.s1y); lineTo(g.v1x, g.v1y); lineTo(g.v2x, g.v2y)
            lineTo(g.s2x, g.s2y); lineTo(g.cX, g.cY); close()
        }
        val back = Path().apply {
            moveTo(g.v2x, g.v2y); lineTo(g.v1x, g.v1y); lineTo(g.e1x, g.e1y)
            lineTo(g.tX, g.tY); lineTo(g.e2x, g.e2y); close()
        }

        // L0 — draw current page full, then clear the cut region (avoid clipOutPath, which
        // appears to be a no-op on this Compose nativeCanvas).
        canvas.drawBitmap(pages.base, null, pageRect, null)
        solidPaint.color = paperColor
        canvas.drawPath(cut, solidPaint)

        // L1 — revealed page, clipped to cut ∩ reveal, plus back shadow.
        canvas.save(); val r1 = canvas.clipPath(cut); val r2 = canvas.clipPath(reveal)
        canvas.drawBitmap(pages.reveal, null, pageRect, null)
        drawBackShadow(canvas, g, paperColor, width, height)
        canvas.restore()

        // L2 — the lifted back face: opaque paper, old page mirrored about c1.
        canvas.save(); canvas.clipPath(cut); canvas.clipPath(back)
        solidPaint.color = paperColor; canvas.drawRect(0f, 0f, width, height, solidPaint)
        val dis = hypot((g.cX - g.c1x).toDouble(), (g.c2y - g.cY).toDouble()).toFloat().coerceAtLeast(0.001f)
        val u = (g.cX - g.c1x) / dis
        val v = (g.c2y - g.cY) / dis
        val a = 1f - 2f * v * v; val b = 2f * u * v; val dd = 1f - 2f * u * u
        mirror.setValues(floatArrayOf(a, b, g.c1x - a * g.c1x - b * g.c1y, b, dd, g.c1y - b * g.c1x - dd * g.c1y, 0f, 0f, 1f))
        canvas.save(); canvas.concat(mirror); canvas.drawBitmap(pages.base, null, pageRect, null); canvas.restore()
        drawFolderShadow(canvas, g, paperColor, height)
        canvas.restore()

        // 卷边阴影：沿 cut 轮廓的柔边 + 细折痕（先给可见的卷页边界）
        val edgeSoft = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 16f * density; color = 0x22000000 }
        canvas.drawPath(cut, edgeSoft)
        val edgeLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * density; color = 0x55000000 }
        canvas.drawPath(cut, edgeLine)
        canvas.restore()
        return true
    }

    /** Simple translucent band after the fold on the revealed page. */
    private fun drawBackShadow(c: Canvas, g: G, paperColor: Int, width: Float, height: Float) {
        val w = (g.touchCorner / 4f).coerceAtLeast(8f)
        c.save(); c.rotate(g.deg, g.s1x, g.s1y)
        shadowPaint.shader = LinearGradient(g.s1x, 0f, g.s1x + w, 0f, intArrayOf(0x66000000, 0x00000000), null, Shader.TileMode.CLAMP)
        c.drawRect(g.s1x, 0f, g.s1x + w, height, shadowPaint); c.restore()
    }

    private fun drawFolderShadow(c: Canvas, g: G, paperColor: Int, height: Float) {
        val w = g.foldW.coerceAtLeast(4f).coerceAtMost(80f)
        c.save(); c.rotate(g.deg, g.s1x, g.s1y)
        shadowPaint.shader = LinearGradient(g.s1x, 0f, g.s1x + w, 0f, intArrayOf(0x55000000, 0x00000000), null, Shader.TileMode.CLAMP)
        c.drawRect(g.s1x, 0f, g.s1x + w, height, shadowPaint); c.restore()
    }

    private fun drawFrontShadow(c: Canvas, g: G, cut: Path, width: Float, height: Float) {
        // conservative: a faint 12px edge inside the cut outline near the lift
        val brush = shadowPaint
        brush.shader = LinearGradient(g.c1x - 24f, g.c1y, g.c1x, g.c1y, intArrayOf(0x00000000, 0x30000000), null, Shader.TileMode.CLAMP)
        c.save(); c.clipPath(cut); c.drawRect(0f, 0f, width, height, brush); c.restore()
    }
}
