package app.stackview.reader.feature.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.kit.SvHairline
import app.stackview.reader.ui.kit.SvNoticeBar
import app.stackview.reader.ui.kit.SvSectionHead
import app.stackview.reader.ui.kit.SvStatePane
import app.stackview.reader.ui.theme.SvTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Novel discovery rail, V2 editorial layout. Only real platform data is shown:
 * channel → lead → remainder → hot list → serial grid. No placeholder controls.
 */
@Composable
fun NovelHomeContent(
    vm: NovelHomeViewModel,
    onOpenNovel: (String, String) -> Unit,
    listState: LazyListState,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val busy = s.channelLoading || (s.loading && s.guess.isEmpty())
    val empty = s.guess.isEmpty() && s.hotItems.isEmpty() && s.serialItems.isEmpty()
    val remainder = s.guess.drop(1)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = SvTokens.Space.Xl),
    ) {
        item(key = "channel", contentType = "novel-channel") {
            NovelChannelBar(
                channel = s.channel,
                enabled = !busy,
                onPick = { vm.setChannel(it) },
            )
        }
        if (s.stale && !busy) {
            item(key = "stale", contentType = "notice") {
                val time = s.cachedAtMs?.let {
                    SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(it))
                }
                SvNoticeBar(
                    message = if (time != null) "显示上次内容 · 更新于 $time" else "显示上次内容",
                    actionLabel = "刷新",
                    onAction = { vm.load(forceRefresh = true) },
                )
            }
        }
        if (busy) {
            item(key = "loading", contentType = "state") {
                SvStatePane(
                    title = "正在整理这一轨",
                    message = "书单和封面马上就来。",
                    mark = false,
                    busy = true,
                )
            }
            return@LazyColumn
        }
        if (empty) {
            item(key = "empty", contentType = "state") {
                SvStatePane(
                    title = if (s.error != null) "这次没有取到书单" else "这一轨暂时没有推荐",
                    message = s.error ?: "可以点右上角刷新，或切换到另一轨看看。",
                    actionLabel = "重新加载",
                    onAction = { vm.load(forceRefresh = true) },
                )
            }
            return@LazyColumn
        }

        val lead = s.guess.firstOrNull()
        if (lead != null) {
            item(key = "lead", contentType = "lead") {
                NovelLeadCard(item = lead) { onOpenNovel(lead.itemId, lead.title) }
            }
        }
        if (remainder.isNotEmpty()) {
            item(key = "guess-head", contentType = "section") {
                Spacer(Modifier.height(SvTokens.Space.Md))
                SvSectionHead(title = "猜你喜欢", index = "01", subtitle = "来自当前频道的推荐")
            }
            item(key = "guess-row", contentType = "row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = SvTokens.Size.Gutter),
                    horizontalArrangement = Arrangement.spacedBy(SvTokens.Space.Md),
                ) {
                    items(
                        items = remainder,
                        key = { "guess-${it.itemId}" },
                        contentType = { "guess-card" },
                    ) { item ->
                        DiscoveryCoverCard(
                            item = item,
                            onClick = { onOpenNovel(item.itemId, item.title) },
                            modifier = Modifier.width(126.dp),
                        )
                    }
                }
            }
        }
        if (s.hotItems.isNotEmpty()) {
            item(key = "hot-head", contentType = "section") {
                Spacer(Modifier.height(SvTokens.Space.Lg))
                SvSectionHead(title = "热门分类", index = if (lead != null) "02" else "01")
            }
            itemsIndexed(
                items = s.hotItems,
                key = { _, item -> "hot-${item.itemId}" },
                contentType = { _, _ -> "novel-row" },
            ) { index, item ->
                NovelIndexRow(
                    rank = index + 1,
                    item = item,
                    onClick = { onOpenNovel(item.itemId, item.title) },
                    showRule = index < s.hotItems.lastIndex,
                )
            }
        }
        if (s.serialItems.isNotEmpty()) {
            item(key = "serial-head", contentType = "section") {
                Spacer(Modifier.height(SvTokens.Space.Lg))
                val idx = 1 + (if (lead != null) 1 else 0) + (if (s.hotItems.isNotEmpty()) 1 else 0)
                SvSectionHead(title = "火热连载", index = idx.toString().padStart(2, '0'))
            }
            val rows = s.serialItems.chunked(2)
            itemsIndexed(
                items = rows,
                key = { rowIndex, row -> "serial-$rowIndex-${row.joinToString("-") { it.itemId }}" },
                contentType = { _, _ -> "serial-row" },
            ) { _, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SvTokens.Size.Gutter, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(SvTokens.Space.Md),
                ) {
                    row.forEach { item ->
                        DiscoveryCoverCard(
                            item = item,
                            onClick = { onOpenNovel(item.itemId, item.title) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        s.error?.let { error ->
            item(key = "error-tail", contentType = "notice") {
                Spacer(Modifier.height(SvTokens.Space.Sm))
                SvNoticeBar(
                    message = error,
                    error = true,
                    actionLabel = "重试",
                    onAction = { vm.load(forceRefresh = true) },
                )
            }
        }
    }
}

@Composable
private fun NovelChannelBar(
    channel: String,
    enabled: Boolean,
    onPick: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = SvTokens.Size.Gutter, vertical = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(SvTokens.Space.Sm)) {
            listOf("boy" to "男生", "girl" to "女生").forEach { (key, label) ->
                val active = key == channel
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(SvTokens.Radius.Pill))
                        .background(if (active) SvTokens.Colors.Ink else SvTokens.Colors.Panel)
                        .accessibleClick(
                            label = label,
                            role = Role.Tab,
                            enabled = enabled,
                            selected = active,
                        ) { onPick(key) }
                        .padding(horizontal = 22.dp),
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
        Spacer(Modifier.height(10.dp))
        SvHairline()
    }
}
