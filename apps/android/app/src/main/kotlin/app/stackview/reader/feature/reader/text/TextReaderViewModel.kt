package app.stackview.reader.feature.reader.text

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.core.model.ChapterSummary
import app.stackview.reader.core.model.ProgressLocator
import app.stackview.reader.data.BookmarkItem
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.feature.reader.common.BookStyle
import app.stackview.reader.feature.reader.common.EyeCareSettings
import app.stackview.reader.feature.reader.common.bookStyleFromJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HighlightItem(
    val id: String,
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val quote: String,
    val kind: String,
    val thought: String,
)

data class SearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val snippet: String,
    val offset: Int,
)

data class TextReaderUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val bookId: String = "",
    val title: String = "",
    val chapters: List<ChapterSummary> = emptyList(),
    val chapterIndex: Int = 0,
    /** Single source of truth position: Unicode char offset in stored content_text. */
    val anchorCharOffset: Int = 0,
    val style: BookStyle = BookStyle(),
    val bodies: Map<Int, String> = emptyMap(),
    val eyeCare: EyeCareSettings = EyeCareSettings(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    /** 在线章节正文加载中（显示加载动画，而不是空白章末）。 */
    val chapterLoading: Boolean = false,
    /** 在线章节加载失败（显示重试；null = 无错）。 */
    val chapterError: String? = null,
    /** 全文搜索（已缓存章节）：状态与结果。 */
    val searching: Boolean = false,
    val searchDone: Boolean = false,
    val searchResults: List<SearchHit> = emptyList(),
    /** 划线/想法（highlight）列表。 */
    val highlights: List<HighlightItem> = emptyList(),
)

