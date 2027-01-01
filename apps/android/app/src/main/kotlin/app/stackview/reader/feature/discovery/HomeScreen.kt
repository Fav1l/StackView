package app.stackview.reader.feature.discovery

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.ui.accessibleClick
import kotlinx.coroutines.launch

/**
 * 首页容器（用户指令 2026-12-25）:
 * - 默认「并列」：顶部两个按钮「小说 | 漫画」并排切换，各自是独立界面（独立 VM、独立滚动），
 *   可并行加载、互不影响；
 * - 「首页自定义」= 仅小说 / 仅漫画：直接显示对应首页，另一个 VM 不创建、数据不加载；
 * - 首页内选中态记忆（settings home.tab），重启恢复。
 */
@Composable
fun HomeScreen(
    repo: LibraryRepository,
    homeMode: String, // parallel | novel | comic
    onOpenNovel: (String, String) -> Unit,
    onOpenComic: (String, String) -> Unit,
) {
    // 并列模式下的首页内选中态（默认小说；持久化恢复）
    var homeTab by remember { mutableStateOf("novel") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val saved = runCatching { repo.platformVerb("settings.get", org.json.JSONObject().put("key", "home.tab")) }
            .getOrNull()?.optString("value").orEmpty()
        if (saved == "novel" || saved == "comic") homeTab = saved
    }

    // 独占模式：另一个首页的 VM 不创建（init 不执行 → 不发任何请求）
    val comicVm: ComicHomeViewModel? = if (homeMode != "novel") {
        viewModel(factory = ComicHomeViewModel.Factory(repo))
    } else null
    val novelVm: NovelHomeViewModel? = if (homeMode != "comic") {
        viewModel(factory = NovelHomeViewModel.Factory(repo))
    } else null

    Column(Modifier.fillMaxSize().statusBarsPadding().background(Color.White)) {
        // 极简头部：一行工具条（切换胶囊 + 发现 + 刷新）
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (homeMode == "parallel") {
                HomeSwitchCapsule(
                    current = homeTab,
                    onPick = { tab ->
                        homeTab = tab
                        persistHomeTab(repo, tab)
                    },
                )
                Spacer(Modifier.width(8.dp))
            }
            Text("发现", color = Ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                "刷新",
                color = Accent,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .accessibleClick(label = "刷新首页") {
                        comicVm?.load(forceRefresh = true)
                        novelVm?.load(forceRefresh = true)
                    }
                    .padding(8.dp),
            )
        }
        // 选中的独立首页（各自滚动，互不影响）
        val showNovel = homeMode == "novel" || (homeMode == "parallel" && homeTab == "novel")
        val showComic = homeMode == "comic" || (homeMode == "parallel" && homeTab == "comic")
        if (showComic) {
            comicVm?.let { vm ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    ComicHomeContent(vm, onOpenComic)
                }
            }
        }
        if (showNovel && !showComic) {
            novelVm?.let { vm ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    NovelHomeContent(vm, onOpenNovel)
                }
            }
        }
    }
}

/** 首页内选中态持久化（fire-and-forget）。 */
private fun persistHomeTab(repo: LibraryRepository, tab: String) {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        runCatching {
            repo.platformVerb("settings.set", org.json.JSONObject().put("key", "home.tab").put("value", tab))
        }
    }
}

/**
 * 首页切换胶囊（用户指令 2026-12-26）：并列模式下「小说 | 漫画」两选项始终并排可见，
 * 沿用最初胶囊展开态的样子——浅底胶囊、12sp、竖分隔线、活跃项朱色加粗；不再收起。
 */
@Composable
private fun HomeSwitchCapsule(current: String, onPick: (String) -> Unit) {
    val options = listOf("novel" to "小说", "comic" to "漫画")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 2.dp, vertical = 6.dp),
    ) {
        options.forEachIndexed { idx, (key, label) ->
            val active = key == current
            Text(
                label,
                color = if (active) Accent else Sub,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .accessibleClick(label = "$label 首页", role = Role.Tab, selected = active) { onPick(key) }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            if (idx < options.lastIndex) {
                Box(Modifier.width(1.dp).height(13.dp).background(Color(0xFFC9C4BC)))
            }
        }
    }
}
