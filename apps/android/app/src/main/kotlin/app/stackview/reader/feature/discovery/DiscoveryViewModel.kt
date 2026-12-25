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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject

/** 首页轨道三态（ADR-0004 §4.5）：双轨同屏 / 仅漫画 / 仅小说。 */
enum class TrackMode(val label: String) { DUAL("双轨"), COMIC("漫画"), NOVEL("小说") }

data class DiscoverySection(
    val title: String,
    val items: List<DiscoveryItem>,
)

data class DiscoveryItem(
    val itemId: String,
    val title: String,
    val coverUrl: String,
    val badge: String,
    val updatedText: String,
    val extra: String,
)

data class DiscoveryUiState(
    val trackMode: TrackMode = TrackMode.DUAL,
    val liziHome: List<DiscoverySection> = emptyList(),
    val liziRank: List<DiscoverySection> = emptyList(),
    val novelRankTitle: String = "总排行榜",
    val novelItems: List<DiscoveryItem> = emptyList(),
    /** banner 轮播（swiper-slide，wap 首页顶部）。 */
    val jiuaiSwipers: List<DiscoveryItem> = emptyList(),
    /** 热门专题分类（名称 → /sort/{cat}-{page}.html 路径）。 */
    val jiuaiTopics: List<Pair<String, String>> = emptyList(),
    /** 当前分类浏览态（null=榜单模式）；title 用于返回 chip。 */
    val jiuaiSortTitle: String? = null,
    val jiuaiPicks: List<DiscoveryItem> = emptyList(),
    val jiuaiHot: List<DiscoveryItem> = emptyList(),
    val jiuaiLatest: List<DiscoveryItem> = emptyList(),
    val liziSwipers: List<Pair<String, String>> = emptyList(),
    val loading: Boolean = false,
    /** 上次成功数据时间戳；null = 从未加载。 */
    val cachedAtMs: Long? = null,
    /** true = 本次展示来自旧快照（拉取失败），诚实标注。 */
    val stale: Boolean = false,
    val error: String? = null,
)

