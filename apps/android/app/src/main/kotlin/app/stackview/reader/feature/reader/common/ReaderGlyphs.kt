package app.stackview.reader.feature.reader.common

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * StackView's own 24dp line family for reader chrome.
 *
 * Designed for this app: one consistent stroke, round caps, no filled glyph fonts.
 * It is not copied from iReader (only the plain line-icon language is shared).
 */
internal enum class ReaderGlyph { Menu, Sun, Moon, Gear, ChevronDown }

@Composable
internal fun ReaderGlyphIcon(
    glyph: ReaderGlyph,
    color: Color,
    modifier: Modifier = Modifier,
    strokeDp: Float = 1.8f,
) {
    Canvas(modifier) {
        val w = size.minDimension
        val sw = strokeDp.dp.toPx()
        val c = Offset(size.width / 2f, size.height / 2f)
        when (glyph) {
            ReaderGlyph.Menu -> {
                val half = w * 0.30f
                for (i in -1..1) {
                    val y = c.y + i * w * 0.13f
                    drawLine(color, Offset(c.x - half, y), Offset(c.x + half, y), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
            ReaderGlyph.Sun -> {
                drawCircle(color, radius = w * 0.135f, center = c, style = Stroke(width = sw))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val cs = cos(a).toFloat(); val sn = sin(a).toFloat()
                    drawLine(
                        color,
                        Offset(c.x + cs * w * 0.245f, c.y + sn * w * 0.245f),
                        Offset(c.x + cs * w * 0.36f, c.y + sn * w * 0.36f),
                        strokeWidth = sw, cap = StrokeCap.Round,
                    )
                }
            }
            ReaderGlyph.Moon -> {
                val outer = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - w * 0.27f, c.y - w * 0.27f, c.x + w * 0.27f, c.y + w * 0.27f)) }
                val inner = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - w * 0.10f, c.y - w * 0.27f, c.x + w * 0.36f, c.y + w * 0.19f)) }
                val crescent = Path().apply { op(outer, inner, PathOperation.Difference) }
                drawPath(crescent, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            ReaderGlyph.Gear -> {
                drawCircle(color, radius = w * 0.15f, center = c, style = Stroke(width = sw))
                drawCircle(color, radius = w * 0.265f, center = c, style = Stroke(width = sw))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val cs = cos(a).toFloat(); val sn = sin(a).toFloat()
                    drawLine(
                        color,
                        Offset(c.x + cs * w * 0.27f, c.y + sn * w * 0.27f),
                        Offset(c.x + cs * w * 0.37f, c.y + sn * w * 0.37f),
                        strokeWidth = sw * 1.7f, cap = StrokeCap.Round,
                    )
                }
            }
            ReaderGlyph.ChevronDown -> {
                drawLine(color, Offset(c.x - w * 0.22f, c.y - w * 0.07f), Offset(c.x, c.y + w * 0.13f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(c.x + w * 0.22f, c.y - w * 0.07f), Offset(c.x, c.y + w * 0.13f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}
