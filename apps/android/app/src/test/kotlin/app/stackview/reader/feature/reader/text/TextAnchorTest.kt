package app.stackview.reader.feature.reader.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextAnchorTest {
    @Test
    fun mapsOffsetsToExactPageAcrossReflow() {
        val layoutA = intArrayOf(0, 420, 890, 1300)
        val layoutB = intArrayOf(0, 300, 610, 950, 1280)
        val charOffset = 700

        val pageA = TextAnchor.pageIndexForCharOffset(layoutA, charOffset)
        val pageB = TextAnchor.pageIndexForCharOffset(layoutB, charOffset)
        assertEquals(1, pageA)
        assertEquals(2, pageB)
        assertEquals(420, TextAnchor.charOffsetForPage(layoutA, pageA))
        assertEquals(610, TextAnchor.charOffsetForPage(layoutB, pageB))
    }

    @Test
    fun boundaryAndEmptyCasesAreClamped() {
        assertEquals(0, TextAnchor.pageIndexForCharOffset(intArrayOf(), 100))
        val starts = intArrayOf(0, 100, 200)
        assertEquals(0, TextAnchor.pageIndexForCharOffset(starts, 0))
        assertEquals(1, TextAnchor.pageIndexForCharOffset(starts, 100))
        assertEquals(2, TextAnchor.pageIndexForCharOffset(starts, 99999))
        assertEquals(200, TextAnchor.charOffsetForPage(starts, 99))
        assertEquals(0, TextAnchor.charOffsetForPage(intArrayOf(), 3))
    }
}
