package app.stackview.reader.feature.discovery

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import app.stackview.reader.data.LibraryRepository

private val PaperBg = Color(0xFFF7F7F7)
private val Ink = Color(0xFF2B2A29)
private val Sub = Color(0xFF7A7773)
private val Accent = Color(0xFFC84B2C)
private val Line = Color(0xFFE5E1DC)
private val CardBg = Color(0xFFFCFBF9)

/**
 * M2.4 首页（流量主入口）：极简头部（一行工具条，不占版面）、便携隐藏式轨道切换、
 * 栗子/就爱文学直连数据。缓存优先 + 手动刷新 + stale 诚实标注（ADR-0004 §4.5）。
 */
@Composable
fun DiscoveryScreen(
    repo: LibraryRepository,
    onOpenNovel: (platformItemId: String, title: String) -> Unit,
    onOpenComic: (platformItemId: String, title: String) -> Unit,
) {
    val vm: DiscoveryViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = DiscoveryViewModel.Factory(repo),
    )
    val state by vm.state.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(Unit) { vm.load(forceRefresh = false) }

    Column(Modifier.fillMaxSize().background(PaperBg)) {
        // 极简头部：一行工具条（轨道胶囊 + 标题 + 刷新），高度 ~48dp
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackSwitchCapsule(state.trackMode, onPick = { vm.setTrackMode(it) })
            Spacer(Modifier.width(8.dp))
            Text("发现", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (state.stale) {
                Spacer(Modifier.width(6.dp))
                Text("上次缓存", color = Accent, fontSize = 11.sp)
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (state.loading) "…" else "刷新",
                color = Accent,
                fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !state.loading) { vm.load(forceRefresh = true) }.padding(8.dp),
            )
        }

        // 内容区：轨道切换自然过渡（水平滑动 + 淡入淡出 250ms）
        AnimatedContent(
            targetState = state.trackMode,
            transitionSpec = {
                (slideInHorizontally(tween(250)) { it / 6 } + fadeIn(tween(250)))
                    .togetherWith(slideOutHorizontally(tween(250)) { -it / 6 } + fadeOut(tween(250)))
            },
            label = "trackContent",
        ) { mode ->
            when (mode) {
                TrackMode.DUAL -> DualTrackContent(state, vm, onOpenComic, onOpenNovel)
                TrackMode.COMIC -> ComicOnlyContent(state, onOpenComic)
                TrackMode.NOVEL -> NovelOnlyContent(state, vm, onOpenNovel)
            }
        }
    }
}

/**
 * 便携隐藏式轨道切换：折叠态 = 一枚小胶囊（当前态图标化文字）；点击展开三个选项；
 * 选择后自动收回。animateContentSize 保证展开/收回自然。
 */
@Composable
private fun TrackSwitchCapsule(current: TrackMode, onPick: (TrackMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (expanded) Color(0xFFF0EEEA) else Color(0xFFF0EEEA).copy(alpha = 0.7f))
            .animateContentSize(tween(220))
            .clickable { expanded = !expanded }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (expanded) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackMode.entries.forEachIndexed { idx, mode ->
                    val active = mode == current
                    Text(
                        mode.label,
                        color = if (active) Accent else Sub,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clickable { onPick(mode); expanded = false }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    if (idx < TrackMode.entries.lastIndex) {
                        Box(Modifier.width(1.dp).height(14.dp).background(Line))
                    }
                }
            }
        } else {
            Text(
                "轨道 · " + current.label,
                color = Sub,
                fontSize = 12.sp,
            )
        }
    }
}

// ---------------- 双轨同屏：漫画栏目横滑 + 小说榜单 ----------------

/** 就爱 banner 轮播（wap 首页 swiper-slide）。 */
@Composable
private fun JiuaiBannerRow(items: List<DiscoveryItem>) {
    if (items.isEmpty()) return
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { "sw-" + it.itemId }) { item ->
            Box(
                Modifier
                    .width(240.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFE9E5DF))
                    .clickable { },
            ) {
                if (item.coverUrl.isNotEmpty()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Text(
                    item.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                )
            }
        }
    }
}

