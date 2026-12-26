package app.stackview.reader.feature.reader.text

import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.stackview.reader.core.input.VolumeKeyTurnGate
import app.stackview.reader.feature.reader.common.BookStyle
import app.stackview.reader.feature.reader.common.ReadingTone
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Non-PTQ page modes 1 (cover), 2 (vertical), 3 (none), 4 (slide).
 * Uses virtual neighbor-chapter pages during animation so chapter boundaries
 * animate instead of jumping instantly.
 */
@Composable
internal fun NonPtqPageTurn(
    pages: List<ReaderPage>,
    pageIndex: Int,
    chapterIndex: Int,
    chapterCount: Int,
    style: BookStyle,
    tone: ReadingTone,
    volumeActive: Boolean,
    prevLastPage: ReaderPage?,
    nextFirstPage: ReaderPage?,
    onPageAnchor: (Int) -> Unit,
    onChapter: (Int, Float?) -> Unit,
    onToggleChrome: () -> Unit,
    onLongPress: (androidx.compose.ui.geometry.Offset) -> Unit = {},
    onTextSelect: (Int, Int) -> Unit = { _, _ -> },
) {
    val measurer = rememberTextMeasurer()
    val nDensity = LocalDensity.current
    var selecting by remember { mutableStateOf(false) }
    var selA by remember { mutableIntStateOf(0) }
    var selB by remember { mutableIntStateOf(0) }
    fun charAt(pos: androidx.compose.ui.geometry.Offset): Int {
        val page = pages.getOrNull(pageIndex) ?: return 0
        var y = with(nDensity) { style.marginTopDp.dp.toPx() }
        val left = with(nDensity) { style.marginHorizontalDp.dp.toPx() }
        for (line in page.lines) {
            y += line.gapBeforePx
            if (pos.y < y + line.heightPx) {
                val st = lineStyleFor(line.kind, style, tone)
                val w = measurer.measure(line.text, st).size.width.toFloat().coerceAtLeast(1f)
                val ratio = ((pos.x - left) / w).coerceIn(0f, 1f)
                return line.start + (ratio * line.text.length).toInt().coerceIn(0, line.text.length)
            }
            y += line.heightPx
        }
        return page.lines.lastOrNull()?.let { it.start + it.text.length } ?: 0
    }
    val scope = rememberCoroutineScope()
    val anim = remember { Animatable(0f) }

    var targetPage by remember { mutableStateOf<ReaderPage?>(null) }
    var targetPageIdx by remember { mutableIntStateOf(-1) }
    var targetCh by remember { mutableIntStateOf(-1) }
    var targetToEnd by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf(true) }
    var turning by remember { mutableStateOf(false) }

    val currentPage = pages.getOrNull(pageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))

    fun resetTurnState() {
        targetPage = null
        targetPageIdx = -1
        targetCh = -1
        turning = false
    }

    val finishTurn: (Boolean) -> Unit = { complete ->
        scope.launch {
            anim.animateTo(if (complete) 1f else 0f, animationSpec = tween(if (complete) 190 else 150))
            if (complete) {
                when {
                    targetCh >= 0 -> onChapter(targetCh, if (targetToEnd) 1f else null)
                    targetPageIdx >= 0 -> onPageAnchor(targetPageIdx)
                }
            }
            anim.snapTo(0f)
            resetTurnState()
        }
    }

    val requestDir: (Boolean) -> Unit = { next ->
        if (!turning) {
            forward = next
            val idx = pageIndex + if (next) 1 else -1
            when {
                idx in pages.indices -> {
                    targetPage = pages[idx]; targetPageIdx = idx; targetCh = -1
                    turning = true
                    scope.launch {
                        anim.animateTo(1f, animationSpec = tween(if (style.pageMode == 3) 0 else 230))
                        onPageAnchor(idx)
                        anim.snapTo(0f)
                        resetTurnState()
                    }
                }
                next && chapterIndex + 1 < chapterCount && nextFirstPage != null -> {
                    targetPage = nextFirstPage; targetCh = chapterIndex + 1; targetToEnd = false
                    turning = true
                    scope.launch {
                        anim.animateTo(1f, animationSpec = tween(if (style.pageMode == 3) 0 else 230))
                        onChapter(chapterIndex + 1, null)
                        anim.snapTo(0f)
                        resetTurnState()
                    }
                }
                !next && chapterIndex > 0 && prevLastPage != null -> {
                    targetPage = prevLastPage; targetCh = chapterIndex - 1; targetToEnd = true
                    turning = true
                    scope.launch {
                        anim.animateTo(1f, animationSpec = tween(if (style.pageMode == 3) 0 else 230))
                        onChapter(chapterIndex - 1, 1f)
                        anim.snapTo(0f)
                        resetTurnState()
                    }
                }
            }
        }
    }
    val currentReq = rememberUpdatedState(requestDir)

    DisposableEffect(style.volumeTurn, volumeActive) {
        val active = style.volumeTurn && volumeActive
        VolumeKeyTurnGate.enabled = active
        if (active) VolumeKeyTurnGate.onTurn = { key -> currentReq.value(key == KeyEvent.KEYCODE_VOLUME_DOWN) }
        else VolumeKeyTurnGate.onTurn = null
        onDispose { VolumeKeyTurnGate.enabled = false; VolumeKeyTurnGate.onTurn = null }
    }

    val tapModifier = Modifier.pointerInput(style.pageMode, chapterIndex, pageIndex, pages.size) {
        detectTapGestures { tap ->
            val w = size.width.toFloat()
            val edge = (w * 0.10f).coerceIn(44.dp.toPx(), 72.dp.toPx())
            when {
                tap.x <= edge -> {
                    if (chapterIndex > 0) {
                        if (pageIndex == 0) currentReq.value(false) else onChapter(chapterIndex - 1, 1f)
                    } else currentReq.value(false)
                }
                tap.x >= w - edge -> {
                    if (chapterIndex + 1 < chapterCount) {
                        if (pageIndex >= pages.lastIndex) currentReq.value(true) else onChapter(chapterIndex + 1, null)
                    } else currentReq.value(true)
                }
                tap.x < w * 0.34f -> currentReq.value(false)
                tap.x > w * 0.66f -> currentReq.value(true)
                else -> onToggleChrome()
            }
        }
    }

    val selectModifier = Modifier.pointerInput(pageIndex, chapterIndex, pages.size) {
        detectDragGesturesAfterLongPress(
            onDragStart = { pos -> android.util.Log.i("TextReader", "selDrag start y=" + pos.y); selecting = true; selA = charAt(pos); selB = selA },
            onDrag = { change, _ -> change.consume(); selB = charAt(change.position) },
            onDragEnd = {
                android.util.Log.i("TextReader", "selDrag end " + selA + ".." + selB)
                selecting = false
                val a = minOf(selA, selB); val b = maxOf(selA, selB)
                if (b > a) onTextSelect(a, b + 1)
            },
            onDragCancel = { selecting = false },
        )
    }

    val horizontalDragModifier = Modifier.pointerInput(style.pageMode, chapterIndex, pageIndex, pages.size, selecting) {
        if (selecting) return@pointerInput
        var towardNextPx = 0f
        var decided = false
        var dragDir = 1
        detectHorizontalDragGestures(
            onDragStart = { _ ->
                towardNextPx = 0f; decided = false; dragDir = 1
            },
            onHorizontalDrag = { change, amount ->
                if (selecting) return@detectHorizontalDragGestures
                change.consume()
                if (turning && !decided) return@detectHorizontalDragGestures
                towardNextPx += -amount
                val thresholdPx = 10.dp.toPx()
                if (!decided) {
                    if (abs(towardNextPx) < thresholdPx) return@detectHorizontalDragGestures
                    dragDir = if (towardNextPx > 0) 1 else -1
                    val idx = pageIndex + dragDir
                    when {
                        idx in pages.indices -> { targetPage = pages[idx]; targetPageIdx = idx; targetCh = -1 }
                        dragDir > 0 && chapterIndex + 1 < chapterCount && nextFirstPage != null -> {
                            targetPage = nextFirstPage; targetCh = chapterIndex + 1; targetToEnd = false
                        }
                        dragDir < 0 && chapterIndex > 0 && prevLastPage != null -> {
                            targetPage = prevLastPage; targetCh = chapterIndex - 1; targetToEnd = true
                        }
                    }
                    if (targetPage == null) return@detectHorizontalDragGestures
                    decided = true
                    forward = dragDir > 0
                    turning = true
                }
                if (targetPage != null) {
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    scope.launch { anim.snapTo((towardNextPx * dragDir / w).coerceIn(0f, 1f)) }
                }
            },
            onDragEnd = {
                if (decided && targetPage != null) finishTurn(anim.value >= 0.07f || style.pageMode == 3)
                else scope.launch { anim.snapTo(0f); resetTurnState() }
            },
            onDragCancel = {
                if (decided) finishTurn(false)
                else scope.launch { anim.snapTo(0f); resetTurnState() }
            },
        )
    }

    val verticalDragModifier = Modifier.pointerInput(style.pageMode, chapterIndex, pageIndex, pages.size) {
        var towardNextPx = 0f
        var decided = false
        var dragDir = 1
        detectVerticalDragGestures(
            onDragStart = { _ -> towardNextPx = 0f; decided = false; dragDir = 1 },
            onVerticalDrag = { change, amount ->
                change.consume()
                if (turning && !decided) return@detectVerticalDragGestures
                towardNextPx += -amount
                val thresholdPx = 16.dp.toPx()
                if (!decided) {
                    if (abs(towardNextPx) < thresholdPx) return@detectVerticalDragGestures
                    dragDir = if (towardNextPx > 0) 1 else -1
                    val idx = pageIndex + dragDir
                    when {
                        idx in pages.indices -> { targetPage = pages[idx]; targetPageIdx = idx; targetCh = -1 }
                        dragDir > 0 && chapterIndex + 1 < chapterCount && nextFirstPage != null -> {
                            targetPage = nextFirstPage; targetCh = chapterIndex + 1; targetToEnd = false
                        }
                        dragDir < 0 && chapterIndex > 0 && prevLastPage != null -> {
                            targetPage = prevLastPage; targetCh = chapterIndex - 1; targetToEnd = true
                        }
                    }
                    if (targetPage == null) return@detectVerticalDragGestures
                    decided = true
                    forward = dragDir > 0
                    turning = true
                }
                if (targetPage != null) {
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    scope.launch { anim.snapTo((towardNextPx * dragDir / h).coerceIn(0f, 1f)) }
                }
            },
            onDragEnd = {
                if (decided && targetPage != null) finishTurn(anim.value >= 0.2f)
                else scope.launch { anim.snapTo(0f); resetTurnState() }
            },
            onDragCancel = {
                if (decided) finishTurn(false)
                else scope.launch { anim.snapTo(0f); resetTurnState() }
            },
        )
    }

    val p = anim.value.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(tapModifier)
            .then(selectModifier)
            .then(if (style.pageMode == 2) verticalDragModifier else horizontalDragModifier),
    ) {
        if (targetPage == null || style.pageMode == 3) {
            PageContent(currentPage, style, tone, Modifier.fillMaxSize())
        } else {
            val dir = if (forward) 1f else -1f
            when (style.pageMode) {
                1 -> {
                    PageContent(currentPage, style, tone, Modifier.fillMaxSize())
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            translationX = (if (forward) (1f - p) else -(1f - p)) * size.width
                        },
                    ) {
                        PageContent(targetPage, style, tone, Modifier.fillMaxSize())
                        Canvas(Modifier.fillMaxSize()) {
                            val band = size.width * 0.14f
                            val startX = if (forward) 0f else size.width - band
                            val endX = if (forward) band else size.width
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    if (forward) listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent)
                                    else listOf(Color.Transparent, Color.Black.copy(alpha = 0.22f)),
                                    startX = startX, endX = endX,
                                ),
                            )
                        }
                    }
                }
                2 -> {
                    PageContent(currentPage, style, tone, Modifier.fillMaxSize().graphicsLayer { translationY = -p * size.height })
                    PageContent(targetPage, style, tone, Modifier.fillMaxSize().graphicsLayer { translationY = (1f - p) * size.height })
                }
                else -> {
                    PageContent(currentPage, style, tone, Modifier.fillMaxSize().graphicsLayer { translationX = -p * size.width * dir })
                    PageContent(targetPage, style, tone, Modifier.fillMaxSize().graphicsLayer { translationX = (1f - p) * size.width * dir })
                }
            }
        }
    }
}
