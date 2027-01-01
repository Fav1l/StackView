package app.stackview.reader.feature.reader.text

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
    private val BREAKS = charArrayOf(
        ' ', '\u3000', '\n', '\t',
        '，', '。', '、', '；', '：', '？', '！', '…', '—',
        '“', '”', '‘', '’', '（', '）', '《', '》',
        '「', '」', '『', '』',
        ',', '.', ';', ':', '?', '!', '(', ')', '[', ']', '<', '>', '"', '\'',
    )

    internal fun isBreak(c: Char): Boolean = BREAKS.contains(c)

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

    /** Word / clause around [offset] inside [lineStart, lineEnd); end exclusive. */
    internal fun wordRangeAt(body: String, offset: Int, lineStart: Int, lineEnd: Int): Sel? {
        if (body.isEmpty()) return null
        val lo = lineStart.coerceIn(0, body.length)
        val hi = lineEnd.coerceIn(lo, body.length)
        if (lo >= hi) return null
        val at = offset.coerceIn(lo, hi - 1)
        if (isBreak(body[at])) return Sel(at, at + 1)
        var s = at
        while (s > lo && !isBreak(body[s - 1])) s--
        var e = at + 1
        while (e < hi && !isBreak(body[e])) e++
        if (e <= s) e = (s + 1).coerceAtMost(hi)
        return Sel(s, e)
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
