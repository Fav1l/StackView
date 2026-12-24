package app.mangastack.reader.ui.prototype

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mangastack.reader.ui.theme.*
import app.mangastack.reader.ui.OffGridMark
import app.mangastack.reader.R

/** Data used only by the M1 native prototype. Never shipped as real catalogue content. */
private data class DemoBook(
    val id: String,
    val title: String,
    val author: String,
    val glyph: String,
    val cover: Color,
    val chapterLabel: String,
    val pageIndex: Int,
    val totalPages: Int,
)

private val demoBooks = listOf(
    DemoBook("shanhai", "山海拾遗", "林栖", "山", Color(0xFFC95B36), "第 12 话 · 雾岭", 8, 24),
    DemoBook("starmap", "纸上的星图", "苏合", "纸", Color(0xFF3F6B5C), "第 6 话 · 夜航", 3, 18),
    DemoBook("nightboat", "夜航船", "闻笛", "夜", Color(0xFF455D79), "第 3 话 · 潮声", 0, 20),
    DemoBook("rainlane", "雨巷奇谭", "白榆", "雨", Color(0xFF9A6A3F), "第 1 话 · 雨落", 4, 22),
)

@Composable
fun PrototypeApp() {
    val books = remember { mutableStateListOf(*demoBooks.toTypedArray()) }
    var openBookId by remember { mutableStateOf<String?>(null) }
    var lastBookId by remember { mutableStateOf(demoBooks.first().id) }
    var tab by remember { mutableIntStateOf(0) }

    val openBook = openBookId?.let { id -> books.firstOrNull { it.id == id } }
    val continueBook = books.firstOrNull { it.id == lastBookId } ?: books.first()

    BackHandler(enabled = openBookId == null && tab != 0) { tab = 0 }

    when {
        openBook != null -> key(openBook.id) {
            ReaderScreen(
                book = openBook,
                onBack = { openBookId = null },
                onProgress = { page ->
                    val index = books.indexOfFirst { it.id == openBook.id }
                    if (index >= 0 && books[index].pageIndex != page) {
                        books[index] = books[index].copy(pageIndex = page)
                    }
                },
            )
        }
        tab != 0 -> PlaceholderTab(tab, onTab = { tab = it })
        else -> LibraryScreen(
            books = books,
            continueBook = continueBook,
            onContinue = {
                lastBookId = continueBook.id
                openBookId = continueBook.id
            },
            onOpenBook = { book ->
                lastBookId = book.id
                openBookId = book.id
            },
            onTab = { tab = it },
        )
    }
}

