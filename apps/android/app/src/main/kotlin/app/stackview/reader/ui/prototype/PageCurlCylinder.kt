package app.stackview.reader.ui.prototype

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt


// Runtime-measured horizontal-drag response (iReader 8.7.5.2, 1080×1920), §3.3:
// p is the horizontal drag fraction (=-totalX/width), plateau & shadow in px @1080 width.
private val CURL_P = floatArrayOf(
    0.1917f, 0.2407f, 0.2787f, 0.3185f, 0.3593f, 0.3972f, 0.4379f, 0.4787f, 0.5167f, 0.5574f,
    0.5954f, 0.6352f, 0.6759f, 0.7139f, 0.7574f, 0.7972f, 0.8083f, 0.851f,
)
private val CURL_PLATEAU = floatArrayOf(24f, 36f, 41f, 44f, 48f, 52f, 59f, 63f, 65f, 84f, 105f, 126f, 148f, 169f, 192f, 213f, 219f, 242f)
private val CURL_SHADOW = floatArrayOf(129f, 142f, 157f, 173f, 191f, 207f, 221f, 237f, 254f, 258f, 257f, 258f, 258f, 257f, 257f, 259f, 258f, 258f)
private fun curlTable(values: FloatArray, p: Float, below: Float, above: Float): Float {
    if (p <= CURL_P[0]) return below
    if (p >= CURL_P.last()) return above
    for (i in 1 until CURL_P.size) {
        if (p <= CURL_P[i]) {
            val t = (p - CURL_P[i - 1]) / (CURL_P[i] - CURL_P[i - 1])
            return values[i - 1] + (values[i] - values[i - 1]) * t
        }
    }
    return above
}

internal data class PageCurlBitmaps(val base: Bitmap, val reveal: Bitmap)

/**
 * iReader simulation page-turn, clean-room implementation from the native static analysis.
 *
 * Source of the maths: docs/research/ireader-pageturn-native-deep.md (mode 1):
 * - R = clamp(D/π, W/10, W/5); D = |touch − anchor|;
 * - A = anchor + ((D+πR)/(2D))·(touch−anchor);
 * - P1 = (A.x − (anchor.y−A.y)²/(anchor.x−A.x), anchor.y),
 *   P2 = (anchor.x, A.y − (anchor.x−A.x)²/(anchor.y−A.y));
 * - vertex distance t to the fold line: d' = R·sin(t/R) for t ≤ πR, else πR − t;
 * - drawBitmapMesh on a subdivision grid; rotated linear-gradient band ±1.5R.
 *
 * iReader's exact zone→anchor table and its animation clock were not recovered, so the
 * touch path below is our own progress-driven approximation (not claimed as its numbers).
 * Unlike the old MIT vertical wave, this produces a real folded sheet: the mesh flips
 * vertices past the fold, so the base bitmap turns over and its back reads mirrored.
 */
