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

data class OnlineComicChapter(
    val id: String,
    val name: String,
)

data class OnlineComicUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val chapters: List<OnlineComicChapter> = emptyList(),
    val chapterIndex: Int = 0,
    val images: List<String> = emptyList(),
    val imagesLoading: Boolean = false,
    val title: String = "",
    val platformItemId: String = "",
    val showToc: Boolean = false,
)

/**
 * M2.4-e4 在线漫画阅读 VM（Legado 式按需取页）：detail 拉章节列表，
 * chapter_images 拉页图 URL（media.imgo.buzz 直拼），打开即 record_open。
 */
class OnlineComicReaderViewModel(
    private val repo: LibraryRepository,
    val platform: String,
    val platformItemId: String,
    val bookTitle: String,
    val coverUrl: String,
) : ViewModel() {
    private val _state = MutableStateFlow(OnlineComicUiState(platformItemId = platformItemId, title = bookTitle))
    val state: StateFlow<OnlineComicUiState> = _state.asStateFlow()

    fun load() {
        if (_state.value.chapters.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val d = repo.platformVerb("online.comic.detail",
                    org.json.JSONObject().put("item_id", platformItemId))
                val arr = d.optJSONArray("chapters")
                val chs = buildList {
                    for (i in 0 until (arr?.length() ?: 0)) {
                        val c = arr!!.optJSONObject(i) ?: continue
                        add(OnlineComicChapter(c.optString("id"), c.optString("name")))
                    }
                }
                val prog = runCatching {
                    repo.platformVerb("online.progress.get",
                        org.json.JSONObject().put("online_id", "$platform:$platformItemId"))
                }.getOrNull()
                val saved = prog?.optJSONObject("progress")?.optInt("chapter_index") ?: 0
                _state.update {
                    it.copy(loading = false, chapters = chs, chapterIndex = saved.coerceIn(0, (chs.size - 1).coerceAtLeast(0)))
                }
                repo.platformVerb("online.record_open", org.json.JSONObject()
                    .put("online_id", "$platform:$platformItemId")
                    .put("kind", "image")
                    .put("platform", platform)
                    .put("platform_item_id", platformItemId)
                    .put("title", bookTitle)
                    .put("cover_url", coverUrl))
                loadImages(chs.size.coerceAtLeast(1).let { saved.coerceIn(0, it - 1) })
            } catch (e: Exception) {
                Log.e("OnlineComic", "load failed", e)
                _state.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    fun loadImages(idx: Int) {
        val s = _state.value
        if (idx !in s.chapters.indices) return
        _state.update { it.copy(chapterIndex = idx, imagesLoading = true, images = emptyList()) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ch = s.chapters[idx]
                val r = repo.platformVerb("online.comic.images",
                    org.json.JSONObject().put("chapter_id", ch.id))
                val arr = r.optJSONArray("images")
                val urls = buildList { for (i in 0 until (arr?.length() ?: 0)) arr!!.optString(i)?.let { add(it) } }
                _state.update { it.copy(imagesLoading = false, images = urls) }
                repo.platformVerb("online.progress.save", org.json.JSONObject()
                    .put("online_id", "$platform:$platformItemId")
                    .put("chapter_index", idx)
                    .put("in_chapter", org.json.JSONObject().put("page", 0)))
            } catch (e: Exception) {
                Log.e("OnlineComic", "images failed", e)
                _state.update { it.copy(imagesLoading = false, error = e.message ?: "页图加载失败") }
            }
        }
    }

    fun nextChapter() { loadImages(_state.value.chapterIndex + 1) }
    fun prevChapter() { loadImages(_state.value.chapterIndex - 1) }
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
            OnlineComicReaderViewModel(repo, platform, itemId, title, cover) as T
    }
}