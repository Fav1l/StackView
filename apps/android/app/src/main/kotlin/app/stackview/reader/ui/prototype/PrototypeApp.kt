package app.stackview.reader.ui.prototype

import android.app.Activity
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.R
import app.stackview.reader.core.NativeCore
import app.stackview.reader.ui.DeflectMark
import app.stackview.reader.ui.theme.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Prototype data only. Prose below is original demo text written for this repository. */
private data class Chapter(val title: String, val paragraphs: List<String>)

private data class BookStyle(
    val fontFamily: Int = 0, // 0 = 霞鹜文楷, 1 = 宋, 2 = 黑
    val fontSize: Int = 18,
    val lineHeight: Int = 1, // 0 = 1.6, 1 = 1.8, 2 = 2.0
    val paragraphSpacing: Int = 1, // 0 = 0.4em, 1 = 0.6em, 2 = 1.0em
    val indent: Boolean = true,
    val tone: Int = 0, // 纸白 / 暖黄 / 护眼绿 / 深灰 / 纯黑
    val immersive: Boolean = true, // open a book full-screen; tap to summon chrome
    val showSystemStatusBar: Boolean = false,
    val showProgress: Boolean = true,
    val progressScope: Int = 0, // 0 = 全书, 1 = 本章
    val progressFormat: Int = 0, // 0 = 百分比, 1 = 页码
    val pageMode: Int = 0, // 0 仿真翻页, 1 左右覆盖, 2 上下滑动, 3 无动效, 4 平移翻页
    val volumeTurn: Boolean = true,
)

private data class ReadingTone(
    val name: String,
    val bg: Color, val fg: Color, val secondary: Color, val tertiary: Color,
    val line: Color, val accent: Color, val accentText: Color, val selected: Color,
)

private val readingTones = listOf(
    ReadingTone("纸白", Color(0xFFF4F0E7), Color(0xFF1F211D), Color(0xFF555A52), Color(0xFF636860), Color(0xFFDED7C8), Color(0xFFD95C36), Color(0xFFAD4321), Color(0xFFF8E7DE)),
    ReadingTone("暖黄", Color(0xFFF3E4C3), Color(0xFF33291A), Color(0xFF6B5B3F), Color(0xFF6C5B3D), Color(0xFFDCC9A3), Color(0xFFB54A26), Color(0xFF8F3718), Color(0xFFE9D5AA)),
    ReadingTone("护眼绿", Color(0xFFD9E6CF), Color(0xFF1E2A1C), Color(0xFF4B5B47), Color(0xFF55654F), Color(0xFFC5D2BD), Color(0xFFA84422), Color(0xFF873418), Color(0xFFCADCBC)),
    ReadingTone("深灰", Color(0xFF1E211E), Color(0xFFE6E2D8), Color(0xFFB7B4A9), Color(0xFF9C9A8F), Color(0xFF343A33), Color(0xFFE8734E), Color(0xFFF08763), Color(0xFF342720)),
    ReadingTone("纯黑", Color(0xFF000000), Color(0xFFDAD7CE), Color(0xFFA9A79E), Color(0xFF8E8C84), Color(0xFF2A2A27), Color(0xFFE8734E), Color(0xFFF08763), Color(0xFF2A1C16)),
)

private val WenKaiFamily = FontFamily(Font(R.font.lxgw_wenkai_lite_regular))

private fun readerFontFamily(index: Int): FontFamily = when (index) {
    0 -> WenKaiFamily
    1 -> FontFamily.Serif
    else -> FontFamily.SansSerif
}

private data class Book(
    val id: String,
    val title: String,
    val author: String,
    val origin: String,
    val chapters: List<Chapter>,
    val chapterIndex: Int = 0,
    val scrollPx: Int = 0,
    val chapterProgress: Float = 0f,
    val style: BookStyle = BookStyle(),
)

private fun Book.overall(): Float =
    if (chapters.isEmpty()) 0f else ((chapterIndex + chapterProgress) / chapters.size).coerceIn(0f, 1f)

private fun Book.currentChapterTitle(): String =
    chapters.getOrNull(chapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)))?.title ?: "正文"

private val demoBooks = listOf(
    Book(
        id = "lamp", title = "灯下客", author = "沈砚", origin = "原创演示样章 · 本地",
        chapters = listOf(
            Chapter("第一章 灯下", listOf(
                "雨是入夜以后才落下来的。先是几滴，敲在檐角的旧铁皮上，像有人在远处试着敲门。后来雨声密了，街口的灯便一盏接一盏地亮起来。",
                "陈砚把摊开的书合上一半，抬眼看门外。那个穿灰衣的人又站在灯下，怀里抱着一只旧木匣，像昨天、也像前天一样。",
                "“等人？”陈砚问。",
                "灰衣人没有回答，只把木匣往前递了递。木头被雨水泡得发暗，铜扣却擦得很亮。",
            )),
            Chapter("第二章 旧信", listOf(
                "匣子里只有一封信，信封上没写收信人，只压着一枚褪色的邮戳。",
                "陈砚认得那个日子。三年前的今天，也是这样的雨夜。",
                "信纸很薄，展开时发出细小的声响。第一行写着：“若你读到这封信，请替我把灯留着。”",
                "他抬头时，灯下已经空了。雨还在下，檐角的水线亮得像一根细银。",
            )),
            Chapter("第三章 归途", listOf(
                "后来的许多天，陈砚都把那盏灯点到天明。",
                "街坊笑他多事，他也不辩，只说夜里总得有人守着一处亮。",
                "入秋那天，邮差送来一张没有寄信人的明信片。背面只有四个字：灯还亮着。",
                "他把它夹进那本摊开的书里，翻到夹着书签的那一页，慢慢读了下去。",
            )),
        ),
        chapterIndex = 1, scrollPx = 220, chapterProgress = 0.38f,
    ),
    Book(
        id = "north", title = "北岸来信", author = "林栖", origin = "原创演示样章 · 本地",
        chapters = listOf(
            Chapter("第一章 潮声", listOf(
                "码头每天清晨五点二十分响起第一声汽笛。",
                "许知远在那一刻醒来，听潮水退过石阶，听缆绳一下一下碰着船帮。",
                "他在这里住了七年，从未等过一封信。直到那个系着蓝头巾的邮差把信递到他手里，说：“北岸来的。”",
                "信封有盐的味道。",
            )),
            Chapter("第二章 来客", listOf(
                "信上只有一行地址，和一个名字。",
                "许知远按着地址找到那间临海的旧屋，门没有锁，窗台上放着一只盛满清水的玻璃瓶。",
                "屋主人正在修补一张渔网。她抬起头来，看了看他手里的信封，笑了：“你比信上写的，晚了三天。”",
                "这一天，北岸的潮水比往常退得更远。",
            )),
        ),
    ),
    Book(
        id = "stars", title = "纸上星河", author = "苏合", origin = "原创演示样章 · 本地",
        chapters = listOf(
            Chapter("第一章 夜航", listOf(
                "天文台的灯总比别处熄得晚。",
                "苏澄值最后一个夜班，把观测记录一页页叠好，夹进装订夹。窗外没有云，星子密得像撒了一把盐。",
                "她想起老师说过，人真正看见一颗星，是在它离开之后很久。",
                "于是她在记录本的空页上写下：今日晴，宜读旧信。",
            )),
            Chapter("第二章 微光", listOf(
                "凌晨两点，打印机吐出一张从未见过的图表。",
                "一串微弱的亮点排成弧线，像有人隔着很远的地方，用铅笔轻轻画下了一道记号。",
                "苏澄把台灯调暗，伏在桌上看了很久。",
                "窗外天将亮未亮，纸上那点微光，却像替谁把夜留住了。",
            )),
        ),
    ),
)

