package app.stackview.reader.feature.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stackview.reader.data.LibraryRepository
import app.stackview.reader.ui.kit.SvMasthead
import app.stackview.reader.ui.kit.SvTabs
import app.stackview.reader.ui.kit.SvTextAction
import app.stackview.reader.ui.theme.SvTokens
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V2 discovery shell. A single editorial masthead, one rail switch, and two
 * genuinely lazy rails; no duplicated controls, no placeholder pages.
 */
@Composable
fun HomeScreen(
    repo: LibraryRepository,
    homeMode: String, // parallel | novel | comic
    onOpenNovel: (String, String) -> Unit,
    onOpenComic: (String, String) -> Unit,
) {
    var homeTab by rememberSaveable { mutableStateOf("novel") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val saved = runCatching {
            repo.platformVerb("settings.get", JSONObject().put("key", "home.tab"))
        }.getOrNull()?.optString("value").orEmpty()
        if (saved == "novel" || saved == "comic") homeTab = saved
    }

    val showComic = homeMode == "comic" || (homeMode == "parallel" && homeTab == "comic")
    val showNovel = homeMode == "novel" || (homeMode == "parallel" && homeTab == "novel")
    val comicVm: ComicHomeViewModel? = if (homeMode != "novel") {
        viewModel(factory = ComicHomeViewModel.Factory(repo))
    } else null
    val novelVm: NovelHomeViewModel? = if (homeMode != "comic") {
        viewModel(factory = NovelHomeViewModel.Factory(repo))
    } else null
    val novelState = rememberLazyListState()
    val comicState = rememberLazyListState()
    val stamp = remember {
        SimpleDateFormat("M月d日 · EEEE", Locale.CHINA).format(Date())
    }
    val refresh: () -> Unit = {
        if (showComic) {
            comicVm?.load(forceRefresh = true)
        } else {
            novelVm?.load(forceRefresh = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SvTokens.Colors.Canvas)
            .statusBarsPadding(),
    ) {
        SvMasthead(
            eyebrow = "$stamp · 在线发现",
            trailing = { SvTextAction(label = "刷新", onClick = refresh) },
        )
        if (homeMode == "parallel") {
            SvTabs(
                options = listOf("novel", "comic"),
                labels = listOf("小说", "漫画"),
                selected = if (showComic) 1 else 0,
                onSelect = { index ->
                    val tab = if (index == 0) "novel" else "comic"
                    homeTab = tab
                    scope.launch {
                        runCatching {
                            repo.platformVerb(
                                "settings.set",
                                JSONObject().put("key", "home.tab").put("value", tab),
                            )
                        }
                    }
                },
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (showComic) {
                comicVm?.let { vm ->
                    ComicHomeContent(vm = vm, onOpenComic = onOpenComic, listState = comicState)
                }
            }
            if (showNovel && !showComic) {
                novelVm?.let { vm ->
                    NovelHomeContent(vm = vm, onOpenNovel = onOpenNovel, listState = novelState)
                }
            }
        }
    }
}
