package app.stackview.reader.feature.reader.text

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import app.stackview.reader.R
import app.stackview.reader.feature.reader.common.BookStyle
import app.stackview.reader.feature.reader.common.edgeDarkAlpha
import app.stackview.reader.feature.reader.common.ReadingTone
import app.stackview.reader.feature.reader.common.readerFontFamily
import kotlin.math.roundToInt

internal const val PAGE_TITLE = 1
internal const val PAGE_BODY = 0


internal data class ReaderLine(
    val text: String,
    val kind: Int,
    val gapBeforePx: Int,
    /** Character offset in stored chapter content_text (database ground truth). */
    val start: Int,
    val heightPx: Int,
    /** Body offset just past this line's last character; equals [start] for synthetic lines. */
    val end: Int = start,
    /** Measured characters before body content on this line (paragraph indent). */
    val prefixChars: Int = 0,
)

internal data class ReaderPage(val lines: List<ReaderLine>, val startOffset: Int)

private fun cleanHeadingLine(s: String): String = s.trim().removePrefix("#").trim()

internal fun paginateChapterText(
    chapterTitle: String,
    bodyText: String,
    chapterNumber: Int,
    totalChapters: Int,
    style: BookStyle,
    tone: ReadingTone,
    widthPx: Int,
    heightPx: Int,
    measurer: TextMeasurer,
    density: Density,
): List<ReaderPage> {
    if (widthPx <= 1 || heightPx <= 1) return emptyList()
    val lines = ArrayList<ReaderLine>()

    val rawLines = ArrayList<Pair<String, Int>>()
    var cursor = 0
    for (piece in bodyText.split('\n')) {
        rawLines.add(piece to cursor)
        cursor += piece.length + 1
    }

    fun addBlockMapped(
        text: String,
        textStyle: TextStyle,
        kind: Int,
        gapBeforeDp: Dp,
        prefixChars: Int = 0,
        srcMapper: (Int) -> Int,
    ) {
        if (text.isEmpty()) return
        val layout = measurer.measure(
            text = AnnotatedString(text),
            style = textStyle,
            constraints = Constraints(maxWidth = widthPx),
        )
        val gapBeforePx = with(density) { gapBeforeDp.roundToPx() }
        val lineHeight = lineHeightPxFor(kind, style, density)
        for (lineIndex in 0 until layout.lineCount) {
            val lineStart = layout.getLineStart(lineIndex)
            val lineEnd = layout.getLineEnd(lineIndex, visibleEnd = true)
            if (lineEnd <= lineStart) continue
            val srcStartLine = srcMapper(lineStart).coerceIn(0, bodyText.length)
            val srcEndLine = srcMapper(lineEnd).coerceIn(srcStartLine, bodyText.length)
            lines += ReaderLine(
                text = text.substring(lineStart, lineEnd),
                kind = kind,
                gapBeforePx = if (lineIndex == 0) gapBeforePx else 0,
                start = srcStartLine,
                heightPx = lineHeight,
                end = srcEndLine,
                prefixChars = if (lineIndex == 0) prefixChars else 0,
            )
        }
    }

    addBlockMapped("第 $chapterNumber / $totalChapters 章", eyebrowTextStyle(tone), 2, 0.dp) { 0 }
    addBlockMapped(chapterTitle, titleTextStyle(style, tone), PAGE_TITLE, 8.dp) { 0 }

    val nonBlankIndices = rawLines.indices.filter { rawLines[it].first.isNotBlank() }
    val firstIdx = nonBlankIndices.firstOrNull() ?: -1
    val skipFirstAsHeading = firstIdx >= 0 &&
        cleanHeadingLine(rawLines[firstIdx].first) == cleanHeadingLine(chapterTitle)

    var firstParagraph = true
    rawLines.forEachIndexed { idx, (raw, srcStart) ->
        if (raw.isBlank()) return@forEachIndexed
        if (idx == firstIdx && skipFirstAsHeading) return@forEachIndexed
        val prefix = if (style.indent) "\u3000\u3000" else ""
        val text = prefix + raw
        val gap = if (firstParagraph) 20.dp else with(density) { (style.fontSize * style.paragraphSpacing).sp.toDp() }
        addBlockMapped(text, bodyTextStyle(style, tone).copy(textIndent = null), PAGE_BODY, gap, prefix.length) { lineStartInMeasured ->
            val inParagraph = (lineStartInMeasured - prefix.length).coerceIn(0, raw.length)
            srcStart + inParagraph
        }
        firstParagraph = false
    }
    val closing = if (chapterNumber >= totalChapters) "本章完 · 已是最后一章" else "本章完 · 再翻一页读下一章"
    addBlockMapped(closing, footerTextStyle(tone), 3, 22.dp) { bodyText.length }

    val pages = ArrayList<ReaderPage>()
    var current = ArrayList<ReaderLine>()
    var used = 0
    for (line in lines) {
        val gap = if (current.isEmpty()) 0 else line.gapBeforePx
        if (current.isNotEmpty() && used + gap + line.heightPx > heightPx) {
            pages += ReaderPage(current, current.first().start)
            current = ArrayList()
            used = 0
        }
        if (current.isNotEmpty()) used += line.gapBeforePx
        current += line
        used += line.heightPx
    }
    if (current.isNotEmpty()) pages += ReaderPage(current, current.first().start)
    if (pages.size > 1 && pages.last().lines.all { it.kind == 3 }) pages.removeAt(pages.lastIndex)
    if (pages.isEmpty()) pages += ReaderPage(emptyList(), 0)
    return pages
}