@Composable
fun PrototypeApp() {
    val books = remember { mutableStateListOf(*demoBooks.toTypedArray()) }
    var openBookId by remember { mutableStateOf<String?>(null) }
    var lastBookId by remember { mutableStateOf(demoBooks.first().id) }
    var tab by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val message = runCatching {
                    withContext(Dispatchers.IO) {
                        val resolver = context.contentResolver
                        val name = displayName(resolver, uri)
                        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("无法读取所选文件")
                        val json = NativeCore.importTxt(name, bytes)
                        bookFromImportJson(name, json)
                    }
                }.fold(
                    onSuccess = { book ->
                        books.add(book)
                        lastBookId = book.id
                        "已导入《${book.title}》· ${book.chapters.size} 章 · ${book.origin}"
                    },
                    onFailure = { error -> "导入失败：${error.message ?: "未知错误"}" },
                )
                notice = message
            }
        }
    }

    val openBook = openBookId?.let { id -> books.firstOrNull { it.id == id } }
    val continueBook = books.firstOrNull { it.id == lastBookId } ?: books.first()

    BackHandler(enabled = openBookId == null && tab != 0) { tab = 0 }

    when {
        openBook != null -> ReaderScreen(
            book = openBook,
            onBack = { openBookId = null },
            onProgress = { chapter, px, fraction ->
                val index = books.indexOfFirst { it.id == openBook.id }
                if (index >= 0) {
                    val current = books[index]
                    if (current.chapterIndex != chapter || current.scrollPx != px || current.chapterProgress != fraction) {
                        books[index] = current.copy(chapterIndex = chapter, scrollPx = px, chapterProgress = fraction)
                    }
                    lastBookId = current.id
                }
            },
            onStyle = { style ->
                val index = books.indexOfFirst { it.id == openBook.id }
                if (index >= 0) books[index] = books[index].copy(style = style)
            },
        )
        tab == 1 -> SourcesScreen(notice = notice, onImportLocal = { picker.launch(arrayOf("text/plain")) }, onTab = { tab = it })
        tab == 2 -> StatusScreen(onTab = { tab = it })
        else -> LibraryScreen(
            books = books,
            continueBook = continueBook,
            notice = notice,
            onDismissNotice = { notice = null },
            onContinue = {
                lastBookId = continueBook.id
                openBookId = continueBook.id
            },
            onOpenBook = { book ->
                lastBookId = book.id
                openBookId = book.id
            },
            onImport = { picker.launch(arrayOf("text/plain")) },
            onTab = { tab = it },
        )
    }
}

