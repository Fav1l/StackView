package app.stackview.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.core.model.ShelfKind
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.feature.discovery.HomeGlyphIcon
import app.stackview.reader.feature.discovery.bottomTabGlyph
import org.json.JSONObject
import app.stackview.reader.feature.library.LibraryScreen
import app.stackview.reader.feature.library.LibraryViewModel
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.kit.SvNoticeBar
import app.stackview.reader.ui.theme.SvTokens
import app.stackview.reader.feature.reader.comic.ComicReaderScreen
import app.stackview.reader.feature.reader.comic.ComicReaderViewModel
import app.stackview.reader.feature.reader.text.TextReaderScreen
import app.stackview.reader.feature.reader.text.TextReaderViewModel
import androidx.compose.runtime.key

data class OpenReaderTarget(val bookId: String, val kind: ShelfKind)

class AppNavigationViewModel : ViewModel() {
    var openBook by mutableStateOf<OpenReaderTarget?>(null)
        private set
    /** M2.4-e：在线书缓存中（platform/item/title）；完成后 openBook。 */
    var onlineCaching by mutableStateOf<OnlineCacheTarget?>(null)
        private set
    /** 在线阅读器打开状态。 */
    var openOnlineNovel by mutableStateOf<OnlineCacheTarget?>(null)
        private set
    var openOnlineComic by mutableStateOf<OnlineCacheTarget?>(null)
        private set
    var onlineError by mutableStateOf<String?>(null)
        private set

    data class OnlineCacheTarget(val platform: String, val itemId: String, val title: String, val coverUrl: String)

    fun openOnline(target: OnlineCacheTarget, repo: LibraryRepository, onBookId: (String) -> Unit) {
        onlineError = null
        onlineCaching = target
        viewModelScope.launch {
            val verb = if (target.platform == "jiuai") "online.cache_novel" else "online.cache_comic_chapter"
            val args = org.json.JSONObject()
                .put("platform", target.platform)
                .put("item_id", target.itemId)
                .put("title", target.title)
                .put("cover_url", target.coverUrl)
            val r = runCatching { repo.platformVerb(verb, args) }
            onlineCaching = null
            val bookId = r.getOrNull()?.optString("book_id")
            if (!bookId.isNullOrEmpty()) {
                open(OpenReaderTarget(bookId, if (target.platform == "jiuai") ShelfKind.TEXT else ShelfKind.IMAGE))
                onBookId(bookId)
            } else {
                onlineError = r.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                    ?: "无法打开这本书，请检查网络或在“来源状态”里刷新后重试"
            }
        }
    }
    fun clearOnlineError() { onlineError = null }
    fun open(target: OpenReaderTarget) { openBook = target }
    fun openOnlineNovel(target: OnlineCacheTarget) { openOnlineNovel = target }
    fun closeOnlineNovel() { openOnlineNovel = null }
    fun openOnlineComic(target: OnlineCacheTarget) { openOnlineComic = target }
    fun closeOnlineComic() { openOnlineComic = null }
    fun close() { openBook = null }
}


/**
 * Formal app shell (M2): shelf <-> novel reader / comic reader backed by Rust DB.
 * Does not reference ui.prototype.
 */
