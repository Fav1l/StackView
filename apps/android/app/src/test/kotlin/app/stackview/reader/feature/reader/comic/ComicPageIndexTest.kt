package app.stackview.reader.feature.reader.comic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicPageIndexTest {
    @Test
    fun crossChapterBoundariesMapContinuouslyBothDirections() {
        val idx = FlatPageIndex(listOf(3, 2, 4))
        assertEquals(9, idx.total)
        assertEquals(PageAddress(0, 2), idx.flatToAddress(2))
        assertEquals(PageAddress(1, 0), idx.flatToAddress(3))
        assertEquals(3, idx.addressToFlat(1, 0))
        assertEquals(2, idx.addressToFlat(0, 2))
        assertEquals(PageAddress(2, 0), idx.flatToAddress(5))
        assertEquals(5, idx.firstFlatOfChapter(2))
    }

    @Test
    fun zeroPageChaptersAreSkippedAndInvalidIndicesRejected() {
        val idx = FlatPageIndex(listOf(0, 2, 0, 1))
        assertEquals(3, idx.total)
        assertEquals(PageAddress(1, 0), idx.flatToAddress(0))
        assertEquals(PageAddress(3, 0), idx.flatToAddress(2))
        assertTrue(runCatching { idx.addressToFlat(0, 0) }.isFailure)
        assertTrue(runCatching { idx.flatToAddress(3) }.isFailure)
    }

    @Test
    fun stripLayoutResolvesPagesAndSeamAnchors() {
        val items = listOf(
            StripItem.Page(0, 0), StripItem.Page(0, 1),
            StripItem.Seam(0, "第一话", "第二话"),
            StripItem.Page(1, 0), StripItem.Page(1, 1), StripItem.Page(1, 2),
            StripItem.Seam(1, "第二话", null),
        )
        val layout = StripLayout(items)
        assertEquals(0, layout.itemIndexForPage(0, 0))
        assertEquals(3, layout.itemIndexForPage(1, 0))
        assertEquals(5, layout.itemIndexForPage(1, 2))
        assertEquals(PageAddress(0, 1), layout.progressAnchorForItem(2, 1f))
        assertEquals(PageAddress(1, 0), layout.progressAnchorForItem(3, 0.4f))
    }
}
