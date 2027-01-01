package app.stackview.reader.feature.sources

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.ui.kit.SvNoticeBar
import app.stackview.reader.ui.kit.SvPrimaryButton
import app.stackview.reader.ui.kit.SvSubpageHeader
import app.stackview.reader.ui.theme.SvTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SourceUiState(
    val loading: Boolean = true,
    val novelSummary: String = "正在检查…",
    val comicSummary: String = "正在检查…",
    val novelBusy: Boolean = false,
    val comicBusy: Boolean = false,
    val notice: String? = null,
)

/**
 * Source status: real platform verbs, real cache state, and only actions that
 * actually exist. This page deliberately offers no fake rule toggles.
 */
class SourceViewModel(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(SourceUiState())
    val state: StateFlow<SourceUiState> = _state.asStateFlow()

    private fun clock(at: Long?): String =
        if (at == null) "" else SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(at))

    private fun describe(o: JSONObject?, failure: String?): String {
        if (o == null) return "暂不可达" + if (failure != null) " · " + failure.take(36) else ""
        val stale = o.optBoolean("stale", false)
        val at = o.optLong("cached_at_ms", 0L).takeIf { it > 0L }
        return when {
            stale && at != null -> "缓存快照 · 更新于 ${clock(at)}"
            stale -> "缓存快照（已过期）"
            at != null -> "已缓存 · ${clock(at)}"
            else -> "在线读取成功"
        }
    }

    fun inspect() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, notice = null) }
            try {
                val novel = async(Dispatchers.IO) {
                    runCatching {
                        repo.platformVerb("platform.jiuai.channel", JSONObject().put("channel", "boy"))
                    }.getOrNull()
                }
                val comic = async(Dispatchers.IO) {
                    runCatching {
                        repo.platformVerb("platform.lizi.rank", JSONObject().put("refresh", false))
                    }.getOrNull()
                }
                val n = novel.await()
                val c = comic.await()
                _state.update {
                    it.copy(
                        loading = false,
                        novelSummary = describe(n, if (n == null) "读取失败" else null),
                        comicSummary = describe(c, if (c == null) "读取失败" else null),
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        novelSummary = "暂不可达",
                        comicSummary = "暂不可达",
                        notice = "来源检查失败：" + (e.message ?: "未知错误"),
                    )
                }
            }
        }
    }

    fun refreshNovel() {
        if (_state.value.novelBusy) return
        _state.update { it.copy(novelBusy = true, notice = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    repo.platformVerb(
                        "platform.jiuai.channel",
                        JSONObject().put("channel", "boy").put("refresh", true),
                    )
                }
            }
            _state.update {
                it.copy(
                    novelBusy = false,
                    novelSummary = describe(result.getOrNull(), result.exceptionOrNull()?.message),
                    notice = result.exceptionOrNull()?.let { e -> "小说缓存刷新失败：" + (e.message ?: "请检查网络") },
                )
            }
        }
    }

    fun refreshComic() {
        if (_state.value.comicBusy) return
        _state.update { it.copy(comicBusy = true, notice = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    repo.platformVerb("platform.lizi.rank", JSONObject().put("refresh", true))
                }
            }
            _state.update {
                it.copy(
                    comicBusy = false,
                    comicSummary = describe(result.getOrNull(), result.exceptionOrNull()?.message),
                    notice = result.exceptionOrNull()?.let { e -> "漫画缓存刷新失败：" + (e.message ?: "请检查网络") },
                )
            }
        }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SourceViewModel(repo) as T
    }
}

private data class SourceCardData(
    val code: String,
    val title: String,
    val subtitle: String,
    val capabilities: List<String>,
)

