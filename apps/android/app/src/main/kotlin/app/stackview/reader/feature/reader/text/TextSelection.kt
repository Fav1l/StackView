package app.stackview.reader.feature.reader.text

import java.text.BreakIterator
import java.util.Locale

/** Half-open character range in chapter content_text coordinates: [start, end). */
internal data class Sel(val start: Int, val end: Int) {
    val length: Int get() = (end - start).coerceAtLeast(0)
    val isEmpty: Boolean get() = length == 0
}

/**
 * Character-level selection rules shared by the reader gesture layer and unit tests.
 *
 * Everything here works on stored chapter text offsets, so a selection survives
 * repagination, style changes and page turns. Synthetic page lines (chapter eyebrow,
 * title, footer) never reach these rules: only body lines are selectable.
 */
internal object TextSelectionRules {
    /**
     * Body offset -> measured-text index on one laid-out line.
     *
     * A paragraph's first line carries [prefix] synthetic indent characters that have no
     * body offset. They must never look "selected": otherwise a selection that starts on
     * an earlier line would paint over the indent of every following paragraph.
     */
    internal fun measuredIndex(
        lineStart: Int,
        lineEnd: Int,
        prefix: Int,
        textLength: Int,
        offset: Int,
    ): Int {
        if (textLength <= 0) return 0
        val p = prefix.coerceIn(0, textLength)
        return when {
            offset <= lineStart -> p
            offset >= lineEnd -> textLength
            else -> (p + (offset - lineStart)).coerceIn(p, textLength)
        }
    }

    /**
     * Word (UAX#29) around [offset] inside the laid-out line [lineStart, lineEnd); end exclusive.
     *
     * 为什么不用 Compose 的 `TextLayoutResult.getWordBoundary`：androidx 的 AndroidParagraph
     * 从不把 TextStyle 的 localeList 写进 TextPaint.textLocale，那边的 WordIterator 用系统
     * locale。系统是 en-US 时 ICU 不启用中文词典，一整串汉字会被当成一个 token，长按就退化
     * 成“整句全选”。这里显式用中文 locale 调平台 ICU 分词（Android WordIterator 底层就是
     * 它），与系统文本选择同一套 UAX#29 语义，且不受系统语言影响。
     */
    internal fun wordRangeAt(body: String, offset: Int, lineStart: Int, lineEnd: Int): Sel? {
        if (body.isEmpty()) return null
        val lo = lineStart.coerceIn(0, body.length)
        val hi = lineEnd.coerceIn(lo, body.length)
        if (lo >= hi) return null
        val at = offset.coerceIn(lo, hi - 1)
        val seg = wordBounds(body, lo, hi, at) ?: return Sel(at, (at + 1).coerceAtMost(hi))
        return resolveWord(body, lo, hi, at, seg.first, seg.second)
    }

    /**
     * Decide the seed selection from a raw word segment.
     *
     * 行内非空白正文被一个片段全吃掉，说明分词器在这行找不到词边界（无标点连写、
     * 词典未命中）。那不是“词”而是整行，退回单字起选，剩下的交给手指拖动。
     */
    internal fun resolveWord(body: String, lo: Int, hi: Int, at: Int, segStart: Int, segEnd: Int): Sel {
        val single = Sel(at, (at + 1).coerceAtMost(hi))
        val s = segStart.coerceIn(lo, hi)
        val e = segEnd.coerceIn(s, hi)
        if (e <= s) return single
        var tlo = lo
        while (tlo < hi && body[tlo].isWhitespace()) tlo++
        var thi = hi
        while (thi > tlo && body[thi - 1].isWhitespace()) thi--
        if (s <= tlo && e >= thi) return single
        return Sel(s, e)
    }

    /** UAX#29 word segment containing [at] inside [lo, hi), returned in body offsets. */
    private fun wordBounds(body: String, lo: Int, hi: Int, at: Int): Pair<Int, Int>? {
        val breaker = BreakIterator.getWordInstance(Locale.CHINA)
        breaker.setText(body.substring(lo, hi))
        val p = at - lo
        var s = breaker.first()
        if (s == BreakIterator.DONE) return null
        var e = breaker.next()
        while (e != BreakIterator.DONE) {
            if (p in s until e) return (lo + s) to (lo + e)
            s = e
            e = breaker.next()
        }
        return null
    }

    /** Extend a long-press selection while the same finger keeps moving. */
    internal fun extend(anchor: Sel, anchorOffset: Int, dragOffset: Int, bodyLength: Int): Sel {
        if (bodyLength <= 0) return anchor
        return if (dragOffset >= anchorOffset) {
            val end = maxOf(anchor.end, (dragOffset + 1).coerceAtMost(bodyLength))
            Sel(anchor.start.coerceIn(0, bodyLength - 1), end)
        } else {
            Sel(dragOffset.coerceIn(0, anchor.start), anchor.end)
        }
    }

    /** Drag the start handle to [target]; the end always stays after it. */
    internal fun moveStart(current: Sel, target: Int, bodyLength: Int): Sel {
        if (bodyLength <= 0) return current
        val maxStart = (current.end - 1).coerceIn(0, bodyLength - 1)
        return Sel(target.coerceIn(0, maxStart), current.end)
    }

    /** Drag the end handle to [target] (exclusive); the start always stays before it. */
    internal fun moveEnd(current: Sel, target: Int, bodyLength: Int): Sel {
        if (bodyLength <= 0) return current
        val minEnd = (current.start + 1).coerceAtMost(bodyLength)
        return Sel(current.start, target.coerceIn(minEnd, bodyLength))
    }
}
