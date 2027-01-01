package app.stackview.reader.feature.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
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
import app.stackview.reader.ui.kit.SvNoticeBar
import app.stackview.reader.ui.kit.SvSectionHead
import app.stackview.reader.ui.kit.SvStatePane
import app.stackview.reader.ui.theme.SvTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Comic discovery rail, V2 editorial ranking board. All ranking sections stay
 * visible at once; tags are real filters backed by `platform.lizi.search`.
 */
@Composable
fun ComicHomeContent(
    vm: ComicHomeViewModel,
    onOpenComic: (String, String) -> Unit,
    listState: LazyListState,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val busy = s.loading && s.rankSections.isEmpty()
    val hasChips = s.tags.isNotEmpty() || s.activeTag != null

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = SvTokens.Space.Xl),
    ) {
        if (hasChips) {
            item(key = "tags", contentType = "comic-tags") {
                ComicTagRail(
                    tags = s.tags,
                    active = s.activeTag,
                    enabled = !s.tagLoading,
                    onAll = { vm.clearTag() },
                    onPick = { vm.loadTag(it) },
                )
            }
        }
        if (s.stale && !busy) {
            item(key = "stale", contentType = "notice") {
                val time = s.cachedAtMs?.let {
                    SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(it))
                }
                SvNoticeBar(
                    message = if (time != null) "显示上次榜单 · 更新于 $time" else "显示上次榜单",
                    actionLabel = "刷新",
                    onAction = { vm.load(forceRefresh = true) },
                )
            }
        }
        if (busy) {
            item(key = "loading", contentType = "state") {
                SvStatePane(
                    title = "正在翻这期榜单",
                    message = "封面和榜单马上就来。",
                    mark = false,
                    busy = true,
                )
            }
            return@LazyColumn
        }
        if (s.error != null && s.rankSections.isEmpty() && s.tagItems.isEmpty()) {
            item(key = "failed", contentType = "state") {
                SvStatePane(
                    title = "这次没有取到榜单",
                    message = s.error ?: "请检查网络后再试。",
                    actionLabel = "重新加载",
                    onAction = { vm.load(forceRefresh = true) },
                )
            }
            return@LazyColumn
        }

        val activeTag = s.activeTag
        if (activeTag != null) {
            item(key = "tag-head", contentType = "section") {
                Spacer(Modifier.height(6.dp))
                SvSectionHead(
                    title = activeTag,
                    index = "分类",
                    subtitle = if (!s.tagLoading && s.tagItems.isNotEmpty()) "${s.tagItems.size} 部作品" else null,
                )
            }
            if (s.tagLoading) {
                item(key = "tag-loading", contentType = "state") {
                    SvStatePane(
                        title = "正在找这个分类",
                        message = "稍等一下。",
                        mark = false,
                        busy = true,
                    )
                }
            } else if (s.tagItems.isEmpty()) {
                item(key = "tag-empty", contentType = "state") {
                    SvStatePane(
                        title = "这个分类暂时没有结果",
                        message = "可以换一个标签，或者回到全部排行。",
                        actionLabel = "回到全部排行",
                        onAction = { vm.clearTag() },
                        secondaryLabel = "重试",
                        onSecondary = { vm.loadTag(activeTag) },
                    )
                }
            } else {
                val rows = s.tagItems.chunked(2)
                itemsIndexed(
                    items = rows,
                    key = { rowIndex, row -> "tag-$activeTag-$rowIndex-${row.joinToString("-") { it.itemId }}" },
                    contentType = { _, _ -> "comic-grid-row" },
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
                                onClick = { onOpenComic(item.itemId, item.title) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else if (s.rankSections.isEmpty()) {
            item(key = "empty", contentType = "state") {
                SvStatePane(
                    title = "榜单暂时是空的",
                    message = "可以刷新一下，或者换个时间再来看看。",
                    actionLabel = "重新加载",
                    onAction = { vm.load(forceRefresh = true) },
                )
            }
        } else {
            s.rankSections.forEachIndexed { index, section ->
                item(key = "rank-head-${section.title}", contentType = "section") {
                    if (index == 0) Spacer(Modifier.height(4.dp))
                    SvSectionHead(
                        title = section.title,
                        index = (index + 1).toString().padStart(2, '0'),
                        subtitle = "${section.items.size} 部上榜",
                    )
                }
                item(key = "rank-row-${section.title}", contentType = "ranking-shelf") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = SvTokens.Size.Gutter),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            items = section.items,
                            key = { _, item -> "${section.title}-${item.itemId}" },
                            contentType = { _, _ -> "comic-rank-card" },
                        ) { itemIndex, item ->
                            ComicRankCard(
                                item = item,
                                rank = itemIndex + 1,
                                onClick = { onOpenComic(item.itemId, item.title) },
                            )
                        }
                    }
                }
                item(key = "rank-space-${section.title}", contentType = "gap") {
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ComicTagRail(
    tags: List<String>,
    active: String?,
    enabled: Boolean,
    onAll: () -> Unit,
    onPick: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
        contentPadding = PaddingValues(horizontal = SvTokens.Size.Gutter),
        horizontalArrangement = Arrangement.spacedBy(SvTokens.Space.Sm),
    ) {
        item(key = "tag-all", contentType = "comic-tag") {
            ComicTagChip(label = "全部", active = active == null, enabled = enabled, onClick = onAll)
        }
        itemsIndexed(
            items = tags,
            key = { _, tag -> "tag-$tag" },
            contentType = { _, _ -> "comic-tag" },
        ) { _, tag ->
            ComicTagChip(label = tag, active = active == tag, enabled = enabled, onClick = { onPick(tag) })
        }
    }
}

@Composable
private fun ComicTagChip(label: String, active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(42.dp)
            .clip(RoundedCornerShape(SvTokens.Radius.Pill))
            .background(if (active) SvTokens.Colors.Ink else SvTokens.Colors.Panel)
            .accessibleClick(
                label = "分类 $label",
                role = Role.Tab,
                enabled = enabled,
                selected = active,
                onClick = onClick,
            )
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
