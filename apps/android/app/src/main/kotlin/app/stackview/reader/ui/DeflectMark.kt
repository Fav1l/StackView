package app.stackview.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate

/**
 * StackView platform mark — 01 DEFLECT / 偏转, on the shared 256-unit grid.
 *
 * Ink seat, paper slot, a vermilion block that left its place and turned
 * clockwise by 45 degrees, and the amber echo one frame behind. The mark
 * carries no media-specific symbol; the same shape can sit beside novels,
 * comics, audio or video.
 */
@Composable
fun DeflectMark(modifier: Modifier = Modifier, dark: Boolean = false) {
    Canvas(modifier) {
        val s = size.width / 256f
        val seat = if (dark) Color(0xFFFBF8F2) else Color(0xFF191C19)
        val slot = if (dark) Color(0xFF2B2E29) else Color(0xFFE7DFD0)
        drawRoundRect(seat, Offset(38f * s, 32f * s), Size(112f * s, 112f * s), CornerRadius(26f * s, 26f * s))
        drawRoundRect(slot, Offset(134f * s, 106f * s), Size(84f * s, 84f * s), CornerRadius(24f * s, 24f * s))
        rotate(45f, Offset(196f * s, 182f * s)) {
            drawRoundRect(Color(0xFFEBA24E), Offset(156f * s, 142f * s), Size(80f * s, 80f * s), CornerRadius(18f * s, 18f * s))
        }
        rotate(45f, Offset(184f * s, 170f * s)) {
            drawRoundRect(Color(0xFFD95C36), Offset(142f * s, 128f * s), Size(84f * s, 84f * s), CornerRadius(20f * s, 20f * s))
        }
    }
}
