package app.stackview.reader.feature.reader.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import app.stackview.reader.feature.reader.common.BookStyle
import app.stackview.reader.feature.reader.common.ReadingTone

/**
 * One laid-out page line plus the geometry needed to turn a touch point into a
 * character offset and back. Only [PAGE_BODY] lines own a real text range;
 * the chapter eyebrow, the title and the footer are synthetic and stay
 * unselectable — otherwise offset 0 of any selection would also match them.
 */
internal class PageLineBox(
    val line: ReaderLine,
    val top: Float,
    val bottom: Float,
    val layout: TextLayoutResult,
) {
    val selectable: Boolean get() = line.kind == PAGE_BODY && line.end > line.start

    /** Measured-text index range covering [sel] on this line, or null when disjoint. */
    fun measuredRange(sel: Sel): Pair<Int, Int>? {
        if (!selectable) return null
        var lo = TextSelectionRules.measuredIndex(
            line.start, line.end, line.prefixChars, line.text.length, sel.start,
        )
        val hi = TextSelectionRules.measuredIndex(
            line.start, line.end, line.prefixChars, line.text.length, sel.end,
        )
        // 行首缩进不参与高亮（仅显示层裁剪，引用文本仍是原文）。
        while (lo < hi - 1 && (line.text[lo] == '\u3000' || line.text[lo] == ' ')) lo++
        return if (hi > lo) lo to hi else null
    }

    fun xAt(measuredIndex: Int): Float =
        layout.getHorizontalPosition(measuredIndex.coerceIn(0, line.text.length), usePrimaryDirection = true)

    /** Source offset for a horizontal position inside this line. */
    fun offsetAtX(x: Float, leftPad: Float): Int {
        val idx = layout.getOffsetForPosition(Offset((x - leftPad).coerceAtLeast(0f), 0f))
        val src = line.start + (idx - line.prefixChars)
        return src.coerceIn(line.start, line.end)
    }

    /** Word at a measured index, in chapter body offsets; null for synthetic lines. */
    fun wordAt(body: String, measuredIndex: Int): Sel? {
        if (!selectable) return null
        val src = (line.start + (measuredIndex - line.prefixChars)).coerceIn(line.start, line.end)
        return TextSelectionRules.wordRangeAt(body, src, line.start, line.end)
    }
}

/** Page-space geometry for a whole page: hit testing, selection rects and handles. */
internal class SelectionGeometry(
    private val boxes: List<PageLineBox>,
    private val leftPad: Float,
) {
    val bodyLines: List<PageLineBox> get() = boxes.filter { it.selectable }

    /** Nearest selectable character offset to a page-space touch point. */
    fun charAt(pos: Offset): Int? {
        val body = bodyLines
        if (body.isEmpty()) return null
        body.firstOrNull { pos.y >= it.top && pos.y < it.bottom }?.let {
            return it.offsetAtX(pos.x, leftPad)
        }
        return when {
            pos.y < body.first().top -> body.first().line.start
            pos.y >= body.last().bottom -> body.last().line.end
            else -> body.firstOrNull { pos.y < it.top }?.line?.start
        }
    }

    /** Whole word under a page-space touch point; null when no body line matches. */
    fun wordAt(pos: Offset, body: String): Sel? {
        val hit = charAt(pos) ?: return null
        val box = bodyLines.firstOrNull { hit >= it.line.start && hit < it.line.end } ?: return null
        val idx = TextSelectionRules.measuredIndex(
            box.line.start, box.line.end, box.line.prefixChars, box.line.text.length, hit,
        )
        return box.wordAt(body, idx)
    }

    /** Exact char-range rects (page space) for the given selection. */
    fun rects(sel: Sel): List<Rect> = buildList {
        for (b in boxes) {
            val r = b.measuredRange(sel) ?: continue
            val x0 = b.xAt(r.first)
            val x1 = b.xAt(r.second)
            if (x1 > x0) add(Rect(leftPad + x0, b.top, leftPad + x1, b.bottom))
        }
    }

    fun startKnob(sel: Sel): Offset? {
        val b = boxes.firstOrNull { it.measuredRange(sel) != null } ?: return null
        val r = b.measuredRange(sel) ?: return null
        return Offset(leftPad + b.xAt(r.first), b.bottom)
    }

    fun endKnob(sel: Sel): Offset? {
        val b = boxes.lastOrNull { it.measuredRange(sel) != null } ?: return null
        val r = b.measuredRange(sel) ?: return null
        return Offset(leftPad + b.xAt(r.second), b.bottom)
    }
}

@Composable
internal fun rememberSelectionGeometry(
    page: ReaderPage?,
    style: BookStyle,
    tone: ReadingTone,
    measurer: TextMeasurer,
    topPadPx: Int,
    leftPadPx: Int,
    maxWidthPx: Int,
): SelectionGeometry = remember(page, style, tone, topPadPx, leftPadPx, maxWidthPx) {
    val boxes = ArrayList<PageLineBox>()
    var y = topPadPx.toFloat()
    val width = maxWidthPx.coerceAtLeast(1)
    page?.lines?.forEach { line ->
        y += line.gapBeforePx
        val layout = measurer.measure(
            text = AnnotatedString(line.text),
            style = lineStyleFor(line.kind, style, tone),
            constraints = Constraints(maxWidth = width),
        )
        boxes += PageLineBox(line, y, y + line.heightPx, layout)
        y += line.heightPx
    }
    SelectionGeometry(boxes, leftPadPx.toFloat())
}
