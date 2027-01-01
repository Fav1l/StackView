package app.stackview.reader.feature.library

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stackview.reader.core.model.ProgressLocator
import app.stackview.reader.core.model.ShelfBook
import app.stackview.reader.core.model.ShelfKind
import app.stackview.reader.feature.reader.comic.ComicImageLoaderHolder
import app.stackview.reader.ui.StackViewMark
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.kit.SvBadge
import app.stackview.reader.ui.kit.SvHairline
import app.stackview.reader.ui.kit.SvMasthead
import app.stackview.reader.ui.kit.SvNoticeBar
import app.stackview.reader.ui.kit.SvPrimaryButton
import app.stackview.reader.ui.kit.SvStatePane
import app.stackview.reader.ui.kit.SvTabs
import app.stackview.reader.ui.kit.SvTextAction
import app.stackview.reader.ui.theme.SvTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CoverPalette = listOf(
    SvTokens.Colors.Cover1,
    SvTokens.Colors.Cover2,
    SvTokens.Colors.Cover3,
    SvTokens.Colors.Cover4,
    SvTokens.Colors.Cover5,
    SvTokens.Colors.Cover6,
)

/**
 * V2 shelf: one editorial scroll with masthead, continue strip, filters and
 * an adaptive cover grid. Import is one real "入栈" sheet; removal is explicit
 * (整理 mode + undo), never a permanently hovered × on every cover.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenBook: (String, ShelfKind) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showImport by rememberSaveable { mutableStateOf(false) }
    var managing by rememberSaveable { mutableStateOf(false) }
    val txtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importTxt(uri)
    }
    val cbzLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importComicZip(uri)
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) viewModel.importComicTree(uri)
    }
    if (showImport) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showImport = false },
            sheetState = sheetState,
            containerColor = SvTokens.Colors.Surface,
            shape = RoundedCornerShape(topStart = SvTokens.Radius.Lg, topEnd = SvTokens.Radius.Lg),
        ) {
            ImportSheet(
                onDismiss = { showImport = false },
                onImport = { mode ->
                    showImport = false
                    when (mode) {
                        ImportMode.TXT -> txtLauncher.launch(arrayOf("*/*"))
                        ImportMode.CBZ -> cbzLauncher.launch(arrayOf("*/*"))
                        ImportMode.FOLDER -> folderLauncher.launch(null)
                    }
                },
            )
        }
    }

    val textCount = state.books.count { it.kind == ShelfKind.TEXT }
    val imageCount = state.books.count { it.kind == ShelfKind.IMAGE }
    val pendingId = state.pendingRemoval?.id
    val activeBooks = state.books.filter { it.id != pendingId }
    val filtered = activeBooks.filter { b -> state.filter.kind?.let { it == b.kind } ?: true }
    val continueBook = activeBooks.firstOrNull()
    val busy = state.loading && state.books.isEmpty()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .background(SvTokens.Colors.Canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "masthead", contentType = "masthead") {
            SvMasthead(
                eyebrow = "STACKVIEW · 私人书桌",
                trailing = { SvBadge("小说 $textCount · 漫画 $imageCount", accent = true) },
            )
        }
        if (state.importingLabel != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "importing", contentType = "banner") {
                ImportBanner(label = state.importingLabel ?: "正在入栈…")
            }
        }
        if (state.pendingRemoval != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "removed", contentType = "notice") {
                SvNoticeBar(
                    message = "已从书架移除《${state.pendingRemoval?.title ?: ""}》",
                    actionLabel = "撤销",
                    onAction = { viewModel.undoRemove() },
                )
            }
        } else if (state.notice != null) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "notice", contentType = "notice") {
                SvNoticeBar(
                    message = state.notice ?: "",
                    error = state.noticeIsError,
                    actionLabel = "知道了",
                    onAction = { viewModel.clearNotice() },
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "filters", contentType = "tabs") {
            SvTabs(
                options = ShelfFilter.entries.map { it.name },
                labels = listOf(
                    "全部 ${activeBooks.size}",
                    "小说 $textCount",
                    "漫画 $imageCount",
                ),
                selected = ShelfFilter.entries.indexOf(state.filter),
                onSelect = { index ->
                    managing = false
                    viewModel.setFilter(ShelfFilter.entries[index])
                },
                modifier = Modifier.padding(horizontal = SvTokens.Size.Gutter),
            )
        }

        if (busy) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "loading", contentType = "state") {
                SvStatePane(
                    title = "正在打开书桌",
                    message = "书架马上就好。",
                    mark = false,
                    busy = true,
                )
            }
            return@LazyVerticalGrid
        }

        if (activeBooks.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty", contentType = "state") {
                EmptyShelfState(onOpenImport = { showImport = true })
            }
            return@LazyVerticalGrid
        }

        if (continueBook != null && state.filter == ShelfFilter.ALL) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "continue", contentType = "continue") {
                ContinueHero(book = continueBook, onClick = { onOpenBook(continueBook.id, continueBook.kind) })
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }, key = "shelf-head", contentType = "section") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SvTokens.Size.Gutter)
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when (state.filter) {
                        ShelfFilter.ALL -> "在栈里"
                        ShelfFilter.NOVEL -> "小说栈"
                        ShelfFilter.COMIC -> "漫画栈"
                    },
                    color = SvTokens.Colors.Ink,
                    fontSize = SvTokens.Type.SectionTitleSize,
                    lineHeight = SvTokens.Type.SectionTitleLine,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(SvTokens.Space.Sm))
                Text(
                    filtered.size.toString(),
                    color = SvTokens.Colors.Faint,
                    fontSize = SvTokens.Type.MetaSize,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.weight(1f))
                SvTextAction(
                    label = if (managing) "完成" else "整理",
                    onClick = { managing = !managing },
                    color = SvTokens.Colors.Muted,
                )
                SvPrimaryButton(label = "＋ 入栈", onClick = { showImport = true })
            }
        }

        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "filter-empty", contentType = "state") {
                SvStatePane(
                    title = "这一格还空着",
                    message = if (state.filter == ShelfFilter.COMIC) "导入 CBZ 或图片文件夹，漫画就会出现在这里。" else "导入 TXT，小说就会出现在这里。",
                    mark = false,
                    actionLabel = "入栈",
                    onAction = { showImport = true },
                )
            }
            return@LazyVerticalGrid
        }

        itemsIndexed(
            items = filtered,
            key = { _, book -> book.id },
            span = { _, _ -> GridItemSpan(1) },
            contentType = { _, book -> book.kind.name },
        ) { index, book ->
            ShelfBookCard(
                book = book,
                managing = managing,
                modifier = Modifier.padding(
                    start = if (index % 2 == 0) SvTokens.Size.Gutter else 0.dp,
                    end = if (index % 2 == 1) SvTokens.Size.Gutter else 0.dp,
                ),
                onClick = { if (!managing) onOpenBook(book.id, book.kind) },
                onRemove = { viewModel.requestRemove(book) },
            )
        }
    }
}

