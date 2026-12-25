package app.stackview.reader.feature.discovery

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject

data class OnlineChapter(
    val urlPath: String,
    val title: String,
)

data class OnlineNovelUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val chapters: List<OnlineChapter> = emptyList(),
    val chapterIndex: Int = 0,
    val content: String = "",
    val contentLoading: Boolean = false,
    val title: String = "",
    val bookId: String = "",
    val showToc: Boolean = false,
)

/**
 * M2.4-e3 在线小说阅读 VM（Legado 式按需取章）：目录一次拉，正文按需逐章取，
 * 打开即 record_open（历史），翻章防抖保存 online.progress。
 */
class OnlineNovelReaderViewModel(
    private val repo: LibraryRepository,
    val platform: String,
    val platformItemId: String,
    val bookTitle: String,
    val coverUrl: String,
) : ViewModel() {
    private val _state = MutableStateFlow(OnlineNovelUiState(bookId = platformItemId, title = bookTitle))
    val state: StateFlow<OnlineNovelUiState> = _state.asStateFlow()

    fun load() {
        if (_state.value.chapters.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val d = repo.platformVerb("online.novel.toc",
                    org.json.JSONObject().put("item_id", platformItemId))
                val arr = d.optJSONArray("chapters")
                val chs = buildList {
                    for (i in 0 until (arr?.length() ?: 0)) {
                        val c = arr!!.optJSONObject(i) ?: continue
                        add(OnlineChapter(c.optString("url_path"), c.optString("title")))
                    }
                }
                // 进度恢复
                val prog = runCatching {
                    repo.platformVerb("online.progress.get",
                        org.json.JSONObject().put("online_id", "$platform:$platformItemId"))
                }.getOrNull()
                val saved = prog?.optJSONObject("progress")?.optInt("chapter_index") ?: 0
                _state.update {
                    it.copy(loading = false, chapters = chs, chapterIndex = saved.coerceIn(0, (chs.size - 1).coerceAtLeast(0)))
                }
                // 打开即 record_open
                repo.platformVerb("online.record_open", org.json.JSONObject()
                    .put("online_id", "$platform:$platformItemId")
                    .put("kind", "text")
                    .put("platform", platform)
                    .put("platform_item_id", platformItemId)
                    .put("title", bookTitle)
                    .put("cover_url", coverUrl))
                // 加载当前章
                loadChapter(saved.coerceIn(0, (chs.size - 1).coerceAtLeast(0)))
            } catch (e: Exception) {
                Log.e("OnlineNovel", "load failed", e)
                _state.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    fun loadChapter(idx: Int) {
        val s = _state.value
        if (idx !in s.chapters.indices) return
        _state.update { it.copy(chapterIndex = idx, contentLoading = true, content = "") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ch = s.chapters[idx]
                val r = repo.platformVerb("platform.jiuai.content",
                    org.json.JSONObject().put("chapter_path", ch.urlPath))
                val text = r.optString("content")
                _state.update { it.copy(contentLoading = false, content = text) }
                // 进度保存
                repo.platformVerb("online.progress.save", org.json.JSONObject()
                    .put("online_id", "$platform:$platformItemId")
                    .put("chapter_index", idx)
                    .put("in_chapter", org.json.JSONObject().put("scroll", 0)))
            } catch (e: Exception) {
                Log.e("OnlineNovel", "chapter failed", e)
                _state.update { it.copy(contentLoading = false, error = e.message ?: "章节加载失败") }
            }
        }
    }

    fun nextChapter() { loadChapter(_state.value.chapterIndex + 1) }
    fun prevChapter() { loadChapter(_state.value.chapterIndex - 1) }
    fun toggleToc() { _state.update { it.copy(showToc = !it.showToc) } }
    fun hideToc() { _state.update { it.copy(showToc = false) } }

    class Factory(
        private val repo: LibraryRepository,
        private val platform: String,
        private val itemId: String,
        private val title: String,
        private val cover: String,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            OnlineNovelReaderViewModel(repo, platform, itemId, title, cover) as T
    }
}