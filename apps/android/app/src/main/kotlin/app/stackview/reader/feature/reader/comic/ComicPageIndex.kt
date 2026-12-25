package app.stackview.reader.feature.reader.comic

data class PageAddress(val chapterIndex: Int, val pageInChapter: Int)

/**
 * Flat page mapping across chapters for continuous HorizontalPager reading:
 * turning past chapter N's last page is simply next flat page = chapter N+1 page 0,
 * with no Activity or composable key remount.
 */
class FlatPageIndex(pageCounts: List<Int>) {
    private val counts = pageCounts.map { it.coerceAtLeast(0) }
    private val prefix: IntArray = IntArray(counts.size + 1).also { arr ->
        for (i in counts.indices) arr[i + 1] = arr[i] + counts[i]
    }

    val total: Int get() = prefix.last()

    fun addressToFlat(chapterIndex: Int, pageInChapter: Int): Int {
        require(chapterIndex in counts.indices) { "chapterIndex out of range: " + chapterIndex }
        val count = counts[chapterIndex]
        require(pageInChapter in 0 until count) { "pageInChapter out of range: " + pageInChapter + " / " + count }
        return prefix[chapterIndex] + pageInChapter
    }

    fun flatToAddress(flat: Int): PageAddress {
        require(total > 0) { "no pages in comic" }
        require(flat in 0 until total) { "flat page out of range: " + flat }
        var lo = 0
        var hi = counts.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (prefix[mid + 1] <= flat) lo = mid + 1 else hi = mid
        }
        return PageAddress(lo, flat - prefix[lo])
    }

    fun firstFlatOfChapter(chapterIndex: Int): Int {
        require(chapterIndex in counts.indices) { "chapterIndex out of range: " + chapterIndex }
        return prefix[chapterIndex]
    }
}

sealed interface StripItem {
    val key: String

    data class Page(val chapter: Int, val page: Int) : StripItem {
        override val key: String get() = "page:" + chapter + ":" + page
    }

    /** Quiet chapter-end seam item placed between chapters; scrolling never jumps. */
    data class Seam(val chapter: Int, val title: String, val nextTitle: String?) : StripItem {
        override val key: String get() = "seam:" + chapter
    }
}

class StripLayout(val items: List<StripItem>) {
    private val pageToItem = HashMap<Long, Int>()
    private val chapterFirstItem = HashMap<Int, Int>()

    init {
        items.forEachIndexed { idx, item ->
            if (item is StripItem.Page) {
                val k = pack(item.chapter, item.page)
                if (!pageToItem.containsKey(k)) pageToItem[k] = idx
                if (!chapterFirstItem.containsKey(item.chapter)) chapterFirstItem[item.chapter] = idx
            }
        }
    }

    fun itemIndexForPage(chapter: Int, page: Int): Int {
        pageToItem[pack(chapter, page)]?.let { return it }
        // Fallback to nearest page in same chapter (or start).
        chapterFirstItem[chapter]?.let { return it }
        return 0
    }

    fun firstItemOfChapter(chapter: Int): Int = chapterFirstItem[chapter] ?: 0

    /** Resolve a visible item to (chapter, page, ratio) for progress persistence. */
    fun progressAnchorForItem(itemIndex: Int, ratioOnItem: Float): PageAddress? {
        if (items.isEmpty()) return null
        val idx = itemIndex.coerceIn(0, items.lastIndex)
        val item = items[idx]
        if (item is StripItem.Page) {
            return PageAddress(item.chapter, item.page)
        }
        // On a seam between chapters: anchor to previous page if available.
        for (i in idx - 1 downTo 0) {
            val prev = items[i]
            if (prev is StripItem.Page) return PageAddress(prev.chapter, prev.page)
        }
        for (i in idx + 1 until items.size) {
            val next = items[i]
            if (next is StripItem.Page) return PageAddress(next.chapter, next.page)
        }
        return null
    }

    private fun pack(chapter: Int, page: Int): Long = (chapter.toLong() shl 32) or page.toLong()
}

fun buildStripItems(chapters: List<app.stackview.reader.core.model.ChapterSummary>): List<StripItem> {
    val out = ArrayList<StripItem>()
    for (i in chapters.indices) {
        val ch = chapters[i]
        for (p in 0 until ch.pageCount) out.add(StripItem.Page(ch.index, p))
        val nextTitle = chapters.getOrNull(i + 1)?.title
        out.add(StripItem.Seam(ch.index, ch.title, nextTitle))
    }
    return out
}