private enum class ImportMode { TXT, CBZ, FOLDER }

@Composable
private fun ImportSheet(
    onDismiss: () -> Unit,
    onImport: (ImportMode) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SvTokens.Size.Gutter)
            .padding(bottom = 28.dp)
            .navigationBarsPadding(),
    ) {
        Text(
            "把书放进栈里",
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.PageTitleSize,
            lineHeight = SvTokens.Type.PageTitleLine,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "原文件只读；解析与拆包都在本机完成，不会移动或改写你的书。",
            color = SvTokens.Colors.Muted,
            fontSize = SvTokens.Type.MetaSize,
            lineHeight = SvTokens.Type.MetaLine,
        )
        Spacer(Modifier.height(16.dp))
        ImportOption("TXT", "小说 TXT", "自动识别编码并按章节切分", onClick = { onImport(ImportMode.TXT) })
        ImportOption("CBZ", "漫画 CBZ / ZIP", "保留自然页序，流式解包到导入区", onClick = { onImport(ImportMode.CBZ) })
        ImportOption("DIR", "漫画图片文件夹", "读取原文件夹里的图片，不复制原件", onClick = { onImport(ImportMode.FOLDER) })
        Spacer(Modifier.height(8.dp))
        SvHairline()
        Spacer(Modifier.height(8.dp))
        SvTextAction(label = "取消", onClick = onDismiss, color = SvTokens.Colors.Muted)
    }
}

@Composable
private fun ImportOption(code: String, title: String, description: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SvTokens.Radius.Md))
            .accessibleClick(label = "$title，$description", onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(SvTokens.Radius.Sm)).background(SvTokens.Colors.Panel),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                code,
                color = SvTokens.Colors.AccentText,
                fontSize = SvTokens.Type.LabelSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(SvTokens.Space.Md))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = SvTokens.Colors.Ink,
                fontSize = SvTokens.Type.ItemTitleSize,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                description,
                color = SvTokens.Colors.Muted,
                fontSize = SvTokens.Type.MetaSize,
                lineHeight = SvTokens.Type.MetaLine,
            )
        }
        Text("›", color = SvTokens.Colors.Muted, fontSize = 20.sp)
    }
}

@Composable
private fun ImportBanner(label: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SvTokens.Size.Gutter, vertical = 4.dp)
            .clip(RoundedCornerShape(SvTokens.Radius.Md))
            .background(SvTokens.Colors.AccentSoft)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                color = SvTokens.Colors.Ink,
                fontSize = SvTokens.Type.MetaSize,
                lineHeight = SvTokens.Type.MetaLine,
                modifier = Modifier.weight(1f),
            )
            Text(
                "后台解析中",
                color = SvTokens.Colors.Muted,
                fontSize = SvTokens.Type.LabelSize,
                fontFamily = FontFamily.Monospace,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(SvTokens.Colors.PanelStrong),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.38f)
                    .height(2.dp)
                    .background(SvTokens.Colors.Accent),
            )
        }
    }
}