@Composable
private fun LibraryScreen(
    books: List<Book>,
    continueBook: Book,
    notice: String?,
    onDismissNotice: () -> Unit,
    onContinue: () -> Unit,
    onOpenBook: (Book) -> Unit,
    onImport: () -> Unit,
    onTab: (Int) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(10.dp))
            BrandHeader()
            Spacer(Modifier.height(24.dp))
            Text("PERSONAL LIBRARY · 本地书架", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            Spacer(Modifier.height(8.dp))
            Text("我的书架", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, lineHeight = 38.sp)
            Spacer(Modifier.height(6.dp))
            Text("把想读的故事，收进自己的栈。", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))
            ContinueCard(book = continueBook, onClick = onContinue)
            if (notice != null) {
                Spacer(Modifier.height(12.dp))
                NoticeCard(notice = notice, onDismiss = onDismissNotice)
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("书脊 · ${books.size} 本", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(50)).background(Ink).clickable(onClick = onImport).padding(horizontal = 13.dp, vertical = 8.dp)) {
                    Text("＋ 导入本地 TXT", color = OnAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(6.dp))
            books.forEach { book ->
                BookRow(book = book, active = book.id == continueBook.id, onClick = { onOpenBook(book) })
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(10.dp))
            Text("演示样章为原创文字；导入 TXT 由 Rust 核心解析。书架与进度目前只在内存，重启不保留。", color = Muted, fontSize = 10.5.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(14.dp))
        }
        BottomNav(selected = 0, onSelect = onTab)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BrandHeader() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DeflectMark(Modifier.size(38.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("栈View", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp)
            Text("STACKVIEW · 长篇小说阅读器", color = Faint, fontSize = 8.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.4.sp)
        }
        Row(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(Green))
            Spacer(Modifier.width(6.dp))
            Text("小说原型 · 演示", color = Ink, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun ContinueCard(book: Book, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).clickable(onClick = onClick).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("继续读", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            Spacer(Modifier.weight(1f))
            Text("章 + 位置", color = Faint, fontSize = 10.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(book.title, color = Ink, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(3.dp))
        Text("${book.author} · ${book.currentChapterTitle()}", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        ProgressLine(book.overall())
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("全书 ${(book.overall() * 100).roundToInt()}% · 第 ${book.chapterIndex + 1} / ${book.chapters.size} 章", color = Muted, fontSize = 11.5.sp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(ActionPrimary).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("回到原句  →", color = OnAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun NoticeCard(notice: String, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AmberSoft).padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(notice, color = WarningText, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text("知道了", color = WarningText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onDismiss))
    }
}

@Composable
private fun BookRow(book: Book, active: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.width(3.dp).height(44.dp).clip(RoundedCornerShape(2.dp)).background(if (active) Accent else Hairline))
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text("${book.author} · ${book.origin}", color = Muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text("${book.currentChapterTitle()} · ${(book.overall() * 100).roundToInt()}%", color = Faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text("${(book.overall() * 100).roundToInt()}%", color = AccentDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("继续  ›", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(9.dp))
        ProgressLine(book.overall())
    }
}

@Composable
private fun ProgressLine(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(3.dp).clip(RoundedCornerShape(50)).background(Accent))
    }
}

@Composable
private fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("书架", "书源", "设置")
    val icons = listOf(R.drawable.ic_m1_bookshelf, R.drawable.ic_m1_list, R.drawable.ic_m1_tune)
    Row(Modifier.fillMaxWidth().background(Paper).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) PaperDeep else Color.Transparent).clickable { onSelect(index) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(painterResource(icons[index]), contentDescription = null, modifier = Modifier.size(22.dp), colorFilter = ColorFilter.tint(if (active) Ink else Muted))
                Spacer(Modifier.height(2.dp))
                Text(label, color = if (active) Ink else Muted, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun SourcesScreen(notice: String?, onImportLocal: () -> Unit, onTab: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(10.dp))
            BrandHeader()
            Spacer(Modifier.height(24.dp))
            Text("SOURCES · 两条轨", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            Spacer(Modifier.height(8.dp))
            Text("书源", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("小说书源与漫画图源分开管理，永不混进同一个搜索结果。", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(18.dp))
            SourceCard(
                eyebrow = "TEXT · 小说轨",
                title = "开源阅读书源",
                big = "22",
                unit = "条样本",
                stats = "4 条声明式候选   ·   17 条含 JS   ·   1 条需登录",
                body = "嵌套 ruleSearch / ruleToc / ruleContent JSON；本轮完成解析、字段归一化与静态能力分级。不能把“导入成功”当作“可读”。",
            )
            Spacer(Modifier.height(12.dp))
            SourceCard(
                eyebrow = "IMAGE · 漫画轨 · 独立",
                title = "异次元图源",
                big = "848",
                unit = "条图源",
                stats = "413 条声明式候选   ·   384 条含 JS   ·   31 条规则不完整",
                body = "扁平 ruleSearchUrl / ruleBookContent 方言。它们是漫画图源，只进图源管理；绝不进入小说搜索或书架。默认全部禁用。",
            )
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).padding(16.dp)) {
                Column {
                    Text("本轮已验证 / 未验证", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                    Spacer(Modifier.height(7.dp))
                    Text("✓ 两类源文件可解析并归一化；22/22、848/848，26 项 Rust 测试通过。", color = Ink, fontSize = 12.5.sp, lineHeight = 19.sp)
                    Text("✓ 图源全部 route = Image，不进小说搜索轨。", color = Ink, fontSize = 12.5.sp, lineHeight = 19.sp)
                    Text("○ 规则执行（CSS/XPath/JSONPath/正则）与 JS 沙箱尚未接入；统计是静态审计，不是联网兼容证明。", color = Muted, fontSize = 12.5.sp, lineHeight = 19.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (notice != null) Text(notice, color = WarningText, fontSize = 11.5.sp, lineHeight = 17.sp)
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Ink).clickable(onClick = onImportLocal).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text("＋ 导入本地 TXT · 走 Rust 核心", color = OnAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
        }
        BottomNav(selected = 1, onSelect = onTab)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SourceCard(eyebrow: String, title: String, big: String, unit: String, stats: String, body: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(17.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(eyebrow, color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(4.dp))
                Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(big, color = Ink, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp)
            Spacer(Modifier.width(4.dp))
            Text(unit, color = Muted, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 5.dp))
        }
        Spacer(Modifier.height(9.dp))
        Text(stats, color = Ink, fontSize = 12.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun StatusScreen(onTab: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(10.dp))
            BrandHeader()
            Spacer(Modifier.height(24.dp))
            Text("SETTINGS · 原型状态", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            Spacer(Modifier.height(8.dp))
            Text("设置", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(17.dp)) {
                Text("已接上", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(7.dp))
                Text("本地 TXT：系统文件选择器 → JNI → Rust（编码识别 / 章节切分 / 字符偏移）。", color = Ink, fontSize = 12.5.sp, lineHeight = 20.sp)
                Text("阅读器：打开即全屏分页，点屏呼菜单；5 种翻页效果、音量键翻页、进度（全书/本章 × 百分比/页码）、状态栏开关、夜间纯黑/护眼、文楷/宋/黑、14–26 号、行距/段距/缩进、5 主题、目录；续读位置只在内存。", color = Ink, fontSize = 12.5.sp, lineHeight = 20.sp)
                Text("源：两种方言解析、归一化、能力报告（纯本地，不联网）。", color = Ink, fontSize = 12.5.sp, lineHeight = 20.sp)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(17.dp)) {
                Text("还没做（不假装已做）", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(7.dp))
                Text("EPUB / DOCX 导入；SQLite 持久化；规则执行与 JS 沙箱；书源网络搜索；图源阅读器；亮度 / 版心 / 自动阅读 / 听书。", color = Muted, fontSize = 12.5.sp, lineHeight = 20.sp)
            }
            Spacer(Modifier.height(12.dp))
            Text("平台标识「偏转 DEFLECT」：墨座 + 纸空位 + 45° 朱菱 + 琥珀回声。启动动效、空态插画与最终字标留待下一轮。", color = Muted, fontSize = 11.5.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(16.dp))
        }
        BottomNav(selected = 2, onSelect = onTab)
        Spacer(Modifier.height(8.dp))
    }
}

private const val PAGE_TITLE = 1
private const val PAGE_BODY = 0

private val pageModes = listOf("仿真翻页", "左右覆盖", "上下滑动", "无动效", "平移翻页")

private fun bodyTextStyle(style: BookStyle, tone: ReadingTone): TextStyle {
    val lineFactor = when (style.lineHeight) { 0 -> 1.6f; 2 -> 2.0f; else -> 1.8f }
    return TextStyle(
        color = tone.fg,
        fontSize = style.fontSize.sp,
        lineHeight = (style.fontSize * lineFactor).sp,
        fontFamily = readerFontFamily(style.fontFamily),
        textIndent = if (style.indent) TextIndent(firstLine = (style.fontSize * 2).sp) else null,
    )
}

private fun titleTextStyle(style: BookStyle, tone: ReadingTone): TextStyle = TextStyle(
    color = tone.fg,
    fontSize = 27.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 36.sp,
    fontFamily = readerFontFamily(style.fontFamily),
)

private fun paragraphGapDp(style: BookStyle) =
    (style.fontSize * when (style.paragraphSpacing) { 0 -> 0.4f; 2 -> 1.0f; else -> 0.6f }).dp

private fun buildProgressLabel(
    style: BookStyle,
    chapterIndex: Int,
    totalChapters: Int,
    chapterFraction: Float,
    pageIndex: Int,
    pageCount: Int,
    bookPageBefore: Int,
    bookPageTotal: Int,
): String {
    if (style.progressFormat == 0) {
        val fraction = chapterFraction.coerceIn(0f, 1f)
        return if (style.progressScope == 0) {
            val pct = (((chapterIndex + fraction) / totalChapters.coerceAtLeast(1)) * 100f).roundToInt().coerceIn(0, 100)
            "全书 $pct%"
        } else {
            val pct = (fraction * 100f).roundToInt().coerceIn(0, 100)
            "本章 $pct%"
        }
    }
    val current = pageIndex + 1
    return when {
        style.progressScope == 0 && bookPageTotal > 0 -> "全书 第 ${bookPageBefore + current} / $bookPageTotal 页"
        style.progressScope == 0 -> "全书 第 ${bookPageBefore + current} 页"
        else -> "本章 第 $current / ${pageCount.coerceAtLeast(1)} 页"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderScreen(
    book: Book,
    onBack: () -> Unit,
    onProgress: (Int, Int, Float) -> Unit,
    onStyle: (BookStyle) -> Unit,
) {
    var chapterIndex by remember(book.id) { mutableIntStateOf(book.chapterIndex.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))) }
    var showSettings by remember(book.id) { mutableStateOf(false) }
    var showChapters by remember(book.id) { mutableStateOf(false) }
    var chromeVisible by remember(book.id) { mutableStateOf(!book.style.immersive) }
    var progressLabel by remember(book.id, chapterIndex) { mutableStateOf("") }
    val style = book.style
    val toneIndex = style.tone.coerceIn(0, readingTones.lastIndex)
    val tone = readingTones[toneIndex]
    val isDarkTone = toneIndex >= 3
    val view = LocalView.current
    val toggleChrome: () -> Unit = { if (style.immersive) chromeVisible = !chromeVisible }
    BackHandler(onBack = onBack)

    LaunchedEffect(style.immersive) { chromeVisible = !style.immersive }

    DisposableEffect(isDarkTone, style.showSystemStatusBar, style.immersive) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDarkTone
            controller.isAppearanceLightNavigationBars = !isDarkTone
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            // Full-screen reading: the app chrome is hidden and, while immersive, so is the
            // gesture/navigation bar. The status bar has its own explicit immersive toggle.
            if (style.immersive) controller.hide(WindowInsetsCompat.Type.navigationBars())
            else controller.show(WindowInsetsCompat.Type.navigationBars())
            if (style.showSystemStatusBar) controller.show(WindowInsetsCompat.Type.statusBars())
            else controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.isAppearanceLightStatusBars = true
                controller.isAppearanceLightNavigationBars = true
            }
        }
    }

    val childProgress: (Int, Float, String) -> Unit = { px, fraction, label ->
        progressLabel = label
        onProgress(chapterIndex, px, fraction)
    }

    Box(Modifier.fillMaxSize().background(tone.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        key(book.id, chapterIndex) {
            PagedChapterReader(
                chapters = book.chapters,
                chapterIndex = chapterIndex,
                initialProgress = if (chapterIndex == book.chapterIndex) book.chapterProgress else 0f,
                style = style,
                tone = tone,
                volumeActive = !showSettings && !showChapters,
                onProgress = childProgress,
                onToggleChrome = toggleChrome,
                onChapter = { target -> if (target in book.chapters.indices) chapterIndex = target },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (style.showProgress && progressLabel.isNotEmpty() && !chromeVisible) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(bottom = if (chromeVisible) 100.dp else 2.dp).padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(progressLabel, color = tone.tertiary, fontSize = 10.5.sp)
            }
        }

        if (chromeVisible) {
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(tone.bg)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReaderPill("‹ 书架", tone, onBack, 13)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(book.title, color = tone.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${book.author} · ${tone.name} · ${style.fontSize} 号", color = tone.secondary, fontSize = 10.5.sp, maxLines = 1)
                    }
                    ReaderPill("目录", tone, { showChapters = true }, 13)
                    Spacer(Modifier.width(6.dp))
                    ReaderPill("Aa", tone, { showSettings = true }, 15)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(tone.bg)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    QuickToggle("夜间", toneIndex == 4, tone) { onStyle(style.copy(tone = if (toneIndex == 4) 0 else 4)) }
                    Spacer(Modifier.width(6.dp))
                    QuickToggle("护眼", toneIndex == 2, tone) { onStyle(style.copy(tone = if (toneIndex == 2) 0 else 2)) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val previous = chapterIndex > 0
                    val next = chapterIndex < book.chapters.size - 1
                    Text("← 上一章", color = if (previous) tone.fg else tone.tertiary.copy(alpha = 0.45f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = if (previous) Modifier.clickable { chapterIndex -= 1 } else Modifier)
                    Spacer(Modifier.weight(1f))
                    Text(if (style.showProgress && progressLabel.isNotEmpty()) "第 ${chapterIndex + 1} / ${book.chapters.size} 章 · $progressLabel" else "第 ${chapterIndex + 1} / ${book.chapters.size} 章", color = tone.secondary, fontSize = 11.sp)
                    Spacer(Modifier.weight(1f))
                    Text("下一章 →", color = if (next) tone.fg else tone.tertiary.copy(alpha = 0.45f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = if (next) Modifier.clickable { chapterIndex += 1 } else Modifier)
                }
            }
        }

        if (showChapters) {
            ChaptersSheet(book = book, current = chapterIndex, tone = tone, onDismiss = { showChapters = false }, onPick = { chapterIndex = it; showChapters = false })
        }
        if (showSettings) {
            ReaderSettingsSheet(style = style, tone = tone, bookTitle = book.title, onStyle = onStyle, onDismiss = { showSettings = false })
        }
    }
}

@Composable
private fun ReaderPill(label: String, tone: ReadingTone, onClick: () -> Unit, size: Int) {
    Text(label, color = tone.fg, fontSize = size.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(tone.selected).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp))
}

@Composable
private fun QuickToggle(label: String, active: Boolean, tone: ReadingTone, onClick: () -> Unit) {
    Text(label, color = if (active) tone.accentText else tone.secondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (active) tone.selected else Color.Transparent)
            .border(1.dp, if (active) tone.accent else tone.line, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp))
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChaptersSheet(book: Book, current: Int, tone: ReadingTone, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Text("目录", color = tone.fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text("${book.title} · ${book.author} · ${book.chapters.size} 章", color = tone.secondary, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 500.dp)) {
                itemsIndexed(book.chapters) { index, chapter ->
                    val selected = index == current
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) tone.selected else Color.Transparent).clickable { onPick(index) }.padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (selected) {
                            Box(Modifier.width(3.dp).height(20.dp).clip(RoundedCornerShape(2.dp)).background(tone.accent))
                            Spacer(Modifier.width(9.dp))
                        }
                        Text(chapter.title, color = tone.fg, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("%02d".format(index + 1), color = tone.tertiary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(style: BookStyle, tone: ReadingTone, bookTitle: String, onStyle: (BookStyle) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("阅读设置", color = tone.fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("完成", color = tone.accentText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp))
            }
            Text("仅本书生效 · $bookTitle", color = tone.secondary, fontSize = 11.5.sp)
            Spacer(Modifier.height(16.dp))
            SettingLabel("字体", tone)
            SegmentedRow(listOf("霞鹜文楷", "宋体", "黑体"), style.fontFamily, tone) { onStyle(style.copy(fontFamily = it)) }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SettingLabel("字号", tone, Modifier.weight(1f))
                StepButton("A−", style.fontSize > 14, tone) { onStyle(style.copy(fontSize = (style.fontSize - 1).coerceAtLeast(14))) }
                Box(Modifier.width(46.dp), contentAlignment = Alignment.Center) { Text("${style.fontSize}", color = tone.fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold) }
                StepButton("A+", style.fontSize < 26, tone) { onStyle(style.copy(fontSize = (style.fontSize + 1).coerceAtMost(26))) }
            }
            Spacer(Modifier.height(16.dp))
            SettingLabel("行距", tone)
            SegmentedRow(listOf("紧凑", "适中", "宽松"), style.lineHeight, tone) { onStyle(style.copy(lineHeight = it)) }
            Spacer(Modifier.height(16.dp))
            SettingLabel("段距", tone)
            SegmentedRow(listOf("紧凑", "适中", "宽松"), style.paragraphSpacing, tone) { onStyle(style.copy(paragraphSpacing = it)) }
            Spacer(Modifier.height(16.dp))
            SettingLabel("段首缩进", tone)
            SegmentedRow(listOf("不缩进", "缩进 2 字"), if (style.indent) 1 else 0, tone) { onStyle(style.copy(indent = it == 1)) }
            Spacer(Modifier.height(16.dp))
            SettingLabel("阅读主题", tone)
            ToneRow(style.tone, tone) { onStyle(style.copy(tone = it)) }
            Spacer(Modifier.height(8.dp))
            Text("夜间选「纯黑」：OLED 像素不发光，背景 #000000。护眼选「护眼绿」；点正文呼出菜单后也可用夜间 / 护眼快捷开关。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            Spacer(Modifier.height(16.dp))
            SettingLabel("翻页效果", tone)
            OptionGrid(pageModes, style.pageMode, tone) { onStyle(style.copy(pageMode = it)) }
            Spacer(Modifier.height(6.dp))
            Text("仿真翻页为弧形页边 + 阴影的轻量近似；上下滑动是竖向整页滑动。同一章内左右点按 / 滑动翻页，章末自动续到下一章。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(16.dp))
            SettingLabel("音量键翻页", tone)
            SegmentedRow(listOf("关闭", "开启"), if (style.volumeTurn) 1 else 0, tone) { onStyle(style.copy(volumeTurn = it == 1)) }
            Spacer(Modifier.height(6.dp))
            Text("开启后：音量＋上一页，音量−下一页；只在阅读页且未打开面板时拦截，不改变媒体音量。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            Spacer(Modifier.height(16.dp))
            SettingLabel("阅读进度", tone)
            SegmentedRow(listOf("隐藏", "显示"), if (style.showProgress) 1 else 0, tone) { onStyle(style.copy(showProgress = it == 1)) }
            Spacer(Modifier.height(12.dp))
            SettingLabel("进度范围", tone)
            SegmentedRow(listOf("全书", "本章"), style.progressScope, tone) { onStyle(style.copy(progressScope = it)) }
            Spacer(Modifier.height(12.dp))
            SettingLabel("进度格式", tone)
            SegmentedRow(listOf("百分比", "页码"), style.progressFormat, tone) { onStyle(style.copy(progressFormat = it)) }
            Spacer(Modifier.height(6.dp))
            Text("例如「全书 43%」或「本章 第 2 / 9 页」。页码按当前字号与屏幕重新分页后计算。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            Spacer(Modifier.height(16.dp))
            SettingLabel("全屏模式", tone)
            SegmentedRow(listOf("关闭", "开启"), if (style.immersive) 1 else 0, tone) { onStyle(style.copy(immersive = it == 1)) }
            Spacer(Modifier.height(6.dp))
            Text("开启：打开书即隐藏顶 / 底栏，只留正文和可选进度；点屏幕中间呼出菜单。关闭：顶 / 底栏常驻。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(16.dp))
            SettingLabel("显示系统状态栏", tone)
            SegmentedRow(listOf("隐藏", "显示"), if (style.showSystemStatusBar) 1 else 0, tone) { onStyle(style.copy(showSystemStatusBar = it == 1)) }
            Spacer(Modifier.height(6.dp))
            Text("开启为沉浸式状态栏：透明叠在书页上，图标随阅读主题自动变亮 / 变暗；关闭则连手势条一起全屏隐藏。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("恢复默认", color = tone.secondary, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onStyle(BookStyle()) }.padding(horizontal = 10.dp, vertical = 7.dp))
                Spacer(Modifier.weight(1f))
                Text("亮度 · 版心后续加入", color = tone.tertiary, fontSize = 11.sp)
            }
        }
    }
}

/** 3-column choice grid for the five page-turn modes (wraps 3 + 2). */
@Composable
private fun OptionGrid(options: List<String>, selected: Int, tone: ReadingTone, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(3).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { column, label ->
                    val index = rowIndex * 3 + column
                    val active = index == selected
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) tone.selected else tone.bg).border(1.dp, if (active) tone.accent else tone.line, RoundedCornerShape(12.dp)).clickable { onSelect(index) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) tone.fg else tone.secondary, fontSize = 12.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SettingLabel(text: String, tone: ReadingTone, modifier: Modifier = Modifier) {
    Text(text, color = tone.secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, modifier = modifier.padding(bottom = 7.dp))
}

@Composable
private fun SegmentedRow(options: List<String>, selected: Int, tone: ReadingTone, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) tone.selected else tone.bg).border(1.dp, if (active) tone.accent else tone.line, RoundedCornerShape(12.dp)).clickable { onSelect(index) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (active) tone.fg else tone.secondary, fontSize = 12.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, tone: ReadingTone, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(tone.selected).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) tone.fg else tone.tertiary.copy(alpha = 0.45f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ToneRow(selected: Int, tone: ReadingTone, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        readingTones.forEachIndexed { index, item ->
            Column(Modifier.weight(1f).clickable { onSelect(index) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(item.bg).border(if (index == selected) 2.dp else 1.dp, if (index == selected) item.accentText else item.line, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    if (index == selected) Text("✓", color = item.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Text(item.name, color = if (index == selected) tone.fg else tone.secondary, fontSize = 10.5.sp, fontWeight = if (index == selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

private data class ReaderLine(
    val text: String,
    val kind: Int,
    val gapBeforePx: Int,
    val start: Int,
    val heightPx: Int,
)

private data class ReaderPage(val lines: List<ReaderLine>, val startOffset: Int)

private fun eyebrowTextStyle(tone: ReadingTone) = TextStyle(
    color = tone.accentText,
    fontSize = 10.5.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 1.1.sp,
    lineHeight = 16.sp,
)

private fun footerTextStyle(tone: ReadingTone) = TextStyle(
    color = tone.tertiary,
    fontSize = 11.sp,
    lineHeight = 18.sp,
)

private fun lineStyleFor(kind: Int, style: BookStyle, tone: ReadingTone): TextStyle = when (kind) {
    PAGE_TITLE -> titleTextStyle(style, tone)
    2 -> eyebrowTextStyle(tone)
    3 -> footerTextStyle(tone)
    else -> bodyTextStyle(style, tone).copy(textIndent = null)
}

/**
 * Measures a chapter into real screens. Chapter title, body lines and the closing note
 * become immutable line snapshots, so turning a page needs no reflow and never splits a line.
 * The last line of a paragraph streams to the next page without repeating the first-line indent.
 */
private fun lineHeightPxFor(kind: Int, style: BookStyle, density: Density): Int {
    val lineSp = when (kind) {
        PAGE_TITLE -> 36f
        2 -> 16f
        3 -> 18f
        else -> style.fontSize * when (style.lineHeight) { 0 -> 1.6f; 2 -> 2.0f; else -> 1.8f }
    }
    return with(density) { lineSp.sp.toPx().roundToInt().coerceAtLeast(1) }
}

private fun paginateChapter(
    chapter: Chapter,
    chapterNumber: Int,
    totalChapters: Int,
    style: BookStyle,
    tone: ReadingTone,
    widthPx: Int,
    heightPx: Int,
    measurer: TextMeasurer,
    density: Density,
): List<ReaderPage> {
    if (widthPx <= 1 || heightPx <= 1) return emptyList()
    val lines = ArrayList<ReaderLine>()
    var charCursor = 0

    fun addBlock(text: String, textStyle: TextStyle, kind: Int, gapBeforeDp: Dp) {
        if (text.isEmpty()) return
        val layout = measurer.measure(
            text = AnnotatedString(text),
            style = textStyle,
            constraints = Constraints(maxWidth = widthPx),
        )
        val gapBeforePx = with(density) { gapBeforeDp.roundToPx() }
        // A single-line Text ignores TextStyle.lineHeight on Android, so we render each
        // measured line inside a fixed-height box and paginate against the same height.
        val lineHeight = lineHeightPxFor(kind, style, density)
        for (lineIndex in 0 until layout.lineCount) {
            val lineStart = layout.getLineStart(lineIndex)
            val lineEnd = layout.getLineEnd(lineIndex, visibleEnd = true)
            if (lineEnd <= lineStart) continue
            lines += ReaderLine(
                text = text.substring(lineStart, lineEnd),
                kind = kind,
                gapBeforePx = if (lineIndex == 0) gapBeforePx else 0,
                start = charCursor + lineStart,
                heightPx = lineHeight,
            )
        }
        charCursor += text.length + 1
    }

    addBlock("第 $chapterNumber / $totalChapters 章", eyebrowTextStyle(tone), 2, 0.dp)
    addBlock(chapter.title, titleTextStyle(style, tone), PAGE_TITLE, 8.dp)
    var firstParagraph = true
    for (paragraph in chapter.paragraphs) {
        if (paragraph.isBlank()) continue
        val text = if (style.indent) "\u3000\u3000$paragraph" else paragraph
        val gap = if (firstParagraph) 20.dp else paragraphGapDp(style)
        addBlock(text, bodyTextStyle(style, tone).copy(textIndent = null), PAGE_BODY, gap)
        firstParagraph = false
    }
    val closing = if (chapterNumber >= totalChapters) "本章完 · 已是最后一章" else "本章完 · 再翻一页读下一章"
    addBlock(closing, footerTextStyle(tone), 3, 22.dp)

    val pages = ArrayList<ReaderPage>()
    var current = ArrayList<ReaderLine>()
    var used = 0
    for (line in lines) {
        val gap = if (current.isEmpty()) 0 else line.gapBeforePx
        if (current.isNotEmpty() && used + gap + line.heightPx > heightPx) {
            pages += ReaderPage(current, current.first().start)
            current = ArrayList()
            used = 0
        }
        if (current.isNotEmpty()) used += line.gapBeforePx
        current += line
        used += line.heightPx
    }
    if (current.isNotEmpty()) pages += ReaderPage(current, current.first().start)
    // Never strand the closing note alone on an otherwise empty page.
    if (pages.size > 1 && pages.last().lines.all { it.kind == 3 }) pages.removeAt(pages.lastIndex)
    return pages
}

/** A curved page edge used by the simulated (仿真) turn. Direction +1 peels the old page
 * from right to left; -1 reverses it. This is a lightweight paper-turn approximation, not
 * a full physical page-curl shader. */
private class PageCurlShape(private val direction: Int, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val p = progress.coerceIn(0f, 1f)
        val path = Path()
        if (direction >= 0) {
            val edge = w * (1f - p)
            path.moveTo(0f, 0f)
            path.lineTo(edge, 0f)
            path.cubicTo(edge - w * 0.055f, h * 0.30f, edge + w * 0.045f, h * 0.68f, edge - w * 0.02f, h)
            path.lineTo(0f, h)
            path.close()
        } else {
            val edge = w * p
            path.moveTo(w, 0f)
            path.lineTo(edge, 0f)
            path.cubicTo(edge + w * 0.055f, h * 0.30f, edge - w * 0.045f, h * 0.68f, edge + w * 0.02f, h)
            path.lineTo(w, h)
            path.close()
        }
        return Outline.Generic(path)
    }
}

@Composable
private fun PageCurlShade(direction: Int, progress: () -> Float, pageWidth: Float, pageHeight: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val p = progress().coerceIn(0f, 1f)
        val edge = if (direction >= 0) pageWidth * (1f - p) else pageWidth * p
        val band = pageWidth * 0.14f
        if (direction >= 0) {
            val left = (edge - band).coerceAtLeast(0f)
            val right = edge.coerceAtMost(pageWidth)
            if (right - left > 0.5f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)),
                        startX = left,
                        endX = right,
                    ),
                    topLeft = Offset(left, 0f),
                    size = Size(right - left, pageHeight),
                )
            }
        } else {
            val left = edge.coerceIn(0f, pageWidth)
            val right = (edge + band).coerceAtMost(pageWidth)
            if (right - left > 0.5f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent),
                        startX = left,
                        endX = right,
                    ),
                    topLeft = Offset(left, 0f),
                    size = Size(right - left, pageHeight),
                )
            }
        }
    }
}

@Composable
private fun PageContent(page: ReaderPage?, style: BookStyle, tone: ReadingTone, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Column(modifier.fillMaxSize().background(tone.bg).padding(horizontal = 24.dp).padding(top = 26.dp, bottom = 54.dp)) {
        page?.lines?.forEachIndexed { index, line ->
            if (index > 0 && line.gapBeforePx > 0) {
                Spacer(Modifier.height(with(density) { line.gapBeforePx.toDp() }))
            }
            val lineStyle = lineStyleFor(line.kind, style, tone)
            Box(Modifier.fillMaxWidth().height(with(density) { line.heightPx.toDp() })) {
                Text(
                    text = line.text,
                    style = lineStyle,
                    lineHeight = lineStyle.lineHeight,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

/**
 * Full-screen paged reader. It owns page math, tap/drag zones, the five page-turn looks and
 * hardware volume keys. The page is the unit; a page turn reports chapter progress upward.
 */
@Composable
private fun PagedChapterReader(
    chapters: List<Chapter>,
    chapterIndex: Int,
    initialProgress: Float,
    style: BookStyle,
    tone: ReadingTone,
    volumeActive: Boolean,
    onProgress: (Int, Float, String) -> Unit,
    onToggleChrome: () -> Unit,
    onChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier.background(tone.bg).clipToBounds()) {
        val horizontalPadPx = with(density) { 24.dp.roundToPx() }
        val topPadPx = with(density) { 26.dp.roundToPx() }
        val bottomPadPx = with(density) { 54.dp.roundToPx() }
        val pageWidthPx = (constraints.maxWidth - horizontalPadPx * 2).coerceAtLeast(1)
        val pageHeightPx = (constraints.maxHeight - topPadPx - bottomPadPx).coerceAtLeast(1)
        val pageWidth = constraints.maxWidth.toFloat()
        val pageHeight = constraints.maxHeight.toFloat()
        val chapter = chapters[chapterIndex]

        val pages = remember(chapterIndex, style, pageWidthPx, pageHeightPx, density) {
            paginateChapter(chapter, chapterIndex + 1, chapters.size, style, tone, pageWidthPx, pageHeightPx, measurer, density)
        }
        // Whole-book page numbers need every chapter measured. Keep that work bounded so a
        // huge imported book cannot freeze the UI; past the cap the label falls back to chapter pages.
        val pageCounts = remember(chapters, style, pageWidthPx, pageHeightPx, density) {
            if (style.progressFormat == 1 && style.progressScope == 0 && chapters.size <= 40) {
                chapters.mapIndexed { index, item ->
                    paginateChapter(item, index + 1, chapters.size, style, tone, pageWidthPx, pageHeightPx, measurer, density).size.coerceAtLeast(1)
                }
            } else null
        }
        val bookPageTotal = pageCounts?.sum() ?: 0
        val bookPageBefore = pageCounts?.take(chapterIndex)?.sum() ?: 0

        val startPage = if (pages.isEmpty() || initialProgress <= 0f) 0
            else (ceil(initialProgress.toDouble() * pages.size).toInt() - 1).coerceIn(0, pages.lastIndex)
        val initialAnchor = pages.getOrNull(startPage)?.startOffset ?: 0
        var anchor by remember(chapterIndex) { mutableIntStateOf(initialAnchor) }
        val pageIndex = if (pages.isEmpty()) 0
            else pages.indexOfLast { it.startOffset <= anchor }.coerceIn(0, pages.lastIndex)

        var turning by remember(chapterIndex) { mutableStateOf(false) }
        var turnTo by remember(chapterIndex) { mutableIntStateOf(-1) }
        var turnDir by remember(chapterIndex) { mutableIntStateOf(1) }
        val turnAnim = remember(chapterIndex) { Animatable(0f) }

        val requestTurn: (Boolean) -> Unit = { forward ->
            if (!turning) {
                val direction = if (forward) 1 else -1
                val target = pageIndex + direction
                if (target in pages.indices) {
                    if (style.pageMode == 3) {
                        anchor = pages[target].startOffset
                    } else {
                        turning = true
                        turnTo = target
                        turnDir = direction
                        scope.launch {
                            turnAnim.snapTo(0f)
                            turnAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = if (style.pageMode == 0) 420 else 280,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                            anchor = pages[target].startOffset
                            turning = false
                            turnTo = -1
                        }
                    }
                } else {
                    val nextChapter = chapterIndex + direction
                    if (nextChapter in chapters.indices) onChapter(nextChapter)
                }
            }
        }
        val currentTurn by rememberUpdatedState(requestTurn)
        val currentToggle by rememberUpdatedState(onToggleChrome)

        LaunchedEffect(chapterIndex, pageIndex, pages, style.progressScope, style.progressFormat, bookPageTotal, bookPageBefore) {
            if (pages.isNotEmpty()) {
                val fraction = (pageIndex + 1).toFloat() / pages.size
                val label = buildProgressLabel(style, chapterIndex, chapters.size, fraction, pageIndex, pages.size, bookPageBefore, bookPageTotal)
                onProgress(pageIndex, fraction, label)
            }
        }

        DisposableEffect(style.volumeTurn, volumeActive) {
            val active = style.volumeTurn && volumeActive
            VolumeKeyGate.enabled = active
            if (active) {
                VolumeKeyGate.onTurn = { keyCode -> currentTurn(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) }
            } else {
                VolumeKeyGate.onTurn = null
            }
            onDispose {
                VolumeKeyGate.enabled = false
                VolumeKeyGate.onTurn = null
            }
        }

        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { position ->
                        val fraction = position.x / size.width.toFloat().coerceAtLeast(1f)
                        when {
                            fraction < 0.30f -> currentTurn(false)
                            fraction > 0.70f -> currentTurn(true)
                            else -> currentToggle()
                        }
                    })
                }
                .pointerInput(style.pageMode) {
                    var totalX = 0f
                    var totalY = 0f
                    val threshold = 56.dp.toPx()
                    detectDragGestures(
                        onDragStart = { totalX = 0f; totalY = 0f },
                        onDragCancel = { totalX = 0f; totalY = 0f },
                        onDragEnd = {
                            if (style.pageMode == 2) {
                                if (totalY < -threshold) currentTurn(true)
                                else if (totalY > threshold) currentTurn(false)
                            } else {
                                if (totalX < -threshold) currentTurn(true)
                                else if (totalX > threshold) currentTurn(false)
                            }
                        },
                        onDrag = { change, amount ->
                            totalX += amount.x
                            totalY += amount.y
                            change.consume()
                        },
                    )
                },
        ) {
            if (!turning || turnTo !in pages.indices) {
                PageContent(pages.getOrNull(pageIndex), style, tone, Modifier.fillMaxSize())
            } else {
                when (style.pageMode) {
                    0 -> {
                        PageContent(pages[turnTo], style, tone, Modifier.fillMaxSize())
                        PageContent(
                            pages[pageIndex], style, tone,
                            Modifier.fillMaxSize().graphicsLayer {
                                clip = true
                                shape = PageCurlShape(turnDir, turnAnim.value)
                            },
                        )
                        PageCurlShade(turnDir, { turnAnim.value }, pageWidth, pageHeight)
                    }
                    1 -> {
                        PageContent(pages[pageIndex], style, tone, Modifier.fillMaxSize())
                        PageContent(
                            pages[turnTo], style, tone,
                            Modifier.fillMaxSize().graphicsLayer { translationX = (1f - turnAnim.value) * pageWidth * turnDir },
                        )
                    }
                    2 -> {
                        PageContent(
                            pages[pageIndex], style, tone,
                            Modifier.fillMaxSize().graphicsLayer { translationY = -turnAnim.value * pageHeight * turnDir },
                        )
                        PageContent(
                            pages[turnTo], style, tone,
                            Modifier.fillMaxSize().graphicsLayer { translationY = (1f - turnAnim.value) * pageHeight * turnDir },
                        )
                    }
                    else -> {
                        PageContent(
                            pages[pageIndex], style, tone,
                            Modifier.fillMaxSize().graphicsLayer { translationX = -turnAnim.value * pageWidth * turnDir },
                        )
                        PageContent(
                            pages[turnTo], style, tone,
                            Modifier.fillMaxSize().graphicsLayer { translationX = (1f - turnAnim.value) * pageWidth * turnDir },
                        )
                    }
                }
            }
        }
    }
}

private fun charOffsetToUtf16(text: String, charOffset: Int): Int {
    val total = text.codePointCount(0, text.length)
    val safe = charOffset.coerceIn(0, total)
    return text.offsetByCodePoints(0, safe)
}

private fun bookFromImportJson(filename: String, json: String): Book {
    val root = JSONObject(json)
    if (root.has("error")) throw IllegalArgumentException(root.optString("error", "Rust 导入失败"))
    val text = root.getString("text")
    val title = root.optString("title").ifBlank { filename.substringBeforeLast('.') }
    val encoding = root.optString("encoding", "UTF-8")
    val array = root.getJSONArray("chapters")
    val chapters = (0 until array.length()).map { index ->
        val obj = array.getJSONObject(index)
        val chapterTitle = obj.getString("title")
        val start = charOffsetToUtf16(text, obj.optInt("start_char", 0))
        val end = charOffsetToUtf16(text, obj.optInt("end_char", root.optInt("char_count", text.length)))
        val raw = text.substring(start, end).trim()
        val lines = raw.lines()
        val body = if (lines.firstOrNull()?.trim() == chapterTitle) lines.drop(1) else lines
        Chapter(chapterTitle, body.map { it.trim() }.filter { it.isNotEmpty() })
    }
    return Book(
        id = "import-${System.nanoTime()}",
        title = title,
        author = "本地导入",
        origin = "本地 TXT · $encoding",
        chapters = if (chapters.isEmpty()) listOf(Chapter("全文", listOf(text))) else chapters,
    )
}

private fun displayName(resolver: ContentResolver, uri: Uri): String {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0) {
                val name = cursor.getString(column)
                if (!name.isNullOrBlank()) return name
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "导入的书.txt"
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PrototypePreview() { StackViewTheme { PrototypeApp() } }
