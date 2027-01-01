package app.stackview.reader.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.ui.StackViewMark
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.kit.SvBadge
import app.stackview.reader.ui.kit.SvHairline
import app.stackview.reader.ui.kit.SvMasthead
import app.stackview.reader.ui.kit.SvNoticeBar
import app.stackview.reader.ui.kit.SvSectionHead
import app.stackview.reader.ui.kit.SvStatePane
import app.stackview.reader.ui.kit.SvTextAction
import app.stackview.reader.ui.theme.SvTokens
import coil.compose.AsyncImage

@Composable
fun MyScreen(
    repo: LibraryRepository,
    homeMode: String = "parallel",
    onSetHomeMode: (String) -> Unit = {},
    onOpenSources: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenOnline: (platform: String, itemId: String, title: String, cover: String) -> Unit = { _, _, _, _ -> },
) {
    val vm: MyViewModel = viewModel(factory = MyViewModel.Factory(repo))
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SvTokens.Colors.Canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "masthead", contentType = "masthead") {
            SvMasthead(eyebrow = "阅读档案 · LOCAL READER")
        }
        state.notice?.let { notice ->
            item(key = "notice", contentType = "notice") {
                SvNoticeBar(
                    message = notice,
                    error = true,
                    actionLabel = "知道了",
                    onAction = { vm.clearNotice() },
                )
            }
        }
        item(key = "identity", contentType = "identity") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = SvTokens.Size.Gutter, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(SvTokens.Radius.Md)).background(SvTokens.Colors.Panel),
                    contentAlignment = Alignment.Center,
                ) { StackViewMark(Modifier.size(34.dp)) }
                Spacer(Modifier.width(SvTokens.Space.Md))
                Column(Modifier.weight(1f)) {
                    Text(
                        "本地读者",
                        color = SvTokens.Colors.Ink,
                        fontSize = SvTokens.Type.PageTitleSize,
                        lineHeight = SvTokens.Type.PageTitleLine,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        state.schemaLine.ifBlank { "正在读取本地库…" },
                        color = SvTokens.Colors.Muted,
                        fontSize = SvTokens.Type.MetaSize,
                        lineHeight = SvTokens.Type.MetaLine,
                    )
                }
            }
        }
        item(key = "stats", contentType = "stats") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SvTokens.Size.Gutter, vertical = 10.dp)
                    .clip(RoundedCornerShape(SvTokens.Radius.Md))
                    .background(SvTokens.Colors.Surface)
                    .padding(vertical = 14.dp),
            ) {
                StatCell("小说", state.novelCount, Modifier.weight(1f))
                StatCell("漫画", state.comicCount, Modifier.weight(1f))
                StatCell("最近记录", state.history.size, Modifier.weight(1f))
            }
        }
        item(key = "history-head", contentType = "section") {
            Spacer(Modifier.height(4.dp))
            SvSectionHead(
                title = "阅读记录",
                index = "01",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HistoryFilterChip("全部", "all", state.historyFilter, vm::setHistoryFilter)
                        HistoryFilterChip("漫画", "image", state.historyFilter, vm::setHistoryFilter)
                        HistoryFilterChip("小说", "text", state.historyFilter, vm::setHistoryFilter)
                    }
                },
            )
        }
        if (state.historyLoading && state.history.isEmpty()) {
            item(key = "history-loading", contentType = "state") {
                SvStatePane(title = "正在翻阅读记录", message = "本地记录马上就好。", mark = false, busy = true)
            }
        } else if (state.history.isEmpty()) {
            item(key = "history-empty", contentType = "state") {
                SvStatePane(
                    title = "还没有阅读记录",
                    message = "从首页打开一本书，读到哪里都会记在这里。",
                    mark = false,
                )
            }
        } else {
            items(
                items = state.history,
                key = { it.onlineId + "-" + it.kind },
                contentType = { "history-row" },
            ) { entry ->
                HistoryRow(entry) {
                    val itemId = entry.onlineId.substringAfterLast(':')
                    if (entry.platform.isNotBlank() && itemId.isNotBlank()) {
                        onOpenOnline(entry.platform, itemId, entry.title, entry.coverUrl)
                    }
                }
            }
        }
        item(key = "library-head", contentType = "section") {
            Spacer(Modifier.height(SvTokens.Space.Sm))
            SvSectionHead(title = "我的资料", index = "02")
        }
        item(key = "notes", contentType = "entry") {
            SettingsEntry(
                title = "笔记",
                subtitle = "划线与想法 · 按书聚合",
                onClick = onOpenNotes,
            )
        }
        item(key = "sources", contentType = "entry") {
            SettingsEntry(
                title = "来源状态",
                subtitle = "小说与漫画的当前来源、缓存与可执行动作",
                onClick = onOpenSources,
            )
        }
        item(key = "home-mode", contentType = "section") {
            Spacer(Modifier.height(SvTokens.Space.Sm))
            SvSectionHead(title = "首页轨道", index = "03")
        }
        item(key = "home-mode-controls", contentType = "setting") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SvTokens.Size.Gutter)
                    .clip(RoundedCornerShape(SvTokens.Radius.Md))
                    .background(SvTokens.Colors.Surface)
                    .padding(14.dp),
            ) {
                Text(
                    when (homeMode) {
                        "novel" -> "当前只加载小说；漫画首页不发请求。"
                        "comic" -> "当前只加载漫画；小说首页不发请求。"
                        else -> "双轨预载小说与漫画；在首页顶部切换，另一侧不重复请求。"
                    },
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(SvTokens.Space.Sm)) {
                    listOf("parallel" to "双轨预载", "novel" to "仅小说", "comic" to "仅漫画").forEach { (key, label) ->
                        val active = key == homeMode
                        Box(
                            Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(SvTokens.Radius.Pill))
                                .background(if (active) SvTokens.Colors.Ink else SvTokens.Colors.Panel)
                                .accessibleClick(
                                    label = label,
                                    role = Role.RadioButton,
                                    selected = active,
                                ) { onSetHomeMode(key) }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                color = if (active) SvTokens.Colors.Canvas else SvTokens.Colors.Ink,
                                fontSize = SvTokens.Type.BodySize,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
        item(key = "cache", contentType = "setting") {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SvTokens.Size.Gutter)
                    .clip(RoundedCornerShape(SvTokens.Radius.Md))
                    .background(SvTokens.Colors.Surface)
                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(
                        "清缓存",
                        color = SvTokens.Colors.Ink,
                        fontSize = SvTokens.Type.ItemTitleSize,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        state.cacheMessage ?: "只清理可再生缓存；书架、进度、笔记、历史不会动。",
                        color = SvTokens.Colors.Muted,
                        fontSize = SvTokens.Type.MetaSize,
                        lineHeight = SvTokens.Type.MetaLine,
                    )
                }
                SvTextAction(
                    label = if (state.clearing) "清理中" else "清理",
                    onClick = { vm.clearCache() },
                    enabled = !state.clearing,
                )
            }
        }
        item(key = "license", contentType = "footer") {
            Column(Modifier.padding(horizontal = SvTokens.Size.Gutter, vertical = 18.dp)) {
                SvHairline()
                Spacer(Modifier.height(12.dp))
                Text(
                    "开源许可",
                    color = SvTokens.Colors.Ink,
                    fontSize = SvTokens.Type.MetaSize,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "霞鹜文楷 Lite（OFL 1.1，可选字体） · PTQFlipper（MIT）",
                    color = SvTokens.Colors.Faint,
                    fontSize = SvTokens.Type.LabelSize,
                    lineHeight = SvTokens.Type.LabelLine,
                )
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value.toString().padStart(2, '0'),
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.PageTitleSize,
            lineHeight = SvTokens.Type.PageTitleLine,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = SvTokens.Colors.Muted,
            fontSize = SvTokens.Type.LabelSize,
            lineHeight = SvTokens.Type.LabelLine,
        )
    }
}

