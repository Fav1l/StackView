package app.stackview.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import app.stackview.reader.ui.theme.Ink

/**
 * StackView PAGE STACK identity on the shared 256-unit grid.
 * Three offset pages, four text lines, one vermilion current line.
 * On dark surfaces the front page becomes paper-white (sv-mark-dark).
 */
@Composable
fun PageStackMark(modifier: Modifier = Modifier, dark: Boolean = false) {
    Canvas(modifier) {
        val s = size.width / 256f
        val r = CornerRadius(16f * s, 16f * s)
        val lineR = CornerRadius(7f * s, 7f * s)
        val back = if (dark) Color(0xFF2B2E29) else Ink
        val amber = Color(0xFFEBA24E)
        val front = if (dark) Color(0xFFFBF8F2) else Ink
        val line = if (dark) Ink else Color(0xFFFBF8F2)
        drawRoundRect(back, Offset(56f * s, 26f * s), Size(146f * s, 202f * s), r)
        drawRoundRect(amber, Offset(68f * s, 33f * s), Size(140f * s, 198f * s), r)
        drawRoundRect(front, Offset(80f * s, 40f * s), Size(140f * s, 196f * s), r)
        drawRoundRect(line, Offset(104f * s, 82f * s), Size(92f * s, 14f * s), lineR)
        drawRoundRect(line, Offset(104f * s, 110f * s), Size(72f * s, 14f * s), lineR)
        drawRoundRect(Color(0xFFD95C36), Offset(104f * s, 142f * s), Size(96f * s, 14f * s), lineR)
        drawRoundRect(line, Offset(104f * s, 180f * s), Size(58f * s, 14f * s), lineR)
    }
}