internal fun bodyTextStyle(style: BookStyle, tone: ReadingTone): TextStyle {
    val lineFactor = style.lineHeight
    return TextStyle(
        color = tone.fg,
        fontSize = style.fontSize.sp,
        lineHeight = (style.fontSize * lineFactor).sp,
        fontFamily = readerFontFamily(style.fontFamily),
        textIndent = if (style.indent) TextIndent(firstLine = (style.fontSize * 2).sp) else null,
    )
}

internal fun titleTextStyle(style: BookStyle, tone: ReadingTone): TextStyle = TextStyle(
    color = tone.fg,
    fontSize = (style.fontSize * 1.5f).sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = (style.fontSize * 2.0f).sp,
    fontFamily = readerFontFamily(style.fontFamily),
)

internal fun buildProgressLabel(
    style: BookStyle,
    chapterIndex: Int,
    totalChapters: Int,
    chapterFraction: Float,
    pageIndex: Int,
    pageCount: Int,
    bookPageBefore: Int,
    bookPageTotal: Int,
): String {
    if (style.progressFormat == 0) {
        val fraction = chapterFraction.coerceIn(0f, 1f)
        return if (style.progressScope == 0) {
            val pct = (((chapterIndex + fraction) / totalChapters.coerceAtLeast(1)) * 100f).roundToInt().coerceIn(0, 100)
            "全书 $pct%"
        } else {
            val pct = (fraction * 100f).roundToInt().coerceIn(0, 100)
            "本章 $pct%"
        }
    }
    val current = pageIndex + 1
    return when {
        style.progressScope == 0 && bookPageTotal > 0 -> "全书 第 ${bookPageBefore + current} / $bookPageTotal 页"
        style.progressScope == 0 -> "全书 第 ${bookPageBefore + current} 页"
        else -> "本章 第 $current / ${pageCount.coerceAtLeast(1)} 页"
    }
}

internal fun eyebrowTextStyle(tone: ReadingTone) = TextStyle(
    color = tone.accentText,
    fontSize = 10.5.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 1.1.sp,
    lineHeight = 16.sp,
)

internal fun footerTextStyle(tone: ReadingTone) = TextStyle(
    color = tone.tertiary,
    fontSize = 11.sp,
    lineHeight = 18.sp,
)

internal fun lineStyleFor(kind: Int, style: BookStyle, tone: ReadingTone): TextStyle = when (kind) {
    PAGE_TITLE -> titleTextStyle(style, tone)
    2 -> eyebrowTextStyle(tone)
    3 -> footerTextStyle(tone)
    else -> bodyTextStyle(style, tone).copy(textIndent = null)
}