@Composable
private fun ContinueHero(book: ShelfBook, onClick: () -> Unit) {
    val kind = if (book.kind == ShelfKind.IMAGE) "漫画" else "小说"
    val caption = progressCaption(book)
    Column(
        modifier = Modifier
            .padding(horizontal = SvTokens.Size.Gutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(SvTokens.Radius.Lg))
            .background(SvTokens.Colors.Surface)
            .accessibleClick(label = "继续读《${book.title}》，$kind，$caption", onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "继续读 · $kind",
                color = SvTokens.Colors.AccentText,
                fontSize = SvTokens.Type.LabelSize,
                lineHeight = SvTokens.Type.LabelLine,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text("→", color = SvTokens.Colors.Action, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BookCoverThumb(book, Modifier.width(84.dp).aspectRatio(SvTokens.Size.CoverRatio))
            Spacer(Modifier.width(SvTokens.Space.Lg))
            Column(Modifier.weight(1f)) {
                Text(
                    book.title,
                    color = SvTokens.Colors.Ink,
                    fontSize = SvTokens.Type.PageTitleSize,
                    lineHeight = SvTokens.Type.PageTitleLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                val sub = when (book.kind) {
                    ShelfKind.TEXT -> (book.author ?: "本地小说") + " · " + book.chapterCount + " 章"
                    ShelfKind.IMAGE -> "漫画 · " + book.chapterCount + " 话 · " + (book.pageCountTotal ?: 0L) + " 页"
                }
                Text(
                    sub,
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                val total = book.chapterCount.coerceAtLeast(1)
                val done = (book.progress?.chapterIndex ?: 0).coerceIn(0, total)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(SvTokens.Colors.PanelStrong),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((done.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            .height(2.dp)
                            .background(SvTokens.Colors.Accent),
                    )
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    caption,
                    color = SvTokens.Colors.Action,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                )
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
private fun ShelfBookCard(
    book: ShelfBook,
    managing: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val caption = progressCaption(book)
    val kind = if (book.kind == ShelfKind.IMAGE) "漫画" else "小说"
    Box(modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SvTokens.Radius.Sm))
                .accessibleClick(
                    label = "${book.title}，$kind，$caption" + if (managing) "，整理模式" else "",
                    enabled = !managing,
                    onClick = onClick,
                )
                .padding(horizontal = 1.dp),
        ) {
            BookCoverThumb(book, Modifier.fillMaxWidth().aspectRatio(SvTokens.Size.CoverRatio))
            Spacer(Modifier.height(8.dp))
            Text(
                book.title,
                color = SvTokens.Colors.Ink,
                fontSize = SvTokens.Type.ItemTitleSize,
                lineHeight = SvTokens.Type.ItemTitleLine,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    kind,
                    color = SvTokens.Colors.AccentText,
                    fontSize = SvTokens.Type.LabelSize,
                    lineHeight = SvTokens.Type.LabelLine,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    caption,
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.LabelSize,
                    lineHeight = SvTokens.Type.LabelLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (managing) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(SvTokens.Colors.Surface.copy(alpha = 0.94f))
                    .accessibleClick(label = "移除《${book.title}》", role = Role.Button) { onRemove() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "移除",
                    color = SvTokens.Colors.Danger,
                    fontSize = SvTokens.Type.LabelSize,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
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
                bitmap = image,
                contentDescription = null,
                modifier = modifier.clip(RoundedCornerShape(SvTokens.Radius.Sm)),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
            return
        }
    }
    val paletteIndex = kotlin.math.abs(book.title.hashCode()) % CoverPalette.size
    val bg = CoverPalette[paletteIndex]
    val glyph = book.title.trim('《', '》').firstOrNull()?.toString() ?: "栈"
    Box(modifier.clip(RoundedCornerShape(SvTokens.Radius.Sm)).background(bg)) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(SvTokens.Colors.Canvas.copy(alpha = 0.22f)),
        )
        Text(
            glyph,
            color = SvTokens.Colors.OnAction,
            fontSize = 42.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.Center),
        )
        Text(
            "STACKVIEW",
            color = SvTokens.Colors.OnAction.copy(alpha = 0.74f),
            fontSize = 8.sp,
            letterSpacing = 1.4.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun EmptyShelfState(onOpenImport: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StackViewMark(Modifier.size(64.dp))
        Spacer(Modifier.height(18.dp))
        Text(
            "你的栈还空着",
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.PageTitleSize,
            lineHeight = SvTokens.Type.PageTitleLine,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "小说与漫画各占一半的书桌。\n导入自己的 TXT、CBZ 漫画包或图片文件夹，全部离线可读。",
            color = SvTokens.Colors.Muted,
            fontSize = SvTokens.Type.BodySize,
            lineHeight = SvTokens.Type.BodyLine,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        SvPrimaryButton(label = "入栈", onClick = onOpenImport, modifier = Modifier.width(148.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            "TXT · CBZ · 图片文件夹 · 原文件只读",
            color = SvTokens.Colors.Faint,
            fontSize = SvTokens.Type.LabelSize,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