@Composable
fun SourceScreen(repo: LibraryRepository, onBack: () -> Unit) {
    val vm: SourceViewModel = viewModel(factory = SourceViewModel.Factory(repo))
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.inspect() }

    val cards = listOf(
        SourceCardData(
            code = "TEXT",
            title = "就爱文学",
            subtitle = "小说轨 · 频道 / 猜你喜欢 / 热门分类 / 在线阅读 / 缓存",
            capabilities = listOf(
                "平台原生直连，不经过书源规则引擎",
                "频道分男生 / 女生；在线阅读按章取正文并缓存",
                "章节正文按需读取；缓存可清理，进度与书架保留",
            ),
        ),
        SourceCardData(
            code = "IMAGE",
            title = "栗子",
            subtitle = "漫画轨 · 日漫 / 国漫 / 韩漫排行 / 标签分类 / 在线阅读",
            capabilities = listOf(
                "平台原生直连，不经过图源规则引擎",
                "详情与章节页图按需获取；未解锁 / 拒绝访问如实报错",
                "封面与页图可缓存；长图按窗口切片，不整图入显存",
            ),
        ),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SvTokens.Colors.Canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "header", contentType = "header") {
            SvSubpageHeader(title = "来源", onBack = onBack)
        }
        item(key = "intro", contentType = "intro") {
            Text(
                "当前只使用这两条内置来源。可达性、缓存年龄由真实请求决定；失败时会说明原因，不会伪造“可用”。",
                color = SvTokens.Colors.Muted,
                fontSize = SvTokens.Type.BodySize,
                lineHeight = SvTokens.Type.BodyLine,
                modifier = Modifier.padding(horizontal = SvTokens.Size.Gutter).padding(top = 4.dp, bottom = 12.dp),
            )
        }
        state.notice?.let { notice ->
            item(key = "notice", contentType = "notice") {
                SvNoticeBar(message = notice, error = true, actionLabel = "知道了", onAction = vm::clearNotice)
            }
        }
        items(cards, key = { it.code }, contentType = { "source-card" }) { card ->
            val summary = if (card.code == "TEXT") state.novelSummary else state.comicSummary
            val busy = if (card.code == "TEXT") state.novelBusy else state.comicBusy
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SvTokens.Size.Gutter, vertical = 8.dp)
                    .clip(RoundedCornerShape(SvTokens.Radius.Md))
                    .background(SvTokens.Colors.Surface)
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        card.code,
                        color = SvTokens.Colors.AccentText,
                        fontSize = SvTokens.Type.LabelSize,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(SvTokens.Radius.Xs))
                            .background(SvTokens.Colors.AccentSoft)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                    Spacer(Modifier.width(SvTokens.Space.Sm))
                    Text(
                        card.title,
                        color = SvTokens.Colors.Ink,
                        fontSize = SvTokens.Type.SectionTitleSize,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    card.subtitle,
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        "当前状态",
                        color = SvTokens.Colors.Faint,
                        fontSize = SvTokens.Type.LabelSize,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.width(SvTokens.Space.Sm))
                    Text(
                        if (state.loading) "检查中…" else summary,
                        color = SvTokens.Colors.Ink,
                        fontSize = SvTokens.Type.BodySize,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(12.dp))
                card.capabilities.forEach { line ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text("·", color = SvTokens.Colors.AccentText, modifier = Modifier.padding(end = 8.dp))
                        Text(
                            line,
                            color = SvTokens.Colors.Muted,
                            fontSize = SvTokens.Type.MetaSize,
                            lineHeight = SvTokens.Type.MetaLine,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                SvPrimaryButton(
                    label = when {
                        busy -> "刷新中…"
                        card.code == "TEXT" -> "刷新小说缓存"
                        else -> "刷新漫画缓存"
                    },
                    enabled = !busy && !state.loading,
                    onClick = { if (card.code == "TEXT") vm.refreshNovel() else vm.refreshComic() },
                )
            }
        }
        item(key = "footnote", contentType = "footer") {
            Text(
                "规则库（图源 / 书源）与联网执行引擎尚未接入；这里不展示空壳开关。",
                color = SvTokens.Colors.Faint,
                fontSize = SvTokens.Type.LabelSize,
                lineHeight = SvTokens.Type.LabelLine,
                modifier = Modifier.padding(horizontal = SvTokens.Size.Gutter, vertical = 12.dp),
            )
        }
    }
}
