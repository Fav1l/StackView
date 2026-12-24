package app.stackview.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * StackView platform mark — 01 DEFLECT / 偏转, on the shared 256-unit grid.
 *
 * Ink seat, paper slot, a vermilion block that left its place and turned
 * clockwise by 45 degrees, and the amber echo one frame behind. The mark
 * carries no media-specific symbol; the same shape can sit beside novels,
 * comics, audio or video.
 */
/**
 * StackView mark — 「出格 OUT OF FRAME」 (original draft, 2026-12-24).
 *
 * An ink view-frame; the next layer (orange) has slipped out of it and the amber echo
 * trails one step behind. It is a new original abstract mark: no iReader logo/asset is
 * copied. Draft status: pending final product-owner sign-off.
 */
@Composable
fun StackViewMark(modifier: Modifier = Modifier, dark: Boolean = false) {
    Canvas(modifier) {
        val s = size.width / 256f
        val ink = if (dark) Color(0xFFFBF8F2) else Color(0xFF191C19)
        drawRoundRect(
            color = ink,
            topLeft = Offset(39f * s, 39f * s),
            size = Size(154f * s, 154f * s),
            cornerRadius = CornerRadius(37f * s, 37f * s),
            style = Stroke(width = 17f * s),
        )
        drawRoundRect(
            color = Color(0xFFEBA24E),
            topLeft = Offset(119f * s, 119f * s),
            size = Size(78f * s, 78f * s),
            cornerRadius = CornerRadius(19f * s, 19f * s),
        )
        drawRoundRect(
            color = Color(0xFFD95C36),
            topLeft = Offset(107f * s, 107f * s),
            size = Size(79f * s, 79f * s),
            cornerRadius = CornerRadius(20f * s, 20f * s),
        )
    }
}
