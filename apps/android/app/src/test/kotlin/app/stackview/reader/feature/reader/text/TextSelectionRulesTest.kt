package app.stackview.reader.feature.reader.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSelectionRulesTest {
    private val body = "雨落在旧屋的瓦上，声音很轻。\n我坐在门边，等一封迟迟没有来的信。"

    // 分词本身交给平台 ICU（UAX#29，与系统文本选区同源）；JVM 的 BreakIterator 与
    // Android 的 ICU 不保证同一结果，所以单测只覆盖“分区结果 -> 选区”这一步纯逻辑。

    private val line = "雨落在旧屋的瓦上，声音很轻。"

    @Test
    fun resolve_word_keeps_real_word_inside_line() {
        // 3..5 = 「旧屋」：分词器给出的词，不是整句。
        assertEquals(Sel(3, 5), TextSelectionRules.resolveWord(line, 0, line.length, 4, 3, 5))
    }

    @Test
    fun resolve_word_clamps_segment_to_line_span() {
        // 片段越过行首/行尾时夹回本行（行首缩进没有正文偏移，也靠这一步挡掉）。
        assertEquals(Sel(3, 7), TextSelectionRules.resolveWord(line, 3, 14, 4, 0, 7))
        assertEquals(Sel(5, 10), TextSelectionRules.resolveWord(line, 0, 10, 8, 5, 20))
    }

    @Test
    fun resolve_word_degrades_to_single_char() {
        assertEquals(Sel(5, 6), TextSelectionRules.resolveWord(line, 0, line.length, 5, 5, 5))
        assertEquals(Sel(5, 6), TextSelectionRules.resolveWord(line, 0, line.length, 5, 8, 3))
        assertEquals(Sel(13, 14), TextSelectionRules.resolveWord(line, 0, line.length, 13, 14, 14))
    }

    @Test
    fun resolve_word_rejects_segment_that_swallows_whole_line() {
        // 无标点连写时 ICU 可能把整行当一个片段；那不是词，退回单字起选。
        val stress = "林海墨雨云纸舟风书星山巷潮松城影雪月"
        assertEquals(Sel(5, 6), TextSelectionRules.resolveWord(stress, 0, stress.length, 5, 0, stress.length))
    }

    @Test
    fun resolve_word_fallback_ignores_indent_and_trailing_blanks() {
        val padded = "\u3000\u3000林海墨雨云纸舟\u3000"
        assertEquals(Sel(4, 5), TextSelectionRules.resolveWord(padded, 0, padded.length, 4, 0, padded.length))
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
