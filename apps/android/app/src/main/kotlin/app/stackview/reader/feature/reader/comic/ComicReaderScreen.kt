package app.stackview.reader.feature.reader.comic

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stackview.reader.data.BookmarkItem
import app.stackview.reader.feature.reader.common.ReaderGlyph
import app.stackview.reader.feature.reader.common.ReaderGlyphIcon
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.theme.SvTokens
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// V2: reader chrome shares the generated token source with the rest of the app.
private val PaperBg = SvTokens.Colors.ReaderPaper
private val PaperInk = SvTokens.Colors.ReaderInk
private val NightBg = SvTokens.Colors.Night
private val NightInk = SvTokens.Colors.NightInk
private val AccentVermilion = SvTokens.Colors.Accent
private val ChromeSurface = SvTokens.Colors.Surface
private val ChromeMuted = SvTokens.Colors.ReaderMuted
private val ChromeHairline = SvTokens.Colors.Hairline

@Composable
fun ComicReaderScreen(
    viewModel: ComicReaderViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.load(); viewModel.loadBookmarks() }
    DisposableEffect(Unit) {
        onDispose { viewModel.flushNow() }
    }

    var showNav by remember { mutableStateOf(false) }
    var navTab by remember { mutableIntStateOf(0) }
    val bg = if (state.nightBg) NightBg else PaperBg
    val ink = if (state.nightBg) NightInk else PaperInk

    Box(modifier = Modifier.fillMaxSize().background(bg)) {
        when {
            state.loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(28.dp),
                    color = AccentVermilion,
                    strokeWidth = 2.5.dp,
                )
            }
            state.error != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.error ?: "打开失败", color = ink, fontSize = 16.sp)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "返回书架",
                        color = AccentVermilion,
                        fontSize = 15.sp,
                        modifier = Modifier.clickable { onBack() }.padding(12.dp),
                    )
                }
            }
            else -> {
                when (state.mode) {
                    ComicMode.PAGED -> PagedComicContent(state, viewModel, bg)
                    ComicMode.STRIP -> StripComicContent(state, viewModel, bg)
                }
            }
        }

        AnimatedVisibility(
            visible = state.chromeVisible,
            enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { -it / 3 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 3 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChromeSurface)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .accessibleClick(label = "返回书架") { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    BackChevron(AccentVermilion)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        state.title,
                        color = PaperInk,
                        fontSize = SvTokens.Type.ItemTitleSize,
                        lineHeight = SvTokens.Type.ItemTitleLine,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        state.chapters.getOrNull(state.currentChapter)?.title.orEmpty(),
                        color = ChromeMuted,
                        fontSize = SvTokens.Type.MetaSize,
                        lineHeight = SvTokens.Type.MetaLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .accessibleClick(
                            label = if (state.nightBg) "夜间模式：夜墨，点按切换纸白" else "夜间模式：纸白，点按切换夜墨",
                        ) { viewModel.toggleNightBg() },
                    contentAlignment = Alignment.Center,
                ) {
                    ReaderGlyphIcon(
                        glyph = if (state.nightBg) ReaderGlyph.Sun else ReaderGlyph.Moon,
                        color = AccentVermilion,
                        modifier = Modifier.size(SvTokens.Size.Icon),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .accessibleClick(label = "目录：章节、页格与书签") { showNav = true },
                    contentAlignment = Alignment.Center,
                ) {
                    ReaderGlyphIcon(
                        glyph = ReaderGlyph.Menu,
                        color = AccentVermilion,
                        modifier = Modifier.size(SvTokens.Size.Icon),
                    )
                }
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .accessibleClick(label = "添加本页书签") { viewModel.addPageBookmark() }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "＋书签",
                        color = AccentVermilion,
                        fontSize = SvTokens.Type.LabelSize,
                        lineHeight = SvTokens.Type.LabelLine,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = state.chromeVisible,
            enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 2 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChromeSurface)
                    .navigationBarsPadding()
                    .padding(horizontal = SvTokens.Size.Gutter, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModeCapsuleToggle(
                        mode = state.mode,
                        onSelect = { viewModel.setMode(it) },
                        modifier = Modifier.width(188.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    val posText = "第 " + (state.currentChapter + 1) + " / " + state.chapters.size + " 话 · " +
                        (state.currentPage + 1) + " / " + state.currentPageCount + " 页"
                    Text(
                        posText,
                        color = ChromeMuted,
                        fontSize = SvTokens.Type.MetaSize,
                        lineHeight = SvTokens.Type.MetaLine,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(ChromeHairline))
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val canPrev = state.currentChapter > 0
                    val canNext = state.currentChapter + 1 < state.chapters.size
                    Box(
                        modifier = Modifier
                            .height(SvTokens.Size.Touch)
                            .clip(RoundedCornerShape(SvTokens.Radius.Pill))
                            .accessibleClick(label = "上一话", enabled = canPrev) {
                                viewModel.jumpToChapter(-1)
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "← 上一话",
                            color = if (canPrev) PaperInk else ChromeHairline,
                            fontSize = SvTokens.Type.BodySize,
                            lineHeight = SvTokens.Type.BodyLine,
                        )
                    }
                    Text(
                        "点画面中央收起菜单",
                        color = ChromeMuted,
                        fontSize = SvTokens.Type.LabelSize,
                        lineHeight = SvTokens.Type.LabelLine,
                    )
                    Box(
                        modifier = Modifier
                            .height(SvTokens.Size.Touch)
                            .clip(RoundedCornerShape(SvTokens.Radius.Pill))
                            .accessibleClick(label = "下一话", enabled = canNext) {
                                viewModel.jumpToChapter(1)
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "下一话 →",
                            color = if (canNext) AccentVermilion else ChromeHairline,
                            fontSize = SvTokens.Type.BodySize,
                            lineHeight = SvTokens.Type.BodyLine,
                        )
                    }
                }
            }
        }
    }

        if (showNav) {
            ComicNavSheet(
                state = state,
                initialTab = navTab,
                onDismiss = { showNav = false },
                onPickChapter = { idx ->
                    navTab = 0
                    showNav = false
                    val delta = idx - state.currentChapter
                    viewModel.jumpToChapter(delta)
                },
                onPickPage = { chapter, page ->
                    showNav = false
                    viewModel.jumpToPage(chapter, page)
                },
                onPickBookmark = { bm ->
                    showNav = false
                    val loc = bm.locator
                    if (loc is app.stackview.reader.core.model.ProgressLocator.PageOffset) {
                        viewModel.jumpToPage(bm.chapterIndex, loc.pageIndex)
                    }
                },
                onDeleteBookmark = { viewModel.deleteBookmark(it) },
            )
        }
    }