@Composable
private fun HistoryFilterChip(
    label: String,
    key: String,
    activeKey: String,
    onPick: (String) -> Unit,
) {
    val active = key == activeKey
    Box(
        Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(SvTokens.Radius.Pill))
            .background(if (active) SvTokens.Colors.Ink else SvTokens.Colors.Panel)
            .accessibleClick(
                label = "筛选 $label",
                role = Role.Tab,
                selected = active,
            ) { onPick(key) }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (active) SvTokens.Colors.Canvas else SvTokens.Colors.Muted,
            fontSize = SvTokens.Type.MetaSize,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, onClick: () -> Unit) {
    val kind = if (entry.kind == "image") "漫画" else "小说"
    val label = "继续读《${entry.title}》，$kind，第 ${entry.chapterIndex + 1} 章"
    Column(Modifier.padding(horizontal = SvTokens.Size.Gutter)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SvTokens.Radius.Sm))
                .accessibleClick(label = label, onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(44.dp).aspectRatio(SvTokens.Size.CoverRatio).clip(RoundedCornerShape(6.dp))
                    .background(SvTokens.Colors.Panel),
            ) {
                if (entry.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = entry.coverUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        if (entry.kind == "image") "漫" else "文",
                        color = SvTokens.Colors.AccentText,
                        fontSize = SvTokens.Type.MetaSize,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            Spacer(Modifier.width(SvTokens.Space.Md))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    color = SvTokens.Colors.Ink,
                    fontSize = SvTokens.Type.ItemTitleSize,
                    lineHeight = SvTokens.Type.ItemTitleLine,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "$kind · 第 ${entry.chapterIndex + 1} 章",
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                )
            }
            Text("→", color = SvTokens.Colors.Faint, fontSize = 18.sp)
        }
        SvHairline(color = SvTokens.Colors.Hairline.copy(alpha = 0.72f))
    }
}

@Composable
private fun SettingsEntry(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SvTokens.Size.Gutter, vertical = 3.dp)
            .clip(RoundedCornerShape(SvTokens.Radius.Md))
            .background(SvTokens.Colors.Surface)
            .accessibleClick(label = "$title，$subtitle", onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = SvTokens.Colors.Ink,
                fontSize = SvTokens.Type.ItemTitleSize,
                lineHeight = SvTokens.Type.ItemTitleLine,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                color = SvTokens.Colors.Muted,
                fontSize = SvTokens.Type.MetaSize,
                lineHeight = SvTokens.Type.MetaLine,
            )
        }
        Text("›", color = SvTokens.Colors.Muted, fontSize = 22.sp)
    }
}
