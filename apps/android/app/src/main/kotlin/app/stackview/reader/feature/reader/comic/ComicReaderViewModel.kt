package app.stackview.reader.feature.reader.comic

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.core.model.ChapterSummary
import app.stackview.reader.core.model.ProgressLocator
import app.stackview.reader.data.BookmarkItem
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ComicMode { PAGED, STRIP }

data class ComicReaderState(
    val loading: Boolean = true,
    val error: String? = null,
    val bookId: String = "",
    val title: String = "",
    val chapters: List<ChapterSummary> = emptyList(),
    val mode: ComicMode = ComicMode.PAGED,
    val nightBg: Boolean = false,
    val pagesByChapter: Map<Int, List<String>> = emptyMap(),
    val boundsByPage: Map<Long, PageBounds> = emptyMap(),
    val stripItems: List<StripItem> = emptyList(),
    val totalFlatPages: Int = 0,
    val initialFlatPage: Int = 0,
    val targetStripIndex: Int = 0,
    val targetStripRatio: Float = 0f,
    val restoreReady: Boolean = false,
    val currentChapter: Int = 0,
    val currentPage: Int = 0,
    val currentPageCount: Int = 1,
    val currentRatio: Float = 0f,
    val chromeVisible: Boolean = false,
    val chapterJumpNonce: Int = 0,
    val bookmarks: List<BookmarkItem> = emptyList(),
)