@Composable
private fun ModeCapsuleToggle(mode: ComicMode, onSelect: (ComicMode) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(36.dp)
            .background(SvTokens.Colors.Panel, RoundedCornerShape(18.dp))
            .padding(3.dp),
    ) {
        val density = LocalDensity.current
        val travelPx = with(density) { 91.dp.toPx() }
        val offsetX = androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (mode == ComicMode.PAGED) 0f else travelPx,
            animationSpec = tween(200),
            label = "modePill",
        ).value
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = offsetX }
                .width(91.dp)
                .fillMaxHeight()
                .background(ChromeSurface, RoundedCornerShape(15.dp)),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelect(ComicMode.PAGED) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "页漫",
                    color = if (mode == ComicMode.PAGED) AccentVermilion else ChromeMuted,
                    fontSize = SvTokens.Type.LabelSize,
                    lineHeight = SvTokens.Type.LabelLine,
                    fontWeight = FontWeight.Medium,
                )
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelect(ComicMode.STRIP) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "条漫",
                    color = if (mode == ComicMode.STRIP) AccentVermilion else ChromeMuted,
                    fontSize = SvTokens.Type.LabelSize,
                    lineHeight = SvTokens.Type.LabelLine,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun PagedComicContent(
    state: ComicReaderState,
    viewModel: ComicReaderViewModel,
    bg: Color,
) {
    val flat = viewModel.flatIndex() ?: return
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = state.initialFlatPage,
        pageCount = { state.totalFlatPages },
    )
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        viewModel.markRestoreComplete()
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            scale = 1f
            offsetX = 0f
            offsetY = 0f
            viewModel.onFlatPageSettled(page)
            val addr = flat.flatToAddress(page)
            viewModel.ensureChapterLoaded(addr.chapterIndex)
            viewModel.ensureChapterLoaded(addr.chapterIndex + 1)
        }
    }

    // Chapter-jump requests from bottom bar (guarded so first composition does not re-scroll).
    var lastNonce by remember { mutableStateOf(state.chapterJumpNonce) }
    LaunchedEffect(state.chapterJumpNonce) {
        if (state.chapterJumpNonce != lastNonce) {
            lastNonce = state.chapterJumpNonce
            scale = 1f
            offsetX = 0f
            offsetY = 0f
            pagerState.animateScrollToPage(state.initialFlatPage)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .pointerInput(state.mode) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (scale > 1.01f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            scale = 2.2f
                            offsetX = (size.width / 2f - tap.x) * 1.2f
                            offsetY = (size.height / 2f - tap.y) * 1.2f
                        }
                    },
                    onTap = { tap ->
                        val w = size.width.toFloat()
                        when {
                            tap.x < w * 0.28f -> scope.launch {
                                if (pagerState.currentPage > 0) pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                            tap.x > w * 0.72f -> scope.launch {
                                if (pagerState.currentPage + 1 < state.totalFlatPages) {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                            else -> viewModel.toggleChrome()
                        }
                    },
                )
            },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = scale <= 1.01f,
        ) { page ->
            val addr = flat.flatToAddress(page)
            val isCurrent = pagerState.currentPage == page
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (isCurrent) {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                    }
                    .then(
                        if (isCurrent && scale > 1.01f) {
                            Modifier.pointerInput(Unit) {
                                detectDragGestures { _, drag ->
                                    offsetX += drag.x
                                    offsetY += drag.y
                                }
                            }
                        } else Modifier,
                    ),
            ) {
                val path = state.pagesByChapter[addr.chapterIndex]?.getOrNull(addr.pageInChapter)
                SampledPageBitmap(path = path, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
    }
}

@Composable
private fun StripComicContent(
    state: ComicReaderState,
    viewModel: ComicReaderViewModel,
    bg: Color,
) {
    val layout = viewModel.stripLayout() ?: return
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = state.targetStripIndex.coerceIn(0, (state.stripItems.size - 1).coerceAtLeast(0)),
        initialFirstVisibleItemScrollOffset = 0,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(bg)) {
        val density = LocalDensity.current
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val viewWidthPx = with(density) { maxWidth.toPx() }.toInt()

        LaunchedEffect(state.stripItems.size) {
            if (state.stripItems.isEmpty()) return@LaunchedEffect
            withFrameNanos { }
            val targetIdx = state.targetStripIndex.coerceIn(0, state.stripItems.lastIndex)
            val itemSize = snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }?.size
            }.filterNotNull().first()
            val offsetPx = (itemSize * state.targetStripRatio).toInt().coerceIn(0, (itemSize - 1).coerceAtLeast(0))
            listState.scrollToItem(targetIdx, offsetPx)
            viewModel.markRestoreComplete()
            Log.i("ComicReader", "strip restore applied idx=" + targetIdx + " itemSize=" + itemSize + " offsetPx=" + offsetPx)
        }

        LaunchedEffect(listState, state.stripItems.size) {
            snapshotFlow { listState.isScrollInProgress }
                .distinctUntilChanged()
                .filter { !it }
                .collect {
                    if (!viewModel.isRestoreComplete()) return@collect
                    val info = listState.layoutInfo
                    val firstVisible = info.visibleItemsInfo.firstOrNull { it.offset + it.size > info.viewportStartOffset + 8 }
                        ?: return@collect
                    val isSeam = state.stripItems.getOrNull(firstVisible.index) is StripItem.Seam
                    val topClipped = (info.viewportStartOffset - firstVisible.offset).coerceAtLeast(0)
                    val ratio = if (isSeam) 1f else if (firstVisible.size > 0) {
                        (topClipped.toFloat() / firstVisible.size.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val anchor = layout.progressAnchorForItem(firstVisible.index, ratio) ?: return@collect
                    viewModel.onStripAnchor(anchor.chapterIndex, anchor.pageInChapter, ratio)
                }
        }

        // Jump-to-chapter requests from chrome bar.
        var lastNonce by remember { mutableStateOf(state.chapterJumpNonce) }
        LaunchedEffect(state.chapterJumpNonce) {
            if (state.chapterJumpNonce != lastNonce) {
                lastNonce = state.chapterJumpNonce
                val targetIdx = state.targetStripIndex.coerceIn(0, (state.stripItems.size - 1).coerceAtLeast(0))
                listState.animateScrollToItem(targetIdx, 0)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val w = size.width.toFloat()
                        when {
                            tap.x < w * 0.28f -> scope.launch { listState.animateScrollBy(-viewportHeightPx * 0.85f) }
                            tap.x > w * 0.72f -> scope.launch { listState.animateScrollBy(viewportHeightPx * 0.85f) }
                            else -> viewModel.toggleChrome()
                        }
                    }
                },
        ) {
            itemsIndexed(items = state.stripItems, key = { _, item -> item.key }) { _, item ->
                when (item) {
                    is StripItem.Page -> {
                        val chPages = state.pagesByChapter[item.chapter]
                        LaunchedEffect(item.chapter) { viewModel.ensureChapterLoaded(item.chapter) }
                        val path = chPages?.getOrNull(item.page)
                        StripPageItem(
                            chapter = item.chapter,
                            page = item.page,
                            path = path,
                            fallbackAspect = 1.42f,
                            viewWidthPx = viewWidthPx,
                            viewportHeightPx = viewportHeightPx,
                            boundsProvider = { p -> if (path != null) viewModel.boundsFor(item.chapter, p) else null },
                        )
                    }
                    is StripItem.Seam -> ChapterSeamItem(seam = item, nightBg = state.nightBg)
                }
            }
        }
    }
}