internal fun lineHeightPxFor(kind: Int, style: BookStyle, density: Density): Int {
    val lineSp = when (kind) {
        PAGE_TITLE -> style.fontSize * 2.0f
        2 -> 16f
        3 -> 18f
        else -> style.fontSize * style.lineHeight
    }
    return with(density) { lineSp.sp.toPx().roundToInt().coerceAtLeast(1) }
}

internal var readerPaperBitmapCache: Bitmap? = null

private fun readerPaperBitmap(context: android.content.Context): Bitmap? {
    readerPaperBitmapCache?.let { return it }
    return runCatching { BitmapFactory.decodeResource(context.applicationContext.resources, R.drawable.reader_paper_grain) }
        .getOrNull()?.also { readerPaperBitmapCache = it }
}

internal fun renderPageBitmap(
    page: ReaderPage?,
    style: BookStyle,
    tone: ReadingTone,
    width: Int,
    height: Int,
    density: Density,
    context: android.content.Context,
): Bitmap {
    val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    if (tone.texture != 0) {
        val paper = readerPaperBitmap(context)
        if (paper != null) canvas.drawBitmap(paper, null, android.graphics.Rect(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1)), null)
        else canvas.drawColor(tone.bg.toArgb())
    } else {
        canvas.drawColor(tone.bg.toArgb())
    }
    if (page == null) return bitmap
    val typeface = when (style.fontFamily) {
        0 -> Typeface.DEFAULT // 系统字体
        1 -> ResourcesCompat.getFont(context, R.font.lxgw_wenkai_lite_regular) ?: Typeface.DEFAULT
        2 -> Typeface.SERIF
        else -> Typeface.SANS_SERIF
    }
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG)
    val marginX = with(density) { style.marginHorizontalDp.dp.toPx() }
    var top = with(density) { style.marginTopDp.dp.toPx() }
    page.lines.forEachIndexed { index, line ->
        if (index > 0 && line.gapBeforePx > 0) top += line.gapBeforePx
        paint.textSize = with(density) {
            when (line.kind) {
                PAGE_TITLE -> (style.fontSize * 1.5f).sp.toPx()
                2 -> 10.5f.sp.toPx()
                3 -> 11f.sp.toPx()
                else -> style.fontSize.sp.toPx()
            }
        }
        paint.color = when (line.kind) {
            2 -> tone.accentText.toArgb()
            3 -> tone.tertiary.toArgb()
            else -> tone.fg.toArgb()
        }
        paint.typeface = typeface
        paint.isFakeBoldText = line.kind == PAGE_TITLE || line.kind == 2
        paint.letterSpacing = if (line.kind == 2) 0.10f else 0f
        val fm = paint.fontMetrics
        val baseline = top + (line.heightPx - (fm.descent - fm.ascent)) / 2f - fm.ascent
        canvas.drawText(line.text, marginX, baseline, paint)
        top += line.heightPx
    }
    return bitmap
}

// iReader default-theme page edge profile, sampled from S61224-19573380 at 1080×2340.
// The default paper is a FLAT #F6F5F3; the perceived 'texture' is these page-edge
// shadows and the stacked-page strip on the right (see reading-ergonomics / static analysis).

internal val paperLeftEdge = longArrayOf(
    0xFFA3A2A1, 0xFFA7A6A5, 0xFFAEADAC, 0xFFAFAEAC, 0xFFB2B1AF, 0xFFB7B7B5, 0xFFB9B8B7, 0xFFBBBAB9,
    0xFFC1C0BF, 0xFFC3C2C0, 0xFFC6C5C3, 0xFFC9C8C6, 0xFFCDCDCB, 0xFFD0D0CE, 0xFFD2D1D0, 0xFFD6D5D4,
    0xFFD9D8D6, 0xFFDCDBD9, 0xFFE0DFDD, 0xFFE2E1DF, 0xFFE5E4E2, 0xFFE7E6E4, 0xFFEAE9E8, 0xFFECEBE9,
    0xFFEDECEA, 0xFFF0EFED, 0xFFF1F0EE, 0xFFF1F0EE, 0xFFF3F2F0, 0xFFF4F3F1, 0xFFF4F3F1,
)

