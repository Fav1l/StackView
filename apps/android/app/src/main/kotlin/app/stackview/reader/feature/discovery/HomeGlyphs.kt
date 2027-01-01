package app.stackview.reader.feature.discovery

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.stackview.reader.ui.theme.SvTokens

/**
 * StackView 自绘线稿家族（首页 chrome 五按钮 + 底栏三 tab）。
 *
 * 与主标「破格 OFF-GRID」同一风格血源：
 * - 色盘：墨 0xFF191C19（主笔）、朱 0xFFD95C36（出格的那一片）、
 * - 构形：圆角小格 / 一片朱色「离格」——主标里那枚脱格的朱块在这里化作小图标的点睛；
 * - 与阅读器 ReaderGlyph 同一笔法：单 stroke、圆头圆角、纯 Canvas 自绘；
 * - flash/lite：每枚只用 3~5 笔，不填大色块、不堆细节，不拉任何平台图标资源。
 */
internal enum class HomeGlyph {
    Category, Rank, Male, Female, Finished,
    TabHome, TabShelf, TabMe,
}

internal val GlyphVermilion = SvTokens.Colors.Accent

/** 频道五按钮的图标：按平台按钮序（分类/排行榜/男生/女生/完本）逐一对应。 */
internal fun channelNavGlyph(label: String, index: Int): HomeGlyph = when (label) {
    "分类" -> HomeGlyph.Category
    "排行榜" -> HomeGlyph.Rank
    "男生" -> HomeGlyph.Male
    "女生" -> HomeGlyph.Female
    "完本" -> HomeGlyph.Finished
    else -> when (index) {
        0 -> HomeGlyph.Category
        1 -> HomeGlyph.Rank
        2 -> HomeGlyph.Male
        3 -> HomeGlyph.Female
        else -> HomeGlyph.Finished
    }
}

/** 底栏三 tab 的图标：首页（发现）/ 书架 / 我的。 */
internal fun bottomTabGlyph(index: Int): HomeGlyph = when (index) {
    0 -> HomeGlyph.TabHome
    1 -> HomeGlyph.TabShelf
    else -> HomeGlyph.TabMe
}