/** @param onlineItemId 非空 = 在线阅读（就爱文学书源按需取章）；空 = 本地导入书。两者同用这一个阅读器。 */
class TextReaderViewModel(
    private val repo: LibraryRepository,
    val bookId: String,
    val onlineItemId: String? = null,
    val onlineTitle: String? = null,
    val onlineCover: String? = null,
) : ViewModel() {
    /** 在线章节目录（与 chapters 同序）：url_path 列表，正文按需取。 */
    private var onlinePaths: List<String> = emptyList()
    private val _state = MutableStateFlow(TextReaderUiState(bookId = bookId))
    val state: StateFlow<TextReaderUiState> = _state.asStateFlow()

    private var loadStarted = false
    private var styleSaveJob: Job? = null
    private var eyeCareSaveJob: Job? = null
    private val prefetchJobs = mutableMapOf<Int, Job>()

    companion object {
        private const val STYLE_KEY = "text_reader_style_v2"
        private const val EYE_CARE_KEY = "eye_care_settings_v1"
    }

    fun load() {
        if (loadStarted) return
        loadStarted = true
        if (onlineItemId != null) { loadOnline(); return }
        viewModelScope.launch {
            runCatching {
                val book = repo.getBook(bookId) ?: throw IllegalStateException("书籍不在书架中（可能已被移除）")
                val chapters = repo.listChapters(bookId)
                if (chapters.isEmpty()) throw IllegalStateException("本书没有可读章节")
                // M2.3: book-level override wins; global default is the fallback.
                val style = bookStyleFromJson(
                    repo.getBookStyleJson(bookId) ?: repo.getSettingString(STYLE_KEY),
                )
                val ecRaw = repo.getSettingString(EYE_CARE_KEY)
                val eyeCare = if (ecRaw != null) parseEyeCare(ecRaw) else EyeCareSettings()

                val progress = repo.getProgress(bookId)
                val (initCh, initOffset) = when (val loc = progress?.locator) {
                    is ProgressLocator.CharOffset -> Pair(
                        progress.chapterIndex.coerceIn(0, chapters.lastIndex),
                        loc.offset.coerceIn(0, chapters.getOrNull(progress.chapterIndex)?.charCount?.toInt() ?: loc.offset),
                    )
                    else -> Pair(0, 0)
                }
                val bodies = fetchBodies(listOf(initCh - 1, initCh, initCh + 1).filter { it in chapters.indices })
                _state.value = TextReaderUiState(
                    loading = false,
                    bookId = bookId,
                    title = book.title,
                    chapters = chapters,
                    chapterIndex = initCh,
                    anchorCharOffset = initOffset,
                    style = style,
                    bodies = bodies,
                    eyeCare = eyeCare,
                    bookmarks = repo.listBookmarks(bookId),
                )
                Log.i("TextReader", "restored ch=" + initCh + " charOffset=" + initOffset + " fontSp=" + style.fontSize + " pageMode=" + style.pageMode)
                loadHighlights()
            }.onFailure { e ->
                Log.e("TextReader", "load failed: " + e.message, e)
                _state.update { it.copy(loading = false, error = e.message ?: "打开书籍失败") }
            }
        }
    }

    private suspend fun fetchBodies(indices: List<Int>): Map<Int, String> = coroutineScope {
        val deferred: List<Pair<Int, Deferred<String>>> = indices.distinct().map { idx ->
            idx to async(Dispatchers.IO) {
                runCatching { repo.getChapter(bookId, idx, includeText = true)?.text.orEmpty() }.getOrDefault("")
            }
        }
        deferred.associate { (idx, d) -> idx to d.await() }
    }

    private fun prefetchAround(center: Int) {
        val chapters = _state.value.chapters
        for (idx in listOf(center - 1, center, center + 1)) {
            if (idx !in chapters.indices) continue
            if (_state.value.bodies.containsKey(idx) || prefetchJobs.containsKey(idx)) continue
            prefetchJobs[idx] = viewModelScope.launch {
                val text = chapterText(idx)
                _state.update { it.copy(bodies = (_state.value.bodies + (idx to text)).filterKeys { kotlin.math.abs(it - center) <= 3 }) }
                prefetchJobs.remove(idx)
            }
        }
    }

    suspend fun getBodyForPageCount(index: Int): String {
        return chapterText(index)
    }

    fun setPageAnchor(charOffset: Int) {
        val s = _state.value
        if (s.loading || charOffset == s.anchorCharOffset) return
        _state.update { it.copy(anchorCharOffset = charOffset) }
        viewModelScope.launch { persistProgress(s.chapterIndex, charOffset) }
    }

    /** Called after an animated cross-chapter turn finishes (PTQ or NonPTQ). */
    fun crossChapterFromTurn(target: Int, fraction: Float?) {
        val s = _state.value
        if (target !in s.chapters.indices || target == s.chapterIndex) return
        val toEnd = fraction != null && fraction >= 0.99f
        val offset = if (toEnd) (s.chapters[target].charCount - 1).coerceAtLeast(0).toInt() else 0
        _state.update { it.copy(chapterIndex = target, anchorCharOffset = offset) }
        viewModelScope.launch {
            if (!_state.value.bodies.containsKey(target)) {
                if (onlineItemId != null) _state.update { it.copy(chapterLoading = true, chapterError = null) }
                val text = chapterText(target)
                _state.update {
                    it.copy(
                        bodies = it.bodies + (target to text),
                        chapterLoading = false,
                        chapterError = if (onlineItemId != null && text.isBlank()) "本章加载失败，点此重试" else null,
                    )
                }
            }
            persistProgress(target, offset)
            prefetchAround(target)
        }
    }

    /** Direct navigation (menu prev/next, TOC pick, bookmark, overall slider). */
    fun navigateTo(chapterIndex: Int, charOffset: Int? = null, fraction: Float? = null, toEnd: Boolean = false) {
        val s = _state.value
        if (chapterIndex !in s.chapters.indices) return
        val ch = s.chapters[chapterIndex]
        val maxOffset = ch.charCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val offset = when {
            charOffset != null -> charOffset.coerceIn(0, maxOffset)
            fraction != null -> (fraction.coerceIn(0f, 1f) * maxOffset).toInt()
            toEnd -> (maxOffset - 1).coerceAtLeast(0)
            else -> 0
        }
        _state.update { it.copy(chapterIndex = chapterIndex, anchorCharOffset = offset, bodies = s.bodies.filterKeys { kotlin.math.abs(it - chapterIndex) <= 3 }) }
        viewModelScope.launch {
            if (!_state.value.bodies.containsKey(chapterIndex)) {
                if (onlineItemId != null) _state.update { it.copy(chapterLoading = true, chapterError = null) }
                val text = chapterText(chapterIndex)
                _state.update {
                    it.copy(
                        bodies = it.bodies + (chapterIndex to text),
                        chapterLoading = false,
                        chapterError = if (onlineItemId != null && text.isBlank()) "本章加载失败，点此重试" else null,
                    )
                }
            }
            persistProgress(chapterIndex, offset)
            prefetchAround(chapterIndex)
        }
    }

    fun jumpOverall(value: Float) {
        val count = _state.value.chapters.size
        if (count == 0) return
        val position = value.coerceIn(0f, 0.9999f) * count
        val target = position.toInt().coerceIn(0, count - 1)
        navigateTo(target, fraction = position - target)
    }

    fun updateStyle(style: BookStyle) {
        _state.update { it.copy(style = style) }
        styleSaveJob?.cancel()
        styleSaveJob = viewModelScope.launch {
            delay(200)
            // M2.3: style changes while reading update BOTH the global default and
            // this book's override row (reopening restores exactly what was tuned).
            runCatching { repo.setSettingString(STYLE_KEY, style.toJsonString()) }
            if (onlineItemId == null) runCatching { repo.saveBookStyleJson(bookId, style.toJsonString()) }
        }
    }

    fun updateEyeCare(ec: EyeCareSettings) {
        _state.update { it.copy(eyeCare = ec) }
        eyeCareSaveJob?.cancel()
        eyeCareSaveJob = viewModelScope.launch {
            delay(150)
            runCatching { repo.setSettingString(EYE_CARE_KEY, serializeEyeCare(ec)) }
        }
    }

    fun addBookmark(charOffset: Int, label: String, chapterIdx: Int = _state.value.chapterIndex) {
        viewModelScope.launch {
            if (onlineItemId != null) {
                // 在线书签（v4 online_bookmarks 表，不依赖本地 books 行）——修此前直接 return 的 bug
                val o = runCatching {
                    repo.platformVerb("online.bookmark.add", org.json.JSONObject()
                        .put("online_id", "jiuai:" + onlineItemId)
                        .put("chapter_index", chapterIdx)
                        .put("char_offset", charOffset)
                        .put("label", label))
                }.getOrNull()
                val b = o?.optJSONObject("bookmark") ?: return@launch
                _state.update {
                    it.copy(bookmarks = listOf(BookmarkItem(b.optString("id"), chapterIdx, ProgressLocator.CharOffset(charOffset), label, System.currentTimeMillis())) + it.bookmarks)
                }
            } else {
                runCatching { repo.addBookmark(bookId, chapterIdx, ProgressLocator.CharOffset(charOffset), label) }
                    .onSuccess { bm ->
                        _state.update { it.copy(bookmarks = listOf(bm) + _state.value.bookmarks) }
                    }
            }
        }
    }

    fun removeBookmark(id: String) {
        viewModelScope.launch {
            if (onlineItemId != null) {
                runCatching { repo.platformVerb("online.bookmark.delete", org.json.JSONObject().put("id", id)) }
            } else {
                runCatching { repo.deleteBookmark(id) }
            }
            _state.update { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == id }) }
        }
    }

    fun refreshBookmarks() {
        viewModelScope.launch {
            if (onlineItemId != null) {
                val o = runCatching {
                    repo.platformVerb("online.bookmark.list", org.json.JSONObject().put("online_id", "jiuai:" + onlineItemId))
                }.getOrNull()
                val arr = o?.optJSONArray("bookmarks") ?: return@launch
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val b = arr.optJSONObject(i) ?: continue
                        add(BookmarkItem(
                            id = b.optString("id"),
                            chapterIndex = b.optInt("chapter_index"),
                            locator = ProgressLocator.CharOffset(b.optInt("char_offset")),
                            label = b.optString("label"),
                            createdAtMs = b.optLong("created_at_ms"),
                        ))
                    }
                }
                _state.update { it.copy(bookmarks = list) }
            } else {
                val list = repo.listBookmarks(bookId)
                _state.update { it.copy(bookmarks = list) }
            }
        }
    }

    fun flushNow() {
        val s = _state.value
        if (s.chapters.isEmpty()) return
        if (onlineItemId == null) repo.flushTextProgress(bookId, s.chapterIndex, s.anchorCharOffset)
        repo.flushSetting(STYLE_KEY, s.style.toJsonString())
        repo.flushSetting(EYE_CARE_KEY, serializeEyeCare(s.eyeCare))
    }

    // ---------------- 在线阅读（书源）：同一阅读器，只是正文来源改为书源按需逐章取 ----------------

    private fun loadOnline() {
        viewModelScope.launch {
            try {
                val itemId = onlineItemId!!
                val toc = repo.platformVerb("online.novel.toc", org.json.JSONObject().put("item_id", itemId))
                val arr = toc.optJSONArray("chapters") ?: throw IllegalStateException("目录为空")
                val paths = buildList {
                    for (i in 0 until arr.length()) { val c = arr.optJSONObject(i) ?: continue; add(c.optString("url_path")) }
                }
                val chapters = buildList {
                    for (i in 0 until arr.length()) {
                        val c = arr.optJSONObject(i) ?: continue
                        add(ChapterSummary(index = i, title = c.optString("title"), charCount = 0L, pageCount = 0))
                    }
                }
                if (chapters.isEmpty()) throw IllegalStateException("目录为空")
                onlinePaths = paths
                val onlineId = "jiuai:" + itemId
                val prog = runCatching { repo.platformVerb("online.progress.get", org.json.JSONObject().put("online_id", onlineId)) }.getOrNull()
                val saved = prog?.optJSONObject("progress")?.optInt("chapter_index") ?: 0
                val initCh = saved.coerceIn(0, chapters.lastIndex)
                val style = bookStyleFromJson(repo.getSettingString(STYLE_KEY))
                val ecRaw = repo.getSettingString(EYE_CARE_KEY)
                val eyeCare = if (ecRaw != null) parseEyeCare(ecRaw) else EyeCareSettings()
                val bodies = fetchOnlineBodies(listOf(initCh))
                _state.value = TextReaderUiState(
                    loading = false, bookId = bookId, title = onlineTitle ?: "",
                    chapters = chapters, chapterIndex = initCh, anchorCharOffset = 0,
                    style = style, bodies = bodies, eyeCare = eyeCare, bookmarks = emptyList(),
                    chapterError = if (bodies[initCh].isNullOrBlank()) "本章加载失败，点此重试" else null,
                )
                runCatching {
                    repo.platformVerb("online.record_open", org.json.JSONObject()
                        .put("online_id", onlineId).put("kind", "text").put("platform", "jiuai")
                        .put("platform_item_id", itemId).put("title", onlineTitle ?: "").put("cover_url", onlineCover ?: ""))
                }
                Log.i("TextReader", "online restored ch=" + initCh + " chapters=" + chapters.size)
                loadHighlights()
                refreshBookmarks()
            } catch (e: Exception) {
                Log.e("TextReader", "online load failed: " + e.message, e)
                _state.update { it.copy(loading = false, error = e.message ?: "打开在线书籍失败") }
            }
        }
    }

    /**
     * 全文搜索。两条独立通路，此前本地书走错路导致「永远没有命中」：
     * - 本地导入书：`library.search` 直接检索 chapters.content_text（导入即落库）；
     * - 在线阅读：`online.search_cached` 只扫 cache/chapters 的已抓章节，再按 url_path 映射回章索引。
     */
    fun searchCached(q: String) {
        val query = q.trim()
        if (query.isEmpty()) return
        _state.update { it.copy(searching = true, searchDone = false, searchResults = emptyList()) }
        viewModelScope.launch {
            val hits = if (onlineItemId == null) searchLocal(query) else searchOnline(query)
            _state.update { it.copy(searching = false, searchDone = true, searchResults = hits) }
        }
    }

    /** 本地书搜索：Rust 侧 library.search 返回 { chapter_index, title, snippet, offset }。 */
    private suspend fun searchLocal(query: String): List<SearchHit> {
        val o = runCatching {
            repo.platformVerb("library.search", org.json.JSONObject()
                .put("book_id", bookId).put("q", query).put("limit", 50))
        }.getOrNull() ?: return emptyList()
        val arr = o.optJSONArray("items") ?: return emptyList()
        val chapters = _state.value.chapters
        return buildList {
            for (i in 0 until arr.length()) {
                val h = arr.optJSONObject(i) ?: continue
                val idx = h.optInt("chapter_index", -1)
                if (idx < 0) continue
                add(
                    SearchHit(
                        chapterIndex = idx,
                        chapterTitle = h.optString("title")
                            .ifBlank { chapters.getOrNull(idx)?.title.orEmpty() },
                        snippet = h.optString("snippet"),
                        offset = h.optInt("offset", 0),
                    ),
                )
            }
        }
    }

    /** 在线阅读搜索：只覆盖已抓取过的章节。 */
    private suspend fun searchOnline(query: String): List<SearchHit> {
        val o = runCatching {
            repo.platformVerb("online.search_cached", org.json.JSONObject().put("q", query).put("limit", 50))
        }.getOrNull() ?: return emptyList()
        val arr = o.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val h = arr.optJSONObject(i) ?: continue
                val idx = onlinePaths.indexOf(h.optString("path"))
                if (idx >= 0) add(SearchHit(idx, _state.value.chapters.getOrNull(idx)?.title ?: "", h.optString("snippet"), h.optInt("offset", 0)))
            }
        }
    }

    /** 载入本书划线/想法（highlight.list）。 */
    fun loadHighlights() {
        val key = if (onlineItemId != null) "jiuai:" + onlineItemId else bookId
        viewModelScope.launch {
            val o = runCatching { repo.platformVerb("highlight.list", org.json.JSONObject().put("book_key", key)) }.getOrNull()
            val arr = o?.optJSONArray("items") ?: return@launch
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val h = arr.optJSONObject(i) ?: continue
                    add(HighlightItem(h.optString("id"), h.optInt("chapter_index"), h.optInt("char_start"), h.optInt("char_end"), h.optString("quote"), h.optString("kind"), h.optString("thought")))
                }
            }
            _state.update { it.copy(highlights = list) }
        }
    }

    /** 保存划线（kind=underline）或想法（kind=thought）。 */
    fun addHighlight(charStart: Int, charEnd: Int, quote: String, kind: String, thought: String = "") {
        val key = if (onlineItemId != null) "jiuai:" + onlineItemId else bookId
        viewModelScope.launch {
            runCatching {
                repo.platformVerb("highlight.save", org.json.JSONObject()
                    .put("book_key", key).put("chapter_index", _state.value.chapterIndex)
                    .put("char_start", charStart).put("char_end", charEnd)
                    .put("quote", quote).put("kind", kind).put("thought", thought))
            }
            loadHighlights()
        }
    }

    fun clearSearch() {
        _state.update { it.copy(searching = false, searchDone = false, searchResults = emptyList()) }
    }

    /** 重试当前在线章节（清错 → 取正文 → 成功清错 / 仍空保留错误）。 */
    fun retryChapter() {
        val s = _state.value
        val idx = s.chapterIndex
        viewModelScope.launch {
            _state.update { it.copy(chapterError = null, chapterLoading = true) }
            val text = chapterText(idx)
            _state.update {
                it.copy(
                    chapterLoading = false,
                    bodies = it.bodies + (idx to text),
                    chapterError = if (text.isBlank()) "本章加载失败，点此重试" else null,
                )
            }
        }
    }

    private suspend fun chapterText(idx: Int): String {
        if (onlineItemId == null) return runCatching { repo.getChapter(bookId, idx, includeText = true)?.text.orEmpty() }.getOrDefault("")
        return runCatching {
            repo.platformVerb("platform.jiuai.content", org.json.JSONObject().put("chapter_path", onlinePaths.getOrNull(idx) ?: "")).optString("content")
        }.getOrDefault("")
    }

    private suspend fun fetchOnlineBodies(indices: List<Int>): Map<Int, String> = coroutineScope {
        val deferred: List<Pair<Int, Deferred<String>>> = indices.distinct().map { idx ->
            idx to async(Dispatchers.IO) { chapterText(idx) }
        }
        deferred.associate { (idx, d) -> idx to d.await() }
    }

    private suspend fun persistProgress(chapter: Int, offset: Int) {
        if (onlineItemId == null) {
            runCatching { repo.saveTextProgress(bookId, chapter, offset) }
            return
        }
        runCatching {
            repo.platformVerb("online.progress.save", org.json.JSONObject()
                .put("online_id", "jiuai:" + onlineItemId)
                .put("chapter_index", chapter)
                .put("in_chapter", org.json.JSONObject().put("char_offset", offset)))
        }
    }

    private fun serializeEyeCare(ec: EyeCareSettings): String =
        org.json.JSONObject()
            .put("enabled", ec.enabled)
            .put("temperatureK", ec.temperatureK)
            .put("blueFilterPct", ec.blueFilterPct)
            .put("backlightDimPct", ec.backlightDimPct)
            .toString()

    private fun parseEyeCare(raw: String): EyeCareSettings = runCatching {
        val o = org.json.JSONObject(raw)
        EyeCareSettings(
            enabled = o.optBoolean("enabled", false),
            temperatureK = o.optInt("temperatureK", 1500).coerceIn(1000, 6000),
            blueFilterPct = o.optInt("blueFilterPct", 25).coerceIn(0, 80),
            backlightDimPct = o.optInt("backlightDimPct", 5).coerceIn(0, 40),
        )
    }.getOrDefault(EyeCareSettings())

    class Factory(
        private val repo: LibraryRepository,
        private val bookId: String,
        private val onlineItemId: String? = null,
        private val onlineTitle: String? = null,
        private val onlineCover: String? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            TextReaderViewModel(repo, bookId, onlineItemId, onlineTitle, onlineCover) as T
    }
}