@Composable
private fun StripPageItem(
    chapter: Int,
    page: Int,
    path: String?,
    fallbackAspect: Float,
    viewWidthPx: Int,
    viewportHeightPx: Float,
    boundsProvider: (Int) -> PageBounds?,
) {
    val density = LocalDensity.current
    val loader = ComicImageLoaderHolder.shared
    var measuredBounds by remember(path) { mutableStateOf(path?.let { loader.cachedBounds(it) }) }

    LaunchedEffect(path) {
        if (path != null && measuredBounds == null) {
            measuredBounds = loader.getBounds(path)
        }
    }

    val meta = measuredBounds ?: path?.let { boundsProvider(page) }
    val aspect = meta?.aspectRatio ?: fallbackAspect
    val itemHeightPx = (viewWidthPx * aspect).toInt().coerceAtLeast(1)
    val itemHeightDp = with(density) { itemHeightPx.toDp() }

    if (path == null) {
        Box(
            modifier = Modifier.fillMaxWidth().height(itemHeightDp).background(Color(0xFFEFECE7)),
            contentAlignment = Alignment.Center,
        ) {
            Text("载入中…", color = Color(0xFF9B958D), fontSize = 12.sp)
        }
        return
    }

    if (meta == null || !meta.isTall) {
        Box(modifier = Modifier.fillMaxWidth().height(itemHeightDp)) {
            SampledPageBitmap(path = path, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
    } else {
        TallStripWindowedItem(
            path = path,
            meta = meta,
            viewWidthPx = viewWidthPx,
            viewportHeightPx = viewportHeightPx,
            itemHeightPx = itemHeightPx,
            itemHeightDp = itemHeightDp,
        )
    }
}

/**
 * Windowed slice renderer for tall images (>4096 source px): draws only 2048-src-px
 * aligned windows from LRU cache, so decoded bitmap height never exceeds 2048 px
 * and no GPU texture limit is hit on 14000–30000 px strip pages.
 */
@Composable
private fun TallStripWindowedItem(
    path: String,
    meta: PageBounds,
    viewWidthPx: Int,
    viewportHeightPx: Float,
    itemHeightPx: Int,
    itemHeightDp: androidx.compose.ui.unit.Dp,
) {
    val loader = ComicImageLoaderHolder.shared
    val windows = remember(path) { mutableStateMapOf<Int, BitmapWindow>() }
    var windowRange by remember(path) { mutableStateOf(Pair(-1, -1)) }

    LaunchedEffect(windowRange.first, windowRange.second, path) {
        if (windowRange.first < 0) return@LaunchedEffect
        val first = windowRange.first
        val last = windowRange.second
        val prefetchStart = (first - 1).coerceAtLeast(0)
        val prefetchEnd = last + 1
        val loaded = HashMap<Int, BitmapWindow>()
        for (idx in prefetchStart..prefetchEnd) {
            val w = loader.loadWindow(path, idx, viewWidthPx)
            if (w != null) loaded[idx] = w
        }
        val staleKeys = windows.keys.filter { it !in loaded }
        staleKeys.forEach { windows.remove(it) }
        loaded.forEach { (k, v) -> windows[k] = v }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(itemHeightDp)
            .onGloballyPositioned { coords ->
                val topInRoot = coords.positionInRoot().y
                val visTopInItem = (-topInRoot).coerceIn(0f, itemHeightPx.toFloat())
                val visBottomInItem = (viewportHeightPx - topInRoot).coerceIn(visTopInItem, itemHeightPx.toFloat())
                val scale = viewWidthPx.toFloat() / meta.width.coerceAtLeast(1).toFloat()
                val srcTop = (visTopInItem / scale).toInt().coerceIn(0, meta.height - 1)
                val srcBottom = (visBottomInItem / scale).toInt().coerceIn(srcTop + 1, meta.height)
                val firstWin = (srcTop / ComicImageLoader.WINDOW_SRC_PX).coerceAtLeast(0)
                val lastWin = ((srcBottom - 1) / ComicImageLoader.WINDOW_SRC_PX).coerceAtLeast(firstWin)
                if (firstWin != windowRange.first || lastWin != windowRange.second) {
                    windowRange = Pair(firstWin, lastWin)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = size.width / meta.width.coerceAtLeast(1).toFloat()
            val sorted = windows.values.sortedBy { it.srcTop }
            for (win in sorted) {
                val dstTop = (win.srcTop * scale).roundToInt()
                val dstBottom = ((win.srcTop + win.srcHeight) * scale).roundToInt()
                val dstH = (dstBottom - dstTop).coerceAtLeast(1)
                drawImage(
                    image = win.bitmap.asImageBitmap(),
                    srcOffset = IntOffset(0, 0),
                    srcSize = IntSize(win.bitmap.width, win.bitmap.height),
                    dstOffset = IntOffset(0, dstTop),
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), dstH),
                )
            }
        }
    }
}

@Composable
private fun ChapterSeamItem(seam: StripItem.Seam, nightBg: Boolean) {
    val ink = if (nightBg) NightInk else PaperInk
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 38.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f).height(1.dp).background(if (nightBg) Color(0xFF4E4745) else Color(0xFFE2DDD5)))
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.size(7.dp).background(AccentVermilion))
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f).height(1.dp).background(if (nightBg) Color(0xFF4E4745) else Color(0xFFE2DDD5)))
        }
        Spacer(Modifier.height(14.dp))
        Text(seam.title + " · 完", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (seam.nextTitle != null) "向下继续 · " + seam.nextTitle else "已读至最后一话",
            color = if (nightBg) Color(0xFFB4ABA6) else Color(0xFF8A837B),
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun SampledPageBitmap(path: String?, modifier: Modifier, contentScale: ContentScale) {
    val loader = ComicImageLoaderHolder.shared
    var image by remember(path) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val density = LocalDensity.current
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val targetWidthPx = with(density) { screenWidthDp.dp.toPx() }.toInt().coerceAtLeast(320)

    LaunchedEffect(path) {
        image = null
        if (!path.isNullOrEmpty()) {
            image = loader.loadPageBitmap(path, targetWidthPx)?.asImageBitmap()
        }
    }
    val current = image
    if (current != null) {
        Image(bitmap = current, contentDescription = null, modifier = modifier, contentScale = contentScale)
    }
}

@Composable
private fun BackChevron(color: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val p = Path().apply {
            moveTo(size.width * 0.64f, size.height * 0.2f)
            lineTo(size.width * 0.32f, size.height * 0.5f)
            lineTo(size.width * 0.64f, size.height * 0.8f)
        }
        drawPath(p, color = color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** M2.3 书内导航：章节 / 页格（当前章缩略图网格）/ 书签 三 tab。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComicNavSheet(
    state: ComicReaderState,
    initialTab: Int,
    onDismiss: () -> Unit,
    onPickChapter: (Int) -> Unit,
    onPickPage: (Int, Int) -> Unit,
    onPickBookmark: (BookmarkItem) -> Unit,
    onDeleteBookmark: (String) -> Unit,
) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (state.currentChapter - 2).coerceAtLeast(0),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ChromeSurface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
        ) {
            Text(state.title, color = PaperInk, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                "共 " + state.chapters.size + " 话 · 第 " + (state.currentChapter + 1) + " 话 第 " + (state.currentPage + 1) + " 页",
                color = Color(0xFF9A948D),
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("章节", "页格", "书签 (" + state.bookmarks.size + ")").forEachIndexed { idx, label ->
                    val active = tab == idx
                    Column(
                        modifier = Modifier.weight(1f).clickable { tab = idx }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            label,
                            color = if (active) PaperInk else Color(0xFF7D7872),
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.width(28.dp).height(2.dp).background(if (active) AccentVermilion else Color.Transparent))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE5E1DC)))
            when (tab) {
                0 -> LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    itemsIndexed(state.chapters, key = { _, ch -> ch.index }, contentType = { _, _ -> "chapter" }) { idx, ch ->
                        val active = idx == state.currentChapter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) Color(0xFFF6EAE5) else Color.Transparent)
                                .clickable { onPickChapter(idx) }
                                .padding(horizontal = 10.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.width(3.dp).height(16.dp).background(if (active) AccentVermilion else Color.Transparent))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                (idx + 1).toString() + ". " + ch.title,
                                color = if (active) AccentVermilion else PaperInk,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
                1 -> ChapterPageGrid(state, onPickPage)
                else -> BookmarkList(state, onPickBookmark, onDeleteBookmark)
            }
        }
    }
}