@Composable
private fun LibraryScreen(
    books: List<DemoBook>,
    continueBook: DemoBook,
    onContinue: () -> Unit,
    onOpenBook: (DemoBook) -> Unit,
    onTab: (Int) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Paper)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        BrandHeader()
        Spacer(Modifier.height(24.dp))
        Text(
            "PERSONAL LIBRARY · 本地书架",
            color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text("我的书架", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, lineHeight = 38.sp)
        Spacer(Modifier.height(6.dp))
        Text("把想看的故事，收进自己的栈。", color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))
        ContinueCard(book = continueBook, onClick = onContinue)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            val reading = books.filter { it.pageIndex > 0 }
            val wantToRead = books.filter { it.pageIndex == 0 }
            Text("在读 · 想读", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${reading.size} / ${wantToRead.size} · 演示数据", color = Faint, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            books.chunked(2).forEachIndexed { rowIndex, rowBooks ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowBooks.forEach { book ->
                        BookTile(book = book, modifier = Modifier.weight(1f), onClick = { onOpenBook(book) })
                    }
                    if (rowBooks.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Spacer(Modifier.height(10.dp))
        Text("本地优先 · 无账号也能开始 · 这是 M1 原型演示数据，非真实书单", color = Muted, fontSize = 10.5.sp)
        Spacer(Modifier.height(12.dp))
        BottomNav(selected = 0, onSelect = onTab)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun BrandHeader() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OffGridMark(Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("漫栈", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
            Text("MANGASTACK", color = Faint, fontSize = 8.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.1.sp)
        }
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(Green))
            Spacer(Modifier.width(6.dp))
            Text("M1 原型 · 演示", color = Ink, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun ContinueCard(book: DemoBook, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Card)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text("继续读", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Cover(book = book, modifier = Modifier.size(width = 78.dp, height = 104.dp), big = false)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(book.chapterLabel, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text("第 ${book.pageIndex + 1} / ${book.totalPages} 页", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                ProgressLine(fraction = (book.pageIndex + 0.5f) / book.totalPages)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.clip(RoundedCornerShape(50)).background(ActionPrimary).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("继续读", color = OnAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Image(
                            painter = painterResource(R.drawable.ic_m1_continue_read),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            colorFilter = ColorFilter.tint(OnAccent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookTile(book: DemoBook, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick)) {
        Cover(book = book, modifier = Modifier.fillMaxWidth().aspectRatio(0.76f), big = true)
        Spacer(Modifier.height(8.dp))
        Text(book.title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        Spacer(Modifier.height(3.dp))
        Text("${book.chapterLabel} · ${book.pageIndex + 1}/${book.totalPages} 页", color = Muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Cover(book: DemoBook, modifier: Modifier = Modifier, big: Boolean) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(book.cover)) {
        Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(if (big) 22.dp else 14.dp).clip(RoundedCornerShape(50)).background(Paper.copy(alpha = 0.22f)))
        Text(
            book.glyph,
            color = RailText,
            fontSize = if (big) 52.sp else 38.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.Center),
        )
        Text("M1 Prototype", color = RailText.copy(alpha = 0.62f), fontSize = 8.sp, letterSpacing = 1.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
    }
}

@Composable
private fun ProgressLine(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(4.dp).clip(RoundedCornerShape(50)).background(Accent))
    }
}

@Composable
private fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("书架", "搜索", "历史", "设置")
    val icons = listOf(
        R.drawable.ic_m1_bookshelf,
        R.drawable.ic_m1_search,
        R.drawable.ic_m1_list,
        R.drawable.ic_m1_tune,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) PaperDeep else Color.Transparent)
                    .clickable { onSelect(index) }.padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(icons[index]),
                    contentDescription = null,
                    modifier = Modifier.size(23.dp),
                    colorFilter = ColorFilter.tint(if (active) Ink else Muted),
                )
                Spacer(Modifier.height(3.dp))
                Text(label, color = if (active) Ink else Muted, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun PlaceholderTab(tab: Int, onTab: (Int) -> Unit) {
    val titles = listOf("书架", "搜索", "历史", "设置")
    val blurb = when (tab) {
        1 -> "搜索：本地先出、多源流式到达；证据卡与失败态是下一步重点。"
        2 -> "历史：按最近阅读时间排列；继续读为主操作，未入栈的书也保留。"
        else -> "设置：外观、阅读、缓存管理、来源管理与帮助；清缓存不删进度。"
    }
    Column(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(10.dp))
        BrandHeader()
        Spacer(Modifier.height(34.dp))
        Text(titles[tab], color = Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(blurb, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(20.dp)) {
            Column {
                Text("M1 原型占位", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(8.dp))
                Text("这一条路径已进入设计，但还没有假装做完。", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("先回到书架，试一下「继续读」与滚动阅读的闭环。", color = Muted, fontSize = 12.5.sp, lineHeight = 20.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        BottomNav(selected = tab, onSelect = onTab)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ReaderScreen(book: DemoBook, onBack: () -> Unit, onProgress: (Int) -> Unit) {
    val start = book.pageIndex.coerceIn(0, book.totalPages - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    var currentPage by remember { mutableIntStateOf(start) }
    BackHandler(onBack = onBack)
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { page ->
            if (page in 0 until book.totalPages) {
                currentPage = page
                onProgress(page)
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Ink)) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(RailSoft).clickable(onClick = onBack).padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_m1_chevron),
                    contentDescription = "返回",
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(RailText),
                )
                Spacer(Modifier.width(3.dp))
                Text("返回", color = RailText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, color = RailText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${book.chapterLabel}  ·  第 ${currentPage + 1} / ${book.totalPages} 页", color = Color(0xFF9DA397), fontSize = 11.sp)
            }
            Text("M1 原型", color = Color(0xFF7E877C), fontSize = 10.sp)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(book.totalPages) { page -> ReaderPage(book, page) }
        }
    }
}

@Composable
private fun ReaderPage(book: DemoBook, page: Int) {
    Column(Modifier.fillMaxWidth().aspectRatio(0.73f).clip(RoundedCornerShape(14.dp)).background(Card).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("第 ${page + 1} 页", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text("原型页面 · 不是实际漫画内容", color = Faint, fontSize = 9.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(0.58f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(Ink), contentAlignment = Alignment.Center) {
                Text(book.glyph, color = RailText.copy(alpha = 0.82f), fontSize = 52.sp, fontWeight = FontWeight.Medium)
            }
            Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth().weight(0.54f).clip(RoundedCornerShape(10.dp)).background(PaperDeep))
                Box(Modifier.fillMaxWidth().weight(0.46f).clip(RoundedCornerShape(10.dp)).background(Accent))
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep))
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PrototypePreview() { MangaStackTheme { PrototypeApp() } }
