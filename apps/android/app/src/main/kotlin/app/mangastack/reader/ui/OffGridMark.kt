package app.mangastack.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import app.mangastack.reader.ui.theme.Accent
import app.mangastack.reader.ui.theme.Ink
import app.mangastack.reader.ui.theme.RailText

/**
 * Brand direction D — OFF-GRID on the shared 256-unit grid.
 *
 * Two panels hold the grid, one warm-grey slot stays empty, and a vermilion
 * page stack slips out with the amber page behind it.
 */
@Composable
fun OffGridMark(modifier: Modifier = Modifier, dark: Boolean = false) {
    Canvas(modifier) {
        val s = size.width / 256f
        val r = CornerRadius(6f * s, 6f * s)
        val panel = if (dark) RailText else Ink
        val slot = if (dark) Color(0xFF2A2E29) else Color(0xFFECE5D7)
        drawRoundRect(color = panel, topLeft = Offset(26f * s, 34f * s), size = Size(96f * s, 188f * s), cornerRadius = r)
        drawRoundRect(color = panel, topLeft = Offset(138f * s, 34f * s), size = Size(92f * s, 78f * s), cornerRadius = r)
        drawRoundRect(color = slot, topLeft = Offset(138f * s, 126f * s), size = Size(92f * s, 96f * s), cornerRadius = r)
        drawRoundRect(color = Color(0xFFEBA24E), topLeft = Offset(166f * s, 152f * s), size = Size(84f * s, 90f * s), cornerRadius = r)
        drawRoundRect(color = Accent, topLeft = Offset(154f * s, 142f * s), size = Size(86f * s, 92f * s), cornerRadius = r)
    }
}
