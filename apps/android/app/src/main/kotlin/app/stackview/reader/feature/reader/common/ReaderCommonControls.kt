package app.stackview.reader.feature.reader.common

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import kotlin.math.sqrt
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.R
import app.stackview.reader.ui.accessibleClick
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun OptionGrid(options: List<String>, selected: Int, tone: ReadingTone, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(3).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { column, label ->
                    val index = rowIndex * 3 + column
                    val active = index == selected
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) tone.selected else tone.bg).border(1.dp, if (active) tone.accent else tone.line, RoundedCornerShape(12.dp)).clickable { onSelect(index) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) tone.fg else tone.secondary, fontSize = 12.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun SettingLabel(text: String, tone: ReadingTone, modifier: Modifier = Modifier) {
    Text(text, color = tone.secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, modifier = modifier.padding(bottom = 7.dp))
}

@Composable
internal fun SegmentedRow(options: List<String>, selected: Int, tone: ReadingTone, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) tone.selected else tone.bg).border(1.dp, if (active) tone.accent else tone.line, RoundedCornerShape(12.dp)).clickable { onSelect(index) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (active) tone.fg else tone.secondary, fontSize = 12.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun StepButton(label: String, enabled: Boolean, tone: ReadingTone, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(tone.selected).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) tone.fg else tone.tertiary.copy(alpha = 0.45f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun ToneRow(selected: Int, tone: ReadingTone, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        readingTones.forEachIndexed { index, item ->
            Column(Modifier.weight(1f).clickable { onSelect(index) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(item.bg).border(if (index == selected) 2.dp else 1.dp, if (index == selected) item.accentText else item.line, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    if (index == selected) Text("✓", color = item.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Text(item.name, color = if (index == selected) tone.fg else tone.secondary, fontSize = 10.5.sp, fontWeight = if (index == selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpacingSheet(
    style: BookStyle,
    tone: ReadingTone,
    onStyle: (BookStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("间距设置", color = tone.fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("恢复默认", color = tone.accentText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                    onStyle(style.copy(lineHeight = 1.8f, paragraphSpacing = 0.4f, marginTopDp = 26f, marginBottomDp = 54f, marginHorizontalDp = 24f))
                }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
            Text("即时生效 · 当前字号 ${style.fontSize}", color = tone.tertiary, fontSize = 11.5.sp)
            SpacingSlider("行间距", style.lineHeight, 1.3f..2.4f, fmt2(style.lineHeight) + "×", tone) { onStyle(style.copy(lineHeight = it)) }
            SpacingSlider("段间距", style.paragraphSpacing, 0f..1.4f, fmt2(style.paragraphSpacing) + " em", tone) { onStyle(style.copy(paragraphSpacing = it)) }
            SpacingSlider("上间距", style.marginTopDp, 16f..48f, "${style.marginTopDp.roundToInt()} dp", tone) { onStyle(style.copy(marginTopDp = it)) }
            SpacingSlider("下间距", style.marginBottomDp, 24f..64f, "${style.marginBottomDp.roundToInt()} dp", tone) { onStyle(style.copy(marginBottomDp = it)) }
            SpacingSlider("左右间距", style.marginHorizontalDp, 16f..40f, "${style.marginHorizontalDp.roundToInt()} dp", tone) { onStyle(style.copy(marginHorizontalDp = it)) }
            Spacer(Modifier.height(8.dp))
            Text("行距 = 字号 × 倍数；段距以 em 计；上下左右间距按 dp。改动会重新分页，位置锚定当前首字符。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
internal fun SpacingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    tone: ReadingTone,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = tone.secondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = tone.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = sliderColors(tone),
            modifier = Modifier.fillMaxWidth().height(36.dp),
        )
    }
}

@Composable
internal fun sliderColors(tone: ReadingTone) = SliderDefaults.colors(
    thumbColor = tone.accent,
    activeTrackColor = tone.accent,
    inactiveTrackColor = tone.line,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

@Composable
internal fun CenterMenuPanel(
    style: BookStyle,
    tone: ReadingTone,
    chapterIndex: Int,
    chapterCount: Int,
    progressLabel: String,
    overallNow: Float,
    scrub: Float?,
    onScrub: (Float?) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onJumpOverall: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 2.dp)) {
        Text(
            if (style.showProgress && progressLabel.isNotEmpty())
                "第 ${chapterIndex + 1} / $chapterCount 章 · $progressLabel"
            else "第 ${chapterIndex + 1} / $chapterCount 章",
            color = tone.secondary, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val previous = chapterIndex > 0
            val next = chapterIndex < chapterCount - 1
            Text(
                "上一章",
                color = if (previous) tone.fg else tone.tertiary.copy(alpha = 0.4f),
                fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .accessibleClick(label = "上一章", enabled = previous, onClick = onPrevChapter)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Slider(
                value = (scrub ?: overallNow).coerceIn(0f, 1f),
                onValueChange = { value -> onScrub(value.coerceIn(0f, 1f)) },
                onValueChangeFinished = {
                    val value = scrub
                    if (value != null) onJumpOverall(value)
                    onScrub(null)
                },
                colors = SliderDefaults.colors(
                    thumbColor = tone.accent,
                    activeTrackColor = tone.accent,
                    inactiveTrackColor = tone.line,
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            Text(
                "下一章",
                color = if (next) tone.fg else tone.tertiary.copy(alpha = 0.4f),
                fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .accessibleClick(label = "下一章", enabled = next, onClick = onNextChapter)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
internal fun switchColors(tone: ReadingTone) = SwitchDefaults.colors(
    checkedThumbColor = tone.bg,
    checkedTrackColor = tone.accent,
    uncheckedThumbColor = tone.tertiary,
    uncheckedTrackColor = tone.line,
)

@Composable
internal fun QuickSettingsPanel(
    style: BookStyle,
    tone: ReadingTone,
    onStyle: (BookStyle) -> Unit,
    onMoreSpacing: () -> Unit,
    onMoreBackgrounds: () -> Unit,
    onPageModes: () -> Unit,
    onMoreSettings: () -> Unit,
) {
    var showFonts by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickPill("A−", tone, enabled = style.fontSize > 14) { onStyle(style.copy(fontSize = (style.fontSize - 1).coerceAtLeast(14))) }
            Text(
                "${style.fontSize}",
                color = tone.fg,
                fontSize = 18.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.width(34.dp),
            )
            QuickPill("A+", tone, enabled = style.fontSize < 26) { onStyle(style.copy(fontSize = (style.fontSize + 1).coerceAtMost(26))) }
            Box(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(50)).background(tone.selected)
                    .accessibleClick(label = "字体，当前${fontFamilyName(style.fontFamily)}", role = Role.Button) {
                        showFonts = !showFonts
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "字体 · ${fontFamilyName(style.fontFamily)} " + if (showFonts) "⌃" else "⌄",
                    color = tone.fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        if (showFonts) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (0..3).forEach { index ->
                    val active = style.fontFamily == index
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (active) tone.selected else tone.bg)
                            .border(1.dp, if (active) tone.accent else tone.line, RoundedCornerShape(12.dp))
                            .accessibleClick(
                                label = "选择字体 ${fontFamilyName(index)}",
                                role = Role.RadioButton,
                                selected = active,
                            ) {
                                onStyle(style.copy(fontFamily = index))
                                showFonts = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            fontFamilyName(index),
                            color = if (active) tone.fg else tone.secondary,
                            fontFamily = if (index == 1) WenKaiFamily else readerFontFamily(index),
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("行距", color = tone.secondary, fontSize = 12.sp, modifier = Modifier.width(34.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quickLinePresets.forEach { preset ->
                    val selected = abs(style.lineHeight - preset) < 0.06f
                    Box(
                        Modifier.height(44.dp).width(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (selected) tone.selected else Color.Transparent)
                            .border(1.dp, if (selected) tone.accent else tone.line, RoundedCornerShape(12.dp))
                            .accessibleClick(
                                label = "行距 ${preset}",
                                role = Role.RadioButton,
                                selected = selected,
                            ) { onStyle(style.copy(lineHeight = preset)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${preset}×",
                            color = if (selected) tone.fg else tone.secondary,
                            fontSize = 11.5.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            QuickPill("更多间距", tone) { onMoreSpacing() }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            readingTones.forEachIndexed { index, item ->
                val selected = style.tone == index && style.customBg == 0L && style.customFg == 0L
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .accessibleClick(
                            label = "阅读背景 ${item.name}",
                            role = Role.RadioButton,
                            selected = selected,
                        ) { onStyle(style.copy(tone = index, customBg = 0L, customFg = 0L)) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(item.bg)
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) item.fg else item.line,
                                RoundedCornerShape(10.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.texture != 0) {
                            Image(
                                painter = painterResource(R.drawable.reader_paper_grain),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        if (selected) {
                            Text("✓", color = item.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        item.name,
                        color = if (selected) tone.fg else tone.secondary,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "翻页方式 · ${pageModes[style.pageMode.coerceIn(0, pageModes.lastIndex)]}",
                color = tone.fg,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .accessibleClick(label = "翻页方式", onClick = onPageModes)
                    .padding(horizontal = 8.dp, vertical = 15.dp),
            )
            Spacer(Modifier.weight(1f))
            Text(
                "更多设置 ›",
                color = tone.fg,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .accessibleClick(label = "更多设置", onClick = onMoreSettings)
                    .padding(horizontal = 8.dp, vertical = 15.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            QuickPill("更多背景", tone) { onMoreBackgrounds() }
        }
    }
}

@Composable
internal fun QuickPill(label: String, tone: ReadingTone, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(50)).background(tone.selected)
            .accessibleClick(label = label, enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (enabled) tone.fg else tone.tertiary.copy(alpha = 0.4f), fontSize = 12.5.sp, fontWeight = FontWeight.Medium) }
}

@Composable
internal fun LineSpacingGlyph(index: Int, selected: Boolean, tone: ReadingTone, onClick: () -> Unit) {
    Box(
        Modifier.padding(end = 4.dp).size(40.dp).clip(RoundedCornerShape(50)).background(if (selected) tone.selected else Color.Transparent)
            .border(if (selected) 1.dp else 0.dp, if (selected) tone.accent else Color.Transparent, RoundedCornerShape(50))
            .accessibleClick(
                label = "行距预设 ${index + 1}",
                role = Role.RadioButton,
                selected = selected,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 20.dp, height = 22.dp)) {
            val fractions = when (index) { 0 -> listOf(0.16f, 0.34f, 0.66f, 0.84f); 1 -> listOf(0.08f, 0.36f, 0.64f, 0.92f); 2 -> listOf(0.06f, 0.30f, 0.70f, 0.94f); else -> listOf(0.02f, 0.32f, 0.68f, 0.98f) }
            fractions.forEach { f ->
                drawLine(
                    color = if (selected) tone.fg else tone.secondary,
                    start = androidx.compose.ui.geometry.Offset(0f, size.height * f),
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height * f),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
internal fun ReaderSubpage(
    tone: ReadingTone,
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(tone.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(50))
                    .accessibleClick(label = "返回", onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text("‹", color = tone.fg, fontSize = 30.sp)
            }
            Text(title, color = tone.fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp)) {
            content()
        }
    }
}

@Composable
internal fun SpacingPage(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onBack: () -> Unit) {
    ReaderSubpage(tone, "间距设置", onBack) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("即时生效 · 当前字号 ${style.fontSize}", color = tone.tertiary, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
            Text("恢复默认", color = tone.accentText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                onStyle(style.copy(lineHeight = 1.8f, paragraphSpacing = 0.4f, marginTopDp = 26f, marginBottomDp = 54f, marginHorizontalDp = 24f))
            }.padding(horizontal = 10.dp, vertical = 8.dp))
        }
        SpacingSlider("行间距", style.lineHeight, 1.3f..2.4f, fmt2(style.lineHeight) + "×", tone) { onStyle(style.copy(lineHeight = it)) }
        SpacingSlider("段间距", style.paragraphSpacing, 0f..1.4f, fmt2(style.paragraphSpacing) + " em", tone) { onStyle(style.copy(paragraphSpacing = it)) }
        SpacingSlider("上间距", style.marginTopDp, 16f..48f, "${style.marginTopDp.roundToInt()} dp", tone) { onStyle(style.copy(marginTopDp = it)) }
        SpacingSlider("下间距", style.marginBottomDp, 24f..64f, "${style.marginBottomDp.roundToInt()} dp", tone) { onStyle(style.copy(marginBottomDp = it)) }
        SpacingSlider("左右间距", style.marginHorizontalDp, 16f..40f, "${style.marginHorizontalDp.roundToInt()} dp", tone) { onStyle(style.copy(marginHorizontalDp = it)) }
        Spacer(Modifier.height(8.dp))
        Text("行距 = 字号 × 倍数；段距以 em 计；上下左右间距按 dp。改动会重新分页，位置锚定当前首字符。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
    }
}

// iReader's "选择翻页方式" is a bottom overlay WindowBase (200ms slide-up), not a full-screen
// settings page. Its five 69dp cards scroll horizontally; unselected cards are alpha 0.4
// (no extra selected outline). This is our own illustration, drawn in Compose.

@Composable
internal fun PageModeSheet(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onDismiss: () -> Unit) {
    val selected = style.pageMode.coerceIn(0, pageModes.lastIndex)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f))
                .clickable(onClick = onDismiss),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(tone.bg)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(50))
                        .accessibleClick(label = "关闭翻页方式选择", onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { ReaderGlyphIcon(ReaderGlyph.ChevronDown, tone.fg, Modifier.size(22.dp)) }
                Text(
                    "选择翻页方式", color = tone.fg, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(44.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                pageModes.forEachIndexed { index, label ->
                    val isSelected = index == selected
                    Column(
                        Modifier.width(69.dp)
                            .graphicsLayer { alpha = if (isSelected) 1f else 0.4f }
                            .accessibleClick(
                                label = "翻页方式 $label",
                                role = Role.RadioButton,
                                selected = isSelected,
                            ) { onStyle(style.copy(pageMode = index)) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PageModeThumb(index, tone, Modifier.width(66.dp).height(88.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(label, color = tone.fg, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PageModeThumb(mode: Int, tone: ReadingTone, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val ink = tone.fg
        val accent = tone.accent
        val corner = 4.dp.toPx()
        val line = 1.dp.toPx()
        val stroke = 1.7.dp.toPx()

        fun arrow(from: Offset, to: Offset) {
            val dx = to.x - from.x
            val dy = to.y - from.y
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            val ux = dx / len
            val uy = dy / len
            drawLine(accent, from, to, strokeWidth = stroke, cap = StrokeCap.Round)
            val head = stroke * 2.4f
            val bx = to.x - ux * head
            val by = to.y - uy * head
            drawLine(accent, to, Offset(bx - uy * head * 0.65f, by + ux * head * 0.65f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(accent, to, Offset(bx + uy * head * 0.65f, by - ux * head * 0.65f), strokeWidth = stroke, cap = StrokeCap.Round)
        }

        // A second sheet behind gives cover/translate a two-page feel.
        if (mode == 1 || mode == 4) {
            drawRoundRect(
                color = ink.copy(alpha = 0.06f),
                topLeft = Offset(w * 0.22f, h * 0.04f), size = Size(w * 0.68f, h * 0.84f),
                cornerRadius = CornerRadius(corner * 1.2f, corner * 1.2f),
            )
        }
        val left = w * 0.08f
        val top = h * 0.055f
        val pageW = w * 0.74f
        val pageH = h * 0.80f
        drawRoundRect(
            color = ink.copy(alpha = 0.045f),
            topLeft = Offset(left, top), size = Size(pageW, pageH),
            cornerRadius = CornerRadius(corner, corner),
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.50f),
            topLeft = Offset(left, top), size = Size(pageW, pageH),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = line),
        )
        // three text bars
        for (i in 0 until 3) {
            val barW = pageW * (if (i == 1) 0.56f else 0.62f)
            drawRoundRect(
                color = ink.copy(alpha = 0.28f),
                topLeft = Offset(left + pageW * 0.13f, top + pageH * (0.13f + i * 0.11f)),
                size = Size(barW, h * 0.022f),
                cornerRadius = CornerRadius(h * 0.011f, h * 0.011f),
            )
        }
        val by = top + pageH - h * 0.10f
        when (mode) {
            0 -> {
                // curled corner + a left arrow
                val fold = w * 0.24f
                val p = Path().apply {
                    moveTo(left + pageW - fold, top + pageH)
                    lineTo(left + pageW, top + pageH - fold)
                    lineTo(left + pageW, top + pageH)
                    close()
                }
                drawPath(p, color = accent.copy(alpha = 0.30f))
                drawPath(p, color = accent.copy(alpha = 0.9f), style = Stroke(width = line))
                arrow(Offset(left + pageW * 0.30f, by), Offset(left + pageW * 0.06f, by))
            }
            1 -> arrow(Offset(left + pageW * 0.92f, by), Offset(left + pageW * 0.43f, by))
            2 -> {
                val x = left + pageW * 0.20f
                arrow(Offset(x, top + pageH * 0.84f), Offset(x, top + pageH * 0.62f))
                arrow(Offset(x + w * 0.11f, top + pageH * 0.62f), Offset(x + w * 0.11f, top + pageH * 0.84f))
            }
            4 -> {
                arrow(Offset(left + pageW * 0.92f, by), Offset(left + pageW * 0.52f, by))
                arrow(Offset(left + pageW * 0.10f, by), Offset(left + pageW * 0.50f, by))
            }
        }
    }
}

@Composable
internal fun MoreBackgroundsPage(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onBack: () -> Unit) {
    val ratio = contrastRatio(tone.fg, tone.bg)
    val isCustom = style.customBg != 0L || style.customFg != 0L
    ReaderSubpage(tone, "更多背景", onBack) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isCustom) "自选配色 · 即时生效" else "纸白（默认）", color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("字 ${hexRgb(tone.fg)} · 底 ${hexRgb(tone.bg)}", color = tone.tertiary, fontSize = 10.5.sp)
            }
            Text("恢复纸白", color = tone.accentText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onStyle(style.copy(tone = 0, customBg = 0L, customFg = 0L)) }.padding(horizontal = 10.dp, vertical = 8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "字/底对比度 " + "%.1f".format(ratio) + " : 1" + when {
                ratio < 3f -> " · 太低，文字难读"
                ratio < 4.5f -> " · 偏低，建议换色"
                else -> " · 清晰"
            },
            color = if (ratio < 4.5f) tone.accentText else tone.tertiary,
            fontSize = 11.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("字体颜色", color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("掌阅 19 色", color = tone.tertiary, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(10.dp))
        IReaderSwatchGrid(ireaderFontColors, style.customFg, tone) { color ->
            onStyle(style.copy(tone = 0, customFg = color))
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("背景颜色", color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("掌阅 19 色", color = tone.tertiary, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(10.dp))
        IReaderSwatchGrid(ireaderBgColors, style.customBg, tone) { color ->
            val bg = Color(color)
            onStyle(style.copy(tone = 0, customBg = color, customFg = if (style.customFg == 0L) defaultInkFor(bg) else style.customFg))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "色值来自掌阅 8.7.5.2 APK：array/custom_color_font_array 与 custom_color_bg_array，各 19 色，按 APK 原顺序。选背景时会先自动配一个清晰的内置字色，之后可再点字体颜色；可随时恢复纸白。上传背景图 / 自定义取色器尚未提供。",
            color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp,
        )
    }
}

@Composable
internal fun IReaderSwatchGrid(colors: LongArray, selected: Long, tone: ReadingTone, onPick: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        colors.toList().chunked(7).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { argb ->
                    val swatch = Color(argb)
                    val isSelected = selected == argb
                    val checkInk = if (relativeLuminance(swatch) < 0.45f) Color(0xFFFFFAFA) else Color(0xFF111111)
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(swatch)
                            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) tone.fg else tone.line, RoundedCornerShape(50))
                            .accessibleClick(
                                label = "颜色 ${hexRgb(swatch)}",
                                role = Role.RadioButton,
                                selected = isSelected,
                            ) { onPick(argb) },
                        contentAlignment = Alignment.Center,
                    ) { if (isSelected) Text("✓", color = checkInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
                if (row.size < 7) Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal fun hexRgb(color: Color): String {
    val argb = color.toArgb()
    return "#%02X%02X%02X".format((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
}

@Composable
internal fun MoreSettingsPage(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onBack: () -> Unit) {
    ReaderSubpage(tone, "更多设置", onBack) {
        Text("阅读设置已实时自动保存", color = tone.secondary, fontSize = 11.5.sp)
        Spacer(Modifier.height(16.dp))
        SettingLabel("阅读进度", tone)
        SegmentedRow(listOf("隐藏", "显示"), if (style.showProgress) 1 else 0, tone) { onStyle(style.copy(showProgress = it == 1)) }
        Spacer(Modifier.height(12.dp))
        SettingLabel("进度范围", tone)
        SegmentedRow(listOf("全书", "本章"), style.progressScope, tone) { onStyle(style.copy(progressScope = it)) }
        Spacer(Modifier.height(12.dp))
        SettingLabel("进度格式", tone)
        SegmentedRow(listOf("百分比", "页码"), style.progressFormat, tone) { onStyle(style.copy(progressFormat = it)) }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
        Spacer(Modifier.height(16.dp))
        SettingLabel("音量键翻页", tone)
        SegmentedRow(listOf("关闭", "开启"), if (style.volumeTurn) 1 else 0, tone) { onStyle(style.copy(volumeTurn = it == 1)) }
        Spacer(Modifier.height(16.dp))
        SettingLabel("全屏模式", tone)
        SegmentedRow(listOf("关闭", "开启"), if (style.immersive) 1 else 0, tone) { onStyle(style.copy(immersive = it == 1)) }
        Spacer(Modifier.height(16.dp))
        SettingLabel("显示系统状态栏", tone)
        SegmentedRow(listOf("隐藏", "显示"), if (style.showSystemStatusBar) 1 else 0, tone) { onStyle(style.copy(showSystemStatusBar = it == 1)) }
        Spacer(Modifier.height(6.dp))
        Text("开启为沉浸式状态栏：透明叠在书页上，图标随主题变亮/变暗；关闭时连手势条一起隐藏。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(16.dp))
        SettingLabel("书边效果", tone)
        SegmentedRow(listOf("关闭", "开启"), if (style.showPageEdges) 1 else 0, tone) { onStyle(style.copy(showPageEdges = it == 1)) }
        Spacer(Modifier.height(6.dp))
        Text("掌阅同款纸页边缘：左内阴影、上下淡影、右侧叠页条。全屏阅读时贴到屏幕最上/最下；按当前底色自适应，深色底上较淡。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("恢复默认", color = tone.secondary, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onStyle(BookStyle()) }.padding(horizontal = 10.dp, vertical = 7.dp))
            Spacer(Modifier.weight(1f))
            Text("进度 · 音量 · 书边 · 翻页自动保存", color = tone.tertiary, fontSize = 10.5.sp)
        }
    }
}

@Composable
internal fun RowScope.MenuAction(icon: ReaderGlyph, label: String, tone: ReadingTone, active: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
            .accessibleClick(label = label, role = Role.Tab, selected = active, onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(if (active) tone.selected else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) { ReaderGlyphIcon(icon, color = if (active) tone.accentText else tone.fg, modifier = Modifier.size(24.dp)) }
        Text(label, color = if (active) tone.accentText else tone.secondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
internal fun BrightnessPanel(
    style: BookStyle,
    tone: ReadingTone,
    eyeCare: EyeCareSettings,
    onStyle: (BookStyle) -> Unit,
    onToggleEyeCare: (Boolean) -> Unit,
    onOpenEyeCare: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 2.dp, bottom = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ReaderGlyphIcon(ReaderGlyph.Sun, tone.tertiary, Modifier.size(16.dp), strokeDp = 1.5f)
            Slider(
                value = style.brightness.coerceIn(0.4f, 1f),
                enabled = !style.followSystemBrightness,
                onValueChange = { value -> onStyle(style.copy(brightness = value)) },
                valueRange = 0.4f..1f,
                colors = sliderColors(tone),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            ReaderGlyphIcon(ReaderGlyph.Sun, tone.fg, Modifier.size(22.dp), strokeDp = 1.7f)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("系统亮度", color = tone.fg, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = style.followSystemBrightness,
                onCheckedChange = { enabled -> onStyle(style.copy(followSystemBrightness = enabled)) },
                colors = switchColors(tone),
            )
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenEyeCare).padding(vertical = 4.dp)) {
                Text("护眼模式", color = tone.fg, fontSize = 13.sp)
                Text("暖色滤镜 · 悬浮窗 · 可调颜色/蓝光/背光", color = tone.tertiary, fontSize = 10.5.sp)
            }
            Text("›", color = tone.secondary, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenEyeCare).padding(horizontal = 8.dp, vertical = 4.dp))
            Switch(
                checked = eyeCare.enabled,
                onCheckedChange = onToggleEyeCare,
                colors = switchColors(tone),
            )
        }
    }
}

@Composable
internal fun EyeCarePage(tone: ReadingTone, eyeCare: EyeCareSettings, onChange: (EyeCareSettings) -> Unit, onToggleEnable: (Boolean) -> Unit, onBack: () -> Unit) {
    ReaderSubpage(tone, "护眼模式", onBack) {
        Text("我们是如何保护您的眼睛？", color = tone.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("护眼模式", color = tone.fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(checked = eyeCare.enabled, onCheckedChange = onToggleEnable, colors = switchColors(tone))
        }
        Text("滤镜用 SYSTEM_ALERT_WINDOW 悬浮窗覆盖，需要你在系统设置中授予「显示在其他应用上层」；仅在本应用前台显示。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(8.dp))
        SpacingSlider("过滤器颜色", eyeCare.temperatureK.toFloat(), 1000f..6000f, "${eyeCare.temperatureK}K", tone) { onChange(eyeCare.copy(temperatureK = it.roundToInt())) }
        SpacingSlider("蓝光过滤比例", eyeCare.blueFilterPct.toFloat(), 0f..80f, "${eyeCare.blueFilterPct}%", tone) { onChange(eyeCare.copy(blueFilterPct = it.roundToInt())) }
        SpacingSlider("背光削弱强度", eyeCare.backlightDimPct.toFloat(), 0f..40f, "${eyeCare.backlightDimPct}%", tone) { onChange(eyeCare.copy(backlightDimPct = it.roundToInt())) }
        Spacer(Modifier.height(8.dp))
        Text("恢复默认", color = tone.accentText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onChange(EyeCareSettings()) }.padding(horizontal = 4.dp, vertical = 8.dp))
        Spacer(Modifier.height(8.dp))
        Text("这是暖色滤镜 + 亮度压暗的近似，不是医疗设备；屏幕蓝光与视网膜损伤的证据有限（见 reading-ergonomics 的 AAO / Cochrane 2023 摘要）。如长时间阅读，优先休息与眨眼。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
    }
}
