package app.stackview.reader.feature.discovery

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import org.json.JSONObject

/** 漫画首页数据（栗子）：三大排行 + 分类 tags + banner。独立加载，与小说首页互不影响。 */
data class ComicHomeUiState(
    val loading: Boolean = false,
    val error: String? = null,
    /** 三大排行（日漫排行/国漫排行/韩漫排行），去除热播/精选三区（用户指令：与排行重复且不全）。 */
    val rankSections: List<DiscoverySection> = emptyList(),
    /** 栗子 banner（home_swiper_list）。 */
    val swipers: List<DiscoveryItem> = emptyList(),
    /** 首页分类 tags（冒险/恋爱/校园/古风/爆笑/科幻/热血）。 */
    val tags: List<String> = emptyList(),
    /** 分类浏览态（tag 名 + 搜索结果）。 */
    val activeTag: String? = null,
    val tagItems: List<DiscoveryItem> = emptyList(),
    val tagLoading: Boolean = false,
    val stale: Boolean = false,
    val cachedAtMs: Long? = null,
)

class ComicHomeViewModel(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(ComicHomeUiState())
    val state: StateFlow<ComicHomeUiState> = _state.asStateFlow()

    init {
        android.util.Log.i("HomeMode", "ComicHomeViewModel created")
        load(forceRefresh = false)
    }

    fun load(forceRefresh: Boolean) {
        if (_state.value.loading && !forceRefresh) return
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                supervisorScope {
                    val rankJob = async(Dispatchers.IO) {
                        runCatching { repo.platformVerb("platform.lizi.rank", JSONObject().put("refresh", forceRefresh)) }
                            .onFailure { Log.e("ComicHome", "lizi.rank failed", it) }
                            .getOrNull()
                    }
                    val homeJob = async(Dispatchers.IO) {
                        runCatching { repo.platformVerb("platform.lizi.home", JSONObject().put("refresh", forceRefresh)) }
                            .onFailure { Log.e("ComicHome", "lizi.home failed", it) }
                            .getOrNull()
                    }
                    val (rank, home) = awaitAll(rankJob, homeJob).let { it[0] to it[1] }
                    _state.update { cur ->
                        val sections = parseSections(rank, isRankUi = true)
                        val swipers = parseSwipers(home)
                        val tags = parseTags(home)
                        cur.copy(
                            loading = false,
                            rankSections = if (sections.isEmpty()) cur.rankSections else sections,
                            swipers = if (swipers.isEmpty()) cur.swipers else swipers,
                            tags = if (tags.isEmpty()) cur.tags else tags,
                            stale = (rank?.optBoolean("stale", false) ?: false) || (home?.optBoolean("stale", false) ?: false),
                            cachedAtMs = listOfNotNull(
                                rank?.optLong("cached_at_ms", 0L)?.takeIf { it > 0L },
                                home?.optLong("cached_at_ms", 0L)?.takeIf { it > 0L },
                            ).maxOrNull() ?: cur.cachedAtMs,
                            error = if (sections.isEmpty() && tags.isEmpty()) "漫画首页拉取失败，点刷新重试" else null,
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e("ComicHome", "load failed", e)
                _state.update { it.copy(loading = false, error = "漫画首页加载失败") }
            }
        }
    }

    /** 分类浏览：复用搜索接口（keyword=tag 实测可用）。 */
    fun loadTag(tag: String) {
        _state.update { it.copy(activeTag = tag, tagLoading = true, tagItems = emptyList()) }
        viewModelScope.launch(Dispatchers.IO) {
            val o = runCatching {
                repo.platformVerb("platform.lizi.search", JSONObject().put("q", tag).put("page", 0))
            }.onFailure { Log.e("ComicHome", "lizi.search failed", it) }.getOrNull() ?: run {
                _state.update { it.copy(tagLoading = false) }
                return@launch
            }
            val arr = o.optJSONArray("items")
            val list = buildList {
                for (i in 0 until (arr?.length() ?: 0)) {
                    val it2 = arr!!.optJSONObject(i) ?: continue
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
            _state.update { cur ->
                if (cur.activeTag != tag) return@update cur // 过期响应不覆盖
                cur.copy(tagLoading = false, tagItems = list)
            }
        }
    }

    fun clearTag() {
        _state.update { it.copy(activeTag = null, tagItems = emptyList(), tagLoading = false) }
    }

    private fun parseSections(o: JSONObject?, isRankUi: Boolean): List<DiscoverySection> {
        val arr = o?.optJSONArray("sections") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val sec = arr.optJSONObject(i) ?: continue
                val itemsArr = sec.optJSONArray("items") ?: continue
                val items = buildList {
                    for (j in 0 until itemsArr.length()) {
                        val it2 = itemsArr.optJSONObject(j) ?: continue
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
                if (items.isNotEmpty()) add(DiscoverySection(sec.optString("title"), items))
            }
        }
    }

    private fun parseSwipers(o: JSONObject?): List<DiscoveryItem> {
        val arr = o?.optJSONArray("swipers") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val it2 = arr.optJSONObject(i) ?: continue
                add(DiscoveryItem(
                    itemId = it2.optString("id"),
                    title = it2.optString("title"),
                    coverUrl = it2.optString("cover_url"),
                    badge = "", updatedText = "", extra = "",
                ))
            }
        }
    }

    private fun parseTags(o: JSONObject?): List<String> {
        val arr = o?.optJSONArray("tab_tags") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val t = arr.optString(i)
                if (t.isNotBlank()) add(t)
            }
        }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ComicHomeViewModel(repo) as T
    }
}
