package app.stackview.reader.feature.reader.text

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stackview.reader.feature.reader.common.*
import app.stackview.reader.ui.accessibleClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Formal novel reader screen (50% Text track) in feature.reader.text.
 * Business truth (position charOffset, style, eyeCare, bookmarks) lives in ViewModel + Rust DB;
 * remember is used only for menu/sheet visibility.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextReaderScreen(
    viewModel: TextReaderViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    var chromeVisible by remember { mutableStateOf(false) }
    var chromePanel by remember { mutableStateOf(0) }
    var subpage by remember { mutableStateOf<String?>(null) }
    var showPageModes by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selQuote by remember { mutableStateOf<String?>(null) }
    var selStart by remember { mutableIntStateOf(0) }
    var selEnd by remember { mutableIntStateOf(0) }
    var thoughtMode by remember { mutableStateOf(false) }
    var thoughtText by remember { mutableStateOf("") }
    var tocTab by remember { mutableIntStateOf(0) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    // 选区浮条的实际位置：手势层要跳过它，否则按钮会被 Initial-pass 吃掉。
    var toolbarRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var toolbarHeightPx by remember { mutableIntStateOf(0) }

    // 沉浸式选取：长按起选与拖动全程只显示高亮和手柄，松手才展开操作条。
    var selRevealed by remember { mutableStateOf(false) }

    // 操作条收起后清掉旧矩形与旧高度，否则那块区域会变成点不动的死区。
    LaunchedEffect(selQuote, selRevealed) {
        if (selQuote == null || !selRevealed) {
            toolbarRect = null
            toolbarHeightPx = 0
        }
    }

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.loading, state.style.immersive) {
        if (!state.loading) chromeVisible = !state.style.immersive
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.flushNow() }
    }

    val tone = readerToneFor(state.style)
    val isDarkTone = tone.bg.luminance() < 0.5f
    val anyOverlay = chromeVisible || subpage != null || showPageModes || showToc || showMore || showSearch

    BackHandler(enabled = subpage != null || showPageModes || showToc || showMore || showSearch) {
        subpage = null; showPageModes = false; showToc = false; showMore = false; showSearch = false
    }
    BackHandler(enabled = subpage == null && !showPageModes && !showToc && !showMore && !showSearch && chromeVisible) {
        chromeVisible = false; chromePanel = 0
    }

    DisposableEffect(isDarkTone, state.style.showSystemStatusBar, state.style.immersive, state.loading) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDarkTone
            controller.isAppearanceLightNavigationBars = !isDarkTone
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (!state.loading && state.style.immersive) controller.hide(WindowInsetsCompat.Type.navigationBars())
            else controller.show(WindowInsetsCompat.Type.navigationBars())
            if (state.style.showSystemStatusBar) controller.show(WindowInsetsCompat.Type.statusBars())
            else controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.isAppearanceLightStatusBars = true
                controller.isAppearanceLightNavigationBars = true
            }
        }
    }

    // Eye-care warm filter via SYSTEM_ALERT_WINDOW when enabled and granted.
    val eyeCarePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(context)) viewModel.updateEyeCare(state.eyeCare.copy(enabled = true))
    }
    val toggleEyeCare: (Boolean) -> Unit = { want ->
        if (!want) viewModel.updateEyeCare(state.eyeCare.copy(enabled = false))
        else if (Settings.canDrawOverlays(context)) viewModel.updateEyeCare(state.eyeCare.copy(enabled = true))
        else {
            Toast.makeText(context, "请授予「显示在其他应用上层」权限以启用护眼滤镜", Toast.LENGTH_SHORT).show()
            runCatching {
                eyeCarePermLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
            }
        }
    }
    EyeCareOverlayEffect(state.eyeCare)

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(tone.bg).clipToBounds()) {
        if (state.loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).size(28.dp), color = tone.accent, strokeWidth = 2.5.dp)
            return@BoxWithConstraints
        }
        if (state.error != null) {
            Column(modifier = Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.error ?: "打开失败", color = tone.fg, fontSize = 16.sp)
                Spacer(Modifier.height(16.dp))
                Text("返回书架", color = tone.accentText, fontSize = 14.sp, modifier = Modifier.clickable { onBack() }.padding(10.dp))
            }
            return@BoxWithConstraints
        }

        // 在线章节加载中：转圈 + 文案（不再出现空白章末「本章完」）
        if (state.chapterLoading) {
            Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), color = tone.accent, strokeWidth = 2.5.dp)
                Spacer(Modifier.height(10.dp))
                Text("正在加载本章…", color = tone.fg, fontSize = 13.sp)
            }
            return@BoxWithConstraints
        }
        // 在线章节加载失败：说明 + 重试
        if (state.chapterError != null) {
            Column(modifier = Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.chapterError ?: "", color = tone.fg, fontSize = 15.sp)
                Spacer(Modifier.height(14.dp))
                Text("点击重试", color = tone.accentText, fontSize = 14.sp, modifier = Modifier.clickable { viewModel.retryChapter() }.padding(10.dp))
            }
            return@BoxWithConstraints
        }

        val chapters = state.chapters
        val chapterIndex = state.chapterIndex
        val style = state.style
        val body = state.bodies[chapterIndex].orEmpty()

        val horizontalPadPx = with(density) { style.marginHorizontalDp.dp.roundToPx() }
        val topPadPx = with(density) { style.marginTopDp.dp.roundToPx() }
        val bottomPadPx = with(density) { style.marginBottomDp.dp.roundToPx() }
        val pageWidthPx = (constraints.maxWidth - horizontalPadPx * 2).coerceAtLeast(1)
        val pageHeightPx = (constraints.maxHeight - topPadPx - bottomPadPx).coerceAtLeast(1)

        val pages = remember(chapterIndex, body, chapters.size, style, tone, pageWidthPx, pageHeightPx) {
            paginateChapterText(
                chapterTitle = chapters.getOrNull(chapterIndex)?.title ?: "",
                bodyText = body,
                chapterNumber = chapterIndex + 1,
                totalChapters = chapters.size,
                style = style, tone = tone,
                widthPx = pageWidthPx, heightPx = pageHeightPx,
                measurer = measurer, density = density,
            )
        }
        val starts = remember(pages) { pages.map { it.startOffset }.toIntArray() }
        val pageIndex = pageIndexForOffset(pages, state.anchorCharOffset)
        LaunchedEffect(state.chapterIndex, pageIndex, pages.size, state.style.fontSize, body.length) {
            val chOff = pages.getOrNull(pageIndex)?.startOffset ?: 0
            android.util.Log.i(
                "TextReader",
                "visible ch=" + state.chapterIndex + " page=" + pageIndex + "/" + pages.size +
                    " anchorChar=" + state.anchorCharOffset + " pageStartChar=" + chOff + " fontSp=" + state.style.fontSize,
            )
        }

        // Neighbor chapter pages for continuous cross-chapter animation.
        val prevLastPage = remember(chapterIndex, state.bodies, style, tone, pageWidthPx, pageHeightPx) {
            val pIdx = chapterIndex - 1
            val pBody = state.bodies[pIdx]
            if (pIdx >= 0 && pBody != null) {
                paginateChapterText(chapters[pIdx].title, pBody, pIdx + 1, chapters.size, style, tone, pageWidthPx, pageHeightPx, measurer, density).lastOrNull()
            } else null
        }
        val nextFirstPage = remember(chapterIndex, state.bodies, style, tone, pageWidthPx, pageHeightPx) {
            val nIdx = chapterIndex + 1
            val nBody = state.bodies[nIdx]
            if (nIdx < chapters.size && nBody != null) {
                paginateChapterText(chapters[nIdx].title, nBody, nIdx + 1, chapters.size, style, tone, pageWidthPx, pageHeightPx, measurer, density).firstOrNull()
            } else null
        }

        // Whole-book page numbering for <=40 chapter books in page-number mode (matches M1).
        var bookPageMap by remember(state.bookId, style.fontSize, style.lineHeight, style.marginTopDp, style.marginBottomDp, pageWidthPx, pageHeightPx) {
            mutableStateOf<Map<Int, Int>?>(null)
        }
        LaunchedEffect(state.bookId, style.fontSize, style.lineHeight, style.paragraphSpacing, style.indent, style.marginTopDp, style.marginBottomDp, pageWidthPx, pageHeightPx) {
            if (style.progressFormat == 1 && style.progressScope == 0 && chapters.size <= 40) {
                val chapterTexts = withContext(Dispatchers.IO) {
                    (0 until chapters.size).associateWith { idx ->
                        state.bodies[idx] ?: viewModel.getBodyForPageCount(idx)
                    }
                }
                val map = HashMap<Int, Int>()
                for (i in 0 until chapters.size) {
                    map[i] = paginateChapterText(chapters[i].title, chapterTexts[i].orEmpty(), i + 1, chapters.size, style, tone, pageWidthPx, pageHeightPx, measurer, density).size.coerceAtLeast(1)
                }
                bookPageMap = map
            } else bookPageMap = null
        }
        val chapterFraction = ((pageIndex + 1).toFloat() / pages.size.coerceAtLeast(1)).coerceIn(0f, 1f)
        val bookBefore = bookPageMap?.entries?.filter { it.key < chapterIndex }?.sumOf { it.value } ?: 0
        val bookTotal = bookPageMap?.values?.sum() ?: 0
        val progressLabel = buildProgressLabel(style, chapterIndex, chapters.size, chapterFraction, pageIndex, pages.size, bookBefore, bookTotal)

        val pageForSel = pages.getOrNull(pageIndex)
        val selGeom = rememberSelectionGeometry(
            page = pageForSel,
            style = style,
            tone = tone,
            measurer = measurer,
            topPadPx = topPadPx,
            leftPadPx = horizontalPadPx,
            maxWidthPx = pageWidthPx,
        )
        val selNow = rememberUpdatedState(Sel(selStart, selEnd))
        val selLive = rememberUpdatedState(selQuote != null)

        // 字符级选区：长按起选、按住直接拖动扩选、手柄按字符拖动。
        // PTQ 在 Main pass 消费指针，父层必须在 Initial pass 抢在它之前。
        Box(modifier = Modifier.fillMaxSize().pointerInput(pageIndex, chapterIndex, pages, selGeom) {
            val longPressMs = viewConfiguration.longPressTimeoutMillis
            val slop = viewConfiguration.touchSlop
            val knobHitPx = 28.dp.toPx()
            val bodyText = state.bodies[chapterIndex].orEmpty()

            fun commit(range: Sel) {
                val a = range.start.coerceIn(0, bodyText.length)
                val b = range.end.coerceIn(a, bodyText.length)
                selStart = a
                selEnd = b
                selQuote = if (b > a) bodyText.substring(a, b) else null
            }

            // 命中点 -> (起选词, 命中偏移)。词边界走平台 ICU 分词（UAX#29，
            // 系统文本选区的同一套语义）；合成行（章号/标题/页脚）没有正文区间，
            // 因此永远不参与选区。
            fun seedAt(pos: androidx.compose.ui.geometry.Offset): Pair<Sel, Int>? {
                val hit = selGeom.charAt(pos) ?: return null
                val word = selGeom.wordAt(pos, bodyText)
                    ?: Sel(hit, (hit + 1).coerceAtMost(bodyText.length))
                return word to hit
            }

            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                    val down = downEvent.changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: continue
                    if (downEvent.changes.size != 1) continue
                    val downPos = down.position
                    val downAt = down.uptimeMillis
                    // 点在浮条上时完全不拦，交给按钮自己处理。
                    if (toolbarRect?.contains(downPos) == true) continue

                    if (selLive.value) {
                        val curSel = selNow.value
                        val startKnob = selGeom.startKnob(curSel)
                        val endKnob = selGeom.endKnob(curSel)
                        val grabStart = startKnob != null && (downPos - startKnob).getDistance() <= knobHitPx
                        val grabEnd = endKnob != null && (downPos - endKnob).getDistance() <= knobHitPx
                        if (grabStart || grabEnd) {
                            down.consume()
                            selRevealed = false
                            var moving = curSel
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                c.consume()
                                val hit = selGeom.charAt(c.position)
                                if (hit != null) {
                                    moving = if (grabStart) {
                                        TextSelectionRules.moveStart(moving, hit, bodyText.length)
                                    } else {
                                        TextSelectionRules.moveEnd(moving, hit + 1, bodyText.length)
                                    }
                                    commit(moving)
                                }
                                if (!c.pressed) break
                            }
                            selRevealed = true
                        } else {
                            // 点选区外收起选区；这一下不再翻页。
                            selQuote = null
                            selRevealed = false
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                c.consume()
                                if (!c.pressed) break
                            }
                        }
                        continue
                    }

                    // 手指静止时不会有新指针事件；必须用超时把“按住不动”也算成长按，
                    // 否则长按要等手指移动才会触发（原来的实际表现）。
                    var seed: Pair<Sel, Int>? = null
                    var aborted = false
                    var pointer = down
                    while (true) {
                        val remaining = (longPressMs - (pointer.uptimeMillis - downAt)).coerceAtLeast(1L)
                        val ev = withTimeoutOrNull(remaining) {
                            awaitPointerEvent(PointerEventPass.Initial)
                        }
                        if (ev == null) {
                            seed = seedAt(downPos)
                            break
                        }
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if ((c.position - downPos).getDistance() > slop) {
                            aborted = true
                            break
                        }
                        if (!c.pressed) break
                        pointer = c
                    }
                    val picked = seed
                    if (aborted || picked == null) continue

                    selRevealed = false
                    commit(picked.first)
                    val anchor = picked.first
                    val anchorAt = picked.second
                    // 同一个手势继续拖动即扩选；期间消费事件，避免松手被当成翻页。
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        val hit = selGeom.charAt(c.position)
                        if (hit != null) {
                            commit(TextSelectionRules.extend(anchor, anchorAt, hit, bodyText.length))
                        }
                        if (!c.pressed) break
                    }
                    // 松手才弹出操作条，拖动过程不遮视线。
                    selRevealed = true
                }
            }
        }) {
            key(chapterIndex) {
                if (style.pageMode == 0) {
                    PtqMode0Reader(
                        pages = pages, pageIndex = pageIndex,
                        chapterIndex = chapterIndex, chapterCount = chapters.size,
                        style = style, tone = tone,
                        volumeActive = !anyOverlay,
                        bookPageTotal = bookTotal, bookPageBefore = bookBefore,
                        prevLastPage = prevLastPage, nextFirstPage = nextFirstPage,
                        onPageAnchor = { idx -> viewModel.setPageAnchor(pages.getOrNull(idx)?.startOffset ?: state.anchorCharOffset) },
                        onChapter = { target, fraction -> viewModel.crossChapterFromTurn(target, fraction) },
                        onToggleChrome = { chromeVisible = !chromeVisible; if (!chromeVisible) chromePanel = 0 },
                        onProgress = { _, _, _ -> },
                    )
                } else {
                    NonPtqPageTurn(
                        pages = pages, pageIndex = pageIndex,
                        chapterIndex = chapterIndex, chapterCount = chapters.size,
                        style = style, tone = tone,
                        volumeActive = !anyOverlay,
                        prevLastPage = prevLastPage, nextFirstPage = nextFirstPage,
                        onPageAnchor = { idx -> viewModel.setPageAnchor(pages.getOrNull(idx)?.startOffset ?: state.anchorCharOffset) },
                        onChapter = { target, fraction -> viewModel.crossChapterFromTurn(target, fraction) },
                        onToggleChrome = { chromeVisible = !chromeVisible; if (!chromeVisible) chromePanel = 0 },
                    )
                }
            }

            // 划线渲染：只覆盖真实字符区间。章号 / 标题 / 页脚是合成行，不参与选区，
            // 因此不会再出现"选一个字、线却画到页面最上面"的情况。
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val accent = Color(0xFFC84B2C)
                val underlineInset = 7.dp.toPx()
                val underlineThickness = 2.5.dp.toPx()
                for (h in state.highlights) {
                    if (h.chapterIndex != chapterIndex) continue
                    val rects = selGeom.rects(Sel(h.charStart, h.charEnd))
                    for (r in rects) {
                        drawRect(
                            color = accent.copy(alpha = 0.85f),
                            topLeft = Offset(r.left, r.bottom - underlineInset),
                            size = Size(r.width, underlineThickness),
                        )
                    }
                }
                if (selQuote != null) {
                    for (r in selGeom.rects(Sel(selStart, selEnd))) {
                        drawRect(
                            color = accent.copy(alpha = 0.18f),
                            topLeft = androidx.compose.ui.geometry.Offset(r.left, r.top),
                            size = Size(r.width, r.height),
                        )
                    }
                }
            }

            val safeTopInsetPx = WindowInsets.safeDrawing.getTop(density).toFloat()
            val safeBottomInsetPx = WindowInsets.safeDrawing.getBottom(density).toFloat()
            if (style.showPageEdges && subpage == null && !showPageModes) {
                ReaderPaperEdges(
                    Modifier.fillMaxSize(),
                    extendTop = if (!chromeVisible) safeTopInsetPx else 0f,
                    extendBottom = if (!chromeVisible) safeBottomInsetPx else 0f,
                )
            }

            // 「有想法」标记：朱线末端的一枚小笔。
            //
            // 两个坑都踩过了，写在这里免得再犯：
            // ① 必须放在 ReaderPaperEdges 之后组合。纸页边是覆盖层，先画的记号会被边缘纹理压灰；
            // ② 图形必须是“带平底笔尖的铅笔”，不能是“三角 + 长条”——后者在 40px 上就是播放键 / 箭头。
            //    这里用 Material 的 edit 字形：笔尖是一个小方块面（不是尖角），方向感因此消失。
            val markSize = 13.dp
            for (h in state.highlights) {
                if (h.chapterIndex != chapterIndex) continue
                if (h.thought.isBlank() && h.kind != "thought") continue
                val tail = selGeom.rects(Sel(h.charStart, h.charEnd)).lastOrNull() ?: continue
                Icon(
                    imageVector = ThoughtPenMark,
                    contentDescription = "这条划线有想法",
                    tint = Color(0xFFC84B2C).copy(alpha = 0.9f),
                    modifier = Modifier
                        .offset {
                            val m = markSize.toPx()
                            // 横向：紧跟朱线终点，但不越过正文列右界。
                            val columnRight = horizontalPadPx + pageWidthPx
                            val x = (tail.right + 1.dp.toPx()).coerceAtMost(columnRight - m)
                            // 纵向：在该行内垂直居中，笔尖朝下、压在朱线上方。
                            val y = tail.top + (tail.height - m) / 2f
                            IntOffset(x.toInt(), y.toInt())
                        }
                        .size(markSize),
                )
            }

            val effectiveBrightness = if (style.followSystemBrightness) 1f else style.brightness
            if (effectiveBrightness < 0.995f) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (1f - effectiveBrightness).coerceIn(0f, 0.6f))))
            }

            if (style.showProgress && progressLabel.isNotEmpty() && !chromeVisible && subpage == null) {
                Box(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 4.dp, start = 24.dp, end = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(progressLabel, color = tone.tertiary, fontSize = 10.5.sp) }
            }

            // Top chrome bar (icon-only back + more, 200ms slide/fade).
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = LinearOutSlowInEasing)) + slideInVertically(tween(200, easing = LinearOutSlowInEasing)) { -it },
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { -it },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(Modifier.fillMaxWidth().background(tone.bg)) {
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp).statusBarsPadding(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(50))
                                .accessibleClick(label = "返回书架") { onBack() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("‹", color = tone.fg, fontSize = 30.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        Text(state.title, color = tone.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(50))
                                .accessibleClick(label = "更多") { showMore = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("⋮", color = tone.fg, fontSize = 24.sp)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
                }
            }

            // Bottom inline menu (200ms in/out, 300ms inner panel switch).
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) + slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it },
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(Modifier.fillMaxWidth().background(tone.bg)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
                    AnimatedContent(
                        targetState = chromePanel,
                        transitionSpec = {
                            fadeIn(tween(300, easing = FastOutSlowInEasing), initialAlpha = 0.3f) togetherWith
                                fadeOut(tween(300, easing = FastOutSlowInEasing))
                        },
                        label = "featureTextChromePanel",
                        modifier = Modifier.animateContentSize(tween(300, easing = FastOutSlowInEasing)),
                    ) { panel ->
                        when (panel) {
                            1 -> BrightnessPanel(
                                style = style, tone = tone, eyeCare = state.eyeCare,
                                onStyle = { viewModel.updateStyle(it) },
                                onToggleEyeCare = toggleEyeCare,
                                onOpenEyeCare = { subpage = "eyeCare" },
                            )
                            2 -> QuickSettingsPanel(
                                style = style, tone = tone, onStyle = { viewModel.updateStyle(it) },
                                onMoreSpacing = { subpage = "spacing" },
                                onMoreBackgrounds = { subpage = "moreBg" },
                                onPageModes = { showPageModes = true },
                                onMoreSettings = { subpage = "moreSettings" },
                            )
                            else -> CenterMenuPanel(
                                style = style, tone = tone, chapterIndex = chapterIndex, chapterCount = chapters.size,
                                progressLabel = progressLabel,
                                overallNow = ((chapterIndex + chapterFraction) / chapters.size.coerceAtLeast(1)).coerceIn(0f, 1f),
                                scrub = scrub, onScrub = { scrub = it },
                                onPrevChapter = { if (chapterIndex > 0) viewModel.navigateTo(chapterIndex - 1, toEnd = false) },
                                onNextChapter = { if (chapterIndex + 1 < chapters.size) viewModel.navigateTo(chapterIndex + 1) },
                                onJumpOverall = { viewModel.jumpOverall(it) },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        MenuAction(ReaderGlyph.Menu, "目录", tone) { viewModel.refreshBookmarks(); tocTab = 0; showToc = true }
                        MenuAction(ReaderGlyph.Sun, "亮度", tone, active = chromePanel == 1) { chromePanel = if (chromePanel == 1) 0 else 1 }
                        MenuAction(ReaderGlyph.Moon, "夜间", tone, active = style.tone == 4 && style.customBg == 0L && style.customFg == 0L) {
                            viewModel.updateStyle(style.copy(tone = if (style.tone == 4 && style.customBg == 0L) 0 else 4, customBg = 0L, customFg = 0L))
                        }
                        MenuAction(ReaderGlyph.Gear, "设置", tone, active = chromePanel == 2) { chromePanel = if (chromePanel == 2) 0 else 2 }
                    }
                    Spacer(Modifier.height(4.dp).navigationBarsPadding())
                }
            }

            // Subpages & overlays
            when (subpage) {
                "spacing" -> SpacingPage(style = style, tone = tone, onStyle = { viewModel.updateStyle(it) }, onBack = { subpage = null })
                "moreBg" -> MoreBackgroundsPage(style = style, tone = tone, onStyle = { viewModel.updateStyle(it) }, onBack = { subpage = null })
                "moreSettings" -> MoreSettingsPage(style = style, tone = tone, onStyle = { viewModel.updateStyle(it) }, onBack = { subpage = null })
                "eyeCare" -> EyeCarePage(tone = tone, eyeCare = state.eyeCare, onChange = { viewModel.updateEyeCare(it) }, onToggleEnable = toggleEyeCare, onBack = { subpage = null })
            }
            if (showPageModes) {
                PageModeSheet(style = style, tone = tone, onStyle = { viewModel.updateStyle(it) }, onDismiss = { showPageModes = false })
            }
            if (showToc) {
                TocBookmarksSheet(
                    title = state.title, chapters = chapters, currentChapter = chapterIndex,
                    bookmarks = state.bookmarks, initialTab = tocTab, tone = tone,
                    onDismiss = { showToc = false },
                    onPickChapter = { idx -> showToc = false; viewModel.navigateTo(idx) },
                    onPickBookmark = { bm ->
                        showToc = false
                        val off = (bm.locator as? app.stackview.reader.core.model.ProgressLocator.CharOffset)?.offset ?: 0
                        viewModel.navigateTo(bm.chapterIndex, charOffset = off)
                    },
                    onDeleteBookmark = { id -> viewModel.removeBookmark(id) },
                )
            }
            if (showMore) {
                ModalBottomSheet(
                    onDismissRequest = { showMore = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = tone.bg, contentColor = tone.fg,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                        Text("更多操作", color = tone.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (viewModel.onlineItemId != null) "全文搜索（已抓取章节）" else "全文搜索（本书全部章节）",
                            color = tone.fg, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                showMore = false; searchQuery = ""; viewModel.clearSearch(); showSearch = true
                            }.padding(vertical = 12.dp, horizontal = 8.dp),
                        )
                        Text(
                            "添加书签（当前这一句）",
                            color = tone.fg, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                showMore = false
                                val b = state.bodies[chapterIndex].orEmpty()
                                val at = state.anchorCharOffset.coerceIn(0, b.length)
                                val snippet = b.substring(at, (at + 28).coerceAtMost(b.length)).replace('\n', ' ').trim().ifEmpty { chapters.getOrNull(chapterIndex)?.title.orEmpty() }
                                viewModel.addBookmark(state.anchorCharOffset, snippet)
                                Toast.makeText(context, "已添加书签", Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 12.dp, horizontal = 8.dp),
                        )
                        Text(
                            "目录与书签",
                            color = tone.fg, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                showMore = false; viewModel.refreshBookmarks(); tocTab = 1; showToc = true
                            }.padding(vertical = 12.dp, horizontal = 8.dp),
                        )
                    }
                }
            }
            if (showSearch) {
                SearchCachedSheet(
                    state = state,
                    query = searchQuery,
                    onQuery = { searchQuery = it },
                    onSearch = { viewModel.searchCached(searchQuery) },
                    onDismiss = { showSearch = false; viewModel.clearSearch() },
                    onPick = { hit ->
                        showSearch = false
                        viewModel.navigateTo(hit.chapterIndex, charOffset = hit.offset)
                    },
                    tone = tone,
                    online = viewModel.onlineItemId != null,
                )
            }
        }

        // 选区浮条（掌阅式）：位置与手柄都由真实字符矩形决定，不再整行通栏。
        val pickedQuote = selQuote
        if (pickedQuote != null) {
            val currentSel = Sel(selStart, selEnd)
            // 起止手柄贴着真实首尾字符，拖动全程可见。
            val knobs = listOfNotNull(selGeom.startKnob(currentSel), selGeom.endKnob(currentSel))
            for (knob in knobs) {
                Box(
                    Modifier
                        .offset { IntOffset((knob.x - 9.dp.toPx()).toInt(), (knob.y - 9.dp.toPx()).toInt()) }
                        .size(18.dp),
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2f
                        // 实心墨点 + 细白描边：纸白底上一眼可见，且不空心。
                        drawCircle(Color.White, radius = r)
                        drawCircle(Color(0xFF2B2A29), radius = r - 1.5.dp.toPx())
                    }
                }
            }
            // 操作条只在松手后浮出；拖动过程不遮视线（沉浸式选取）。
            val selRects = selGeom.rects(currentSel)
            val selTop = selRects.firstOrNull()?.top ?: topPadPx.toFloat()
            val selBottom = selRects.lastOrNull()?.bottom ?: selTop
            // 浮条贴着选区出现：默认落在选区下方，不遮挡刚读完的上文；
            // 只有选区进入页面下方四分之一、或下方确实放不下时，才翻到上方。
            val toolbarTop = with(density) {
                val gap = 10.dp.toPx()
                val h = if (toolbarHeightPx > 0) {
                    toolbarHeightPx.toFloat()
                } else {
                    (if (thoughtMode) 116.dp.toPx() else 52.dp.toPx())
                }
                val topLimit = WindowInsets.safeDrawing.getTop(density).toFloat() + 4.dp.toPx()
                val bottomLimit = (constraints.maxHeight - WindowInsets.safeDrawing.getBottom(density).toFloat() - h - 4.dp.toPx())
                    .coerceAtLeast(topLimit)
                val above = selTop - gap - h
                val below = selBottom + gap
                val lowerQuarter = constraints.maxHeight * 0.75f
                val preferBelow = selBottom < lowerQuarter && below <= bottomLimit
                (if (preferBelow) below else above).coerceIn(topLimit, bottomLimit).toInt()
            }
            if (selRevealed) Column(
                Modifier.align(Alignment.TopCenter).offset { IntOffset(0, toolbarTop) }
                    .onGloballyPositioned {
                        toolbarRect = it.boundsInParent()
                        toolbarHeightPx = it.size.height
                    }
                    .shadow(6.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp)).background(Color(0xFF2B2A29)).padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!thoughtMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("划线", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).clickable {
                                viewModel.addHighlight(selStart, selEnd, pickedQuote, "underline")
                                selQuote = null
                                Toast.makeText(context, "已划线", Toast.LENGTH_SHORT).show()
                            }.padding(horizontal = 14.dp, vertical = 11.dp))
                        Text("复制", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).clickable {
                                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("StackView", pickedQuote))
                                selQuote = null
                                Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                            }.padding(horizontal = 14.dp, vertical = 11.dp))
                        Text("想法", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).clickable { thoughtMode = true }.padding(horizontal = 14.dp, vertical = 11.dp))
                        Text("取消", color = Color(0xFFB9B4AC), fontSize = 13.sp,
                            modifier = Modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).clickable { selQuote = null }.padding(horizontal = 10.dp, vertical = 12.dp))
                    }
                } else {
                    Column(Modifier.padding(8.dp)) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = thoughtText, onValueChange = { thoughtText = it },
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                            modifier = Modifier.width(230.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF3C3A36)).padding(8.dp),
                            decorationBox = { inner -> if (thoughtText.isEmpty()) Text("写下想法…", color = Color(0xFF9A958C), fontSize = 14.sp); inner() },
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("保存", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).clickable {
                                    viewModel.addHighlight(selStart, selEnd, pickedQuote, "thought", thoughtText)
                                    selQuote = null; thoughtMode = false; thoughtText = ""
                                    Toast.makeText(context, "已记录想法", Toast.LENGTH_SHORT).show()
                                }.padding(horizontal = 12.dp, vertical = 11.dp))
                            Text("取消", color = Color(0xFFB9B4AC), fontSize = 13.sp,
                                modifier = Modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).clickable { thoughtMode = false }.padding(horizontal = 10.dp, vertical = 11.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 「有想法」标记用的铅笔字形。
 *
 * 字形取自 Android 官方 Material Icons 的 Edit（Apache License 2.0）。
 * 自绘的笔形在这里全部失败过：斜杆像箭头、竖笔像感叹号、三角加长条像播放键。
 * 关键差别是 Material 这支铅笔的笔尖被画成一个**小方块面**而不是尖角，
 * 所以它在 40px 上下也不产生方向感，仍读得出是笔。
 * 路径以字符串内联，不引入 material-icons 依赖（全项目只用这一枚）。
 * 授权与出处见 docs/licenses/MaterialIcons-Apache-2.0.txt 与 THIRD_PARTY_NOTICES.md。
 */
private val ThoughtPenMark: ImageVector by lazy {
    ImageVector.Builder(
        name = "ThoughtPenMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(
            "M3 17.25 V21 h3.75 L17.81 9.94 l-3.75 -3.75 L3 17.25 z " +
                "M20.71 7.04 c0.39 -0.39 0.39 -1.02 0 -1.41 l-2.34 -2.34 " +
                "c-0.39 -0.39 -1.02 -0.39 -1.41 0 l-1.83 1.83 l3.75 3.75 l1.83 -1.83 z",
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

private fun pageIndexForOffset(pages: List<ReaderPage>, charOffset: Int): Int {
    if (pages.isEmpty()) return 0
    return TextAnchor.pageIndexForCharOffset(pages.map { it.startOffset }.toIntArray(), charOffset).coerceIn(0, pages.lastIndex)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TocBookmarksSheet(
    title: String,
    chapters: List<app.stackview.reader.core.model.ChapterSummary>,
    currentChapter: Int,
    bookmarks: List<app.stackview.reader.data.BookmarkItem>,
    initialTab: Int,
    tone: ReadingTone,
    onDismiss: () -> Unit,
    onPickChapter: (Int) -> Unit,
    onPickBookmark: (app.stackview.reader.data.BookmarkItem) -> Unit,
    onDeleteBookmark: (String) -> Unit,
) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentChapter - 2).coerceAtLeast(0))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone.bg, contentColor = tone.fg,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(title, color = tone.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("共 " + chapters.size + " 章", color = tone.tertiary, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("目录", "书签 (" + bookmarks.size + ")").forEachIndexed { idx, label ->
                    val active = tab == idx
                    Column(
                        modifier = Modifier.weight(1f).clickable { tab = idx }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(label, color = if (active) tone.fg else tone.secondary, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.width(28.dp).height(2.dp).background(if (active) tone.accent else Color.Transparent))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            if (tab == 0) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(count = chapters.size, key = { idx -> chapters[idx].index }, contentType = { "chapter" }) { idx ->
                        val ch = chapters[idx]
                        val active = idx == currentChapter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) tone.selected else Color.Transparent)
                                .clickable { onPickChapter(idx) }
                                .padding(horizontal = 10.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.width(3.dp).height(16.dp).background(if (active) tone.accent else Color.Transparent))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                (idx + 1).toString() + ". " + ch.title,
                                color = if (active) tone.accentText else tone.fg,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                if (bookmarks.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        Text("还没有书签。点右上角 ⋮ → 添加书签 收藏当前这一句。", color = tone.tertiary, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        items(count = bookmarks.size, key = { idx -> bookmarks[idx].id }, contentType = { "bookmark" }) { idx ->
                            val bm = bookmarks[idx]
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onPickBookmark(bm) }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(chapters.getOrNull(bm.chapterIndex)?.title ?: ("第 " + (bm.chapterIndex + 1) + " 章"), color = tone.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Spacer(Modifier.height(3.dp))
                                    Text(bm.label, color = tone.secondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text("删除", color = tone.accentText, fontSize = 12.sp, modifier = Modifier.clickable { onDeleteBookmark(bm.id) }.padding(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * 全文搜索面板：输入关键词 → 命中列表（章名 + 摘要）→ 点击跳转。
 *
 * 本地书检索全书 chapters.content_text；在线阅读只能检索已抓取过的章节，
 * 所以副标题按来源如实区分，不能统一写「已缓存」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchCachedSheet(
    state: TextReaderUiState,
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (SearchHit) -> Unit,
    tone: ReadingTone,
    online: Boolean,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone.bg, contentColor = tone.fg,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("全文搜索", color = tone.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (online) "在线阅读只搜索已抓取过的章节" else "搜索本书全部章节",
                color = tone.secondary, fontSize = 12.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = tone.fg, fontSize = 15.sp),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(tone.line.copy(alpha = 0.4f)).padding(horizontal = 12.dp, vertical = 10.dp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("输入关键词…", color = tone.secondary, fontSize = 15.sp)
                        inner()
                    },
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "搜索",
                    color = tone.accentText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onSearch() }.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            when {
                state.searching -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = tone.accent, strokeWidth = 2.dp)
                }
                state.searchDone && state.searchResults.isEmpty() -> Text(
                    if (online) "没有命中（在线阅读只搜索已抓取过的章节）" else "没有命中",
                    color = tone.secondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp),
                )
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(state.searchResults.size) { i ->
                        val h = state.searchResults[i]
                        Column(Modifier.fillMaxWidth().clickable { onPick(h) }.padding(vertical = 8.dp)) {
                            Text("第 " + (h.chapterIndex + 1) + " 章 · " + h.chapterTitle, color = tone.accentText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(h.snippet, color = tone.fg, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