/** 热门专题分类 chips（点击进入分类浏览）。 */
@Composable
private fun JiuaiTopicChips(
    topics: List<Pair<String, String>>,
    current: String?,
    onPick: (String, String) -> Unit,
    onClear: () -> Unit,
) {
    if (topics.isEmpty() && current == null) return
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (current != null) {
            item {
                Text(
                    "‹ 全部榜单",
                    color = Accent,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFF6EAE5))
                        .clickable { onClear() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        items(topics, key = { "topic-" + it.second }) { (label, path) ->
            val active = current == label
            Text(
                label,
                color = if (active) Accent else Sub,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) Color(0xFFF6EAE5) else CardBg)
                    .clickable { onPick(path, label) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun DualTrackContent(
    state: DiscoveryUiState,
    vm: DiscoveryViewModel,
    onOpenComic: (String, String) -> Unit,
    onOpenNovel: (String, String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        // 栗子 banner 横滑（如有多张）
        if (state.liziSwipers.isNotEmpty()) {
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.liziSwipers.size, key = { it }) { idx ->
                        val (url, text) = state.liziSwipers[idx]
                        Box(Modifier.width(280.dp).height(120.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFE9E5DF))) {
                            AsyncImage(model = url, contentDescription = text, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                }
            }
        }
        item { SectionHeader("漫画 · 栗子", "热播日漫 / 精选国漫 / 精选韩漫 + 三大排行") }
        state.liziHome.forEach { sec ->
            item { SectionTitle(sec.title) }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(sec.items, key = { it.itemId }) { item ->
                        ComicCard(item, onClick = { onOpenComic(item.itemId, item.title) })
                    }
                }
            }
        }
        item { SectionHeader("小说 · 就爱文学", "编辑推荐 / 热门 / 最新 + 榜单") }
        // banner 轮播 + 热门专题分类
        item { JiuaiBannerRow(state.jiuaiSwipers) }
        item { JiuaiTopicChips(state.jiuaiTopics, state.jiuaiSortTitle, onPick = { path, label -> vm.loadSort(path, label) }, onClear = { vm.clearSort() }) }
        // 编辑推荐横滑卡
        if (state.jiuaiPicks.isNotEmpty() && state.jiuaiSortTitle == null) {
            item { SectionTitle("编辑推荐") }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.jiuaiPicks, key = { "pick-" + it.itemId }) { item ->
                        ComicCard(item, onClick = { onOpenNovel(item.itemId, item.title) })
                    }
                }
            }
        }
        // 热门小说网格（分类浏览时不重复渲染）
        if (state.jiuaiHot.isNotEmpty() && state.jiuaiSortTitle == null) {
            item { SectionTitle("热门小说") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    state.jiuaiHot.take(6).forEach { item ->
                        NovelRow(item, onClick = { onOpenNovel(item.itemId, item.title) })
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
        if (state.jiuaiSortTitle == null) {
            item { NovelRankChips(state.novelRankTitle) { vm.setNovelRank(it) } }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                state.novelItems.take(10).forEach { item ->
                    NovelRow(item, onClick = { onOpenNovel(item.itemId, item.title) })
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ComicOnlyContent(state: DiscoveryUiState, onOpenComic: (String, String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        state.liziHome.forEach { sec ->
            item { SectionTitle(sec.title) }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(sec.items, key = { it.itemId }) { item ->
                        ComicCard(item, onClick = { onOpenComic(item.itemId, item.title) })
                    }
                }
            }
        }
        state.liziRank.forEach { sec ->
            item { SectionTitle(sec.title) }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(sec.items, key = { it.itemId + sec.title }) { item ->
                        ComicCard(item, onClick = { onOpenComic(item.itemId, item.title) })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun NovelOnlyContent(state: DiscoveryUiState, vm: DiscoveryViewModel, onOpenNovel: (String, String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { JiuaiBannerRow(state.jiuaiSwipers) }
        item { JiuaiTopicChips(state.jiuaiTopics, state.jiuaiSortTitle, onPick = { path, label -> vm.loadSort(path, label) }, onClear = { vm.clearSort() }) }
        // 编辑推荐横滑卡
        if (state.jiuaiPicks.isNotEmpty() && state.jiuaiSortTitle == null) {
            item { SectionTitle("编辑推荐") }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.jiuaiPicks, key = { "pick-" + it.itemId }) { item ->
                        ComicCard(item, onClick = { onOpenNovel(item.itemId, item.title) })
                    }
                }
            }
        }
        if (state.jiuaiSortTitle == null) {
            item { NovelRankChips(state.novelRankTitle) { vm.setNovelRank(it) } }
        }
        items(state.novelItems, key = { it.itemId }) { item ->
            NovelRow(item, onClick = { onOpenNovel(item.itemId, item.title) }, modifier = Modifier.padding(horizontal = 12.dp))
            Spacer(Modifier.height(8.dp))
        }
        // 热门小说
        if (state.jiuaiHot.isNotEmpty()) {
            item { SectionTitle("热门小说") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    state.jiuaiHot.take(8).forEach { item ->
                        NovelRow(item, onClick = { onOpenNovel(item.itemId, item.title) })
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
        // 最新小说
        if (state.jiuaiLatest.isNotEmpty()) {
            item { SectionTitle("最新小说") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    state.jiuaiLatest.take(8).forEach { item ->
                        NovelRow(item, onClick = { onOpenNovel(item.itemId, item.title) })
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Sub, fontSize = 11.sp)
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        color = Ink,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** 漫画卡：封面 110x150 + 标题 + 话数/更新。 */
@Composable
private fun ComicCard(item: DiscoveryItem, onClick: () -> Unit) {
    Column(Modifier.width(110.dp).clickable { onClick() }) {
        Box(
            Modifier
                .size(110.dp, 150.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFE9E5DF)),
        ) {
            if (item.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val sub = listOf(item.badge, item.updatedText).filter { it.isNotEmpty() }.joinToString(" · ")
        if (sub.isNotEmpty()) {
            Text(sub, color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 小说行：排名感封面小图 + 标题 + 字数/分类/作者/更新。 */
@Composable
private fun NovelRow(item: DiscoveryItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardBg).clickable { onClick() }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp, 70.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFE9E5DF)),
        ) {
            if (item.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(item.extra, color = Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Row {
                // badge（字数）已在 extra 中出现，不重复渲染
                if (item.updatedText.isNotEmpty()) {
                    Text("更新 " + item.updatedText, color = Sub, fontSize = 11.sp)
                }
            }
        }
    }
}

/** 小说榜单切换 chips（占位：下一轮接 VM 榜单切换，M2.4-c 已有 index 动词）。 */
@Composable
private fun NovelRankChips(current: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("总排行榜", "总推荐榜", "月排行榜", "周排行榜").forEach { label ->
            Text(
                label,
                color = if (label == current) Accent else Sub,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (label == current) Color(0xFFF6EAE5) else CardBg)
                    .clickable { onPick(label) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}