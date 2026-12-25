package app.stackview.reader.feature.reader.text

/**
 * Pure text pagination anchor mapping (novel 50%).
 * Progress is stored as charOffset from chapter start, never page number.
 */
object TextAnchor {
    /** Last page whose startOffset <= charOffset, clamped to valid page range. */
    fun pageIndexForCharOffset(pageStartOffsets: IntArray, charOffset: Int): Int {
        if (pageStartOffsets.isEmpty()) return 0
        if (charOffset <= pageStartOffsets[0]) return 0
        var lo = 0
        var hi = pageStartOffsets.size - 1
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (pageStartOffsets[mid] <= charOffset) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans.coerceIn(0, pageStartOffsets.lastIndex)
    }

    /** Start character offset of a page (for saving progress on page change). */
    fun charOffsetForPage(pageStartOffsets: IntArray, pageIndex: Int): Int {
        if (pageStartOffsets.isEmpty()) return 0
        return pageStartOffsets[pageIndex.coerceIn(0, pageStartOffsets.lastIndex)]
    }
}
