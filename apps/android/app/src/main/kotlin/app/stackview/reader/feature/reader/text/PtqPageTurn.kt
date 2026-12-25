package app.stackview.reader.feature.reader.text

import android.view.KeyEvent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.stackview.reader.core.input.VolumeKeyTurnGate
import app.stackview.reader.feature.reader.common.BookStyle
import app.stackview.reader.feature.reader.common.ReadingTone
import ptq.mpga.ptqbookpageview.widget.PTQBookPageView
import ptq.mpga.ptqbookpageview.widget.PTQBookPageViewConfig
import ptq.mpga.ptqbookpageview.widget.PTQBookPageViewState

@Composable
internal fun PtqMode0Reader(
    pages: List<ReaderPage>,
    pageIndex: Int,
    chapterIndex: Int,
    chapterCount: Int,
    style: BookStyle,
    tone: ReadingTone,
    volumeActive: Boolean,
    bookPageTotal: Int,
    bookPageBefore: Int,
    prevLastPage: ReaderPage?,
    nextFirstPage: ReaderPage?,
    onPageAnchor: (Int) -> Unit,
    onChapter: (Int, Float?) -> Unit,
    onToggleChrome: () -> Unit,
    onProgress: (Int, Float, String) -> Unit,
) {
    val density = LocalDensity.current
    // 章界也走 PTQ 翻页：给页面表前后各接一张邻章页（上一章末页 / 下一章首页）。
    // 否则到 pageCount-1 时 PTQ 直接回 success=false，只能瞬间切章（用户说的“最后一页没有效果”）。
    val boundaryOffset = if (prevLastPage != null) 1 else 0
    val ptqPages = remember(pages, prevLastPage, nextFirstPage) {
        buildList {
            if (prevLastPage != null) add(prevLastPage)
            addAll(pages)
            if (nextFirstPage != null) add(nextFirstPage)
        }
    }
    val pageCount = ptqPages.size.coerceAtLeast(1)
    val state = remember(chapterIndex, pageCount) {
        mutableStateOf(PTQBookPageViewState(pageCount = pageCount, currentPage = (pageIndex + boundaryOffset).coerceIn(0, pageCount - 1)))
    }
    LaunchedEffect(pageIndex, chapterIndex, pageCount) {
        val expected = (pageIndex + boundaryOffset).coerceIn(0, pageCount - 1)
        if (state.value.currentPage != expected) state.value = state.value.copy(currentPage = expected)
    }
    val config = remember(tone.bg) { PTQBookPageViewConfig(pageColor = tone.bg, distortionInterval = 20, bezierEdgeDownSampling = 50) }
    val turn: (Boolean) -> Unit = { next ->
        val current = state.value.currentPage ?: (pageIndex + boundaryOffset)
        val target = current + if (next) 1 else -1
        when {
            !next && target == boundaryOffset - 1 && chapterIndex > 0 -> onChapter(chapterIndex - 1, 1f)
            next && target == boundaryOffset + pages.size && chapterIndex + 1 < chapterCount -> onChapter(chapterIndex + 1, null)
            target in ptqPages.indices -> {
                state.value = state.value.copy(currentPage = target)
                onPageAnchor((target - boundaryOffset).coerceIn(0, pages.lastIndex))
            }
        }
    }
    val currentTurn = rememberUpdatedState(turn)
    DisposableEffect(style.volumeTurn, volumeActive) {
        val active = style.volumeTurn && volumeActive
        VolumeKeyTurnGate.enabled = active
        if (active) VolumeKeyTurnGate.onTurn = { keyCode -> currentTurn.value(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) }
        else VolumeKeyTurnGate.onTurn = null
        onDispose { VolumeKeyTurnGate.enabled = false; VolumeKeyTurnGate.onTurn = null }
    }
    LaunchedEffect(chapterIndex, pageIndex, pages, style.progressScope, style.progressFormat, bookPageTotal, bookPageBefore) {
        if (pages.isNotEmpty()) {
            val fraction = (pageIndex + 1).toFloat() / pages.size
            val label = buildProgressLabel(style, chapterIndex, chapterCount, fraction, pageIndex, pages.size, bookPageBefore, bookPageTotal)
            onProgress(pageIndex, fraction, label)
        }
    }
    PTQBookPageView(modifier = Modifier.fillMaxSize(), config = config, state = state.value) {
        onTurnPageRequest { currentPage, isNextOrPrevious, _ ->
            val target = if (isNextOrPrevious) currentPage + 1 else currentPage - 1
            when {
                isNextOrPrevious && target == boundaryOffset + pages.size && chapterIndex + 1 < chapterCount -> onChapter(chapterIndex + 1, null)
                !isNextOrPrevious && target == boundaryOffset - 1 && chapterIndex > 0 -> onChapter(chapterIndex - 1, 1f)
                target in ptqPages.indices -> {
                    state.value = state.value.copy(currentPage = target)
                    onPageAnchor((target - boundaryOffset).coerceIn(0, pages.lastIndex))
                }
            }
        }
        tapBehavior { leftUp, rightDown, touchPoint ->
            val width = (rightDown.x - leftUp.x).coerceAtLeast(1f)
            val edge = (width * 0.10f).coerceIn(with(density) { 44.dp.toPx() }, with(density) { 72.dp.toPx() })
            val x = touchPoint.x - leftUp.x
            val virtualPage = state.value.currentPage ?: (pageIndex + boundaryOffset)
            val logicalPage = (virtualPage - boundaryOffset).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            when {
                // 远端触区仍是“切章”。只有当前正好在章界时让 PTQ 翻到邻章页，
                // 从而章界也有贝塞尔动画；非章界保持原先的直接切章手感。
                x <= edge -> {
                    if (chapterIndex > 0) {
                        if (logicalPage == 0) false
                        else { onChapter(chapterIndex - 1, null); null }
                    } else null
                }
                x >= width - edge -> {
                    if (chapterIndex + 1 < chapterCount) {
                        if (logicalPage >= pages.size - 1) true
                        else { onChapter(chapterIndex + 1, null); null }
                    } else null
                }
                x < width * 0.34f -> false
                x > width * 0.66f -> true
                else -> { onToggleChrome(); null }
            }
        }
        responseDragWhen { _, startTouchPoint, currentTouchPoint -> currentTouchPoint.x < startTouchPoint.x }
        dragBehavior { rightDown, _, lastTouchPoint, isRightToLeftWhenStart ->
            val isFingerAtRight = lastTouchPoint.x > rightDown.x / 2
            var isNext: Boolean? = null
            if (isRightToLeftWhenStart && !isFingerAtRight) isNext = true
            if (!isRightToLeftWhenStart && isFingerAtRight) isNext = false
            Pair(!isFingerAtRight, isNext)
        }
        contents { currentPage, refresh ->
            val page = ptqPages.getOrNull(currentPage.coerceIn(0, ptqPages.lastIndex))
            PageContent(page, style, tone, Modifier.fillMaxSize())
            refresh()
        }
    }
}