class ComicReaderViewModel(
    private val repo: LibraryRepository,
    val bookId: String,
    private val initialModeOverride: ComicMode? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ComicReaderState(bookId = bookId))
    val state: StateFlow<ComicReaderState> = _state.asStateFlow()

    private var flatIndex: FlatPageIndex? = null
    private var stripLayout: StripLayout? = null
    private var loadingStarted = false
    private var lastSavedPageKey: String? = null
    private var lastSavedStripKey: String? = null

    fun load() {
        if (loadingStarted) return
        loadingStarted = true
        viewModelScope.launch {
            runCatching {
                val book = repo.getBook(bookId) ?: throw IllegalStateException("作品不在书架中（可能已移除）")
                val chapters = repo.listChapters(bookId)
                val flat = FlatPageIndex(chapters.map { it.pageCount })
                val items = buildStripItems(chapters)
                val layout = StripLayout(items)
                flatIndex = flat
                stripLayout = layout

                val savedMode = runCatching {
                    repo.getSettingString("comic_mode:" + bookId)
                }.getOrNull()
                val mode = initialModeOverride ?: when (savedMode) {
                    "STRIP" -> ComicMode.STRIP
                    else -> ComicMode.PAGED
                }
                val night = repo.getSettingString("comic_night:" + bookId) == "1"

                val progress = repo.getProgress(bookId)
                val loc = progress?.locator
                val (initCh, initPage, initRatio) = when (loc) {
                    is ProgressLocator.PageOffset -> Triple(
                        progress.chapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)),
                        loc.pageIndex.coerceAtLeast(0),
                        loc.ratio.coerceIn(0f, 1f),
                    )
                    else -> Triple(0, 0, 0f)
                }
                val safePageCount = chapters.getOrNull(initCh)?.pageCount ?: 1
                val clampedPage = initPage.coerceIn(0, (safePageCount - 1).coerceAtLeast(0))
                val targetFlat = if (flat.total > 0) flat.addressToFlat(initCh, clampedPage) else 0
                val targetStripIdx = layout.itemIndexForPage(initCh, clampedPage)

                // Load visible + next chapter page lists and aspect bounds up front so
                // strip item heights are exact before initial scroll (no layout jumps).
                val pagesMap = mutableMapOf<Int, List<String>>()
                val boundsMap = mutableMapOf<Long, PageBounds>()
                val loader = ComicImageLoaderHolder.shared
                val chIndices = listOf(initCh, initCh + 1).filter { it in chapters.indices }
                for (ci in chIndices) {
                    val chContent = repo.getChapter(bookId, ci, includeText = false)
                    val paths = chContent?.pages ?: emptyList()
                    pagesMap[ci] = paths
                    for (p in paths.indices) {
                        val b = loader.getBounds(paths[p])
                        if (b != null) boundsMap[packPage(ci, p)] = b
                    }
                }

                lastSavedPageKey = initCh.toString() + ":" + clampedPage
                Log.i(
                    "ComicReader",
                    "restored book=" + bookId.take(10) + " ch=" + initCh + " page=" + clampedPage +
                        " ratio=" + initRatio + " mode=" + mode,
                )
                _state.value = ComicReaderState(
                    loading = false,
                    bookId = bookId,
                    title = book.title,
                    chapters = chapters,
                    mode = mode,
                    nightBg = night,
                    pagesByChapter = pagesMap,
                    boundsByPage = boundsMap,
                    stripItems = items,
                    totalFlatPages = flat.total,
                    initialFlatPage = targetFlat,
                    targetStripIndex = targetStripIdx,
                    targetStripRatio = initRatio,
                    restoreReady = mode == ComicMode.PAGED,
                    currentChapter = initCh,
                    currentPage = clampedPage,
                    currentPageCount = safePageCount,
                    currentRatio = initRatio,
                    chromeVisible = false,
                    // loadBookmarks races with load(): keep whichever arrived first.
                    bookmarks = _state.value.bookmarks,
                )
            }.onFailure { e ->
                Log.e("ComicReader", "load failed: " + e.message, e)
                _state.update { it.copy(loading = false, error = e.message ?: "打开漫画失败") }
            }
        }
    }

    fun flatIndex(): FlatPageIndex? = flatIndex
    fun stripLayout(): StripLayout? = stripLayout

    fun markRestoreComplete() {
        if (!_state.value.restoreReady) {
            _state.update { it.copy(restoreReady = true) }
        }
    }

    fun isRestoreComplete(): Boolean = _state.value.restoreReady

    fun toggleChrome() {
        _state.update { it.copy(chromeVisible = !_state.value.chromeVisible) }
    }

    fun setChromeVisible(visible: Boolean) {
        _state.update { it.copy(chromeVisible = visible) }
    }

    fun setMode(mode: ComicMode) {
        if (_state.value.mode == mode) return
        // Switching mode preserves exact (chapter, page, ratio) anchor via new reader init.
        _state.update { s ->
            s.copy(
                mode = mode,
                initialFlatPage = flatIndex?.addressToFlat(s.currentChapter, s.currentPage) ?: 0,
                targetStripIndex = stripLayout?.itemIndexForPage(s.currentChapter, s.currentPage) ?: 0,
                targetStripRatio = if (mode == ComicMode.STRIP) s.currentRatio else 0f,
                restoreReady = mode == ComicMode.PAGED,
            )
        }
        viewModelScope.launch {
            runCatching { repo.setSettingString("comic_mode:" + bookId, mode.name) }
        }
    }

    fun toggleNightBg() {
        val next = !_state.value.nightBg
        _state.update { it.copy(nightBg = next) }
        viewModelScope.launch { runCatching { repo.setSettingString("comic_night:" + bookId, if (next) "1" else "0") } }
    }

    suspend fun ensureChapterLoaded(chapterIndex: Int) {
        if (chapterIndex !in _state.value.chapters.indices) return
        if (_state.value.pagesByChapter.containsKey(chapterIndex)) return
        val content = repo.getChapter(bookId, chapterIndex, includeText = false) ?: return
        val paths = content.pages
        val updated = _state.value.pagesByChapter + (chapterIndex to paths)
        _state.update { it.copy(pagesByChapter = updated) }
        // Load bounds off-thread; updates height map once done.
        val loader = ComicImageLoaderHolder.shared
        val newBounds = HashMap(_state.value.boundsByPage)
        for ((p, path) in paths.withIndex()) {
            if (!_state.value.boundsByPage.containsKey(packPage(chapterIndex, p))) {
                val b = loader.getBounds(path)
                if (b != null) newBounds[packPage(chapterIndex, p)] = b
            }
        }
        _state.update { it.copy(boundsByPage = newBounds) }
    }

    fun pagePath(chapter: Int, page: Int): String? {
        return _state.value.pagesByChapter[chapter]?.getOrNull(page)
    }

    fun boundsFor(chapter: Int, page: Int): PageBounds? = _state.value.boundsByPage[packPage(chapter, page)]

    fun onFlatPageSettled(flatPage: Int) {
        val flat = flatIndex ?: return
        if (flat.total == 0 || flatPage !in 0 until flat.total) return
        val addr = flat.flatToAddress(flatPage)
        _state.update { s ->
            s.copy(
                currentChapter = addr.chapterIndex,
                currentPage = addr.pageInChapter,
                currentPageCount = (s.chapters.getOrNull(addr.chapterIndex)?.pageCount ?: 1).coerceAtLeast(1),
                currentRatio = 0f,
                initialFlatPage = flatPage,
            )
        }
        val key = addr.chapterIndex.toString() + ":" + addr.pageInChapter
        if (_state.value.restoreReady && key != lastSavedPageKey) {
            lastSavedPageKey = key
            lastSavedStripKey = null
            viewModelScope.launch {
                runCatching { repo.saveComicProgress(bookId, addr.chapterIndex, addr.pageInChapter, 0f) }
            }
        }
    }

    fun onStripAnchor(chapter: Int, page: Int, ratio: Float) {
        if (chapter !in _state.value.chapters.indices) return
        val clampedRatio = ratio.coerceIn(0f, 1f)
        _state.update { s ->
            s.copy(
                currentChapter = chapter,
                currentPage = page,
                currentPageCount = (s.chapters.getOrNull(chapter)?.pageCount ?: 1).coerceAtLeast(1),
                currentRatio = clampedRatio,
            )
        }
        if (!_state.value.restoreReady) return
        // Persist on chapter/page change or >= 3% intra-page movement (settle-driven).
        val key = chapter.toString() + ":" + page + ":" + (clampedRatio * 20).toInt()
        if (key != lastSavedStripKey) {
            lastSavedStripKey = key
            lastSavedPageKey = null
            viewModelScope.launch {
                runCatching { repo.saveComicProgress(bookId, chapter, page, clampedRatio) }
            }
        }
    }

    fun jumpToChapter(delta: Int) {
        val target = (_state.value.currentChapter + delta).coerceIn(0, (_state.value.chapters.size - 1).coerceAtLeast(0))
        val firstPage = 0
        val newFlat = flatIndex?.addressToFlat(target, firstPage) ?: 0
        _state.update { s ->
            s.copy(
                initialFlatPage = newFlat,
                targetStripIndex = stripLayout?.itemIndexForPage(target, firstPage) ?: 0,
                targetStripRatio = 0f,
                currentChapter = target,
                currentPage = 0,
                currentRatio = 0f,
                // Bump nonce so active reader scrolls to the requested chapter start once.
                chapterJumpNonce = s.chapterJumpNonce + 1,
            )
        }
        viewModelScope.launch {
            ensureChapterLoaded(target)
            if (_state.value.restoreReady || _state.value.mode == ComicMode.STRIP) {
                runCatching { repo.saveComicProgress(bookId, target, 0, 0f) }
            }
        }
    }

    // ---------------- M2.3 书内导航：页书签（kernel bookmarks, PageOffset locator） ----------------

    fun loadBookmarks() {
        viewModelScope.launch {
            val list = runCatching { repo.listBookmarks(bookId) }
                .onFailure { Log.e("ComicReader", "loadBookmarks failed", it) }
                .getOrDefault(emptyList())
            Log.i("ComicReader", "bookmarks loaded n=" + list.size)
            _state.update { it.copy(bookmarks = list) }
        }
    }

    fun addPageBookmark() {
        val s = _state.value
        val label = "第 " + (s.currentPage + 1) + " 页"
        viewModelScope.launch {
            val bm = runCatching {
                repo.addComicBookmark(bookId, s.currentChapter, s.currentPage, s.currentRatio, label)
            }.getOrNull()
            if (bm != null) _state.update { it.copy(bookmarks = it.bookmarks + bm) }
        }
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch {
            runCatching { repo.deleteBookmark(id) }
            _state.update { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == id }) }
        }
    }

    /** Navigate to an exact page (bookmark pick): paged uses flat index, strip uses item index. */
    fun jumpToPage(chapter: Int, page: Int) {
        val s = _state.value
        val target = chapter.coerceIn(0, (s.chapters.size - 1).coerceAtLeast(0))
        val newFlat = flatIndex?.addressToFlat(target, page) ?: 0
        _state.update { it.copy(
            initialFlatPage = newFlat,
            targetStripIndex = stripLayout?.itemIndexForPage(target, page) ?: 0,
            targetStripRatio = 0f,
            currentChapter = target,
            currentPage = page,
            currentRatio = 0f,
            chapterJumpNonce = s.chapterJumpNonce + 1,
        ) }
        viewModelScope.launch {
            ensureChapterLoaded(target)
            if (_state.value.restoreReady || _state.value.mode == ComicMode.STRIP) {
                runCatching { repo.saveComicProgress(bookId, target, page, 0f) }
            }
        }
    }
    fun flushNow() {
        val s = _state.value
        if (s.chapters.isEmpty()) return
        repo.flushComicProgress(bookId, s.currentChapter, s.currentPage, s.currentRatio)
    }

    companion object {
        fun packPage(chapter: Int, page: Int): Long = (chapter.toLong() shl 32) or page.toLong()
    }

    class Factory(
        private val repo: LibraryRepository,
        private val bookId: String,
        private val initialModeOverride: ComicMode? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ComicReaderViewModel(repo, bookId, initialModeOverride) as T
        }
    }
}

/** Shared decode cache so leaving/re-entering comic pages reuses sampled bitmaps. */
object ComicImageLoaderHolder {
    val shared: ComicImageLoader by lazy { ComicImageLoader(64 * 1024 * 1024) }
}