@Composable
internal fun HomeGlyphIcon(
    glyph: HomeGlyph,
    color: Color,
    modifier: Modifier = Modifier,
    strokeDp: Float = 1.7f,
    accent: Color = GlyphVermilion,
) {
    Canvas(modifier) {
        val w = size.minDimension
        val sw = strokeDp.dp.toPx()
        val c = Offset(size.width / 2f, size.height / 2f)
        fun tile(cx: Float, cy: Float, half: Float, col: Color) {
            val path = Path().apply {
                moveTo(cx - half, cy - half)
                lineTo(cx + half, cy - half)
                lineTo(cx + half, cy + half)
                lineTo(cx - half, cy + half)
                close()
            }
            drawPath(path, col, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        when (glyph) {
            HomeGlyph.Category -> {
                // 九宫格取四格：右下那一格朱色、微微偏出（破格）。
                val half = w * 0.115f
                val off = w * 0.165f
                tile(c.x - off, c.y - off, half, color)
                tile(c.x + off, c.y - off, half, color)
                tile(c.x - off, c.y + off, half, color)
                tile(c.x + off + w * 0.02f, c.y + off - w * 0.02f, half, accent)
            }
            HomeGlyph.Rank -> {
                // 三柱逐级高；最高一柱朱色（登顶的那一步）。
                val base = c.y + w * 0.28f
                val xs = listOf(c.x - w * 0.22f, c.x, c.x + w * 0.22f)
                val hs = listOf(w * 0.22f, w * 0.38f, w * 0.56f)
                drawLine(color, Offset(xs[0], base), Offset(xs[0], base - hs[0]), strokeWidth = sw * 1.35f, cap = StrokeCap.Round)
                drawLine(color, Offset(xs[1], base), Offset(xs[1], base - hs[1]), strokeWidth = sw * 1.35f, cap = StrokeCap.Round)
                drawLine(accent, Offset(xs[2], base), Offset(xs[2], base - hs[2]), strokeWidth = sw * 1.35f, cap = StrokeCap.Round)
            }
            HomeGlyph.Male -> {
                // 圆 + 右上指向箭；箭用朱色（离格的方向）。
                drawCircle(color, radius = w * 0.225f, center = Offset(c.x - w * 0.05f, c.y + w * 0.06f), style = Stroke(width = sw))
                val tip = Offset(c.x + w * 0.31f, c.y - w * 0.30f)
                drawLine(accent, Offset(c.x + w * 0.07f, c.y - w * 0.06f), tip, strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(accent, tip, Offset(tip.x - w * 0.155f, tip.y), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(accent, tip, Offset(tip.x, tip.y + w * 0.155f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            HomeGlyph.Female -> {
                // 圆 + 下出竖标 + 横杠；横杠那一点朱色。
                drawCircle(color, radius = w * 0.215f, center = Offset(c.x, c.y - w * 0.115f), style = Stroke(width = sw))
                drawLine(color, Offset(c.x, c.y + w * 0.10f), Offset(c.x, c.y + w * 0.43f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(accent, Offset(c.x - w * 0.115f, c.y + w * 0.29f), Offset(c.x + w * 0.115f, c.y + w * 0.29f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            HomeGlyph.Finished -> {
                // 圆 + 一笔对勾（朱色）：完本的收束一勾。
                drawCircle(color, radius = w * 0.30f, center = c, style = Stroke(width = sw))
                val check = Path().apply {
                    moveTo(c.x - w * 0.135f, c.y + w * 0.015f)
                    lineTo(c.x - w * 0.03f, c.y + w * 0.10f)
                    lineTo(c.x + w * 0.145f, c.y - w * 0.09f)
                }
                drawPath(check, accent, style = Stroke(width = sw * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            HomeGlyph.TabHome -> {
                // 三格留空 + 一枚朱色菱形（发现 = 格子里探出的那一角）。
                val half = w * 0.105f
                val off = w * 0.155f
                tile(c.x - off, c.y - off, half, color)
                tile(c.x + off, c.y - off, half, color)
                tile(c.x - off, c.y + off, half, color)
                val dx = c.x + off
                val dy = c.y + off
                val r = w * 0.125f
                val star = Path().apply {
                    moveTo(dx, dy - r)
                    lineTo(dx + r, dy)
                    lineTo(dx, dy + r)
                    lineTo(dx - r, dy)
                    close()
                }
                drawPath(star, accent, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            HomeGlyph.TabShelf -> {
                // 三本书脊 + 搁板一线；中间那本略高（朱脊 = 正在读的那一本）。
                val base = c.y + w * 0.28f
                drawLine(color, Offset(c.x - w * 0.20f, c.y - w * 0.27f), Offset(c.x - w * 0.20f, base), strokeWidth = sw * 1.2f, cap = StrokeCap.Round)
                drawLine(accent, Offset(c.x, c.y - w * 0.34f), Offset(c.x, base), strokeWidth = sw * 1.2f, cap = StrokeCap.Round)
                drawLine(color, Offset(c.x + w * 0.20f, c.y - w * 0.21f), Offset(c.x + w * 0.20f, base), strokeWidth = sw * 1.2f, cap = StrokeCap.Round)
                drawLine(color, Offset(c.x - w * 0.33f, base + w * 0.055f), Offset(c.x + w * 0.33f, base + w * 0.055f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            HomeGlyph.TabMe -> {
                // 圆头 + 双肩一笔折线（圆角过渡）；头部那一点朱色环。
                drawCircle(color, radius = w * 0.155f, center = Offset(c.x, c.y - w * 0.15f), style = Stroke(width = sw))
                val shoulders = Path().apply {
                    moveTo(c.x - w * 0.30f, c.y + w * 0.30f)
                    lineTo(c.x - w * 0.23f, c.y + w * 0.115f)
                    lineTo(c.x - w * 0.10f, c.y + w * 0.045f)
                    lineTo(c.x + w * 0.10f, c.y + w * 0.045f)
                    lineTo(c.x + w * 0.23f, c.y + w * 0.115f)
                    lineTo(c.x + w * 0.30f, c.y + w * 0.30f)
                }
                drawPath(shoulders, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
