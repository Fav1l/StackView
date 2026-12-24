package app.mangastack.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Shared visual language: warm paper, near-black ink, one persimmon accent.
val Paper = Color(0xFFF4F0E7)
val PaperDeep = Color(0xFFECE6D8)
val Card = Color(0xFFFCFAF5)
val Ink = Color(0xFF1F211D)
val Muted = Color(0xFF73776E)
val Faint = Color(0xFFA3A69C)
val Hairline = Color(0xFFDED7C8)
val Accent = Color(0xFFD95C36)
val AccentDark = Color(0xFFB54725)
val Green = Color(0xFF3D7A59)
val GreenSoft = Color(0xFFE2EDE2)
val Amber = Color(0xFF9A6A22)
val AmberSoft = Color(0xFFF2E8CF)
val RailText = Color(0xFFF2EEE4)

@Composable
fun MangaStackTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Accent,
            onPrimary = RailText,
            background = Paper,
            surface = Card,
            onBackground = Ink,
            onSurface = Ink,
        ),
        content = content,
    )
}
