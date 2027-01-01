package app.stackview.reader.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.ui.StackViewMark
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.theme.SvTokens

/** Shared V2 surface vocabulary. Feature code composes these pieces instead of inventing local styles. */

@Composable
fun SvMasthead(
    title: String = "栈View",
    eyebrow: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = SvTokens.Size.Gutter, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StackViewMark(modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(SvTokens.Space.Md))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = SvTokens.Colors.Ink,
                fontSize = SvTokens.Type.MastheadSize,
                lineHeight = SvTokens.Type.MastheadLine,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
            )
            if (!eyebrow.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    eyebrow,
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.LabelSize,
                    lineHeight = SvTokens.Type.LabelLine,
                    letterSpacing = 1.2.sp,
                )
            }
        }
        trailing()
    }
}

@Composable
fun SvHairline(modifier: Modifier = Modifier, color: Color = SvTokens.Colors.Hairline) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun SvSubpageHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(SvTokens.Size.Touch)
                .clip(RoundedCornerShape(SvTokens.Radius.Pill))
                .accessibleClick(label = "返回") { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Text("←", color = SvTokens.Colors.Ink, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        }
        Text(
            title,
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.PageTitleSize,
            lineHeight = SvTokens.Type.PageTitleLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(start = 2.dp),
        )
        trailing?.invoke()
    }
}

@Composable
fun SvSectionHead(
    title: String,
    index: String? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = SvTokens.Size.Gutter, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (index != null) {
            Text(
                index,
                color = SvTokens.Colors.AccentText,
                fontSize = SvTokens.Type.LabelSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = SvTokens.Space.Sm, top = 4.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = SvTokens.Colors.Ink,
                fontSize = SvTokens.Type.SectionTitleSize,
                lineHeight = SvTokens.Type.SectionTitleLine,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SvTabs(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    labels: List<String> = options,
) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                val active = index == selected
                val label = labels.getOrElse(index) { option }
                val tint by animateColorAsState(
                    targetValue = if (active) SvTokens.Colors.Ink else SvTokens.Colors.Muted,
                    label = "svTabTint",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .accessibleClick(
                            label = label,
                            role = Role.Tab,
                            selected = active,
                        ) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(13.dp))
                    Text(
                        label,
                        color = tint,
                        fontSize = SvTokens.Type.ItemTitleSize,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .width(22.dp)
                            .height(2.dp)
                            .background(if (active) SvTokens.Colors.Accent else Color.Transparent),
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        SvHairline()
    }
}

@Composable
fun SvPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = SvTokens.Size.Touch)
            .clip(RoundedCornerShape(SvTokens.Radius.Pill))
            .background(if (enabled) SvTokens.Colors.Action else SvTokens.Colors.PanelStrong)
            .accessibleClick(label = label, enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) SvTokens.Colors.OnAction else SvTokens.Colors.Faint,
            fontSize = SvTokens.Type.BodySize,
            lineHeight = SvTokens.Type.BodyLine,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SvTextAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = SvTokens.Colors.AccentText,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = SvTokens.Size.Touch, minHeight = SvTokens.Size.Touch)
            .clip(RoundedCornerShape(SvTokens.Radius.Sm))
            .accessibleClick(label = label, enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) color else SvTokens.Colors.Faint,
            fontSize = SvTokens.Type.BodySize,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SvNoticeBar(
    message: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val bg = if (error) SvTokens.Colors.DangerBg else SvTokens.Colors.InkSoft
    val fg = if (error) SvTokens.Colors.Danger else SvTokens.Colors.Ink
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SvTokens.Size.Gutter, vertical = 4.dp)
            .clip(RoundedCornerShape(SvTokens.Radius.Md))
            .background(bg)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message,
            color = fg,
            fontSize = SvTokens.Type.MetaSize,
            lineHeight = SvTokens.Type.MetaLine,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (actionLabel != null && onAction != null) {
            SvTextAction(label = actionLabel, onClick = onAction, color = if (error) SvTokens.Colors.Danger else SvTokens.Colors.Action)
        }
    }
}

@Composable
fun SvStatePane(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    mark: Boolean = true,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    busy: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (mark) {
            StackViewMark(Modifier.size(54.dp))
            Spacer(Modifier.height(18.dp))
        }
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = SvTokens.Colors.Accent,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.height(14.dp))
        }
        Text(
            title,
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.SectionTitleSize,
            lineHeight = SvTokens.Type.SectionTitleLine,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            color = SvTokens.Colors.Muted,
            fontSize = SvTokens.Type.BodySize,
            lineHeight = SvTokens.Type.BodyLine,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            SvPrimaryButton(label = actionLabel, onClick = onAction)
        }
        if (secondaryLabel != null && onSecondary != null) {
            Spacer(Modifier.height(4.dp))
            SvTextAction(label = secondaryLabel, onClick = onSecondary)
        }
    }
}

@Composable
fun SvBadge(text: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    Text(
        text,
        color = if (accent) SvTokens.Colors.AccentText else SvTokens.Colors.Muted,
        fontSize = SvTokens.Type.LabelSize,
        lineHeight = SvTokens.Type.LabelLine,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .clip(RoundedCornerShape(SvTokens.Radius.Pill))
            .background(if (accent) SvTokens.Colors.AccentSoft else SvTokens.Colors.Panel)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
fun SvSpinner(modifier: Modifier = Modifier) {
    Box(modifier.padding(20.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            color = SvTokens.Colors.Accent,
            strokeWidth = 2.dp,
        )
    }
}

@Composable
fun SvSkeletonBlock(modifier: Modifier = Modifier, alpha: Float = 1f) {
    Box(
        modifier
            .clip(RoundedCornerShape(SvTokens.Radius.Sm))
            .background(SvTokens.Colors.Panel.copy(alpha = alpha)),
    )
}