@Composable
fun StackViewApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember(context) { LibraryRepository(context.applicationContext) }
    val nav: AppNavigationViewModel = viewModel()
    val libraryVm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory(repo))

    val open = nav.openBook
    androidx.activity.compose.BackHandler(enabled = open != null) {
        libraryVm.refresh()
        nav.close()
    }
    // 覆盖层系统返回键（修复用户报告：部分页面无法返回）
    androidx.activity.compose.BackHandler(enabled = nav.openOnlineNovel != null) {
        nav.closeOnlineNovel()
        libraryVm.refresh()
    }
    androidx.activity.compose.BackHandler(enabled = nav.openOnlineComic != null) {
        nav.closeOnlineComic()
        libraryVm.refresh()
    }

    // M2.3 壳层 P0：书架 / 源 / 我的 三个顶层 tab（阅读器打开时隐藏底栏）。
    var shellTab by remember { mutableStateOf(0) }
    var showSources by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = showSources) {
        showSources = false
    }
    androidx.activity.compose.BackHandler(enabled = showNotes) {
        showNotes = false
    }
    // 首页自定义（2026-12-25）：parallel 并列（默认）/ novel 仅小说 / comic 仅漫画。
    var homeMode by remember { mutableStateOf("parallel") }
    LaunchedEffect(Unit) {
        val o = runCatching { repo.platformVerb("settings.get", JSONObject().put("key", "home.mode")) }.getOrNull()
        var mode = o?.optString("value").orEmpty()
        if (mode.isBlank()) {
            // 旧轨道设置迁移：discovery.track_mode → home.mode
            val legacy = runCatching { repo.platformVerb("settings.get", JSONObject().put("key", "discovery.track_mode")) }
                .getOrNull()?.optString("value").orEmpty()
            mode = when (legacy) {
                "NOVEL" -> "novel"
                "COMIC" -> "comic"
                else -> "parallel"
            }
        }
        if (mode == "novel" || mode == "comic" || mode == "parallel") homeMode = mode
    }

    Column(modifier = Modifier.fillMaxSize().background(SvTokens.Colors.Canvas)) {
        // 源管理：全屏独占页（修 bug：此前与主壳同列叠加挤乱状态栏/底栏）
        if (showSources) {
            app.stackview.reader.feature.sources.SourceScreen(repo = repo, onBack = { showSources = false })
            return
        }
        if (showNotes) {
            app.stackview.reader.feature.settings.NotesScreen(repo = repo, onBack = { showNotes = false })
            return
        }
        // M2.4-e3：在线小说阅读器（直接覆盖，onBack 回首页）
        val onlineNovel = nav.openOnlineNovel
        if (onlineNovel != null) {
            // 在线阅读 = 与书架本地书同一个阅读器（TextReaderScreen），只是正文来源走书源按需取章。
            val ovm: TextReaderViewModel = viewModel(
                key = "text-vm-online-" + onlineNovel.platform + "-" + onlineNovel.itemId,
                factory = TextReaderViewModel.Factory(
                    repo,
                    "online:" + onlineNovel.platform + ":" + onlineNovel.itemId,
                    onlineItemId = onlineNovel.itemId,
                    onlineTitle = onlineNovel.title,
                    onlineCover = onlineNovel.coverUrl,
                ),
            )
            TextReaderScreen(
                viewModel = ovm,
                onBack = {
                    ovm.flushNow()
                    nav.closeOnlineNovel()
                    libraryVm.refresh()
                },
            )
            return
        }
        val onlineComic = nav.openOnlineComic
        if (onlineComic != null) {
            app.stackview.reader.feature.discovery.OnlineComicReaderScreen(
                repo = repo,
                platform = onlineComic.platform,
                platformItemId = onlineComic.itemId,
                bookTitle = onlineComic.title,
                coverUrl = onlineComic.coverUrl,
                onBack = {
                    nav.closeOnlineComic()
                    libraryVm.refresh()
                },
            )
            return
        }
        Box(modifier = Modifier.weight(1f)) {
        if (open == null) {
            when (shellTab) {
                0 -> app.stackview.reader.feature.discovery.HomeScreen(
                    repo = repo,
                    homeMode = homeMode,
                    onOpenNovel = { itemId, title ->
                        nav.openOnlineNovel(AppNavigationViewModel.OnlineCacheTarget("jiuai", itemId, title, ""))
                    },
                    onOpenComic = { itemId, title ->
                        nav.openOnlineComic(AppNavigationViewModel.OnlineCacheTarget("lizi", itemId, title, ""))
                    },
                )
                2 -> app.stackview.reader.feature.settings.MyScreen(
                    repo = repo,
                    homeMode = homeMode,
                    onSetHomeMode = { mode ->
                        homeMode = mode
                        // 持久化（fire-and-forget）
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            runCatching {
                                repo.platformVerb("settings.set", JSONObject().put("key", "home.mode").put("value", mode))
                            }
                        }
                    },
                    onOpenSources = { showSources = true },
                    onOpenNotes = { showNotes = true },
                    onOpenOnline = { platform, itemId, title, cover ->
                        nav.openOnline(
                            AppNavigationViewModel.OnlineCacheTarget(platform, itemId, title, cover),
                            repo,
                        ) { libraryVm.refresh() }
                    },
                )
                else -> LibraryScreen(
                    viewModel = libraryVm,
                    onOpenBook = { id, kind -> nav.open(OpenReaderTarget(id, kind)) },
                )
            }
        } else {
            key(open.bookId, open.kind) {
                when (open.kind) {
                    ShelfKind.TEXT -> {
                        val vm: TextReaderViewModel = viewModel(
                            key = "text-vm-" + open.bookId,
                            factory = TextReaderViewModel.Factory(repo, open.bookId),
                        )
                        TextReaderScreen(
                            viewModel = vm,
                            onBack = {
                                vm.flushNow()
                                libraryVm.refresh()
                                nav.close()
                            },
                        )
                    }
                    ShelfKind.IMAGE -> {
                        val vm: ComicReaderViewModel = viewModel(
                            key = "comic-vm-" + open.bookId,
                            factory = ComicReaderViewModel.Factory(repo, open.bookId),
                        )
                        ComicReaderScreen(
                            viewModel = vm,
                            onBack = {
                                vm.flushNow()
                                libraryVm.refresh()
                                nav.close()
                            },
                        )
                    }
                }
            }
        }
            val caching = nav.onlineCaching
            if (caching != null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(SvTokens.Colors.Scrim),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = SvTokens.Colors.Accent,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "正在把《" + caching.title + "》放进栈里…",
                            color = SvTokens.Colors.Canvas,
                            fontSize = SvTokens.Type.BodySize,
                        )
                    }
                }
            }
        }
        nav.onlineError?.let { message ->
            SvNoticeBar(
                message = message,
                error = true,
                actionLabel = "知道了",
                onAction = nav::clearOnlineError,
            )
        }
        if (open == null) {
            ShellBottomBar(shellTab) { shellTab = it }
        }

    }
}

/** V2 底栏：发现 / 书架 / 我的；图标 + 标签，48dp 命中与语义 selected。 */
@Composable
private fun ShellBottomBar(current: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(SvTokens.Colors.Surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(SvTokens.Colors.Hairline))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SvTokens.Colors.Surface)
                .navigationBarsPadding(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
        ) {
            listOf("发现", "书架", "我的").forEachIndexed { idx, label ->
                val active = current == idx
                val tint = if (active) SvTokens.Colors.Accent else SvTokens.Colors.Faint
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .accessibleClick(label = label, role = Role.Tab, selected = active) { onPick(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    HomeGlyphIcon(
                        glyph = bottomTabGlyph(idx),
                        color = if (active) SvTokens.Colors.Ink else SvTokens.Colors.Faint,
                        accent = tint,
                        modifier = Modifier.size(24.dp),
                        strokeDp = 1.9f,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        label,
                        color = if (active) SvTokens.Colors.Ink else SvTokens.Colors.Faint,
                        fontSize = SvTokens.Type.LabelSize,
                        lineHeight = SvTokens.Type.LabelLine,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