@Composable
private fun ChapterPageGrid(state: ComicReaderState, onPickPage: (Int, Int) -> Unit) {
    val pages = state.pagesByChapter[state.currentChapter].orEmpty()
    if (pages.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            Text("本章页面尚未加载。翻到本章后再打开页格。", color = Color(0xFF9A948D), fontSize = 13.sp)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        state = rememberLazyGridState(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(count = pages.size, key = { i -> "pg-" + state.currentChapter + "-" + i }, span = { GridItemSpan(1) }) { i ->
            val path = pages[i]
            var thumb by remember(path) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
            LaunchedEffect(path) {
                thumb = ComicImageLoaderHolder.shared.loadPageBitmap(path, 320)?.asImageBitmap()
            }
            val current: androidx.compose.ui.graphics.ImageBitmap? = thumb
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (i == state.currentPage) Color(0xFFF6EAE5) else Color(0xFFF1EFE9))
                    .clickable { onPickPage(state.currentChapter, i) }
                    .padding(4.dp),
            ) {
                if (current != null) {
                    Image(
                        current,
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(Modifier.fillMaxWidth().height(120.dp).background(Color(0xFFE9E5DF)))
                }
                Text(
                    (i + 1).toString(),
                    color = if (i == state.currentPage) AccentVermilion else Color(0xFF7D7872),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun BookmarkList(
    state: ComicReaderState,
    onPickBookmark: (BookmarkItem) -> Unit,
    onDeleteBookmark: (String) -> Unit,
) {
    if (state.bookmarks.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            Text("还没有页书签。", color = Color(0xFF9A948D), fontSize = 13.sp)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
        itemsIndexed(state.bookmarks, key = { _, bm -> bm.id }, contentType = { _, _ -> "bookmark" }) { _, bm ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onPickBookmark(bm) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        state.chapters.getOrNull(bm.chapterIndex)?.title ?: ("第 " + (bm.chapterIndex + 1) + " 话"),
                        color = PaperInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        bm.label,
                        color = Color(0xFF7D7872),
                        fontSize = 12.sp,
                    )
                }
                Text("删除", color = AccentVermilion, fontSize = 12.sp, modifier = Modifier.clickable { onDeleteBookmark(bm.id) }.padding(8.dp))
            }
        }
    }
}
