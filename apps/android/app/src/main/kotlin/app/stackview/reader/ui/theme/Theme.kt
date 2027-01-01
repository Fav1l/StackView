package app.stackview.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * V2 shell theme. Feature UI reads `SvTokens` directly; MaterialTheme exists
 * only so low-level Material primitives inherit the same palette.
 * Old M0 aliases below are kept as deprecated names for legacy code only;
 * new code must use `SvTokens`.
 */
@Deprecated("V2 uses SvTokens") val Paper = SvTokens.Colors.Canvas
@Deprecated("V2 uses SvTokens") val PaperDeep = SvTokens.Colors.Panel
@Deprecated("V2 uses SvTokens") val Card = SvTokens.Colors.Surface
@Deprecated("V2 uses SvTokens") val Ink = SvTokens.Colors.Ink
@Deprecated("V2 uses SvTokens") val Muted = SvTokens.Colors.Muted
@Deprecated("V2 uses SvTokens") val Faint = SvTokens.Colors.Faint
@Deprecated("V2 uses SvTokens") val Hairline = SvTokens.Colors.Hairline
@Deprecated("V2 uses SvTokens") val Accent = SvTokens.Colors.Accent
@Deprecated("V2 uses SvTokens") val AccentDark = SvTokens.Colors.AccentText
@Deprecated("V2 uses SvTokens") val ActionPrimary = SvTokens.Colors.Action
@Deprecated("V2 uses SvTokens") val OnAccent = SvTokens.Colors.OnAction
@Deprecated("V2 uses SvTokens") val Green = SvTokens.Colors.Success
@Deprecated("V2 uses SvTokens") val GreenSoft = SvTokens.Colors.SuccessBg
@Deprecated("V2 uses SvTokens") val SuccessText = SvTokens.Colors.Success
@Deprecated("V2 uses SvTokens") val Amber = SvTokens.Colors.Warning
@Deprecated("V2 uses SvTokens") val AmberSoft = SvTokens.Colors.WarningBg
@Deprecated("V2 uses SvTokens") val WarningText = SvTokens.Colors.Warning
@Deprecated("V2 uses SvTokens") val SelectionBg = SvTokens.Colors.Panel

@Composable
fun StackViewTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = SvTokens.Colors.Action,
            onPrimary = SvTokens.Colors.OnAction,
            background = SvTokens.Colors.Canvas,
            surface = SvTokens.Colors.Surface,
            onBackground = SvTokens.Colors.Ink,
            onSurface = SvTokens.Colors.Ink,
        ),
        content = content,
    )
}
