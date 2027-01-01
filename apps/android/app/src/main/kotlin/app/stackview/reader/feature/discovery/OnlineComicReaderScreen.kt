package app.stackview.reader.feature.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import app.stackview.reader.ui.theme.SvTokens

private val ReaderBg = SvTokens.Colors.ReaderPaper
private val ReaderFg = SvTokens.Colors.ReaderInk
private val ReaderSub = SvTokens.Colors.ReaderMuted
private val ReaderAccent = SvTokens.Colors.AccentText
private val ReaderSheet = SvTokens.Colors.Surface
private val ReaderActive = SvTokens.Colors.Panel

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
        when {
            state.loading -> {
                CircularProgressIndicator(
                    Modifier.align(Alignment.Center).size(28.dp),
                    color = ReaderAccent,
                    strokeWidth = 2.5.dp,
                )
            }
            state.chapters.isEmpty() && state.error != null -> {
                ReaderMessage(
                    modifier = Modifier.align(Alignment.Center),
                    message = state.error ?: "没有找到可读章节",
                    onRetry = { vm.retry() },
                    onBack = onBack,
                )
            }
            state.imagesLoading && state.images.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = ReaderAccent, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("正在加载本话图片…", color = ReaderSub, fontSize = 12.sp)
                }
            }
            state.images.isEmpty() && state.error != null -> {
                ReaderMessage(
                    modifier = Modifier.align(Alignment.Center),
                    message = state.error ?: "本话图片加载失败",
                    onRetry = { vm.retry() },
                    onBack = onBack,
                )
            }
            state.images.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("这一话暂时没有图片", color = ReaderFg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text("可以重试，或从目录换一话", color = ReaderSub, fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "重试",
                        color = ReaderAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.retry() }.padding(10.dp),
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 56.dp, bottom = 16.dp),
                ) {
                    itemsIndexed(
                        state.images,
                        key = { index, url -> "$index:$url" },
                        contentType = { _, _ -> "page" },
                    ) { index, url ->
                        AsyncImage(
                            model = url,
                            contentDescription = "第 ${index + 1} 页",
                            modifier = Modifier.fillMaxWidth().background(SvTokens.Colors.Panel),
                            contentScale = ContentScale.FillWidth,
                        )
                    }
                    item(key = "chapter-tail") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            val hasNext = state.chapterIndex + 1 < state.chapters.size
                            Text(
                                if (hasNext) "下一话：${state.chapters[state.chapterIndex + 1].name}" else "已是最后一话",
                                color = if (hasNext) ReaderAccent else ReaderSub,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = hasNext) { vm.nextChapter() }
                                    .padding(12.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(ReaderBg)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "←",
                color = ReaderFg,
                fontSize = 18.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onBack() }.padding(12.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    bookTitle,
                    color = ReaderFg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val chapterName = state.chapters.getOrNull(state.chapterIndex)?.name ?: ""
                if (chapterName.isNotEmpty()) {
                    Text(
                        chapterName,
                        color = ReaderSub,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                "目录",
                color = if (state.chapters.isNotEmpty()) ReaderAccent else ReaderSub,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = state.chapters.isNotEmpty()) { vm.toggleToc() }
                    .padding(10.dp),
            )
        }

        if (state.showToc && state.chapters.isNotEmpty()) {
            ModalBottomSheet(
                onDismissRequest = { vm.hideToc() },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = ReaderSheet,
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                    Text("共 ${state.chapters.size} 话", color = ReaderFg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        state = rememberLazyListState(
                            initialFirstVisibleItemIndex = (state.chapterIndex - 2).coerceAtLeast(0),
                        ),
                    ) {
                        itemsIndexed(
                            state.chapters,
                            key = { index, ch -> ch.id.ifBlank { index.toString() } },
                            contentType = { _, _ -> "chapter" },
                        ) { idx, ch ->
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

@Composable
private fun ReaderMessage(
    modifier: Modifier = Modifier,
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = ReaderFg, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            Text(
                "重试",
                color = ReaderAccent,
                fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRetry() }.padding(8.dp),
            )
            Text(
                "返回",
                color = ReaderAccent,
                fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onBack() }.padding(8.dp),
            )
        }
    }
}
