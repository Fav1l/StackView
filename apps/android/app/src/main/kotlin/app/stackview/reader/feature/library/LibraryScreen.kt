package app.stackview.reader.feature.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stackview.reader.core.model.ProgressLocator
import app.stackview.reader.core.model.ShelfBook
import app.stackview.reader.core.model.ShelfKind
import app.stackview.reader.feature.reader.comic.ComicImageLoaderHolder
import app.stackview.reader.ui.StackViewMark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ShelfBg = Color(0xFFF7F7F7)
private val ShelfCard = Color(0xFFFCFCFC)
private val InkStrong = Color(0xFF1D1F1D)
private val InkSub = Color(0xFF666A62)
private val Hairline = Color(0xFFE5E4E0)
private val Vermilion = Color(0xFFD95C36)
private val DeepVermilion = Color(0xFFB54725)

private val CoverPalette = listOf(
    Color(0xFFC95B3A), Color(0xFF2E5B54), Color(0xFF3A4A63), Color(0xFF7A5A43), Color(0xFF584B63), Color(0xFF405547),
)

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenBook: (String, ShelfKind) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val txtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importTxt(uri)
    }
    val cbzLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importComicZip(uri)
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) viewModel.importComicTree(uri)
    }

    val textCount = state.books.count { it.kind == ShelfKind.TEXT }
    val imageCount = state.books.count { it.kind == ShelfKind.IMAGE }
    val pendingId = state.pendingRemoval?.id
    val activeBooks = state.books.filter { it.id != pendingId }
    val filtered = activeBooks.filter { b -> state.filter.kind?.let { it == b.kind } ?: true }
    val continueBook = activeBooks.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ShelfBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Brand header: user-selected A「破格 OFF-GRID」+ 50/50 subtitle.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StackViewMark(modifier = Modifier.size(44.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text("栈View", color = InkStrong, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                Text("STACKVIEW · 漫画与小说", color = Color(0xFF7B786F), fontSize = 10.5.sp, letterSpacing = 1.5.sp)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "小说 " + textCount + " · 漫画 " + imageCount,
                color = DeepVermilion, fontSize = 11.sp,
                modifier = Modifier.background(Color(0xFFF3ECE6), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        // Background import banner (never blocks list interaction).
        if (state.importingLabel != null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                    .background(Color(0xFFFFF4EE), RoundedCornerShape(12.dp)).padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Vermilion)
                    Spacer(Modifier.width(10.dp))
                    Text(state.importingLabel ?: "正在导入…", color = InkStrong, fontSize = 12.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text("后台解析中", color = InkSub, fontSize = 11.sp)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = Vermilion, trackColor = Color(0xFFF0D8CE))
            }
        }

        // Notice banner with dismiss / undo.
        if (state.pendingRemoval != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
                    .background(Color(0xFFEFEFEB), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("已从书架移除《" + (state.pendingRemoval?.title ?: "") + "》", color = InkStrong, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("撤销", color = DeepVermilion, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { viewModel.undoRemove() }.padding(6.dp))
            }
        } else if (state.notice != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
                    .background(if (state.noticeIsError) Color(0xFFFBEDEA) else Color(0xFFEFF3EE), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.notice ?: "", color = if (state.noticeIsError) Color(0xFF9E341E) else Color(0xFF345341), fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("知道了", color = InkSub, fontSize = 12.sp, modifier = Modifier.clickable { viewModel.clearNotice() }.padding(4.dp))
            }
        }

        // Original 「页签滑轨」 type filter (50/50 equal tracks, vermilion index block).
        IndexRailFilter(
            selected = state.filter,
            counts = Triple(state.books.size, textCount, imageCount),
            onSelect = { viewModel.setFilter(it) },
        )

        if (state.loading && state.books.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Vermilion, modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
            }
            return@Column
        }

        if (activeBooks.isEmpty()) {
            EmptyShelfState(
                onImportTxt = { txtLauncher.launch(arrayOf("*/*")) },
                onImportComic = { cbzLauncher.launch(arrayOf("*/*")) },
                onImportFolder = { folderLauncher.launch(null) },
            )
            return@Column
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (continueBook != null && state.filter.kind == null) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                    ContinueHero(book = continueBook, onClick = { onOpenBook(continueBook.id, continueBook.kind) })
                }
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.filter == ShelfFilter.ALL) "在栈里" else if (state.filter == ShelfFilter.NOVEL) "小说栈" else "漫画栈",
                        color = InkStrong, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(filtered.size.toString(), color = InkSub, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "+ TXT",
                        color = InkStrong, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFEDECE8)).clickable { txtLauncher.launch(arrayOf("*/*")) }.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "+ CBZ",
                        color = InkStrong, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFEDECE8)).clickable { cbzLauncher.launch(arrayOf("*/*")) }.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "+ 文件夹",
                        color = InkStrong, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFEDECE8)).clickable { folderLauncher.launch(null) }.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
            if (filtered.isEmpty()) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), contentAlignment = Alignment.Center) {
                        Text("这一类栈里还没有书，点上方按钮导入。", color = InkSub, fontSize = 13.sp)
                    }
                }
            }
            items(items = filtered, key = { it.id }) { book ->
                ShelfBookCard(
                    book = book,
                    onClick = { onOpenBook(book.id, book.kind) },
                    onRemove = { viewModel.requestRemove(book) },
                )
            }
        }
    }
}

