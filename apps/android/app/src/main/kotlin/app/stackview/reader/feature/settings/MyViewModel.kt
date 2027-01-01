package app.stackview.reader.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class HistoryEntry(
    val onlineId: String,
    val kind: String,
    val platform: String,
    val title: String,
    val coverUrl: String,
    val chapterIndex: Int,
    val visitedAtMs: Long,
)

data class MyUiState(
    val loading: Boolean = true,
    val schemaLine: String = "",
    val novelCount: Int = 0,
    val comicCount: Int = 0,
    val history: List<HistoryEntry> = emptyList(),
    val historyFilter: String = "all",
    val historyLoading: Boolean = false,
    val cacheMessage: String? = null,
    val clearing: Boolean = false,
    val notice: String? = null,
)

/** Local reading archive. All inputs are real DB/core values; no fake identity or counters. */
class MyViewModel(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(MyUiState())
    val state: StateFlow<MyUiState> = _state.asStateFlow()
    private var historyJob: Job? = null

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val health = runCatching { repo.coreHealth() }.getOrNull()
            val counts = health?.optJSONObject("counts")
            _state.update {
                it.copy(
                    loading = false,
                    schemaLine = if (health == null) "内核状态暂不可用" else "本地库 schema v${health.optInt("schema_version", -1)} · 已就绪",
                    novelCount = counts?.optInt("text_books", 0) ?: it.novelCount,
                    comicCount = counts?.optInt("image_books", 0) ?: it.comicCount,
                )
            }
            loadHistory(_state.value.historyFilter)
        }
    }

    fun setHistoryFilter(filter: String) {
        if (filter == _state.value.historyFilter) return
        _state.update { it.copy(historyFilter = filter) }
        loadHistory(filter)
    }

    private fun loadHistory(filter: String) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            _state.update { it.copy(historyLoading = true) }
            val o = runCatching {
                repo.platformVerb("history.list", JSONObject().put("kind", filter).put("limit", 50))
            }.getOrNull()
            val arr = o?.optJSONArray("items")
            val list = buildList {
                for (i in 0 until (arr?.length() ?: 0)) {
                    val d = arr!!.optJSONObject(i) ?: continue
                    add(
                        HistoryEntry(
                            onlineId = d.optString("online_id"),
                            kind = d.optString("kind"),
                            platform = d.optString("platform"),
                            title = d.optString("title"),
                            coverUrl = d.optString("cover_url"),
                            chapterIndex = d.optInt("chapter_index", 0),
                            visitedAtMs = d.optLong("visited_at_ms", 0),
                        ),
                    )
                }
            }
            if (_state.value.historyFilter == filter) {
                _state.update { it.copy(history = list, historyLoading = false) }
            }
        }
    }

    fun clearCache() {
        if (_state.value.clearing) return
        _state.update { it.copy(clearing = true, notice = null) }
        viewModelScope.launch {
            val result = runCatching { repo.clearCacheOnly() }.getOrNull()
            _state.update {
                it.copy(
                    clearing = false,
                    cacheMessage = if (result != null) "已清理 ${result.first} 条页清单 · ${result.second} 条图片索引" else "清理失败，请稍后重试",
                    notice = if (result == null) "清理缓存失败" else null,
                )
            }
        }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MyViewModel(repo) as T
    }
}
