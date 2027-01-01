package app.stackview.reader.feature.discovery

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 小说首页数据（wap.92xs.info 频道页 /boy/ /girl/，2026-12-25 用户指认布局）：
 * 男生/女生切换 + 猜你喜欢 + 热门分类（tabs）+ 火热连载。独立加载，与漫画首页互不影响。
 */
data class NovelHomeUiState(
    val loading: Boolean = false,
    val error: String? = null,
    /** 当前频道：boy（男生）/ girl（女生）。 */
    val channel: String = "boy",
    val channelLoading: Boolean = false,
    /** 小爱猜你喜欢（8 本）。 */
    val guess: List<DiscoveryItem> = emptyList(),
    /** 热门分类 tabs（男: 玄幻/仙侠/科幻/历史；女: 都市/言情/游戏/灵异）。 */
    val hotTabs: List<String> = emptyList(),
    /** 热门分类当前 tab 内容（top-list）。 */
    val hotItems: List<DiscoveryItem> = emptyList(),
    /** 火热连载。 */
    val serialItems: List<DiscoveryItem> = emptyList(),
    /** 频道导航五按钮（名称 + 图标 URL）：分类/排行榜/男生/女生/完本（子页面占位）。 */
    val nav: List<Pair<String, String>> = emptyList(),
    val stale: Boolean = false,
    val cachedAtMs: Long? = null,
)

class NovelHomeViewModel(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(NovelHomeUiState())
    val state: StateFlow<NovelHomeUiState> = _state.asStateFlow()

    init {
        load(forceRefresh = false)
    }

    fun load(forceRefresh: Boolean) {
        loadChannel(_state.value.channel, forceRefresh, initial = true)
    }

    /** 切换男生/女生频道。 */
    fun setChannel(channel: String) {
        if (channel == _state.value.channel) return
        _state.update {
            it.copy(
                channel = channel,
                channelLoading = true,
                error = null,
                guess = emptyList(),
                hotTabs = emptyList(),
                hotItems = emptyList(),
                serialItems = emptyList(),
            )
        }
        loadChannel(channel, forceRefresh = false, initial = false)
    }

    private fun loadChannel(channel: String, forceRefresh: Boolean, initial: Boolean) {
        if (initial) _state.update { it.copy(loading = true) } else _state.update { it.copy(channelLoading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val o = runCatching {
                repo.platformVerb("platform.jiuai.channel", JSONObject().put("channel", channel).put("refresh", forceRefresh))
            }.onFailure { Log.e("NovelHome", "jiuai.channel failed", it) }.getOrNull()
            if (o == null) {
                _state.update {
                    it.copy(loading = false, channelLoading = false, error = "频道拉取失败，点刷新重试")
                }
                return@launch
            }
            fun parseArr(key: String): List<DiscoveryItem> {
                val arr = o.optJSONArray(key) ?: return emptyList()
                return buildList {
                    for (i in 0 until arr.length()) {
                        val it2 = arr.optJSONObject(i) ?: continue
                        add(DiscoveryItem(
                            itemId = it2.optString("id"),
                            title = it2.optString("title"),
                            coverUrl = it2.optString("cover_url"),
                            badge = it2.optString("badge"),
                            updatedText = it2.optString("updated_text"),
                            extra = it2.optString("extra"),
                        ))
                    }
                }
            }
            val nav = o.optJSONArray("nav")?.let { arr ->
                buildList {
                    for (i in 0 until arr.length()) {
                        val pair = arr.optJSONArray(i) ?: continue
                        if (pair.length() >= 2) add(pair.optString(0) to pair.optString(1))
                    }
                }
            } ?: emptyList()
            val tabs = o.optJSONArray("hot_tabs")?.let { arr ->
                buildList { for (i in 0 until arr.length()) { val t = arr.optString(i); if (t.isNotBlank()) add(t) } }
            } ?: emptyList()
            _state.update { cur ->
                if (cur.channel != channel) return@update cur // 过期响应不覆盖
                cur.copy(
                    loading = false,
                    channelLoading = false,
                    error = null,
                    guess = parseArr("guess"),
                    hotTabs = tabs,
                    hotItems = parseArr("hot_items"),
                    serialItems = parseArr("serial_items"),
                    nav = nav,
                    stale = o.optBoolean("stale", false),
                    cachedAtMs = o.optLong("cached_at_ms", 0L).takeIf { at -> at > 0L },
                )
            }
        }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            NovelHomeViewModel(repo) as T
    }
}
