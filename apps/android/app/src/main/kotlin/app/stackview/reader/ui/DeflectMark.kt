package app.stackview.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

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
/**
 * StackView logo — user-selected option A, 「破格 OFF-GRID」 (2026-12-24).
 *
 * Exact mark-d geometry from docs/brand/concepts/d-off-grid.svg: left ink column, ink
 * top-right block, warm-paper empty slot, amber slide page and the vermilion page that
 * leaves the grid.  The dark variant flips ink -> paper for the launcher foreground.
 */
@Composable
fun StackViewMark(modifier: Modifier = Modifier, dark: Boolean = false) {
    Canvas(modifier) {
        val s = size.width / 256f
        val ink = if (dark) Color(0xFFFBF8F2) else Color(0xFF191C19)
        val slot = if (dark) Color(0xFF2B2E29) else Color(0xFFECE5D7)
        fun block(x: Float, y: Float, w: Float, h: Float, color: Color) =
            drawRoundRect(color, Offset(x * s, y * s), Size(w * s, h * s), CornerRadius(6f * s, 6f * s))
        block(26f, 34f, 96f, 188f, ink)        // long ink block — the grid's anchor
        block(138f, 34f, 92f, 78f, ink)        // top-right ink block
        block(138f, 126f, 92f, 96f, slot)      // warm-paper empty slot
        block(166f, 152f, 84f, 90f, Color(0xFFEBA24E)) // amber echo
        block(154f, 142f, 86f, 92f, Color(0xFFD95C36)) // vermilion page leaving the grid
    }
}
