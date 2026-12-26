package app.stackview.reader.feature.reader.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import app.stackview.reader.R
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

data class BookStyle(
    // 2026-12-25 用户改口：默认 = 系统字体（0）；霞鹜文楷 1 可选；宋体 2 / 黑体 3 为备选。
    // （2026-12-26 修：曾默认 2 且映射成 SansSerif 黑体，等于无视用户系统字体。）
    val fontFamily: Int = 0,
    val fontSize: Int = 18,
    val lineHeight: Float = 1.8f,
    val paragraphSpacing: Float = 0.4f,
    val indent: Boolean = true,
    val tone: Int = 0,
    val immersive: Boolean = true,
    val showSystemStatusBar: Boolean = false,
    val showProgress: Boolean = true,
    val progressScope: Int = 0,
    val progressFormat: Int = 0,
    val pageMode: Int = 0,
    val volumeTurn: Boolean = true,
    val followSystemBrightness: Boolean = false,
    val brightness: Float = 1f,
    val marginTopDp: Float = 26f,
    val marginBottomDp: Float = 54f,
    val marginHorizontalDp: Float = 24f,
    val customBg: Long = 0L,
    val customFg: Long = 0L,
    val showPageEdges: Boolean = true,
) {
    fun toJsonString(): String = JSONObject()
        .put("fontFamily", fontFamily).put("fontSize", fontSize).put("lineHeight", lineHeight.toDouble())
        .put("paragraphSpacing", paragraphSpacing.toDouble()).put("indent", indent).put("tone", tone)
        .put("immersive", immersive).put("showSystemStatusBar", showSystemStatusBar)
        .put("showProgress", showProgress).put("progressScope", progressScope).put("progressFormat", progressFormat)
        .put("pageMode", pageMode).put("volumeTurn", volumeTurn)
        .put("followSystemBrightness", followSystemBrightness).put("brightness", brightness.toDouble())
        .put("marginTopDp", marginTopDp.toDouble()).put("marginBottomDp", marginBottomDp.toDouble())
        .put("marginHorizontalDp", marginHorizontalDp.toDouble())
        .put("customBg", customBg).put("customFg", customFg).put("showPageEdges", showPageEdges)
        .toString()
}

fun bookStyleFromJson(raw: String?): BookStyle {
    val def = BookStyle()
    if (raw.isNullOrBlank()) return def
    return runCatching {
        val o = JSONObject(raw)
        BookStyle(
            fontFamily = o.optInt("fontFamily", def.fontFamily).coerceIn(0, 3),
            fontSize = o.optInt("fontSize", def.fontSize).coerceIn(14, 26),
            lineHeight = o.optDouble("lineHeight", def.lineHeight.toDouble()).toFloat().coerceIn(1.2f, 2.5f),
            paragraphSpacing = o.optDouble("paragraphSpacing", def.paragraphSpacing.toDouble()).toFloat().coerceIn(0f, 2f),
            indent = o.optBoolean("indent", def.indent),
            tone = o.optInt("tone", def.tone).coerceIn(0, 4),
            immersive = o.optBoolean("immersive", def.immersive),
            showSystemStatusBar = o.optBoolean("showSystemStatusBar", def.showSystemStatusBar),
            showProgress = o.optBoolean("showProgress", def.showProgress),
            progressScope = o.optInt("progressScope", def.progressScope).coerceIn(0, 1),
            progressFormat = o.optInt("progressFormat", def.progressFormat).coerceIn(0, 1),
            pageMode = o.optInt("pageMode", def.pageMode).coerceIn(0, 4),
            volumeTurn = o.optBoolean("volumeTurn", def.volumeTurn),
            followSystemBrightness = o.optBoolean("followSystemBrightness", def.followSystemBrightness),
            brightness = o.optDouble("brightness", def.brightness.toDouble()).toFloat().coerceIn(0.4f, 1f),
            marginTopDp = o.optDouble("marginTopDp", def.marginTopDp.toDouble()).toFloat().coerceIn(8f, 80f),
            marginBottomDp = o.optDouble("marginBottomDp", def.marginBottomDp.toDouble()).toFloat().coerceIn(8f, 96f),
            marginHorizontalDp = o.optDouble("marginHorizontalDp", def.marginHorizontalDp.toDouble()).toFloat().coerceIn(8f, 64f),
            customBg = o.optLong("customBg", 0L),
            customFg = o.optLong("customFg", 0L),
            showPageEdges = o.optBoolean("showPageEdges", def.showPageEdges),
        )
    }.getOrDefault(def)
}

internal data class ReadingTone(
    val name: String,
    val bg: Color, val fg: Color, val secondary: Color, val tertiary: Color,
    val line: Color, val accent: Color, val accentText: Color, val selected: Color,
    val texture: Int = 0, // 1 = original procedural aged-paper grain (iReader paper.jpg preset)
)

// The five quick-panel presets, matched to iReader: 纸白/羊皮纸/米灰/护眼绿/夜墨.
// 纸白 #F6F5F3 = theme_bg2; 米灰 #E6DED5 = theme_bg1; 护眼绿 #CCDBBF = theme_bg_huyan;
// 夜墨 #393435 = theme_bg3. 羊皮纸 is the textured paper.jpg preset: the background is
// NOT a flat colour (screenshot mean 232.5/216.2/182.5, sigma 4.5-5.0). texture=1 draws
// our own procedural grain (res/drawable-nodpi/reader_paper_grain.jpg), not the APK image.

