package app.mangastack.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// M1 semantic tokens. Authority: docs/product/design-system.md.
// Old M0 brand raw values stay available under distinct names.
val Paper = Color(0xFFF4F0E7)
val PaperDeep = Color(0xFFECE6D8)
val Card = Color(0xFFFCFAF5)
val Ink = Color(0xFF1F211D)
val Muted = Color(0xFF555A52)          // text.secondary, 6.22:1 on paper
val Faint = Color(0xFF636860)          // text.tertiary, 5.02:1 on paper
val Hairline = Color(0xFFDED7C8)
val Accent = Color(0xFFD95C36)         // accent.default: graphics/progress only
val AccentDark = Color(0xFFAD4321)     // accent.text: 5.13:1 on paper
val ActionPrimary = Color(0xFFB54725)  // primary button fill, 5.17:1 with on-accent
val OnAccent = Color(0xFFFCFAF5)
val Green = Color(0xFF3D7A59)
val GreenSoft = Color(0xFFE2EDE2)
val SuccessText = Color(0xFF2F6548)
val Amber = Color(0xFF9A6A22)
val AmberSoft = Color(0xFFF2E8CF)
val WarningText = Color(0xFF7C5419)
val RailText = Color(0xFFF2EEE4)
val RailSoft = Color(0xFF2A2E29)
val SelectionBg = Color(0xFFF8E7DE)

@Composable
fun MangaStackTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = ActionPrimary,
            onPrimary = OnAccent,
            background = Paper,
            surface = Card,
            onBackground = Ink,
            onSurface = Ink,
        ),
        content = content,
    )
}
