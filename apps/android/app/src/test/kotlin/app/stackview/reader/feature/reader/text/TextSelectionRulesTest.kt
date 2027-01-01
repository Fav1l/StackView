package app.stackview.reader.feature.reader.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSelectionRulesTest {
    private val body = "雨落在旧屋的瓦上，声音很轻。\n我坐在门边，等一封迟迟没有来的信。"

    @Test
    fun word_range_stops_at_cjk_punctuation() {
        val comma = body.indexOf('，')
        val r = TextSelectionRules.wordRangeAt(body, comma - 2, 0, comma + 1)
        requireNotNull(r)
        assertTrue(r.start in 0 until comma)
        assertEquals(comma, r.end)
    }

    @Test
    fun punctuation_tap_selects_single_char() {
        val comma = body.indexOf('，')
        val r = TextSelectionRules.wordRangeAt(body, comma, 0, comma + 1)
        requireNotNull(r)
        assertEquals(comma, r.start)
        assertEquals(comma + 1, r.end)
    }

    @Test
    fun extend_right_grows_end() {
        val anchor = Sel(2, 6)
        val e = TextSelectionRules.extend(anchor, 2, 10, body.length)
        assertEquals(2, e.start)
        assertEquals(11, e.end)
    }

    @Test
    fun extend_left_moves_start() {
        val anchor = Sel(6, 10)
        val e = TextSelectionRules.extend(anchor, 6, 2, body.length)
        assertEquals(2, e.start)
        assertEquals(10, e.end)
    }

    @Test
    fun move_start_never_crosses_end() {
        val cur = Sel(4, 8)
        val m = TextSelectionRules.moveStart(cur, 50, body.length)
        assertEquals(7, m.start)
        assertEquals(8, m.end)
    }

    @Test
    fun move_end_never_crosses_start() {
        val cur = Sel(4, 8)
        val m = TextSelectionRules.moveEnd(cur, 0, body.length)
        assertEquals(4, m.start)
        assertEquals(5, m.end)
    }

    @Test
    fun measured_index_skips_synthetic_indent() {
        // Paragraph line: 2 indent chars, body starts at 100, measured text length 22.
        assertEquals(
            2,
            TextSelectionRules.measuredIndex(100, 118, 2, 22, 100),
        )
        assertEquals(
            2,
            TextSelectionRules.measuredIndex(100, 118, 2, 22, 90),
        )
        assertEquals(
            7,
            TextSelectionRules.measuredIndex(100, 118, 2, 22, 105),
        )
        assertEquals(
            22,
            TextSelectionRules.measuredIndex(100, 118, 2, 22, 118),
        )
        assertEquals(
            22,
            TextSelectionRules.measuredIndex(100, 118, 2, 22, 140),
        )
    }
}