class DiscoveryViewModel(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(DiscoveryUiState())
    val state: StateFlow<DiscoveryUiState> = _state.asStateFlow()

    private var loadStarted = false
    /** 轨道设置只恢复一次（settings.get）。 */
    private var trackRestored = false

    fun load(forceRefresh: Boolean = false) {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = if (forceRefresh) it.error else it.error) }
        viewModelScope.launch {
            try {
                // 轨道设置持久化恢复（用户指令：轨道设置要持久化）
                if (!trackRestored) {
                    trackRestored = true
                    runCatching {
                        val o = repo.platformVerb("settings.get", JSONObject().put("key", "discovery.track_mode"))
                        val name = o.optString("value")
                        if (name.isNotBlank()) {
                            TrackMode.values().firstOrNull { it.name == name }?.let { m ->
                                _state.update { it.copy(trackMode = m) }
                            }
                        }
                    }.onFailure { Log.w("Discovery", "track restore failed: undefined") }
                }
                // 启动自动重试一次：首次加载失败（内核 init 竞态/DoH 首探/网络抖动）时不留白，
                // 用户无需手动点刷新。
                val attempts = if (forceRefresh) 1 else 2
                for (attempt in 1..attempts) {
                    fireJobs(forceRefresh)
                    val s2 = _state.value
                    val gotSomething = s2.liziHome.isNotEmpty() || s2.liziRank.isNotEmpty() ||
                        s2.novelItems.isNotEmpty() || s2.jiuaiPicks.isNotEmpty()
                    if (gotSomething || attempt == attempts) break
                    delay(2000)
                }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private suspend fun fireJobs(forceRefresh: Boolean) {
        kotlinx.coroutines.coroutineScope {
            val s = _state.value
            val jobs = mutableListOf<kotlinx.coroutines.Job>()
                if (s.liziHome.isEmpty() || forceRefresh) {
                    jobs += launch(Dispatchers.IO) {
                        val o = runCatching { repo.platformVerb("platform.lizi.home", JSONObject().put("refresh", forceRefresh)) }
                            .onFailure { Log.e("Discovery", "lizi.home failed", it) }
                            .getOrNull()
                        if (o != null) applySections(o, isRank = false) else _state.update { it.copy(error = "栗子首页拉取失败") }
                    }
                }
                if (s.liziRank.isEmpty() || forceRefresh) {
                    jobs += launch(Dispatchers.IO) {
                        val o = runCatching { repo.platformVerb("platform.lizi.rank", JSONObject().put("refresh", forceRefresh)) }
                            .onFailure { Log.e("Discovery", "lizi.rank failed", it) }
                            .getOrNull()
                        if (o != null) applySections(o, isRank = true) else Unit
                    }
                }
                if (s.jiuaiPicks.isEmpty() || forceRefresh) {
                    jobs += launch(Dispatchers.IO) {
                        val o = runCatching { repo.platformVerb("platform.jiuai.home", JSONObject().put("refresh", forceRefresh)) }
                            .onFailure { Log.e("Discovery", "jiuai.home failed", it) }
                            .getOrNull()
                        if (o != null) {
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
                            fun parseSwipers(): List<DiscoveryItem> {
                                val arr = o.optJSONArray("swipers") ?: return emptyList()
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
                            val topics = o.optJSONArray("topic_tags")?.let { arr ->
                                buildList {
                                    for (i in 0 until arr.length()) {
                                        val pair = arr.optJSONArray(i) ?: continue
                                        if (pair.length() >= 2) add(pair.optString(0) to pair.optString(1))
                                    }
                                }
                            } ?: emptyList()
                            _state.update {
                                it.copy(
                                    jiuaiSwipers = parseSwipers(),
                                    jiuaiTopics = topics,
                                    jiuaiPicks = parseArr("editor_picks"),
                                    jiuaiHot = parseArr("hot_items"),
                                    jiuaiLatest = parseArr("latest_items"),
                                    stale = o.optBoolean("stale", false),
                                )
                            }
                        }
                    }
                }
                if (s.novelItems.isEmpty() || forceRefresh) {
                    jobs += launch(Dispatchers.IO) {
                        val idx = novelIndex(s.novelRankTitle)
                        val args = JSONObject().put("index", idx).put("page", 1).put("refresh", forceRefresh)
                        val o = runCatching { repo.platformVerb("platform.jiuai.rank", args) }
                            .onFailure { Log.e("Discovery", "jiuai.rank failed", it) }
                            .getOrNull()
                        if (o != null) {
                            val sec = o.optJSONObject("section")
                            val items = sec?.optJSONArray("items")
                            val list = buildList {
                                for (i in 0 until (items?.length() ?: 0)) {
                                    val it2 = items!!.optJSONObject(i) ?: continue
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
                            _state.update {
                                it.copy(
                                    novelItems = list,
                                    stale = o.optBoolean("stale", false),
                                    cachedAtMs = if (o.has("cached_at_ms")) o.optLong("cached_at_ms") else it.cachedAtMs,
                                )
                            }
                        }
                    }
                }
            jobs.forEach { it.join() }
        }
    }

    private fun novelIndex(title: String): Int {
        // RANK_SECTIONS 顺序（ADR §4.3）：总排行 0 总推荐 1 月排行 2 月推荐 3 周排行 4 周推荐 5 总收藏 6 字数 7 最新 8 最近更新 9
        return when (title) {
            "总推荐榜" -> 1
            "月排行榜" -> 2
            "月推荐榜" -> 3
            "周排行榜" -> 4
            "周推荐榜" -> 5
            "总收藏榜" -> 6
            "字数排行" -> 7
            "最新入库" -> 8
            "最近更新" -> 9
            else -> 0
        }
    }

    private fun applySections(o: JSONObject, isRank: Boolean) {
        val sections = o.optJSONArray("sections") ?: return
        val out = buildList {
            for (i in 0 until sections.length()) {
                val sec = sections.optJSONObject(i) ?: continue
                val items = sec.optJSONArray("items")
                val list = buildList {
                    for (j in 0 until (items?.length() ?: 0)) {
                        val it2 = items!!.optJSONObject(j) ?: continue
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
                if (list.isNotEmpty()) add(DiscoverySection(sec.optString("title"), list))
            }
        }
        Log.i("Discovery", "applySections isRank=" + isRank + " parsed=" + out.size + " titles=" + out.joinToString { it.title })
        _state.update {
            it.copy(
                stale = o.optBoolean("stale", false),
                cachedAtMs = if (o.has("cached_at_ms")) o.optLong("cached_at_ms") else it.cachedAtMs,
                liziHome = if (isRank) it.liziHome else out,
                liziRank = if (isRank) out else it.liziRank,
            )
        }
    }

    /** 热门专题分类浏览：拉 /sort/{cat}-{page}.html 第一页替换榜单区，返回 chip 显示分类名。 */
    fun loadSort(path: String, label: String) {
        _state.update { it.copy(jiuaiSortTitle = label, novelItems = emptyList(), novelRankTitle = "分类 · " + label) }
        viewModelScope.launch(Dispatchers.IO) {
            val o = runCatching { repo.platformVerb("platform.jiuai.sort", JSONObject().put("category_path", path)) }
                .onFailure { Log.e("Discovery", "jiuai.sort failed", it) }
                .getOrNull() ?: return@launch
            val sec = o.optJSONObject("section")
            val items = sec?.optJSONArray("items")
            val list = buildList {
                for (i in 0 until (items?.length() ?: 0)) {
                    val it2 = items!!.optJSONObject(i) ?: continue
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
                // 过期响应不得覆盖新状态：分类已被切换则丢弃
                if (cur.jiuaiSortTitle != label) return@update cur
                cur.copy(novelItems = list)
            }
        }
    }

    /** 退出分类浏览，恢复榜单模式。 */
    fun clearSort() {
        _state.update { it.copy(jiuaiSortTitle = null, novelItems = emptyList(), novelRankTitle = "总排行榜") }
        load(forceRefresh = false)
    }

    fun setTrackMode(mode: TrackMode) {
        _state.update { it.copy(trackMode = mode) }
        // 轨道设置持久化（settings 表；fire-and-forget，不打断 UI）
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repo.platformVerb("settings.set", JSONObject().put("key", "discovery.track_mode").put("value", mode.name))
            }.onFailure { Log.w("Discovery", "track save failed: undefined") }
        }
    }

    fun setNovelRank(title: String) {
        _state.update { it.copy(novelRankTitle = title, novelItems = emptyList()) }
        load(forceRefresh = false)
        // load() 内部以 novelItems.isEmpty 判定，强制重新拉该榜
        _state.update { it.copy(novelItems = emptyList()) }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DiscoveryViewModel(repo) as T
    }
}