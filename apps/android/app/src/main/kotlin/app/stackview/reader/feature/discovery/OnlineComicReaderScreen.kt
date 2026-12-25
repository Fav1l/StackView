package app.stackview.reader.feature.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import app.stackview.reader.data.LibraryRepository

private val ReaderBg = Color(0xFF20201E)
private val ReaderFg = Color(0xFFE0DCD6)
private val ReaderSub = Color(0xFF8F8A83)
private val ReaderAccent = Color(0xFFC84B2C)
private val ReaderSheet = Color(0xFF2A2927)
private val ReaderActive = Color(0xFF3A3835)

/**
 * M2.4-e4 在线漫画阅读器（Legado 式按需取页）：detail 拉章节列表，
 * chapter_images 拉页图 URL（media.imgo.buzz），打开即 record_open。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineComicReaderScreen(
    repo: LibraryRepository,
    platform: String,
    platformItemId: String,
    bookTitle: String,
    coverUrl: String,
    onBack: () -> Unit,
) {
    val vm: OnlineComicReaderViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = OnlineComicReaderViewModel.Factory(repo, platform, platformItemId, bookTitle, coverUrl),
    )
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.load() }

    Box(Modifier.fillMaxSize().background(ReaderBg)) {
        if (state.loading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = ReaderAccent, strokeWidth = 2.5.dp)
        } else if (state.error != null) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.error!!, color = ReaderFg, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Text("返回", color = ReaderAccent, fontSize = 13.sp, modifier = Modifier.clickable { onBack() }.padding(8.dp))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(state.images) { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth,
                    )
                }
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (state.chapterIndex + 1 < state.chapters.size) "下一话：${state.chapters[state.chapterIndex + 1].name}" else "已是最后一话",
                            color = ReaderAccent,
                            fontSize = 14.sp,
                            modifier = Modifier.clickable(enabled = state.chapterIndex + 1 < state.chapters.size) { vm.nextChapter() }.padding(12.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xE620201E)).statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("←", color = ReaderFg, fontSize = 18.sp, modifier = Modifier.clickable { onBack() }.padding(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(bookTitle, color = ReaderFg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        state.chapters.getOrNull(state.chapterIndex)?.name ?: "",
                        color = ReaderSub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("目录", color = ReaderAccent, fontSize = 13.sp, modifier = Modifier.clickable { vm.toggleToc() }.padding(10.dp))
                Text(
                    if (state.chapterIndex > 0) "上一话" else "",
                    color = if (state.chapterIndex > 0) ReaderAccent else Color.Transparent,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable(enabled = state.chapterIndex > 0) { vm.prevChapter() }.padding(10.dp),
                )
            }
            if (state.showToc) {
                ModalBottomSheet(
                    onDismissRequest = { vm.hideToc() },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = ReaderSheet,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                        Text("共 ${state.chapters.size} 话", color = ReaderFg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(Modifier.fillMaxWidth().height(420.dp), state = rememberLazyListState(
                            initialFirstVisibleItemIndex = (state.chapterIndex - 2).coerceAtLeast(0),
                        )) {
                            items(state.chapters) { ch ->
                                val idx = state.chapters.indexOf(ch)
                                val active = idx == state.chapterIndex
                                Text(
                                    ch.name,
                                    color = if (active) ReaderAccent else ReaderFg,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) ReaderActive else Color.Transparent)
                                        .clickable { vm.hideToc(); vm.loadImages(idx) }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}