internal class PageCurlCylinderRenderer {
    private var meshW = 0
    private var meshH = 0
    private var vertices = FloatArray(0)
    private val pageRect = RectF()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shadowShader: LinearGradient? = null
    private var shadowShaderR = -1f
    private val creasePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backfacePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowBandPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * Horizontal drag: iReader's measured straight vertical fold. Old page left of the
     * fold is pixel-identical to its original; right side is crease → mirrored old-page
     * ghost strip (30% ink) → shadow trough → untouched new page. Values are the runtime
     * measurements (56px offset, 24px crease, plateau/shadow tables, 58% shadow trough).
     */
    private fun drawHorizontalFold(canvas: Canvas, pages: PageCurlBitmaps, p: Float, startX: Float, width: Float, height: Float, paperColor: Int) {
        val s = width / 1080f
        val touchX = startX - p * width
        val fold = (touchX - 56f * s).coerceIn(0f, width)
        val creaseW = 24f * s
        val plateau = curlTable(CURL_PLATEAU, p, below = 0f, above = 242f) * s
        val shadowW = curlTable(CURL_SHADOW, p, below = CURL_SHADOW[0] * (p / CURL_P[0]).coerceIn(0f, 1f), above = 258f) * s
        val x0 = (fold + creaseW).coerceAtMost(width)
        val x1 = (x0 + plateau).coerceAtMost(width)
        pageRect.set(0f, 0f, width, height)
        canvas.drawBitmap(pages.reveal, null, pageRect, null)
        // old page front — clipped exactly at the fold, no mesh warp
        if (fold > 0f) {
            canvas.save()
            canvas.clipRect(0f, 0f, fold, height)
            canvas.drawBitmap(pages.base, null, pageRect, null)
            canvas.restore()
        }
        // iReader shows the new page only from the shadow start; cover the crease + backface
        // strip with paper colour first so the new page's text cannot bleed through.
        if (x1 > fold) {
            solidPaint.color = paperColor
            canvas.drawRect(fold, 0f, x1, height, solidPaint)
        }
        // 24px crease: transparent at the fold → dark (≈46%) at the hard right edge
        if (fold < width) {
            creasePaint.shader = LinearGradient(
                fold, 0f, fold + creaseW, 0f,
                intArrayOf(0x00000000 or (paperColor and 0xFFFFFF), 0x76000000 or (paperColor and 0xFFFFFF)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(fold, 0f, (fold + creaseW).coerceAtMost(width), height, creasePaint)
        }
        // Opaque paper strip hides the new page, then the whole old page is drawn
        // horizontally flipped at 30% alpha as the back face ghost (measured 1:1 fliplr).
        if (x1 > x0) {
            solidPaint.color = paperColor
            canvas.drawRect(x0, 0f, x1, height, solidPaint)
            canvas.save()
            canvas.clipRect(x0, 0f, x1, height)
            canvas.translate(width, 0f)
            canvas.scale(-1f, 1f)
            backfacePaint.alpha = 77
            canvas.drawBitmap(pages.base, null, pageRect, backfacePaint)
            canvas.restore()
        }
        // measured shadow trough (peak 58% in, ~37% darker) over the new page
        if (shadowW > 0.5f && x1 < width) {
            shadowBandPaint.shader = LinearGradient(
                x1, 0f, x1 + shadowW, 0f,
                intArrayOf(0x00000000 or (paperColor and 0xFFFFFF), 0x2F000000 or (paperColor and 0xFFFFFF), 0x5C000000 or (paperColor and 0xFFFFFF), 0x03000000 or (paperColor and 0xFFFFFF)),
                floatArrayOf(0f, 0.44f, 0.58f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(x1, 0f, (x1 + shadowW).coerceAtMost(width), height, shadowBandPaint)
        }
    }

    fun draw(
        canvas: Canvas,
        pages: PageCurlBitmaps,
        progress: Float,
        forward: Boolean,
        anchorTop: Boolean,
        width: Float,
        height: Float,
        density: Float,
        horizontalDrag: Boolean = false,
        dragStartX: Float = -1f,
        paperColor: Int = Color.WHITE,
    ): Boolean {
        val p = progress.coerceIn(0f, 1f)
        if (width <= 0f || height <= 0f) return false
        pageRect.set(0f, 0f, width, height)
        canvas.save()
        canvas.clipRect(pageRect)
        if (p <= 0.001f) {
            canvas.drawBitmap(pages.base, null, pageRect, null)
            canvas.restore(); return true
        }
        if (p >= 0.999f) {
            canvas.drawBitmap(pages.reveal, null, pageRect, null)
            canvas.restore(); return true
        }
        if (horizontalDrag && forward && dragStartX >= 0f) {
            drawHorizontalFold(canvas, pages, p, dragStartX, width, height, paperColor)
            canvas.restore()
            return true
        }

        // Anchor: iReader's recovered anchors are on the left/top; for a forward turn we
        // mirror the whole frame to put it at the (top|bottom)-right corner.
        val anchorX = if (forward) width else 0f
        val anchorY = if (anchorTop) 0f else height
        val dirX = if (forward) -1f else 1f
        val dirY = if (anchorTop) 1f else -1f
        val touchX = anchorX + dirX * width * 1.05f * p
        val touchY = anchorY + dirY * height * 0.70f * p
        val ddx = touchX - anchorX
        val ddy = touchY - anchorY
        val d = hypot(ddx.toDouble(), ddy.toDouble()).toFloat()
        if (d < 0.01f) {
            canvas.drawBitmap(pages.base, null, pageRect, null)
            canvas.restore(); return true
        }
        val lo = width * 0.10f
        val hi = width * 0.20f
        val radius = if (d < PI.toFloat() * lo) lo else min(d / PI.toFloat(), hi)
        val k = (d + PI.toFloat() * radius) / (2f * d)
        val ax = anchorX + k * ddx
        val ay = anchorY + k * ddy
        val denX = anchorX - ax
        val denY = anchorY - ay
        if (abs(denX) < 0.01f || abs(denY) < 0.01f) {
            canvas.drawBitmap(pages.base, null, pageRect, null)
            canvas.restore(); return true
        }
        val x1 = ax - (denY * denY) / denX
        val y1 = anchorY
        val x2 = anchorX
        val y2 = ay - (denX * denX) / denY
        val foldDx = x2 - x1
        val foldDy = y2 - y1
        val nLen = sqrt(foldDx * foldDx + foldDy * foldDy)
        if (!nLen.isFinite() || nLen < 0.001f) {
            canvas.drawBitmap(pages.base, null, pageRect, null)
            canvas.restore(); return true
        }
        val n2 = nLen * nLen
        val qAnchor = foldDy * (anchorX - x1) - foldDx * (anchorY - y1)
        val piR = PI.toFloat() * radius

        val cell = 14f * density.coerceAtLeast(1f)
        val mw = ceil(width / cell).toInt().coerceIn(6, 96)
        val mh = ceil(height / cell).toInt().coerceIn(6, 160)
        if (mw != meshW || mh != meshH) {
            meshW = mw; meshH = mh
            vertices = FloatArray((mw + 1) * (mh + 1) * 2)
        }
        var vi = 0
        var maxT = 0f
        for (j in 0..mh) {
            val sy = height * j / mh
            for (i in 0..mw) {
                val sx = width * i / mw
                val q = foldDy * (sx - x1) - foldDx * (sy - y1)
                if (q * qAnchor <= 0f) {
                    vertices[vi] = sx; vertices[vi + 1] = sy; vi += 2; continue
                }
                val t = abs(q) / nLen
                if (t > maxT) maxT = t
                val inv = q / n2
                val fx = sx - foldDy * inv
                val fy = sy + foldDx * inv
                val dprime = if (t <= piR) radius * sin(t / radius) else piR - t
                val scale = if (t > 0.0001f) dprime / t else 1f
                vertices[vi] = fx + (sx - fx) * scale
                vertices[vi + 1] = fy + (sy - fy) * scale
                vi += 2
            }
        }

        // Underneath page, then the curled sheet. Vertices past πR turn over: the same
        // base bitmap naturally reads mirrored on the back of the lifted sheet.
        canvas.drawBitmap(pages.reveal, null, pageRect, null)
        canvas.drawBitmapMesh(pages.base, mw, mh, vertices, 0, null, 0, null)

        // The native shadow is a rotated linear gradient band, not a blur. The exact
        // colours/alpha were not recovered; this is a tuned neutral approximation.
        val angle = Math.toDegrees(atan2(foldDy.toDouble(), foldDx.toDouble())).toFloat()
        val mx = (x1 + x2) * 0.5f
        val my = (y1 + y2) * 0.5f
        val span = radius * 1.5f
        val halfLen = (hypot(foldDx.toDouble(), foldDy.toDouble()).toFloat() * 0.5f).coerceAtLeast(width)
        canvas.save()
        canvas.rotate(angle, mx, my)
        val shader = if (shadowShader == null || shadowShaderR != radius) {
            LinearGradient(
                0f, my - span, 0f, my + span,
                intArrayOf(0x00000000, 0x3D000000 or (paperColor and 0xFFFFFF), 0x6A000000 or (paperColor and 0xFFFFFF), 0x3D000000 or (paperColor and 0xFFFFFF), 0x00000000),
                floatArrayOf(0f, 0.30f, 0.50f, 0.70f, 1f),
                Shader.TileMode.CLAMP,
            ).also { shadowShader = it; shadowShaderR = radius }
        } else shadowShader!!
        shadowPaint.shader = shader
        canvas.drawRect(mx - halfLen, my - span, mx + halfLen, my + span, shadowPaint)
        canvas.restore()
        canvas.restore()
        return true
    }
}