internal val paperRightEdge = longArrayOf(
    0xFF9C9991, 0xFF9C9991, 0xFFE4E3E0, 0xFFF5F4F2, 0xFFF5F4F2, 0xFFF3F2F0, 0xFFF3F2F0, 0xFFF2F1EF,
    0xFFF1F0EE, 0xFFDFDEDB, 0xFF98948D, 0xFF98948D, 0xFFDAD9D7, 0xFFE8E7E5, 0xFFE5E4E2, 0xFFE2E1DF,
    0xFFDFDEDC, 0xFFD7D6D5, 0xFFAAA8A2, 0xFF94928B, 0xFFD0D0CE, 0xFFCECECC, 0xFFCCCBC9, 0xFFCAC9C7,
    0xFFC8C7C5, 0xFFC7C6C4, 0xFF817E76, 0xFFA5A49F, 0xFFC2C1C0, 0xFFC3C2C1, 0xFFC3C2C1,
)

internal val paperTopEdge = longArrayOf(
    0xFFDFDEDC, 0xFFE0DFDD, 0xFFE2E1DF, 0xFFE3E2E0, 0xFFE5E4E2, 0xFFE6E5E3, 0xFFE8E7E5, 0xFFE8E8E6,
    0xFFEAE9E8, 0xFFEBEAE9, 0xFFECEBE9, 0xFFEEEDEB, 0xFFEFEEEC, 0xFFF1F0EE, 0xFFF2F1EF, 0xFFF4F3F1, 0xFFF5F4F2,
)

@Composable
internal fun ReaderPaperEdges(modifier: Modifier = Modifier, extendTop: Float = 0f, extendBottom: Float = 0f) {
    Canvas(modifier) {
        val s = size.width / 1080f
        val rightW = paperRightEdge.size * s
        val topY = -extendTop
        val bottomY = size.height + extendBottom
        val totalH = (bottomY - topY).coerceAtLeast(0f)
        // The measured RGB values were sampled over the #F6F5F3 paper; convert them to a
        // darkening alpha so the same page-edge texture follows the chosen background.
        for (i in paperLeftEdge.indices) {
            drawRect(Color.Black.copy(alpha = edgeDarkAlpha(paperLeftEdge[i])), topLeft = Offset(i * s, topY), size = Size(s, totalH))
        }
        for (i in paperRightEdge.indices) {
            drawRect(Color.Black.copy(alpha = edgeDarkAlpha(paperRightEdge[i])), topLeft = Offset(size.width - rightW + i * s, topY), size = Size(s, totalH))
        }
        for (i in paperTopEdge.indices) {
            val c = Color.Black.copy(alpha = edgeDarkAlpha(paperTopEdge[i]))
            drawRect(c, topLeft = Offset(0f, topY + i * s), size = Size(size.width, s))
            drawRect(c, topLeft = Offset(0f, bottomY - (i + 1) * s), size = Size(size.width, s))
        }
    }
}

@Composable
internal fun PageContent(page: ReaderPage?, style: BookStyle, tone: ReadingTone, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Box(modifier.fillMaxSize().background(tone.bg)) {
        if (tone.texture != 0) {
            Image(
                painter = painterResource(R.drawable.reader_paper_grain),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize(),
            )
        }
        Column(
            Modifier.fillMaxSize()
                .padding(horizontal = style.marginHorizontalDp.dp)
                .padding(top = style.marginTopDp.dp, bottom = style.marginBottomDp.dp)
        ) {
            page?.lines?.forEachIndexed { index, line ->
                if (index > 0 && line.gapBeforePx > 0) {
                    Spacer(Modifier.height(with(density) { line.gapBeforePx.toDp() }))
                }
                val lineStyle = lineStyleFor(line.kind, style, tone)
                Box(Modifier.fillMaxWidth().height(with(density) { line.heightPx.toDp() })) {
                    Text(
                        text = line.text,
                        style = lineStyle,
                        lineHeight = lineStyle.lineHeight,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}
