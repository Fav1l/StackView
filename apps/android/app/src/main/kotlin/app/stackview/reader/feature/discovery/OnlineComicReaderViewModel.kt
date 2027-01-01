package app.stackview.reader.feature.discovery

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.TimeoutException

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

    /**
     * JNI calls are blocking and cannot be interrupted from Kotlin. Run them in
     * an independent child so a dead source cannot hold the reader on a spinner
     * forever; the timed-out worker is abandoned and the UI gets a real error.
     */
    private suspend fun <T> bounded(timeoutMs: Long = 12_000, block: suspend () -> T): T {
        val job = viewModelScope.async(Dispatchers.IO) { block() }
        val value = withTimeoutOrNull(timeoutMs) { job.await() }
        if (value == null) {
            job.cancel()
            throw TimeoutException("网络请求超时，请检查网络后重试")
        }
        return value
    }

    fun load() {
        if (_state.value.chapters.isNotEmpty()) return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val d = bounded {
                    repo.platformVerb("online.comic.detail",
                        org.json.JSONObject().put("item_id", platformItemId))
                }
                val arr = d.optJSONArray("chapters")
                val chs = buildList {
                    for (i in 0 until (arr?.length() ?: 0)) {
                        val c = arr!!.optJSONObject(i) ?: continue
                        add(OnlineComicChapter(c.optString("id"), c.optString("name")))
                    }
                }
                if (chs.isEmpty()) {
                    _state.update {
                        it.copy(loading = false, error = "没有找到可读章节，可能是网络或源站暂时不可用")
                    }
                    return@launch
                }
                val prog = runCatching {
                    bounded(5_000) {
                        repo.platformVerb("online.progress.get",
                            org.json.JSONObject().put("online_id", "$platform:$platformItemId"))
                    }
                }.getOrNull()
                val saved = prog?.optJSONObject("progress")?.optInt("chapter_index") ?: 0
                val chapterIndex = saved.coerceIn(0, chs.lastIndex)
                _state.update {
                    it.copy(loading = false, chapters = chs, chapterIndex = chapterIndex, error = null)
                }
                // History is best-effort: a failed record_open must not hide a readable chapter.
                runCatching {
                    repo.platformVerb("online.record_open", org.json.JSONObject()
                        .put("online_id", "$platform:$platformItemId")
                        .put("kind", "image")
                        .put("platform", platform)
                        .put("platform_item_id", platformItemId)
                        .put("title", bookTitle)
                        .put("cover_url", coverUrl))
                }
                loadImages(chapterIndex)
            } catch (e: Exception) {
                Log.e("OnlineComic", "load failed", e)
                _state.update { it.copy(loading = false, error = e.message ?: "加载章节失败，请重试") }
            }
        }
    }

    fun loadImages(idx: Int) {
        val s = _state.value
        if (idx !in s.chapters.indices) return
        _state.update { it.copy(chapterIndex = idx, imagesLoading = true, images = emptyList(), error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ch = s.chapters[idx]
                val r = bounded {
                    repo.platformVerb("online.comic.images",
                        org.json.JSONObject().put("chapter_id", ch.id))
                }
                val arr = r.optJSONArray("images")
                val urls = buildList { for (i in 0 until (arr?.length() ?: 0)) arr!!.optString(i)?.let { add(it) } }
                _state.update { it.copy(imagesLoading = false, images = urls) }
                runCatching {
                    repo.platformVerb("online.progress.save", org.json.JSONObject()
                        .put("online_id", "$platform:$platformItemId")
                        .put("chapter_index", idx)
                        .put("in_chapter", org.json.JSONObject().put("page", 0)))
                }
            } catch (e: Exception) {
                Log.e("OnlineComic", "images failed", e)
                _state.update { it.copy(imagesLoading = false, error = e.message ?: "本话图片加载失败，请重试") }
            }
        }
    }

    fun retry() {
        val s = _state.value
        if (s.chapters.isEmpty()) load() else loadImages(s.chapterIndex)
    }

    fun nextChapter() {
        val next = _state.value.chapterIndex + 1
        if (next in _state.value.chapters.indices) loadImages(next)
    }

    fun prevChapter() {
        val prev = _state.value.chapterIndex - 1
        if (prev in _state.value.chapters.indices) loadImages(prev)
    }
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