@Composable
private fun IndexRailFilter(
    selected: ShelfFilter,
    counts: Triple<Int, Int, Int>,
    onSelect: (ShelfFilter) -> Unit,
) {
    val tabs = ShelfFilter.values()
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 8.dp)) {
        Column {
            Row(modifier = Modifier.fillMaxWidth().height(38.dp)) {
                tabs.forEach { tab ->
                    val active = tab == selected
                    val num = when (tab) { ShelfFilter.ALL -> counts.first; ShelfFilter.NOVEL -> counts.second; ShelfFilter.COMIC -> counts.third }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelect(tab) }, contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tab.label, color = if (active) InkStrong else InkSub, fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                            Spacer(Modifier.width(5.dp))
                            Text(num.toString(), color = if (active) Vermilion else Color(0xFFA8A69E), fontSize = 11.sp)
                        }
                    }
                }
            }
            val targetFraction = tabs.indexOf(selected).toFloat()
            val anim by androidx.compose.animation.core.animateFloatAsState(targetValue = targetFraction, animationSpec = androidx.compose.animation.core.tween(200), label = "rail")
            Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                drawLine(color = Hairline, start = Offset(0f, size.height - 1.dp.toPx()), end = Offset(size.width, size.height - 1.dp.toPx()), strokeWidth = 1.dp.toPx())
                val third = size.width / 3f
                val cx = third * (anim + 0.5f)
                // Vermilion index tab + tiny off-grid square echoing brand A.
                drawRoundRect(
                    color = Vermilion,
                    topLeft = Offset(cx - 18.dp.toPx(), size.height - 3.dp.toPx()),
                    size = Size(36.dp.toPx(), 3.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                )
                drawRect(
                    color = Vermilion,
                    topLeft = Offset(cx + 14.dp.toPx(), size.height - 8.dp.toPx()),
                    size = Size(5.dp.toPx(), 5.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun ContinueHero(book: ShelfBook, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ShelfCard)
            .border(1.dp, Hairline, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        Text("继续读 · " + if (book.kind == ShelfKind.IMAGE) "漫画" else "小说", color = Vermilion, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BookCoverThumb(book, modifier = Modifier.width(84.dp).aspectRatio(0.75f))
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(book.title, color = InkStrong, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                val sub = when (book.kind) {
                    ShelfKind.TEXT -> (book.author ?: "本地小说") + " · " + book.chapterCount + " 章"
                    ShelfKind.IMAGE -> "漫画 · " + book.chapterCount + " 话 · " + (book.pageCountTotal ?: 0L) + " 页"
                }
                Text(sub, color = InkSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Text(progressCaption(book), color = Vermilion, fontSize = 12.5.sp)
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(DeepVermilion).padding(horizontal = 20.dp, vertical = 9.dp),
                ) { Text("继续读  →", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        }
    }
}

private fun progressCaption(book: ShelfBook): String {
    val p = book.progress ?: return "尚未开始 · 从头读起"
    return when (val loc = p.locator) {
        is ProgressLocator.CharOffset -> "读至第 " + (p.chapterIndex + 1) + " 章"
        is ProgressLocator.PageOffset -> "读至第 " + (p.chapterIndex + 1) + " 话 · 第 " + (loc.pageIndex + 1) + " 页"
    }
}

@Composable
private fun ShelfBookCard(book: ShelfBook, onClick: () -> Unit, onRemove: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.75f)) {
            BookCoverThumb(book, modifier = Modifier.fillMaxSize())
            // Small track tag + remove affordance at corners.
            Box(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    .background(Color(0xCC1E1E1C), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            ) { Text(if (book.kind == ShelfKind.IMAGE) "漫画" else "小说", color = Color.White, fontSize = 10.sp) }
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0x99FFFFFF)).clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) { Text("×", color = InkStrong, fontSize = 15.sp) }
        }
        Spacer(Modifier.height(8.dp))
        Text(book.title, color = InkStrong, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        Spacer(Modifier.height(3.dp))
        Text(progressCaption(book), color = InkSub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BookCoverThumb(book: ShelfBook, modifier: Modifier) {
    if (book.kind == ShelfKind.IMAGE && !book.coverPath.isNullOrEmpty()) {
        val path = book.coverPath
        val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, path) {
            value = withContext(Dispatchers.IO) {
                ComicImageLoaderHolder.shared.loadPageBitmap(path, 360)?.asImageBitmap()
            }
        }
        val image = bmp
        if (image != null) {
            Image(
                bitmap = image, contentDescription = book.title,
                modifier = modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, Hairline, RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
            return
        }
    }
    // Text cover or fallback: M1 color block + initial glyph + small slot circle (M1 cover language).
    val paletteIndex = kotlin.math.abs(book.title.hashCode()) % CoverPalette.size
    val bg = CoverPalette[paletteIndex]
    val glyph = book.title.trim('《', '》').firstOrNull()?.toString() ?: "栈"
    Box(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(bg)) {
        Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).size(14.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f)))
        Text(glyph, color = Color(0xFFF7F3EA), fontSize = 44.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.Center))
        Text("STACKVIEW", color = Color.White.copy(alpha = 0.72f), fontSize = 8.5.sp, letterSpacing = 1.4.sp, maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 12.dp))
    }
}

@Composable
private fun EmptyShelfState(onImportTxt: () -> Unit, onImportComic: () -> Unit, onImportFolder: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StackViewMark(modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(20.dp))
        Text("你的栈还空着", color = InkStrong, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text("小说与漫画各占一半的书桌。导入自己的 TXT、CBZ 漫画包或图片文件夹，全部离线可读。", color = InkSub, fontSize = 13.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(DeepVermilion).clickable(onClick = onImportTxt).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("导入小说 TXT", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(InkStrong).clickable(onClick = onImportComic).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("导入漫画 CBZ", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("或导入漫画图片文件夹", color = DeepVermilion, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clickable(onClick = onImportFolder).padding(8.dp))
    }
}