internal val readingTones = listOf(
    ReadingTone("纸白", Color(0xFFF6F5F3), Color(0xFF3A3938), Color(0xFF5D5C58), Color(0xFF6D6C67), Color(0xFFDDDCD8), Color(0xFFD95C36), Color(0xFFAD4321), Color(0xFFECEBE7)),
    ReadingTone("羊皮纸", Color(0xFFE9D9B7), Color(0xFF3D3A32), Color(0xFF57524A), Color(0xFF5E5951), Color(0xFFD2C29D), Color(0xFFB54A26), Color(0xFF8C3D1A), Color(0xFFDECFAF), texture = 1),
    ReadingTone("米灰", Color(0xFFE6DED5), Color(0xFF524F4C), Color(0xFF5A5651), Color(0xFF635E58), Color(0xFFD4CCC3), Color(0xFFB54A26), Color(0xFF8C3D1A), Color(0xFFDBD2C8)),
    ReadingTone("护眼绿", Color(0xFFCCDBBF), Color(0xFF323B32), Color(0xFF475547), Color(0xFF4F5B4E), Color(0xFFB9C9AC), Color(0xFFA84422), Color(0xFF8C3D1A), Color(0xFFC1D1B3)),
    ReadingTone("夜墨", Color(0xFF393435), Color(0xFFE6E0D7), Color(0xFFB5ADA4), Color(0xFFA79E93), Color(0xFF4A4444), Color(0xFFE8734E), Color(0xFFF08763), Color(0xFF4A3F3D)),
)

// iReader 8.7.5.2 built-in 「更多背景」 palette, in APK order.
// resource array/custom_color_font_array (19) and array/custom_color_bg_array (19).

internal val ireaderFontColors = longArrayOf(
    0xFF374234, 0xFF44393A, 0xFF454039, 0xFF484848, 0xFF212936, 0xFF271010, 0xFF000000, 0xFFFFFAFA,
    0xFFE2DBD2, 0xFFD9C7C2, 0xFFDCDFCE, 0xFFD0DFD1, 0xFFB8D2CF, 0xFFC0C0C0, 0xFF8C8C8C, 0xFF666666,
    0xFF5F5353, 0xFF3D4E4E, 0xFF1F4353,
)

internal val ireaderBgColors = longArrayOf(
    0xFF816768, 0xFF7C7364, 0xFF5E5E5E, 0xFF20321A, 0xFF333333, 0xFF321010, 0xFF000000, 0xFFFFFAFA,
    0xFFC0C0C0, 0xFFDBD1C5, 0xFFC5BBAE, 0xFFCACBBB, 0xFFBACABD, 0xFFB5BA9A, 0xFFB69B94, 0xFF688080,
    0xFF6B7D65, 0xFF596476, 0xFF001623,
)

internal fun relativeLuminance(color: Color): Float {
    fun channel(v: Float): Float = if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) + 0.0722f * channel(color.blue)
}

internal fun contrastRatio(a: Color, b: Color): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

internal fun defaultInkFor(bg: Color): Long = ireaderFontColors.maxByOrNull { contrastRatio(Color(it), bg) } ?: 0xFF374234L

internal fun readerToneFor(style: BookStyle): ReadingTone {
    val base = readingTones[style.tone.coerceIn(0, readingTones.lastIndex)]
    if (style.customBg == 0L && style.customFg == 0L) return base
    val paper = readingTones[0]
    val bg = if (style.customBg != 0L) Color(style.customBg) else paper.bg
    val fg = when {
        style.customFg != 0L -> Color(style.customFg)
        style.customBg != 0L -> Color(defaultInkFor(bg))
        else -> base.fg
    }
    val dark = relativeLuminance(bg) < 0.5f
    return ReadingTone(
        name = "自选",
        bg = bg, fg = fg,
        secondary = fg.copy(alpha = 0.72f),
        tertiary = fg.copy(alpha = 0.58f),
        line = fg.copy(alpha = 0.18f),
        accent = if (dark) Color(0xFFE8734E) else Color(0xFFD95C36),
        accentText = if (dark) Color(0xFFF08763) else Color(0xFFAD4321),
        selected = fg.copy(alpha = 0.10f),
    )
}

// Convert the measured edge RGB (over the #F6F5F3 paper) to a darkening alpha.
// Drawing that alpha over the current background keeps the iReader edge exactly for
// paper and lets the same texture adapt to the built-in colour palette.

internal fun edgeDarkAlpha(argb: Long): Float {
    val r = ((argb shr 16) and 0xFF).toFloat() / 246f
    val g = ((argb shr 8) and 0xFF).toFloat() / 245f
    val b = (argb and 0xFF).toFloat() / 243f
    return (1f - (r + g + b) / 3f).coerceIn(0f, 1f)
}

internal val WenKaiFamily = FontFamily(Font(R.font.lxgw_wenkai_lite_regular))

internal fun readerFontFamily(index: Int): FontFamily = when (index) {
    0 -> FontFamily.Default   // 系统字体（不指定 family，随用户系统/厂商字体设定）
    1 -> WenKaiFamily          // 霞鹜文楷（可选）
    2 -> FontFamily.Serif      // 宋体
    else -> FontFamily.SansSerif // 黑体
}

internal val pageModes = listOf("仿真翻页", "左右覆盖", "上下滑动", "无动效", "平移翻页")

internal val quickLinePresets = listOf(1.5f, 1.8f, 2.0f, 2.3f)

internal fun fontFamilyName(index: Int): String = when (index) {
    0 -> "系统"
    1 -> "霞鹜文楷"
    2 -> "宋体"
    else -> "黑体"
}

internal fun nearestPresetIndex(value: Float, presets: List<Float>): Int =
    presets.indices.minByOrNull { abs(presets[it] - value) } ?: 0

internal fun fmt2(value: Float): String = "%.2f".format(Locale.US, value)

data class EyeCareSettings(
    val enabled: Boolean = false,
    val temperatureK: Int = 1500,
    val blueFilterPct: Int = 25,
    val backlightDimPct: Int = 5,
)
