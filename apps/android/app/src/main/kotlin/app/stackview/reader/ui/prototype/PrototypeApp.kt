package app.stackview.reader.ui.prototype

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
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
import app.stackview.reader.ui.StackViewMark
import app.stackview.reader.ui.theme.*
import ptq.mpga.ptqbookpageview.widget.PTQBookPageView
import ptq.mpga.ptqbookpageview.widget.PTQBookPageViewConfig
import ptq.mpga.ptqbookpageview.widget.PTQBookPageViewState
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.ceil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Prototype data only. Prose below is original demo text written for this repository. */
private data class Chapter(val title: String, val paragraphs: List<String>)

private data class BookStyle(
    val fontFamily: Int = 0, // 0 = 霞鹜文楷, 1 = 宋, 2 = 黑
    val fontSize: Int = 18,
    val lineHeight: Float = 1.8f, // multiplier: 1.8 means 1.8x font size
    val paragraphSpacing: Float = 0.4f, // em; 0.4 chosen from CLREQ/reading-ergonomics (Chinese books often use indent only)
    val indent: Boolean = true,
    val tone: Int = 0, // 纸白 / 暖黄 / 青绿 / 深灰 / 纯黑
    val immersive: Boolean = true, // open a book full-screen; tap to summon chrome
    val showSystemStatusBar: Boolean = false,
    val showProgress: Boolean = true,
    val progressScope: Int = 0, // 0 = 全书, 1 = 本章
    val progressFormat: Int = 0, // 0 = 百分比, 1 = 页码
    val pageMode: Int = 0, // 0 仿真翻页, 1 左右覆盖, 2 上下滑动, 3 无动效, 4 平移翻页
    val volumeTurn: Boolean = true,
    val followSystemBrightness: Boolean = false,
    val brightness: Float = 1f, // 1 = full brightness; lower dims reader content via overlay
    val marginTopDp: Float = 26f,
    val marginBottomDp: Float = 54f,
    val marginHorizontalDp: Float = 24f,
    val customBg: Long = 0L, // iReader custom_color_bg_array ARGB; 0 = not set
    val customFg: Long = 0L, // iReader custom_color_font_array ARGB; 0 = not set
    val showPageEdges: Boolean = true, // iReader paper-page edge shading switch
)

private data class ReadingTone(
    val name: String,
    val bg: Color, val fg: Color, val secondary: Color, val tertiary: Color,
    val line: Color, val accent: Color, val accentText: Color, val selected: Color,
    val texture: Int = 0, // 1 = original procedural aged-paper grain (iReader paper.jpg preset)
)

// The five quick-panel presets, matched to iReader: 纸白/羊皮纸/米灰/护眼绿/夜墨.
// 纸白 #F6F5F3 = theme_bg2; 米灰 #E6DED5 = theme_bg1; 护眼绿 #CCDBBF = theme_bg_huyan;
// 夜墨 #393435 = theme_bg3. 羊皮纸 is the textured paper.jpg preset: the background is
// NOT a flat colour (screenshot mean 232.5/216.2/182.5, sigma 4.5-5.0). texture=1 draws
// our own procedural grain (res/drawable-nodpi/reader_paper_grain.jpg), not the APK image.
private val readingTones = listOf(
    ReadingTone("纸白", Color(0xFFF6F5F3), Color(0xFF3A3938), Color(0xFF5D5C58), Color(0xFF6D6C67), Color(0xFFDDDCD8), Color(0xFFD95C36), Color(0xFFAD4321), Color(0xFFECEBE7)),
    ReadingTone("羊皮纸", Color(0xFFE9D9B7), Color(0xFF3D3A32), Color(0xFF57524A), Color(0xFF5E5951), Color(0xFFD2C29D), Color(0xFFB54A26), Color(0xFF8C3D1A), Color(0xFFDECFAF), texture = 1),
    ReadingTone("米灰", Color(0xFFE6DED5), Color(0xFF524F4C), Color(0xFF5A5651), Color(0xFF635E58), Color(0xFFD4CCC3), Color(0xFFB54A26), Color(0xFF8C3D1A), Color(0xFFDBD2C8)),
    ReadingTone("护眼绿", Color(0xFFCCDBBF), Color(0xFF323B32), Color(0xFF475547), Color(0xFF4F5B4E), Color(0xFFB9C9AC), Color(0xFFA84422), Color(0xFF8C3D1A), Color(0xFFC1D1B3)),
    ReadingTone("夜墨", Color(0xFF393435), Color(0xFFE6E0D7), Color(0xFFB5ADA4), Color(0xFFA79E93), Color(0xFF4A4444), Color(0xFFE8734E), Color(0xFFF08763), Color(0xFF4A3F3D)),
)

// iReader 8.7.5.2 built-in 「更多背景」 palette, in APK order.
// resource array/custom_color_font_array (19) and array/custom_color_bg_array (19).
private val ireaderFontColors = longArrayOf(
    0xFF374234, 0xFF44393A, 0xFF454039, 0xFF484848, 0xFF212936, 0xFF271010, 0xFF000000, 0xFFFFFAFA,
    0xFFE2DBD2, 0xFFD9C7C2, 0xFFDCDFCE, 0xFFD0DFD1, 0xFFB8D2CF, 0xFFC0C0C0, 0xFF8C8C8C, 0xFF666666,
    0xFF5F5353, 0xFF3D4E4E, 0xFF1F4353,
)
private val ireaderBgColors = longArrayOf(
    0xFF816768, 0xFF7C7364, 0xFF5E5E5E, 0xFF20321A, 0xFF333333, 0xFF321010, 0xFF000000, 0xFFFFFAFA,
    0xFFC0C0C0, 0xFFDBD1C5, 0xFFC5BBAE, 0xFFCACBBB, 0xFFBACABD, 0xFFB5BA9A, 0xFFB69B94, 0xFF688080,
    0xFF6B7D65, 0xFF596476, 0xFF001623,
)

private fun relativeLuminance(color: Color): Float {
    fun channel(v: Float): Float = if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) + 0.0722f * channel(color.blue)
}

private fun contrastRatio(a: Color, b: Color): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** Pick the most readable built-in iReader font colour for a custom background. */
private fun defaultInkFor(bg: Color): Long = ireaderFontColors.maxByOrNull { contrastRatio(Color(it), bg) } ?: 0xFF374234L

private fun readerToneFor(style: BookStyle): ReadingTone {
    val base = readingTones[style.tone.coerceIn(0, readingTones.lastIndex)]
    if (style.customBg == 0L && style.customFg == 0L) return base
    val paper = readingTones[0]
    val bg = if (style.customBg != 0L) Color(style.customBg) else paper.bg
    val fg = when {
        style.customFg != 0L -> Color(style.customFg)
        style.customBg != 0L -> Color(defaultInkFor(bg))
        else -> base.fg
    }
    val dark = relativeLuminance(bg) < 0.5f
    return ReadingTone(
        name = "自选",
        bg = bg, fg = fg,
        secondary = fg.copy(alpha = 0.72f),
        tertiary = fg.copy(alpha = 0.58f),
        line = fg.copy(alpha = 0.18f),
        accent = if (dark) Color(0xFFE8734E) else Color(0xFFD95C36),
        accentText = if (dark) Color(0xFFF08763) else Color(0xFFAD4321),
        selected = fg.copy(alpha = 0.10f),
    )
}

// Convert the measured edge RGB (over the #F6F5F3 paper) to a darkening alpha.
// Drawing that alpha over the current background keeps the iReader edge exactly for
// paper and lets the same texture adapt to the built-in colour palette.
private fun edgeDarkAlpha(argb: Long): Float {
    val r = ((argb shr 16) and 0xFF).toFloat() / 246f
    val g = ((argb shr 8) and 0xFF).toFloat() / 245f
    val b = (argb and 0xFF).toFloat() / 243f
    return (1f - (r + g + b) / 3f).coerceIn(0f, 1f)
}

private val WenKaiFamily = FontFamily(Font(R.font.lxgw_wenkai_lite_regular))

private fun readerFontFamily(index: Int): FontFamily = when (index) {
    0 -> WenKaiFamily
    1 -> FontFamily.Serif
    else -> FontFamily.SansSerif
}

private data class Bookmark(
    val chapterIndex: Int,
    val fraction: Float,
    val chapterTitle: String,
    val excerpt: String,
    val createdAt: Long,
)

internal data class EyeCareSettings(
    val enabled: Boolean = false,
    val temperatureK: Int = 1500,
    val blueFilterPct: Int = 25,
    val backlightDimPct: Int = 5,
)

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
    val bookmarks: List<Bookmark> = emptyList(),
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
    var eyeCare by remember { mutableStateOf(EyeCareSettings()) }
    EyeCareOverlayEffect(eyeCare)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            notice = "正在导入本地 TXT…"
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

    if (openBook != null) {
        key(openBook.id) {
            ReaderScreen(
                book = openBook,
                onBack = { openBookId = null },
                eyeCare = eyeCare,
                onEyeCare = { eyeCare = it },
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
                onBookmarkAdd = { bookmark ->
                    val index = books.indexOfFirst { it.id == openBook.id }
                    if (index >= 0) books[index] = books[index].copy(bookmarks = books[index].bookmarks + bookmark)
                },
                onBookmarkRemove = { bookmark ->
                    val index = books.indexOfFirst { it.id == openBook.id }
                    if (index >= 0) books[index] = books[index].copy(
                        bookmarks = books[index].bookmarks.filterNot { it.createdAt == bookmark.createdAt }
                    )
                },
            )
        }
    } else {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) },
            label = "rootTabs",
            modifier = Modifier.fillMaxSize(),
        ) { activeTab ->
            when (activeTab) {
                1 -> SourcesScreen(notice = notice, onImportLocal = { picker.launch(arrayOf("text/plain")) }, onTab = { tab = it })
                2 -> StatusScreen(onTab = { tab = it })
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
            Text("把想看的故事，收进自己的栈。", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            ContinueCard(book = continueBook, onClick = onContinue)
            if (notice != null) {
                Spacer(Modifier.height(12.dp))
                NoticeCard(notice = notice, onDismiss = onDismissNotice)
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("在栈里", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text("${books.size} 本", color = Faint, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(50)).background(Ink).clickable(onClick = onImport).padding(horizontal = 13.dp, vertical = 8.dp)) {
                    Text("＋ 导入本地 TXT", color = OnAccent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                books.chunked(2).forEach { rowBooks ->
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
            Text("演示样章为原创文字；导入 TXT 由 Rust 核心解析。书架与进度目前只在内存，重启不保留。", color = Muted, fontSize = 10.5.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(12.dp))
        }
        BottomNav(selected = 0, onSelect = onTab)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BrandHeader() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StackViewMark(Modifier.size(38.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("栈View", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp)
            Text("STACKVIEW · 漫画 · 小说", color = Faint, fontSize = 8.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.4.sp)
        }
        Row(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(Green))
            Spacer(Modifier.width(6.dp))
            Text("本地书架 · 离线可读", color = Ink, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ContinueCard(book: Book, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).border(1.dp, Hairline, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(16.dp)) {
        Text("继续读", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            BookCover(book = book, modifier = Modifier.size(width = 78.dp, height = 104.dp), big = false)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text("${book.author} · ${book.currentChapterTitle()}", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text("第 ${book.chapterIndex + 1} / ${book.chapters.size} 章 · 全书 ${(book.overall() * 100).roundToInt()}%", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(9.dp))
                ProgressLine(book.overall())
                Spacer(Modifier.height(10.dp))
                Box(Modifier.clip(RoundedCornerShape(50)).background(ActionPrimary).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("继续读  →", color = OnAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun BookTile(book: Book, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick)) {
        BookCover(book = book, modifier = Modifier.fillMaxWidth().aspectRatio(0.76f), big = true)
        Spacer(Modifier.height(8.dp))
        Text(book.title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        Spacer(Modifier.height(3.dp))
        Text("${book.currentChapterTitle()} · ${(book.overall() * 100).roundToInt()}%", color = Muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BookCover(book: Book, modifier: Modifier = Modifier, big: Boolean) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(coverColorFor(book))) {
        Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(if (big) 22.dp else 14.dp).clip(RoundedCornerShape(50)).background(Paper.copy(alpha = 0.22f)))
        Text(
            coverGlyphFor(book),
            color = RailText,
            fontSize = if (big) 52.sp else 38.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.Center),
        )
        Text("STACKVIEW", color = RailText.copy(alpha = 0.62f), fontSize = 8.sp, letterSpacing = 1.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
    }
}

private fun coverColorFor(book: Book): Color = when (book.title.trim('《', '》')) {
    "灯下客" -> Color(0xFFC95B36)
    "北岸来信" -> Color(0xFF3F6B5C)
    "纸上星河" -> Color(0xFF455D79)
    else -> listOf(
        Color(0xFF9A6A3F), Color(0xFF7A4B5A), Color(0xFF4E5F3A),
        Color(0xFF6B4C7A), Color(0xFF2F5D62), Color(0xFF8A5A44),
    )[((book.id.hashCode() and 0x7fffffff) % 6)]
}

private fun coverGlyphFor(book: Book): String =
    book.title.trim('《', '》').firstOrNull()?.toString() ?: "书"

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
                Text("阅读器：书架=旧 M1 漫画风 2 列封面网格；全屏分页+内联菜单（滑杆/目录/亮度/夜间/设置）：亮度与设置在底部同位置切换、再点还原；快捷设置只留字号/字体/4 档行距/5 色点/更多间距/更多背景/仿真翻页/更多设置，其他进全屏子页；⋮ 书签/全文搜索；目录/笔记/书签三 tab；护眼=SYSTEM_ALERT_WINDOW 暖色悬浮滤镜（1500K/25%/5%）；5 种翻页（仿真=MIT 波浪网格）、音量键、进度自定义、状态栏；文楷/宋/黑、14–26 号；续读只在内存。", color = Ink, fontSize = 12.5.sp, lineHeight = 20.sp)
                Text("源：两种方言解析、归一化、能力报告（纯本地，不联网）。", color = Ink, fontSize = 12.5.sp, lineHeight = 20.sp)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(17.dp)) {
                Text("还没做（不假装已做）", color = AccentDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(7.dp))
                Text("EPUB / DOCX 导入；SQLite 持久化；规则执行与 JS 沙箱；书源网络搜索；图源阅读器；笔记/划线；掌阅式 28 色自定义背景与上传；自动阅读/听书。", color = Muted, fontSize = 12.5.sp, lineHeight = 20.sp)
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

// iReader's five exposed page-turn cards, same order as its chooser. (The earlier

// fade/3D/scale trials remain unreachable code, not presented as iReader modes.)
private val pageModes = listOf("仿真翻页", "左右覆盖", "上下滑动", "无动效", "平移翻页")

private fun bodyTextStyle(style: BookStyle, tone: ReadingTone): TextStyle {
    val lineFactor = style.lineHeight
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
    fontSize = (style.fontSize * 1.5f).sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = (style.fontSize * 2.0f).sp,
    fontFamily = readerFontFamily(style.fontFamily),
)

private fun paragraphGapDp(style: BookStyle) =
    (style.fontSize * style.paragraphSpacing).dp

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
    onBookmarkAdd: (Bookmark) -> Unit,
    onBookmarkRemove: (Bookmark) -> Unit,
    eyeCare: EyeCareSettings,
    onEyeCare: (EyeCareSettings) -> Unit,
) {
    var chapterIndex by remember(book.id) { mutableIntStateOf(book.chapterIndex.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))) }
    var chromePanel by remember(book.id) { mutableIntStateOf(0) } // 0 centre menu, 1 brightness, 2 quick settings
    var showChapters by remember(book.id) { mutableStateOf(false) }
    var showMore by remember(book.id) { mutableStateOf(false) }
    var showSearch by remember(book.id) { mutableStateOf(false) }
    var showSpacing by remember(book.id) { mutableStateOf(false) }
    var showMoreSettings by remember(book.id) { mutableStateOf(false) }
    var showPageModes by remember(book.id) { mutableStateOf(false) }
    var showMoreBackgrounds by remember(book.id) { mutableStateOf(false) }
    var showEyeCare by remember(book.id) { mutableStateOf(false) }
    var chromeVisible by remember(book.id) { mutableStateOf(!book.style.immersive) }
    var progressLabel by remember(book.id, chapterIndex) { mutableStateOf("") }
    var currentFraction by remember(book.id) { mutableFloatStateOf(0f) }
    var jumpProgress by remember(book.id) { mutableStateOf<Float?>(null) }
    var jumpNonce by remember(book.id) { mutableIntStateOf(0) }
    var scrub by remember(book.id) { mutableStateOf<Float?>(null) }
    val style = book.style
    val toneIndex = style.tone.coerceIn(0, readingTones.lastIndex)
    val tone = readerToneFor(style)
    val isDarkTone = relativeLuminance(tone.bg) < 0.5f
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val density = LocalDensity.current
    val safeTopInsetPx = WindowInsets.safeDrawing.getTop(density).toFloat()
    val safeBottomInsetPx = WindowInsets.safeDrawing.getBottom(density).toFloat()
    val maxContentDp = style.fontSize * 32f
    val adaptiveMarginDp = when {
        screenWidthDp > maxContentDp + style.marginHorizontalDp * 2f -> (screenWidthDp - maxContentDp) / 2f
        screenWidthDp < 360f -> minOf(style.marginHorizontalDp, 16f)
        else -> style.marginHorizontalDp
    }
    val renderStyle = if (adaptiveMarginDp != style.marginHorizontalDp) style.copy(marginHorizontalDp = adaptiveMarginDp) else style
    val view = LocalView.current
    val context = LocalContext.current
    val anySubpage = showSpacing || showMoreSettings || showPageModes || showMoreBackgrounds || showEyeCare
    val toggleChrome: () -> Unit = {
        if (style.immersive) {
            chromeVisible = !chromeVisible
            chromePanel = 0
        }
    }
    val menuOpen = anySubpage || showChapters || showMore || showSearch
    BackHandler(onBack = onBack)
    BackHandler(enabled = anySubpage) {
        showSpacing = false
        showMoreSettings = false
        showPageModes = false
        showMoreBackgrounds = false
        showEyeCare = false
    }
    BackHandler(enabled = !anySubpage && chromeVisible) {
        chromeVisible = false
        chromePanel = 0
    }

    LaunchedEffect(style.immersive) { chromeVisible = !style.immersive }

    DisposableEffect(isDarkTone, style.showSystemStatusBar, style.immersive) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDarkTone
            controller.isAppearanceLightNavigationBars = !isDarkTone
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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

    val systemBrightness = remember(style.followSystemBrightness) {
        runCatching {
            android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 255) / 255f
        }.getOrDefault(1f).coerceIn(0.4f, 1f)
    }
    val effectiveBrightness = if (style.followSystemBrightness) systemBrightness else style.brightness
    val eyeCarePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (android.provider.Settings.canDrawOverlays(context)) onEyeCare(eyeCare.copy(enabled = true))
    }
    val requestEyeCareEnable: (Boolean) -> Unit = { enable ->
        if (!enable) onEyeCare(eyeCare.copy(enabled = false))
        else if (android.provider.Settings.canDrawOverlays(context)) onEyeCare(eyeCare.copy(enabled = true))
        else {
            Toast.makeText(context, "开启护眼滤镜需要悬浮窗权限", Toast.LENGTH_SHORT).show()
            eyeCarePermissionLauncher.launch(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        }
    }

    val childProgress: (Int, Float, String) -> Unit = { px, fraction, label ->
        progressLabel = label
        currentFraction = fraction
        if (jumpProgress != null) jumpProgress = null
        onProgress(chapterIndex, px, fraction)
    }

    val jumpTo: (Int, Float?) -> Unit = { targetChapter, fraction ->
        val target = targetChapter.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))
        chapterIndex = target
        jumpProgress = fraction
        jumpNonce++
        showChapters = false
        showSearch = false
    }

    val goChapter: (Int) -> Unit = { target ->
        val targetIndex = target.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))
        chapterIndex = targetIndex
        jumpProgress = null
        jumpNonce++
        showChapters = false
    }

    val addBookmarkNow: () -> Unit = {
        val chapter = book.chapters.getOrNull(chapterIndex)
        if (chapter != null) {
            val exists = book.bookmarks.any {
                it.chapterIndex == chapterIndex && abs(it.fraction - currentFraction) < 0.02f
            }
            if (exists) {
                Toast.makeText(context, "这一页已有书签", Toast.LENGTH_SHORT).show()
            } else {
                val bookmark = Bookmark(
                    chapterIndex = chapterIndex,
                    fraction = currentFraction.coerceIn(0f, 1f),
                    chapterTitle = chapter.title,
                    excerpt = snippetAtFraction(chapter, currentFraction),
                    createdAt = System.currentTimeMillis(),
                )
                onBookmarkAdd(bookmark)
                Toast.makeText(context, "已添加书签", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val overallNow = if (book.chapters.isEmpty()) 0f
        else ((chapterIndex + currentFraction) / book.chapters.size).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize().background(tone.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        key(book.id, chapterIndex, jumpNonce) {
            PagedChapterReader(
                chapters = book.chapters,
                chapterIndex = chapterIndex,
                initialProgress = jumpProgress ?: if (chapterIndex == book.chapterIndex) book.chapterProgress else 0f,
                style = renderStyle,
                tone = tone,
                volumeActive = !menuOpen && !chromeVisible,
                onProgress = childProgress,
                onToggleChrome = toggleChrome,
                onChapter = { target, fraction -> if (target in book.chapters.indices) jumpTo(target, fraction) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (style.showPageEdges && !anySubpage) {
            // When chrome is hidden, extend the page edges past the safe-area padding so
            // the top/bottom shadow reaches the physical screen edge (iReader behaviour).
            // With chrome open the opaque bars cover them, so keep them inside the safe area.
            val bleedTop = if (!chromeVisible) safeTopInsetPx else 0f
            val bleedBottom = if (!chromeVisible) safeBottomInsetPx else 0f
            ReaderPaperEdges(Modifier.fillMaxSize(), extendTop = bleedTop, extendBottom = bleedBottom)
        }

        if (effectiveBrightness < 0.995f) {
            Box(
                Modifier.fillMaxSize().background(
                    Color.Black.copy(alpha = (1f - effectiveBrightness).coerceIn(0f, 0.6f))
                )
            )
        }

        if (style.showProgress && progressLabel.isNotEmpty() && !chromeVisible) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(bottom = 3.dp).padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(progressLabel, color = tone.tertiary, fontSize = 10.5.sp)
            }
        }

        AnimatedVisibility(
            visible = chromeVisible,
            // iReader: top bar slides in from above over 200ms (decelerate), together
            // with the bottom panel; its runtime title is hidden, leaving back + more.
            enter = fadeIn(tween(200, easing = LinearOutSlowInEasing)) + slideInVertically(tween(200, easing = LinearOutSlowInEasing)) { -it },
            exit = fadeOut(tween(200, easing = FastOutSlowInEasing)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Column(Modifier.fillMaxWidth().background(tone.bg)) {
                Row(
                    Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) { Text("‹", color = tone.fg, fontSize = 30.sp) }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable { showMore = true },
                        contentAlignment = Alignment.Center,
                    ) { Text("⋮", color = tone.fg, fontSize = 24.sp) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            }
        }
        AnimatedVisibility(
            visible = chromeVisible,
            // iReader WindowBase: the entire bottom panel translates 100%→0 while fading 0→1, 200ms, accelerate-decelerate.
            enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) + slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it },
            exit = fadeOut(tween(200, easing = FastOutSlowInEasing)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(Modifier.fillMaxWidth().background(tone.bg)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
                AnimatedContent(
                    targetState = chromePanel,
                    transitionSpec = {
                        fadeIn(tween(300, easing = FastOutSlowInEasing), initialAlpha = 0.3f) togetherWith
                            fadeOut(tween(300, easing = FastOutSlowInEasing))
                    },
                    label = "readerChromePanel",
                    modifier = Modifier.animateContentSize(tween(300, easing = FastOutSlowInEasing)),
                ) { panel ->
                    when (panel) {
                        1 -> BrightnessPanel(
                            style = style,
                            tone = tone,
                            eyeCare = eyeCare,
                            onStyle = onStyle,
                            onToggleEyeCare = requestEyeCareEnable,
                            onOpenEyeCare = { showEyeCare = true },
                        )
                        2 -> QuickSettingsPanel(
                            style = style,
                            tone = tone,
                            onStyle = onStyle,
                            onMoreSpacing = { showSpacing = true },
                            onMoreBackgrounds = { showMoreBackgrounds = true },
                            onPageModes = { showPageModes = true },
                            onMoreSettings = { showMoreSettings = true },
                        )
                        else -> CenterMenuPanel(
                            style = style,
                            tone = tone,
                            chapterIndex = chapterIndex,
                            chapterCount = book.chapters.size,
                            progressLabel = progressLabel,
                            overallNow = overallNow,
                            scrub = scrub,
                            onScrub = { scrub = it },
                            onPrevChapter = { chapterIndex -= 1; jumpProgress = null; jumpNonce++ },
                            onNextChapter = { chapterIndex += 1; jumpProgress = null; jumpNonce++ },
                            onJumpOverall = { value ->
                                if (book.chapters.isNotEmpty()) {
                                    val count = book.chapters.size
                                    val position = value.coerceIn(0f, 0.9999f) * count
                                    val target = position.toInt().coerceIn(0, count - 1)
                                    jumpTo(target, position - target)
                                }
                            },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    MenuAction(ReaderGlyph.Menu, "目录", tone) { showChapters = true }
                    MenuAction(ReaderGlyph.Sun, "亮度", tone, active = chromePanel == 1) { chromePanel = if (chromePanel == 1) 0 else 1 }
                    MenuAction(ReaderGlyph.Moon, "夜间", tone, active = toneIndex == 4 && style.customBg == 0L && style.customFg == 0L) {
                        onStyle(style.copy(tone = if (toneIndex == 4) 0 else 4, customBg = 0L, customFg = 0L))
                    }
                    MenuAction(ReaderGlyph.Gear, "设置", tone, active = chromePanel == 2) { chromePanel = if (chromePanel == 2) 0 else 2 }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        if (showChapters) {
            BookNavSheet(
                book = book, current = chapterIndex, tone = tone,
                onDismiss = { showChapters = false },
                onPick = { index, fraction -> jumpTo(index, fraction) },
                onRemoveBookmark = onBookmarkRemove,
            )
        }
        if (showSearch) {
            SearchSheet(book = book, tone = tone, onDismiss = { showSearch = false }) { index, fraction ->
                jumpTo(index, fraction)
            }
        }
        if (showMore) {
            MoreMenuSheet(
                tone = tone,
                onDismiss = { showMore = false },
                onAddBookmark = { addBookmarkNow(); showMore = false },
                onSearch = { showMore = false; showSearch = true },
            )
        }
        if (showSpacing) {
            SpacingPage(style = style, tone = tone, onStyle = onStyle, onBack = { showSpacing = false })
        }
        if (showMoreSettings) {
            MoreSettingsPage(style = style, tone = tone, onStyle = onStyle, onBack = { showMoreSettings = false })
        }
        if (showPageModes) {
            PageModeSheet(style = style, tone = tone, onStyle = onStyle, onDismiss = { showPageModes = false })
        }
        if (showMoreBackgrounds) {
            MoreBackgroundsPage(style = style, tone = tone, onStyle = onStyle, onBack = { showMoreBackgrounds = false })
        }
        if (showEyeCare) {
            EyeCarePage(tone = tone, eyeCare = eyeCare, onChange = onEyeCare, onToggleEnable = requestEyeCareEnable, onBack = { showEyeCare = false })
        }
    }
}

@Composable
private fun RowScope.MenuAction(icon: ReaderGlyph, label: String, tone: ReadingTone, active: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(if (active) tone.selected else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) { ReaderGlyphIcon(icon, color = if (active) tone.accentText else tone.fg, modifier = Modifier.size(24.dp)) }
        Text(label, color = if (active) tone.accentText else tone.secondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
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
private fun BookNavSheet(
    book: Book,
    current: Int,
    tone: ReadingTone,
    onDismiss: () -> Unit,
    onPick: (Int, Float?) -> Unit,
    onRemoveBookmark: (Bookmark) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var ascending by remember { mutableStateOf(true) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("《${book.title}》", color = tone.fg, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text("${book.author} · 共 ${book.chapters.size} 章", color = tone.secondary, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(tone.selected).padding(3.dp)) {
                listOf("目录", "笔记", "书签").forEachIndexed { index, label ->
                    val active = tab == index
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (active) tone.fg else Color.Transparent).clickable { tab = index }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) tone.bg else tone.secondary, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            when (tab) {
                0 -> ChapterListTab(book, current, tone, ascending, { ascending = !ascending }, onPick)
                1 -> NotesEmptyTab(tone)
                else -> BookmarksTab(book, tone, onPick, onRemoveBookmark)
            }
        }
    }
}

@Composable
private fun ChapterListTab(
    book: Book,
    current: Int,
    tone: ReadingTone,
    ascending: Boolean,
    onToggleOrder: () -> Unit,
    onPick: (Int, Float?) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("共 ${book.chapters.size} 章", color = tone.secondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(if (ascending) "正序" else "倒序", color = tone.accentText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggleOrder).padding(horizontal = 8.dp, vertical = 6.dp))
    }
    Spacer(Modifier.height(4.dp))
    key(ascending) {
        val initial = if (ascending) (current - 1).coerceAtLeast(0) else (book.chapters.size - 1 - current - 1).coerceAtLeast(0)
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = initial)
        val ordered = if (ascending) book.chapters else book.chapters.asReversed()
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 500.dp), state = listState) {
            itemsIndexed(ordered) { position, chapter ->
                val index = if (ascending) position else book.chapters.size - 1 - position
                val selected = index == current
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) tone.selected else Color.Transparent).clickable { onPick(index, null) }.padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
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

@Composable
private fun NotesEmptyTab(tone: ReadingTone) {
    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("本书暂无想法", color = tone.secondary, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            Text("划线与想法功能尚未实现", color = tone.tertiary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BookmarksTab(
    book: Book,
    tone: ReadingTone,
    onPick: (Int, Float?) -> Unit,
    onRemoveBookmark: (Bookmark) -> Unit,
) {
    if (book.bookmarks.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("还没有书签", color = tone.secondary, fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))
                Text("点菜单右上角 ⋮ → 添加书签", color = tone.tertiary, fontSize = 12.sp)
            }
        }
        return
    }
    Text("共 ${book.bookmarks.size} 个书签", color = tone.secondary, fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 500.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(book.bookmarks.asReversed(), key = { it.createdAt }) { bookmark ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(tone.selected).clickable { onPick(bookmark.chapterIndex, bookmark.fraction) }.padding(12.dp)) {
                Text(bookmark.chapterTitle, color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text("「${bookmark.excerpt}」", color = tone.fg, fontSize = 12.5.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(formatBookmarkTime(bookmark.createdAt), color = tone.tertiary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text("删除", color = tone.accentText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRemoveBookmark(bookmark) }.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
    }
}

private fun snippetAtFraction(chapter: Chapter, fraction: Float): String {
    val paragraphs = chapter.paragraphs
    if (paragraphs.isEmpty()) return chapter.title
    val text = paragraphs.joinToString("\n")
    if (text.isEmpty()) return chapter.title
    val target = (fraction.coerceIn(0f, 1f) * text.length).toInt().coerceIn(0, text.length - 1)
    val start = (target - 16).coerceAtLeast(0)
    val end = (start + 52).coerceAtMost(text.length)
    val piece = text.substring(start, end).replace('\n', ' ').trim()
    return if (start > 0) "…$piece…" else "$piece…"
}

private fun formatBookmarkTime(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(ms))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(style: BookStyle, tone: ReadingTone, bookTitle: String, onStyle: (BookStyle) -> Unit, onOpenSpacing: () -> Unit, onDismiss: () -> Unit) {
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
            SegmentedRow(listOf("紧凑", "适中", "宽松"), nearestPresetIndex(style.lineHeight, listOf(1.6f, 1.8f, 2.0f)), tone) { onStyle(style.copy(lineHeight = listOf(1.6f, 1.8f, 2.0f)[it])) }
            Spacer(Modifier.height(16.dp))
            SettingLabel("段距", tone)
            SegmentedRow(listOf("紧凑", "适中", "宽松"), nearestPresetIndex(style.paragraphSpacing, listOf(0.4f, 0.6f, 1.0f)), tone) { onStyle(style.copy(paragraphSpacing = listOf(0.4f, 0.6f, 1.0f)[it])) }
            Spacer(Modifier.height(16.dp))
            SettingLabel("段首缩进", tone)
            SegmentedRow(listOf("不缩进", "缩进 2 字"), if (style.indent) 1 else 0, tone) { onStyle(style.copy(indent = it == 1)) }
            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, tone.line, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSpacing).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("更多间距", color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("行距 ${fmt2(style.lineHeight)}× · 段距 ${fmt2(style.paragraphSpacing)}em · 上下左右边距", color = tone.tertiary, fontSize = 11.sp)
                }
                Text("›", color = tone.secondary, fontSize = 22.sp)
            }
            Spacer(Modifier.height(16.dp))
            SettingLabel("阅读主题", tone)
            ToneRow(style.tone, tone) { onStyle(style.copy(tone = it, customBg = 0L, customFg = 0L)) }
            Spacer(Modifier.height(8.dp))
            Text("夜间选「纯黑」：OLED 像素不发光，背景 #000000。护眼模式是暖色悬浮滤镜，从菜单「亮度」进入。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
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
                Text("亮度在菜单中 · 笔记 / 同步未做", color = tone.tertiary, fontSize = 11.sp)
            }
        }
    }
}

private fun nearestPresetIndex(value: Float, presets: List<Float>): Int =
    presets.indices.minByOrNull { abs(presets[it] - value) } ?: 0

private fun fmt2(value: Float): String = "%.2f".format(Locale.US, value)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreMenuSheet(
    tone: ReadingTone,
    onDismiss: () -> Unit,
    onAddBookmark: () -> Unit,
    onSearch: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MoreMenuAction("签", "添加书签", tone, onAddBookmark)
                MoreMenuAction("搜", "全文搜索", tone, onSearch)
            }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tone.selected)
                    .clickable(onClick = onDismiss).padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("取消", color = tone.fg, fontSize = 15.sp) }
        }
    }
}

@Composable
private fun MoreMenuAction(glyph: String, label: String, tone: ReadingTone, onClick: () -> Unit) {
    Column(
        Modifier.width(132.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(50)).background(tone.selected), contentAlignment = Alignment.Center) {
            Text(glyph, color = tone.fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = tone.secondary, fontSize = 12.5.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrightnessSheet(
    style: BookStyle,
    tone: ReadingTone,
    onStyle: (BookStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Text("亮度", color = tone.fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ReaderGlyphIcon(ReaderGlyph.Sun, tone.tertiary, Modifier.size(16.dp), strokeDp = 1.5f)
                Slider(
                    value = style.brightness.coerceIn(0.4f, 1f),
                    onValueChange = { value -> onStyle(style.copy(brightness = value)) },
                    valueRange = 0.4f..1f,
                    colors = sliderColors(tone),
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
                ReaderGlyphIcon(ReaderGlyph.Sun, tone.fg, Modifier.size(22.dp), strokeDp = 1.7f)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("护眼模式", color = tone.fg, fontSize = 15.sp)
                    Text("旧版亮度 sheet（未使用）", color = tone.tertiary, fontSize = 11.sp)
                }
                Switch(
                    checked = style.tone == 2,
                    onCheckedChange = { enabled -> onStyle(style.copy(tone = if (enabled) 2 else 0, customBg = 0L, customFg = 0L)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tone.bg,
                        checkedTrackColor = tone.accent,
                        uncheckedThumbColor = tone.tertiary,
                        uncheckedTrackColor = tone.line,
                    ),
                )
            }
            Text("亮度只调暗阅读页（40%–100%），不改系统亮度。", color = tone.tertiary, fontSize = 11.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpacingSheet(
    style: BookStyle,
    tone: ReadingTone,
    onStyle: (BookStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("间距设置", color = tone.fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("恢复默认", color = tone.accentText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                    onStyle(style.copy(lineHeight = 1.8f, paragraphSpacing = 0.4f, marginTopDp = 26f, marginBottomDp = 54f, marginHorizontalDp = 24f))
                }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
            Text("即时生效 · 当前字号 ${style.fontSize}", color = tone.tertiary, fontSize = 11.5.sp)
            SpacingSlider("行间距", style.lineHeight, 1.3f..2.4f, fmt2(style.lineHeight) + "×", tone) { onStyle(style.copy(lineHeight = it)) }
            SpacingSlider("段间距", style.paragraphSpacing, 0f..1.4f, fmt2(style.paragraphSpacing) + " em", tone) { onStyle(style.copy(paragraphSpacing = it)) }
            SpacingSlider("上间距", style.marginTopDp, 16f..48f, "${style.marginTopDp.roundToInt()} dp", tone) { onStyle(style.copy(marginTopDp = it)) }
            SpacingSlider("下间距", style.marginBottomDp, 24f..64f, "${style.marginBottomDp.roundToInt()} dp", tone) { onStyle(style.copy(marginBottomDp = it)) }
            SpacingSlider("左右间距", style.marginHorizontalDp, 16f..40f, "${style.marginHorizontalDp.roundToInt()} dp", tone) { onStyle(style.copy(marginHorizontalDp = it)) }
            Spacer(Modifier.height(8.dp))
            Text("行距 = 字号 × 倍数；段距以 em 计；上下左右间距按 dp。改动会重新分页，位置尽量锚定当前页首字符。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun SpacingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    tone: ReadingTone,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = tone.secondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = tone.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = sliderColors(tone),
            modifier = Modifier.fillMaxWidth().height(36.dp),
        )
    }
}

@Composable
private fun sliderColors(tone: ReadingTone) = SliderDefaults.colors(
    thumbColor = tone.accent,
    activeTrackColor = tone.accent,
    inactiveTrackColor = tone.line,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

@Composable
private fun CenterMenuPanel(
    style: BookStyle,
    tone: ReadingTone,
    chapterIndex: Int,
    chapterCount: Int,
    progressLabel: String,
    overallNow: Float,
    scrub: Float?,
    onScrub: (Float?) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onJumpOverall: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 2.dp)) {
        Text(
            if (style.showProgress && progressLabel.isNotEmpty())
                "第 ${chapterIndex + 1} / $chapterCount 章 · $progressLabel"
            else "第 ${chapterIndex + 1} / $chapterCount 章",
            color = tone.secondary, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val previous = chapterIndex > 0
            val next = chapterIndex < chapterCount - 1
            Text(
                "上一章",
                color = if (previous) tone.fg else tone.tertiary.copy(alpha = 0.4f),
                fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = previous, onClick = onPrevChapter)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Slider(
                value = (scrub ?: overallNow).coerceIn(0f, 1f),
                onValueChange = { value -> onScrub(value.coerceIn(0f, 1f)) },
                onValueChangeFinished = {
                    val value = scrub
                    if (value != null) onJumpOverall(value)
                    onScrub(null)
                },
                colors = SliderDefaults.colors(
                    thumbColor = tone.accent,
                    activeTrackColor = tone.accent,
                    inactiveTrackColor = tone.line,
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            Text(
                "下一章",
                color = if (next) tone.fg else tone.tertiary.copy(alpha = 0.4f),
                fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = next, onClick = onNextChapter)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun BrightnessPanel(
    style: BookStyle,
    tone: ReadingTone,
    eyeCare: EyeCareSettings,
    onStyle: (BookStyle) -> Unit,
    onToggleEyeCare: (Boolean) -> Unit,
    onOpenEyeCare: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 2.dp, bottom = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ReaderGlyphIcon(ReaderGlyph.Sun, tone.tertiary, Modifier.size(16.dp), strokeDp = 1.5f)
            Slider(
                value = style.brightness.coerceIn(0.4f, 1f),
                enabled = !style.followSystemBrightness,
                onValueChange = { value -> onStyle(style.copy(brightness = value)) },
                valueRange = 0.4f..1f,
                colors = sliderColors(tone),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            ReaderGlyphIcon(ReaderGlyph.Sun, tone.fg, Modifier.size(22.dp), strokeDp = 1.7f)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("系统亮度", color = tone.fg, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = style.followSystemBrightness,
                onCheckedChange = { enabled -> onStyle(style.copy(followSystemBrightness = enabled)) },
                colors = switchColors(tone),
            )
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenEyeCare).padding(vertical = 4.dp)) {
                Text("护眼模式", color = tone.fg, fontSize = 13.sp)
                Text("暖色滤镜 · 悬浮窗 · 可调颜色/蓝光/背光", color = tone.tertiary, fontSize = 10.5.sp)
            }
            Text("›", color = tone.secondary, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenEyeCare).padding(horizontal = 8.dp, vertical = 4.dp))
            Switch(
                checked = eyeCare.enabled,
                onCheckedChange = onToggleEyeCare,
                colors = switchColors(tone),
            )
        }
    }
}

@Composable
private fun switchColors(tone: ReadingTone) = SwitchDefaults.colors(
    checkedThumbColor = tone.bg,
    checkedTrackColor = tone.accent,
    uncheckedThumbColor = tone.tertiary,
    uncheckedTrackColor = tone.line,
)

private val quickLinePresets = listOf(1.5f, 1.8f, 2.0f, 2.3f)

private fun fontFamilyName(index: Int): String = when (index) {
    0 -> "霞鹜文楷"
    1 -> "宋体"
    else -> "黑体"
}

@Composable
private fun QuickSettingsPanel(
    style: BookStyle,
    tone: ReadingTone,
    onStyle: (BookStyle) -> Unit,
    onMoreSpacing: () -> Unit,
    onMoreBackgrounds: () -> Unit,
    onPageModes: () -> Unit,
    onMoreSettings: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickPill("A−", tone, enabled = style.fontSize > 14) { onStyle(style.copy(fontSize = (style.fontSize - 1).coerceAtLeast(14))) }
            Text("${style.fontSize}", color = tone.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(34.dp))
            QuickPill("A+", tone, enabled = style.fontSize < 26) { onStyle(style.copy(fontSize = (style.fontSize + 1).coerceAtMost(26))) }
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(50)).background(tone.selected)
                    .clickable { onStyle(style.copy(fontFamily = (style.fontFamily + 1) % 3)) },
                contentAlignment = Alignment.Center,
            ) { Text(fontFamilyName(style.fontFamily), color = tone.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            quickLinePresets.forEachIndexed { index, preset ->
                val selected = abs(style.lineHeight - preset) < 0.06f
                val fallback = if (index == 0) 1 else if (index == 3) 3 else if (style.lineHeight < 1.8f) 0 else 3
                LineSpacingGlyph(if (selected) index else fallback, selected = selected, tone = tone) { onStyle(style.copy(lineHeight = preset)) }
            }
            Spacer(Modifier.weight(1f))
            QuickPill("更多间距", tone) { onMoreSpacing() }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            readingTones.forEachIndexed { index, item ->
                val selected = style.tone == index && style.customBg == 0L && style.customFg == 0L
                Box(
                    Modifier.padding(end = 6.dp).size(width = 38.dp, height = 32.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(if (selected) 2.dp else 1.dp, if (selected) tone.fg else item.line, RoundedCornerShape(12.dp))
                        .padding(if (selected) 2.dp else 1.dp)
                        .clip(RoundedCornerShape(10.dp)).background(item.bg)
                        .clickable { onStyle(style.copy(tone = index, customBg = 0L, customFg = 0L)) },
                ) {
                    if (item.texture != 0) {
                        Image(
                            painter = painterResource(R.drawable.reader_paper_grain),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            QuickPill("更多背景", tone) { onMoreBackgrounds() }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("仿真翻页 ▸", color = tone.fg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onPageModes).padding(horizontal = 4.dp, vertical = 6.dp))
            Spacer(Modifier.weight(1f))
            Text("更多设置 ▸", color = tone.fg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onMoreSettings).padding(horizontal = 4.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun QuickPill(label: String, tone: ReadingTone, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(tone.selected)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (enabled) tone.fg else tone.tertiary.copy(alpha = 0.4f), fontSize = 12.5.sp, fontWeight = FontWeight.Medium) }
}

/** Four horizontal rules whose spacing illustrates the four line-height presets. */
@Composable
private fun LineSpacingGlyph(index: Int, selected: Boolean, tone: ReadingTone, onClick: () -> Unit) {
    Box(
        Modifier.padding(end = 4.dp).size(40.dp).clip(RoundedCornerShape(50)).background(if (selected) tone.selected else Color.Transparent)
            .border(if (selected) 1.dp else 0.dp, if (selected) tone.accent else Color.Transparent, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 20.dp, height = 22.dp)) {
            val fractions = when (index) { 0 -> listOf(0.16f, 0.34f, 0.66f, 0.84f); 1 -> listOf(0.08f, 0.36f, 0.64f, 0.92f); 2 -> listOf(0.06f, 0.30f, 0.70f, 0.94f); else -> listOf(0.02f, 0.32f, 0.68f, 0.98f) }
            fractions.forEach { f ->
                drawLine(
                    color = if (selected) tone.fg else tone.secondary,
                    start = androidx.compose.ui.geometry.Offset(0f, size.height * f),
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height * f),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun ReaderSubpage(
    tone: ReadingTone,
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(tone.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("‹", color = tone.fg, fontSize = 30.sp)
            }
            Text(title, color = tone.fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp)) {
            content()
        }
    }
}

@Composable
private fun SpacingPage(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onBack: () -> Unit) {
    ReaderSubpage(tone, "间距设置", onBack) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("即时生效 · 当前字号 ${style.fontSize}", color = tone.tertiary, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
            Text("恢复默认", color = tone.accentText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                onStyle(style.copy(lineHeight = 1.8f, paragraphSpacing = 0.4f, marginTopDp = 26f, marginBottomDp = 54f, marginHorizontalDp = 24f))
            }.padding(horizontal = 10.dp, vertical = 8.dp))
        }
        SpacingSlider("行间距", style.lineHeight, 1.3f..2.4f, fmt2(style.lineHeight) + "×", tone) { onStyle(style.copy(lineHeight = it)) }
        SpacingSlider("段间距", style.paragraphSpacing, 0f..1.4f, fmt2(style.paragraphSpacing) + " em", tone) { onStyle(style.copy(paragraphSpacing = it)) }
        SpacingSlider("上间距", style.marginTopDp, 16f..48f, "${style.marginTopDp.roundToInt()} dp", tone) { onStyle(style.copy(marginTopDp = it)) }
        SpacingSlider("下间距", style.marginBottomDp, 24f..64f, "${style.marginBottomDp.roundToInt()} dp", tone) { onStyle(style.copy(marginBottomDp = it)) }
        SpacingSlider("左右间距", style.marginHorizontalDp, 16f..40f, "${style.marginHorizontalDp.roundToInt()} dp", tone) { onStyle(style.copy(marginHorizontalDp = it)) }
        Spacer(Modifier.height(8.dp))
        Text("行距 = 字号 × 倍数；段距以 em 计；上下左右间距按 dp。改动会重新分页，位置尽量锚定当前页首字符。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
    }
}

// iReader's "选择翻页方式" is a bottom overlay WindowBase (200ms slide-up), not a full-screen
// settings page. Its five 69dp cards scroll horizontally; unselected cards are alpha 0.4
// (no extra selected outline). This is our own illustration, drawn in Compose.
@Composable
private fun PageModeSheet(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onDismiss: () -> Unit) {
    val selected = style.pageMode.coerceIn(0, pageModes.lastIndex)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f))
                .clickable(onClick = onDismiss),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(tone.bg)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { ReaderGlyphIcon(ReaderGlyph.ChevronDown, tone.fg, Modifier.size(22.dp)) }
                Text(
                    "选择翻页方式", color = tone.fg, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(44.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                pageModes.forEachIndexed { index, label ->
                    val isSelected = index == selected
                    Column(
                        Modifier.width(69.dp)
                            .graphicsLayer { alpha = if (isSelected) 1f else 0.4f }
                            .clickable { onStyle(style.copy(pageMode = index)) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PageModeThumb(index, tone, Modifier.width(66.dp).height(88.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(label, color = tone.fg, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageModeThumb(mode: Int, tone: ReadingTone, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val ink = tone.fg
        val accent = tone.accent
        val corner = 4.dp.toPx()
        val line = 1.dp.toPx()
        val stroke = 1.7.dp.toPx()

        fun arrow(from: Offset, to: Offset) {
            val dx = to.x - from.x
            val dy = to.y - from.y
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            val ux = dx / len
            val uy = dy / len
            drawLine(accent, from, to, strokeWidth = stroke, cap = StrokeCap.Round)
            val head = stroke * 2.4f
            val bx = to.x - ux * head
            val by = to.y - uy * head
            drawLine(accent, to, Offset(bx - uy * head * 0.65f, by + ux * head * 0.65f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(accent, to, Offset(bx + uy * head * 0.65f, by - ux * head * 0.65f), strokeWidth = stroke, cap = StrokeCap.Round)
        }

        // A second sheet behind gives cover/translate a two-page feel.
        if (mode == 1 || mode == 4) {
            drawRoundRect(
                color = ink.copy(alpha = 0.06f),
                topLeft = Offset(w * 0.22f, h * 0.04f), size = Size(w * 0.68f, h * 0.84f),
                cornerRadius = CornerRadius(corner * 1.2f, corner * 1.2f),
            )
        }
        val left = w * 0.08f
        val top = h * 0.055f
        val pageW = w * 0.74f
        val pageH = h * 0.80f
        drawRoundRect(
            color = ink.copy(alpha = 0.045f),
            topLeft = Offset(left, top), size = Size(pageW, pageH),
            cornerRadius = CornerRadius(corner, corner),
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.50f),
            topLeft = Offset(left, top), size = Size(pageW, pageH),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = line),
        )
        // three text bars
        for (i in 0 until 3) {
            val barW = pageW * (if (i == 1) 0.56f else 0.62f)
            drawRoundRect(
                color = ink.copy(alpha = 0.28f),
                topLeft = Offset(left + pageW * 0.13f, top + pageH * (0.13f + i * 0.11f)),
                size = Size(barW, h * 0.022f),
                cornerRadius = CornerRadius(h * 0.011f, h * 0.011f),
            )
        }
        val by = top + pageH - h * 0.10f
        when (mode) {
            0 -> {
                // curled corner + a left arrow
                val fold = w * 0.24f
                val p = Path().apply {
                    moveTo(left + pageW - fold, top + pageH)
                    lineTo(left + pageW, top + pageH - fold)
                    lineTo(left + pageW, top + pageH)
                    close()
                }
                drawPath(p, color = accent.copy(alpha = 0.30f))
                drawPath(p, color = accent.copy(alpha = 0.9f), style = Stroke(width = line))
                arrow(Offset(left + pageW * 0.30f, by), Offset(left + pageW * 0.06f, by))
            }
            1 -> arrow(Offset(left + pageW * 0.92f, by), Offset(left + pageW * 0.43f, by))
            2 -> {
                val x = left + pageW * 0.20f
                arrow(Offset(x, top + pageH * 0.84f), Offset(x, top + pageH * 0.62f))
                arrow(Offset(x + w * 0.11f, top + pageH * 0.62f), Offset(x + w * 0.11f, top + pageH * 0.84f))
            }
            4 -> {
                arrow(Offset(left + pageW * 0.92f, by), Offset(left + pageW * 0.52f, by))
                arrow(Offset(left + pageW * 0.10f, by), Offset(left + pageW * 0.50f, by))
            }
        }
    }
}

@Composable
private fun MoreBackgroundsPage(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onBack: () -> Unit) {
    val ratio = contrastRatio(tone.fg, tone.bg)
    val isCustom = style.customBg != 0L || style.customFg != 0L
    ReaderSubpage(tone, "更多背景", onBack) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isCustom) "自选配色 · 即时生效" else "纸白（默认）", color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("字 ${hexRgb(tone.fg)} · 底 ${hexRgb(tone.bg)}", color = tone.tertiary, fontSize = 10.5.sp)
            }
            Text("恢复纸白", color = tone.accentText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onStyle(style.copy(tone = 0, customBg = 0L, customFg = 0L)) }.padding(horizontal = 10.dp, vertical = 8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "字/底对比度 " + "%.1f".format(ratio) + " : 1" + when {
                ratio < 3f -> " · 太低，文字难读"
                ratio < 4.5f -> " · 偏低，建议换色"
                else -> " · 清晰"
            },
            color = if (ratio < 4.5f) tone.accentText else tone.tertiary,
            fontSize = 11.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("字体颜色", color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("掌阅 19 色", color = tone.tertiary, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(10.dp))
        IReaderSwatchGrid(ireaderFontColors, style.customFg, tone) { color ->
            onStyle(style.copy(tone = 0, customFg = color))
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("背景颜色", color = tone.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("掌阅 19 色", color = tone.tertiary, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(10.dp))
        IReaderSwatchGrid(ireaderBgColors, style.customBg, tone) { color ->
            val bg = Color(color)
            onStyle(style.copy(tone = 0, customBg = color, customFg = if (style.customFg == 0L) defaultInkFor(bg) else style.customFg))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "色值来自掌阅 8.7.5.2 APK：array/custom_color_font_array 与 custom_color_bg_array，各 19 色，按 APK 原顺序。选背景时会先自动配一个清晰的内置字色，之后可再点字体颜色；可随时恢复纸白。上传背景图 / 自定义取色器本轮未做。",
            color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp,
        )
    }
}

@Composable
private fun IReaderSwatchGrid(colors: LongArray, selected: Long, tone: ReadingTone, onPick: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        colors.toList().chunked(7).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { argb ->
                    val swatch = Color(argb)
                    val isSelected = selected == argb
                    val checkInk = if (relativeLuminance(swatch) < 0.45f) Color(0xFFFFFAFA) else Color(0xFF111111)
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(swatch)
                            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) tone.fg else tone.line, RoundedCornerShape(50))
                            .clickable { onPick(argb) },
                        contentAlignment = Alignment.Center,
                    ) { if (isSelected) Text("✓", color = checkInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
                if (row.size < 7) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun hexRgb(color: Color): String {
    val argb = color.toArgb()
    return "#%02X%02X%02X".format((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
}

@Composable
private fun MoreSettingsPage(style: BookStyle, tone: ReadingTone, onStyle: (BookStyle) -> Unit, onBack: () -> Unit) {
    ReaderSubpage(tone, "更多设置", onBack) {
        Text("仅本书生效 · 设置目前只在内存", color = tone.secondary, fontSize = 11.5.sp)
        Spacer(Modifier.height(16.dp))
        SettingLabel("阅读进度", tone)
        SegmentedRow(listOf("隐藏", "显示"), if (style.showProgress) 1 else 0, tone) { onStyle(style.copy(showProgress = it == 1)) }
        Spacer(Modifier.height(12.dp))
        SettingLabel("进度范围", tone)
        SegmentedRow(listOf("全书", "本章"), style.progressScope, tone) { onStyle(style.copy(progressScope = it)) }
        Spacer(Modifier.height(12.dp))
        SettingLabel("进度格式", tone)
        SegmentedRow(listOf("百分比", "页码"), style.progressFormat, tone) { onStyle(style.copy(progressFormat = it)) }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(tone.line))
        Spacer(Modifier.height(16.dp))
        SettingLabel("音量键翻页", tone)
        SegmentedRow(listOf("关闭", "开启"), if (style.volumeTurn) 1 else 0, tone) { onStyle(style.copy(volumeTurn = it == 1)) }
        Spacer(Modifier.height(16.dp))
        SettingLabel("全屏模式", tone)
        SegmentedRow(listOf("关闭", "开启"), if (style.immersive) 1 else 0, tone) { onStyle(style.copy(immersive = it == 1)) }
        Spacer(Modifier.height(16.dp))
        SettingLabel("显示系统状态栏", tone)
        SegmentedRow(listOf("隐藏", "显示"), if (style.showSystemStatusBar) 1 else 0, tone) { onStyle(style.copy(showSystemStatusBar = it == 1)) }
        Spacer(Modifier.height(6.dp))
        Text("开启为沉浸式状态栏：透明叠在书页上，图标随主题变亮/变暗；关闭时连手势条一起隐藏。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(16.dp))
        SettingLabel("书边效果", tone)
        SegmentedRow(listOf("关闭", "开启"), if (style.showPageEdges) 1 else 0, tone) { onStyle(style.copy(showPageEdges = it == 1)) }
        Spacer(Modifier.height(6.dp))
        Text("掌阅同款纸页边缘：左内阴影、上下淡影、右侧叠页条。全屏阅读时贴到屏幕最上/最下；按当前底色自适应，深色底上较淡。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("恢复默认", color = tone.secondary, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onStyle(BookStyle()) }.padding(horizontal = 10.dp, vertical = 7.dp))
            Spacer(Modifier.weight(1f))
            Text("进度 / 音量 / 栏位之外的功能未在此", color = tone.tertiary, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun EyeCarePage(tone: ReadingTone, eyeCare: EyeCareSettings, onChange: (EyeCareSettings) -> Unit, onToggleEnable: (Boolean) -> Unit, onBack: () -> Unit) {
    ReaderSubpage(tone, "护眼模式", onBack) {
        Text("我们是如何保护您的眼睛？", color = tone.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("护眼模式", color = tone.fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(checked = eyeCare.enabled, onCheckedChange = onToggleEnable, colors = switchColors(tone))
        }
        Text("滤镜用 SYSTEM_ALERT_WINDOW 悬浮窗覆盖，需要你在系统设置中授予「显示在其他应用上层」；仅在本应用前台显示。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(8.dp))
        SpacingSlider("过滤器颜色", eyeCare.temperatureK.toFloat(), 1000f..6000f, "${eyeCare.temperatureK}K", tone) { onChange(eyeCare.copy(temperatureK = it.roundToInt())) }
        SpacingSlider("蓝光过滤比例", eyeCare.blueFilterPct.toFloat(), 0f..80f, "${eyeCare.blueFilterPct}%", tone) { onChange(eyeCare.copy(blueFilterPct = it.roundToInt())) }
        SpacingSlider("背光削弱强度", eyeCare.backlightDimPct.toFloat(), 0f..40f, "${eyeCare.backlightDimPct}%", tone) { onChange(eyeCare.copy(backlightDimPct = it.roundToInt())) }
        Spacer(Modifier.height(8.dp))
        Text("恢复默认", color = tone.accentText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onChange(EyeCareSettings()) }.padding(horizontal = 4.dp, vertical = 8.dp))
        Spacer(Modifier.height(8.dp))
        Text("这是暖色滤镜 + 亮度压暗的近似，不是医疗设备；屏幕蓝光与视网膜损伤的证据有限（见 reading-ergonomics 的 AAO / Cochrane 2023 摘要）。如长时间阅读，优先休息与眨眼。", color = tone.tertiary, fontSize = 11.sp, lineHeight = 17.sp)
    }
}

private data class SearchHit(val chapterIndex: Int, val title: String, val snippet: String, val fraction: Float)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSheet(
    book: Book,
    tone: ReadingTone,
    onDismiss: () -> Unit,
    onPick: (Int, Float) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            hits = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        hits = withContext(Dispatchers.Default) { searchBook(book, q, 40) }
        searching = false
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = tone.bg, contentColor = tone.fg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("全文搜索", color = tone.fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("取消", color = tone.accentText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(tone.selected).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⌕", color = tone.tertiary, fontSize = 19.sp)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = tone.fg, fontSize = 15.sp),
                    cursorBrush = SolidColor(tone.accent),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) Text("搜索全书正文…", color = tone.tertiary, fontSize = 15.sp)
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) Text("清除", color = tone.accentText, fontSize = 12.sp, modifier = Modifier.clickable { query = "" }.padding(4.dp))
            }
            Spacer(Modifier.height(8.dp))
            when {
                query.isBlank() -> Text("输入关键词，搜索《${book.title}》全书正文。最多显示前 40 条。", color = tone.tertiary, fontSize = 12.sp, lineHeight = 18.sp)
                searching -> Text("正在搜索 ${book.chapters.size} 章…", color = tone.secondary, fontSize = 12.sp)
                hits.isEmpty() -> Text("没有找到「${query.trim()}」", color = tone.secondary, fontSize = 12.5.sp)
                else -> Text("找到 ${hits.size} 条（最多 40 条）", color = tone.secondary, fontSize = 12.sp)
            }
            if (hits.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 430.dp)) {
                    itemsIndexed(hits) { _, hit ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(hit.chapterIndex, hit.fraction) }.padding(horizontal = 8.dp, vertical = 10.dp)) {
                            Text(hit.title, color = tone.fg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            Text(hit.snippet, color = tone.secondary, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private fun searchBook(book: Book, query: String, limit: Int): List<SearchHit> {
    val hits = ArrayList<SearchHit>()
    for ((index, chapter) in book.chapters.withIndex()) {
        if (hits.size >= limit) break
        val text = chapter.paragraphs.joinToString("\n")
        if (text.isEmpty()) continue
        val at = text.indexOf(query, ignoreCase = true)
        if (at >= 0) {
            val start = (at - 18).coerceAtLeast(0)
            val end = (at + query.length + 44).coerceAtMost(text.length)
            val snippet = (if (start > 0) "…" else "") + text.substring(start, end).replace('\n', ' ') + (if (end < text.length) "…" else "")
            hits += SearchHit(index, chapter.title, snippet, at.toFloat() / text.length.coerceAtLeast(1))
        }
    }
    return hits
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
        PAGE_TITLE -> style.fontSize * 2.0f
        2 -> 16f
        3 -> 18f
        else -> style.fontSize * style.lineHeight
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
        val gap = if (firstParagraph) 20.dp else with(density) { (style.fontSize * style.paragraphSpacing).sp.toDp() }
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

private var readerPaperBitmapCache: Bitmap? = null

private fun readerPaperBitmap(context: android.content.Context): Bitmap? {
    readerPaperBitmapCache?.let { return it }
    return runCatching { BitmapFactory.decodeResource(context.applicationContext.resources, R.drawable.reader_paper_grain) }
        .getOrNull()?.also { readerPaperBitmapCache = it }
}

private fun renderPageBitmap(
    page: ReaderPage?,
    style: BookStyle,
    tone: ReadingTone,
    width: Int,
    height: Int,
    density: Density,
    context: android.content.Context,
): Bitmap {
    val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    if (tone.texture != 0) {
        val paper = readerPaperBitmap(context)
        if (paper != null) canvas.drawBitmap(paper, null, android.graphics.Rect(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1)), null)
        else canvas.drawColor(tone.bg.toArgb())
    } else {
        canvas.drawColor(tone.bg.toArgb())
    }
    if (page == null) return bitmap
    val typeface = when (style.fontFamily) {
        0 -> ResourcesCompat.getFont(context, R.font.lxgw_wenkai_lite_regular) ?: Typeface.DEFAULT
        1 -> Typeface.SERIF
        else -> Typeface.SANS_SERIF
    }
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG)
    val marginX = with(density) { style.marginHorizontalDp.dp.toPx() }
    var top = with(density) { style.marginTopDp.dp.toPx() }
    page.lines.forEachIndexed { index, line ->
        if (index > 0 && line.gapBeforePx > 0) top += line.gapBeforePx
        paint.textSize = with(density) {
            when (line.kind) {
                PAGE_TITLE -> (style.fontSize * 1.5f).sp.toPx()
                2 -> 10.5f.sp.toPx()
                3 -> 11f.sp.toPx()
                else -> style.fontSize.sp.toPx()
            }
        }
        paint.color = when (line.kind) {
            2 -> tone.accentText.toArgb()
            3 -> tone.tertiary.toArgb()
            else -> tone.fg.toArgb()
        }
        paint.typeface = typeface
        paint.isFakeBoldText = line.kind == PAGE_TITLE || line.kind == 2
        paint.letterSpacing = if (line.kind == 2) 0.10f else 0f
        val fm = paint.fontMetrics
        val baseline = top + (line.heightPx - (fm.descent - fm.ascent)) / 2f - fm.ascent
        canvas.drawText(line.text, marginX, baseline, paint)
        top += line.heightPx
    }
    return bitmap
}

// iReader default-theme page edge profile, sampled from S61224-19573380 at 1080×2340.
// The default paper is a FLAT #F6F5F3; the perceived 'texture' is these page-edge
// shadows and the stacked-page strip on the right (see reading-ergonomics / static analysis).
private val paperLeftEdge = longArrayOf(
    0xFFA3A2A1, 0xFFA7A6A5, 0xFFAEADAC, 0xFFAFAEAC, 0xFFB2B1AF, 0xFFB7B7B5, 0xFFB9B8B7, 0xFFBBBAB9,
    0xFFC1C0BF, 0xFFC3C2C0, 0xFFC6C5C3, 0xFFC9C8C6, 0xFFCDCDCB, 0xFFD0D0CE, 0xFFD2D1D0, 0xFFD6D5D4,
    0xFFD9D8D6, 0xFFDCDBD9, 0xFFE0DFDD, 0xFFE2E1DF, 0xFFE5E4E2, 0xFFE7E6E4, 0xFFEAE9E8, 0xFFECEBE9,
    0xFFEDECEA, 0xFFF0EFED, 0xFFF1F0EE, 0xFFF1F0EE, 0xFFF3F2F0, 0xFFF4F3F1, 0xFFF4F3F1,
)
private val paperRightEdge = longArrayOf(
    0xFF9C9991, 0xFF9C9991, 0xFFE4E3E0, 0xFFF5F4F2, 0xFFF5F4F2, 0xFFF3F2F0, 0xFFF3F2F0, 0xFFF2F1EF,
    0xFFF1F0EE, 0xFFDFDEDB, 0xFF98948D, 0xFF98948D, 0xFFDAD9D7, 0xFFE8E7E5, 0xFFE5E4E2, 0xFFE2E1DF,
    0xFFDFDEDC, 0xFFD7D6D5, 0xFFAAA8A2, 0xFF94928B, 0xFFD0D0CE, 0xFFCECECC, 0xFFCCCBC9, 0xFFCAC9C7,
    0xFFC8C7C5, 0xFFC7C6C4, 0xFF817E76, 0xFFA5A49F, 0xFFC2C1C0, 0xFFC3C2C1, 0xFFC3C2C1,
)
private val paperTopEdge = longArrayOf(
    0xFFDFDEDC, 0xFFE0DFDD, 0xFFE2E1DF, 0xFFE3E2E0, 0xFFE5E4E2, 0xFFE6E5E3, 0xFFE8E7E5, 0xFFE8E8E6,
    0xFFEAE9E8, 0xFFEBEAE9, 0xFFECEBE9, 0xFFEEEDEB, 0xFFEFEEEC, 0xFFF1F0EE, 0xFFF2F1EF, 0xFFF4F3F1, 0xFFF5F4F2,
)

@Composable
private fun ReaderPaperEdges(modifier: Modifier = Modifier, extendTop: Float = 0f, extendBottom: Float = 0f) {
    Canvas(modifier) {
        val s = size.width / 1080f
        val rightW = paperRightEdge.size * s
        val topY = -extendTop
        val bottomY = size.height + extendBottom
        val totalH = (bottomY - topY).coerceAtLeast(0f)
        // The measured RGB values were sampled over the #F6F5F3 paper; convert them to a
        // darkening alpha so the same page-edge texture follows the chosen background.
        for (i in paperLeftEdge.indices) {
            drawRect(Color.Black.copy(alpha = edgeDarkAlpha(paperLeftEdge[i])), topLeft = Offset(i * s, topY), size = Size(s, totalH))
        }
        for (i in paperRightEdge.indices) {
            drawRect(Color.Black.copy(alpha = edgeDarkAlpha(paperRightEdge[i])), topLeft = Offset(size.width - rightW + i * s, topY), size = Size(s, totalH))
        }
        for (i in paperTopEdge.indices) {
            val c = Color.Black.copy(alpha = edgeDarkAlpha(paperTopEdge[i]))
            drawRect(c, topLeft = Offset(0f, topY + i * s), size = Size(size.width, s))
            drawRect(c, topLeft = Offset(0f, bottomY - (i + 1) * s), size = Size(size.width, s))
        }
    }
}

@Composable
private fun PageContent(page: ReaderPage?, style: BookStyle, tone: ReadingTone, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Box(modifier.fillMaxSize().background(tone.bg)) {
        if (tone.texture != 0) {
            Image(
                painter = painterResource(R.drawable.reader_paper_grain),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize(),
            )
        }
        Column(
            Modifier.fillMaxSize()
                .padding(horizontal = style.marginHorizontalDp.dp)
                .padding(top = style.marginTopDp.dp, bottom = style.marginBottomDp.dp)
        ) {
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
}

/**
 * Full-screen paged reader. It owns page math, tap/drag zones, the five page-turn looks and
 * hardware volume keys. The page is the unit; a page turn reports chapter progress upward.
 */
@Composable
private fun PtqMode0Reader(
    pages: List<ReaderPage>,
    pageIndex: Int,
    chapterIndex: Int,
    chapterCount: Int,
    style: BookStyle,
    tone: ReadingTone,
    volumeActive: Boolean,
    bookPageTotal: Int,
    bookPageBefore: Int,
    prevLastPage: ReaderPage?,
    nextFirstPage: ReaderPage?,
    onPageAnchor: (Int) -> Unit,
    onChapter: (Int, Float?) -> Unit,
    onToggleChrome: () -> Unit,
    onProgress: (Int, Float, String) -> Unit,
) {
    val density = LocalDensity.current
    // 章界也走 PTQ 翻页：给页面表前后各接一张邻章页（上一章末页 / 下一章首页）。
    // 否则到 pageCount-1 时 PTQ 直接回 success=false，只能瞬间切章（用户说的“最后一页没有效果”）。
    val boundaryOffset = if (prevLastPage != null) 1 else 0
    val ptqPages = remember(pages, prevLastPage, nextFirstPage) {
        buildList {
            if (prevLastPage != null) add(prevLastPage)
            addAll(pages)
            if (nextFirstPage != null) add(nextFirstPage)
        }
    }
    val pageCount = ptqPages.size.coerceAtLeast(1)
    val state = remember(chapterIndex, pageCount) {
        mutableStateOf(PTQBookPageViewState(pageCount = pageCount, currentPage = (pageIndex + boundaryOffset).coerceIn(0, pageCount - 1)))
    }
    LaunchedEffect(pageIndex, chapterIndex, pageCount) {
        val expected = (pageIndex + boundaryOffset).coerceIn(0, pageCount - 1)
        if (state.value.currentPage != expected) state.value = state.value.copy(currentPage = expected)
    }
    val config = remember(tone.bg) { PTQBookPageViewConfig(pageColor = tone.bg, distortionInterval = 20, bezierEdgeDownSampling = 50) }
    val turn: (Boolean) -> Unit = { next ->
        val current = state.value.currentPage ?: (pageIndex + boundaryOffset)
        val target = current + if (next) 1 else -1
        when {
            !next && target == boundaryOffset - 1 && chapterIndex > 0 -> onChapter(chapterIndex - 1, 1f)
            next && target == boundaryOffset + pages.size && chapterIndex + 1 < chapterCount -> onChapter(chapterIndex + 1, null)
            target in ptqPages.indices -> {
                state.value = state.value.copy(currentPage = target)
                onPageAnchor((target - boundaryOffset).coerceIn(0, pages.lastIndex))
            }
        }
    }
    val currentTurn = rememberUpdatedState(turn)
    DisposableEffect(style.volumeTurn, volumeActive) {
        val active = style.volumeTurn && volumeActive
        VolumeKeyGate.enabled = active
        if (active) VolumeKeyGate.onTurn = { keyCode -> currentTurn.value(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) }
        else VolumeKeyGate.onTurn = null
        onDispose { VolumeKeyGate.enabled = false; VolumeKeyGate.onTurn = null }
    }
    LaunchedEffect(chapterIndex, pageIndex, pages, style.progressScope, style.progressFormat, bookPageTotal, bookPageBefore) {
        if (pages.isNotEmpty()) {
            val fraction = (pageIndex + 1).toFloat() / pages.size
            val label = buildProgressLabel(style, chapterIndex, chapterCount, fraction, pageIndex, pages.size, bookPageBefore, bookPageTotal)
            onProgress(pageIndex, fraction, label)
        }
    }
    PTQBookPageView(modifier = Modifier.fillMaxSize(), config = config, state = state.value) {
        onTurnPageRequest { currentPage, isNextOrPrevious, _ ->
            val target = if (isNextOrPrevious) currentPage + 1 else currentPage - 1
            when {
                isNextOrPrevious && target == boundaryOffset + pages.size && chapterIndex + 1 < chapterCount -> onChapter(chapterIndex + 1, null)
                !isNextOrPrevious && target == boundaryOffset - 1 && chapterIndex > 0 -> onChapter(chapterIndex - 1, 1f)
                target in ptqPages.indices -> {
                    state.value = state.value.copy(currentPage = target)
                    onPageAnchor((target - boundaryOffset).coerceIn(0, pages.lastIndex))
                }
            }
        }
        tapBehavior { leftUp, rightDown, touchPoint ->
            val width = (rightDown.x - leftUp.x).coerceAtLeast(1f)
            val edge = (width * 0.10f).coerceIn(with(density) { 44.dp.toPx() }, with(density) { 72.dp.toPx() })
            val x = touchPoint.x - leftUp.x
            val virtualPage = state.value.currentPage ?: (pageIndex + boundaryOffset)
            val logicalPage = (virtualPage - boundaryOffset).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            when {
                // 远端触区仍是“切章”。只有当前正好在章界时让 PTQ 翻到邻章页，
                // 从而章界也有贝塞尔动画；非章界保持原先的直接切章手感。
                x <= edge -> {
                    if (chapterIndex > 0) {
                        if (logicalPage == 0) false
                        else { onChapter(chapterIndex - 1, null); null }
                    } else null
                }
                x >= width - edge -> {
                    if (chapterIndex + 1 < chapterCount) {
                        if (logicalPage >= pages.size - 1) true
                        else { onChapter(chapterIndex + 1, null); null }
                    } else null
                }
                x < width * 0.34f -> false
                x > width * 0.66f -> true
                else -> { onToggleChrome(); null }
            }
        }
        responseDragWhen { _, startTouchPoint, currentTouchPoint -> currentTouchPoint.x < startTouchPoint.x }
        dragBehavior { rightDown, _, lastTouchPoint, isRightToLeftWhenStart ->
            val isFingerAtRight = lastTouchPoint.x > rightDown.x / 2
            var isNext: Boolean? = null
            if (isRightToLeftWhenStart && !isFingerAtRight) isNext = true
            if (!isRightToLeftWhenStart && isFingerAtRight) isNext = false
            Pair(!isFingerAtRight, isNext)
        }
        contents { currentPage, refresh ->
            val page = ptqPages.getOrNull(currentPage.coerceIn(0, ptqPages.lastIndex))
            PageContent(page, style, tone, Modifier.fillMaxSize())
            refresh()
        }
    }
}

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
    onChapter: (Int, Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    BoxWithConstraints(modifier.background(tone.bg).clipToBounds()) {
        val horizontalPadPx = with(density) { style.marginHorizontalDp.dp.roundToPx() }
        val topPadPx = with(density) { style.marginTopDp.dp.roundToPx() }
        val bottomPadPx = with(density) { style.marginBottomDp.dp.roundToPx() }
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

        if (style.pageMode == 0) {
            // Adjacent chapter pages for the PTQ boundary turn. Same pagination call as the real
            // chapter so the boundary bitmap is pixel-identical to the chapter it becomes.
            val prevLastPage = remember(chapterIndex, style, pageWidthPx, pageHeightPx, density) {
                if (chapterIndex > 0) paginateChapter(chapters[chapterIndex - 1], chapterIndex, chapters.size, style, tone, pageWidthPx, pageHeightPx, measurer, density).lastOrNull() else null
            }
            val nextFirstPage = remember(chapterIndex, style, pageWidthPx, pageHeightPx, density) {
                if (chapterIndex + 1 < chapters.size) paginateChapter(chapters[chapterIndex + 1], chapterIndex + 2, chapters.size, style, tone, pageWidthPx, pageHeightPx, measurer, density).firstOrNull() else null
            }
            PtqMode0Reader(
                pages = pages, pageIndex = pageIndex,
                chapterIndex = chapterIndex, chapterCount = chapters.size,
                style = style, tone = tone, volumeActive = volumeActive,
                bookPageTotal = bookPageTotal, bookPageBefore = bookPageBefore,
                prevLastPage = prevLastPage, nextFirstPage = nextFirstPage,
                onPageAnchor = { anchor = pages.getOrNull(it)?.startOffset ?: anchor },
                onChapter = onChapter, onToggleChrome = onToggleChrome, onProgress = onProgress,
            )
            return@BoxWithConstraints
        }

        var turning by remember(chapterIndex) { mutableStateOf(false) }
        var turnTo by remember(chapterIndex) { mutableIntStateOf(-1) }
        var turnDir by remember(chapterIndex) { mutableIntStateOf(1) }
        val turnAnim = remember(chapterIndex) { Animatable(0f) }
        var turnChapterTo by remember(chapterIndex) { mutableIntStateOf(-1) }
        var turnChapterPage by remember(chapterIndex) { mutableStateOf<ReaderPage?>(null) }
        var dragActive by remember(chapterIndex) { mutableStateOf(false) }
        var dragProgress by remember(chapterIndex) { mutableFloatStateOf(0f) }
        var dragStartY by remember(chapterIndex) { mutableFloatStateOf(-1f) }
        var dragStartX by remember(chapterIndex) { mutableFloatStateOf(-1f) }
        var dragHorizontal by remember(chapterIndex) { mutableStateOf(false) }
        // For the iReader-style cylinder curl we need both the lifting page (current source)
        // and the page that becomes visible underneath (target). Back face is the same base
        // bitmap turned over by the mesh (no second bitmap needed for the visible result).
        val curlPages = remember(turning, turnTo, turnChapterTo, turnChapterPage, pageIndex, turnDir, style, tone, pages, pageWidthPx, pageHeightPx) {
            if (turning && style.pageMode == 0) {
                val source = pages.getOrNull(pageIndex)
                val target = if (turnChapterTo >= 0) turnChapterPage else pages.getOrNull(turnTo)
                if (source != null && target != null) {
                    PageCurlBitmaps(
                        base = renderPageBitmap(source, style, tone, constraints.maxWidth, constraints.maxHeight, density, context),
                        reveal = renderPageBitmap(target, style, tone, constraints.maxWidth, constraints.maxHeight, density, context),
                    )
                } else null
            } else null
        }
        // 用户选定：改用干净室贝塞尔纸角卷页（见 PageCurlBezier.kt）；iReader 圆柱 renderer 留档未用。
        val curlRenderer = remember { PageCurlBezierRenderer() }

        val requestTurn: (Boolean) -> Unit = { forward ->
            if (!turning) {
                dragStartY = -1f
                dragStartX = -1f
                dragHorizontal = false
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
                                    durationMillis = if (style.pageMode == 0) 250 else 280,
                                    easing = if (style.pageMode == 0) LinearEasing else FastOutSlowInEasing,
                                ),
                            )
                            anchor = pages[target].startOffset
                            turning = false
                            turnTo = -1
                        }
                    }
                } else {
                    val nextChapter = chapterIndex + direction
                    if (nextChapter in chapters.indices) {
                        val startFraction = if (direction > 0) null else 1f
                        if (style.pageMode == 3) {
                            onChapter(nextChapter, startFraction)
                        } else {
                            val boundaryPages = paginateChapter(
                                chapters[nextChapter], nextChapter + 1, chapters.size,
                                style, tone, pageWidthPx, pageHeightPx, measurer, density,
                            )
                            val targetPage = if (direction > 0) boundaryPages.firstOrNull() else boundaryPages.lastOrNull()
                            if (targetPage == null) {
                                onChapter(nextChapter, startFraction)
                            } else {
                                turning = true
                                turnTo = -1
                                turnDir = direction
                                turnChapterTo = nextChapter
                                turnChapterPage = targetPage
                                scope.launch {
                                    turnAnim.snapTo(0f)
                                    turnAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = if (style.pageMode == 0) 250 else 280,
                                            easing = if (style.pageMode == 0) LinearEasing else FastOutSlowInEasing,
                                        ),
                                    )
                                    turning = false
                                    turnChapterTo = -1
                                    turnChapterPage = null
                                    onChapter(nextChapter, startFraction)
                                }
                            }
                        }
                    }
                }
            }
        }
        val dragStep: (Float, Float) -> Unit = dragStep@ { totalX, totalY ->
            if (style.pageMode == 3) return@dragStep
            val axis = if (style.pageMode == 2) totalY else totalX
            if (!turning && !dragActive) {
                if (abs(axis) > 1f) {
                    if (style.pageMode == 0) dragHorizontal = abs(totalY) < abs(totalX) * 0.30f
                    val forward = axis < 0f
                    val direction = if (forward) 1 else -1
                    val extent = if (style.pageMode == 2) pageHeight else pageWidth
                    val target = pageIndex + direction
                    if (target in pages.indices) {
                        turnTo = target
                        turnDir = direction
                        turnChapterTo = -1
                        turnChapterPage = null
                        turning = true
                        dragActive = true
                        dragProgress = 0f
                    } else {
                        val nextChapter = chapterIndex + direction
                        if (nextChapter in chapters.indices) {
                            val boundaryPages = paginateChapter(
                                chapters[nextChapter], nextChapter + 1, chapters.size,
                                style, tone, pageWidthPx, pageHeightPx, measurer, density,
                            )
                            val targetPage = if (direction > 0) boundaryPages.firstOrNull() else boundaryPages.lastOrNull()
                            if (targetPage != null) {
                                turnTo = -1
                                turnDir = direction
                                turnChapterTo = nextChapter
                                turnChapterPage = targetPage
                                turning = true
                                dragActive = true
                                dragProgress = 0f
                            }
                        }
                    }
                }
            }
            if (dragActive) {
                val extent = if (style.pageMode == 2) pageHeight else pageWidth
                dragProgress = (-axis * turnDir / extent.coerceAtLeast(1f)).coerceIn(0f, 1f)
            }
        }
        val finishDrag: () -> Unit = {
            if (dragActive && turning) {
                val complete = style.pageMode == 0 || dragProgress >= 0.18f
                val started = dragProgress
                scope.launch {
                    turnAnim.snapTo(started)
                    dragActive = false
                    if (complete) {
                        turnAnim.animateTo(1f, tween(if (style.pageMode == 0) 133 else 180, easing = if (style.pageMode == 0) LinearEasing else FastOutSlowInEasing))
                        val chapterTarget = turnChapterTo
                        if (chapterTarget >= 0) {
                            val startFraction = if (turnDir > 0) null else 1f
                            turning = false
                            turnChapterTo = -1
                            turnChapterPage = null
                            onChapter(chapterTarget, startFraction)
                        } else {
                            if (turnTo in pages.indices) anchor = pages[turnTo].startOffset
                            turning = false
                            turnTo = -1
                        }
                    } else {
                        turnAnim.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
                        turning = false
                        turnTo = -1
                        turnChapterTo = -1
                        turnChapterPage = null
                    }
                }
            }
        }
        val cancelDrag: () -> Unit = {
            if (dragActive && turning) {
                val started = dragProgress
                scope.launch {
                    turnAnim.snapTo(started)
                    dragActive = false
                    turnAnim.animateTo(0f, tween(160, easing = FastOutSlowInEasing))
                    turning = false
                    turnTo = -1
                    turnChapterTo = -1
                    turnChapterPage = null
                }
            }
        }
        val currentDragStep by rememberUpdatedState(dragStep)
        val currentDragFinish by rememberUpdatedState(finishDrag)
        val currentDragCancel by rememberUpdatedState(cancelDrag)
        val currentTurn by rememberUpdatedState(requestTurn)
        val currentToggle by rememberUpdatedState(onToggleChrome)
        val currentChapterIndex by rememberUpdatedState(chapterIndex)
        val currentChapterCount by rememberUpdatedState(chapters.size)
        val currentOnChapter by rememberUpdatedState(onChapter)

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
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val fraction = position.x / width
                        // iReader-style: far edges switch chapters, centre toggles menu,
                        // the side zones turn pages. Keep tap edge at least 44dp wide.
                        val edge = (width * 0.10f).coerceIn(44.dp.toPx(), 72.dp.toPx())
                        when {
                            position.x <= edge -> {
                                val target = currentChapterIndex - 1
                                if (target in 0 until currentChapterCount) currentOnChapter(target, null)
                            }
                            position.x >= width - edge -> {
                                val target = currentChapterIndex + 1
                                if (target in 0 until currentChapterCount) currentOnChapter(target, null)
                            }
                            fraction < 0.34f -> currentTurn(false)
                            fraction > 0.66f -> currentTurn(true)
                            else -> currentToggle()
                        }
                    })
                }
                .pointerInput(style.pageMode) {
                    var totalX = 0f
                    var totalY = 0f
                    val threshold = 56.dp.toPx()
                    detectDragGestures(
                        onDragStart = { pos -> totalX = 0f; totalY = 0f; dragStartY = pos.y; dragStartX = pos.x },
                        onDragCancel = { totalX = 0f; totalY = 0f; if (style.pageMode != 3) currentDragCancel() },
                        onDragEnd = {
                            if (style.pageMode == 3) {
                                if (style.pageMode == 2) {
                                    if (totalY < -threshold) currentTurn(true)
                                    else if (totalY > threshold) currentTurn(false)
                                } else {
                                    if (totalX < -threshold) currentTurn(true)
                                    else if (totalX > threshold) currentTurn(false)
                                }
                            } else {
                                currentDragFinish()
                            }
                            totalX = 0f
                            totalY = 0f
                        },
                        onDrag = { change, amount ->
                            totalX += amount.x
                            totalY += amount.y
                            if (style.pageMode != 3) currentDragStep(totalX, totalY)
                            change.consume()
                        },
                    )
                },
        ) {
            val targetPage = if (turnChapterTo >= 0) turnChapterPage else pages.getOrNull(turnTo)
            if (!turning || targetPage == null) {
                PageContent(pages.getOrNull(pageIndex), style, tone, Modifier.fillMaxSize())
            } else {
                val sourcePage = pages.getOrNull(pageIndex)
                when (style.pageMode) {
                    0 -> {
                        val forward = turnDir > 0
                        val cp = curlPages
                        if (cp != null) {
                            Canvas(Modifier.fillMaxSize()) {
                                curlRenderer.draw(
                                    drawContext.canvas.nativeCanvas,
                                    cp,
                                    progress = if (dragActive) dragProgress else turnAnim.value,
                                    forward = forward,
                                    anchorTop = if (dragStartY >= 0f) dragStartY < pageHeight * 0.5f else true,
                                    width = pageWidth,
                                    height = pageHeight,
                                    density = density.density,
                                    horizontalDrag = dragHorizontal && forward && dragStartX >= 0f,
                                    dragStartX = dragStartX,
                                    paperColor = tone.bg.toArgb(),
                                )
                            }
                        } else {
                            PageContent(sourcePage, style, tone, Modifier.fillMaxSize())
                        }
                    }
                    1 -> {
                        PageContent(sourcePage, style, tone, Modifier.fillMaxSize())
                        PageContent(
                            targetPage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer { val p = if (dragActive) dragProgress else turnAnim.value; translationX = (1f - p) * pageWidth * turnDir },
                        )
                    }
                    2 -> {
                        PageContent(
                            sourcePage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer { val p = if (dragActive) dragProgress else turnAnim.value; translationY = -p * pageHeight * turnDir },
                        )
                        PageContent(
                            targetPage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer { val p = if (dragActive) dragProgress else turnAnim.value; translationY = (1f - p) * pageHeight * turnDir },
                        )
                    }
                    5 -> {
                        PageContent(sourcePage, style, tone, Modifier.fillMaxSize().graphicsLayer { val p = if (dragActive) dragProgress else turnAnim.value; alpha = 1f - p })
                        PageContent(targetPage, style, tone, Modifier.fillMaxSize().graphicsLayer { val p = if (dragActive) dragProgress else turnAnim.value; alpha = p })
                    }
                    6 -> {
                        PageContent(
                            sourcePage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer {
                                val p = if (dragActive) dragProgress else turnAnim.value
                                rotationY = -p * 70f
                                alpha = 1f - p
                                cameraDistance = 12f * density.density
                            },
                        )
                        PageContent(
                            targetPage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer {
                                val p = if (dragActive) dragProgress else turnAnim.value
                                rotationY = (1f - p) * 70f
                                alpha = p
                                cameraDistance = 12f * density.density
                            },
                        )
                    }
                    7 -> {
                        PageContent(
                            sourcePage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer {
                                val p = if (dragActive) dragProgress else turnAnim.value
                                scaleX = 1f - 0.08f * p
                                scaleY = 1f - 0.08f * p
                                alpha = 1f - p
                            },
                        )
                        PageContent(
                            targetPage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer {
                                val p = if (dragActive) dragProgress else turnAnim.value
                                scaleX = 0.92f + 0.08f * p
                                scaleY = 0.92f + 0.08f * p
                                alpha = p
                            },
                        )
                    }
                    else -> {
                        PageContent(
                            sourcePage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer { val p = if (dragActive) dragProgress else turnAnim.value; translationX = -p * pageWidth * turnDir },
                        )
                        PageContent(
                            targetPage, style, tone,
                            Modifier.fillMaxSize().graphicsLayer { val p = if (dragActive) dragProgress else turnAnim.value; translationX = (1f - p) * pageWidth * turnDir },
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
    val fileStem = filename.substringBeforeLast('.').trim()
    val parsedTitle = Regex("《([^》]+)》").find(fileStem)?.groupValues?.get(1)?.trim()
    val parsedAuthor = Regex("作者\\s*[:：]\\s*([^《]+)").find(fileStem)?.groupValues?.get(1)?.trim()?.trim('-', ' ')
    val title = parsedTitle ?: root.optString("title").ifBlank { fileStem }
    val encoding = root.optString("encoding", "UTF-8")
    val array = root.getJSONArray("chapters")
    val chapterCount = array.length()
    val totalCodePoints = text.codePointCount(0, text.length)
    val starts = IntArray(chapterCount)
    val ends = IntArray(chapterCount)
    for (index in 0 until chapterCount) {
        val obj = array.getJSONObject(index)
        starts[index] = obj.optInt("start_char", 0).coerceIn(0, totalCodePoints)
        ends[index] = obj.optInt("end_char", totalCodePoints).coerceIn(0, totalCodePoints)
    }
    // Rust reports offsets in Unicode code points. Calling codePointCount(0, ...)
    // once per chapter is O(chapters × book length); a 2080-chapter novel would
    // freeze for minutes. Walk the text once and map only the boundary offsets.
    val wanted = (starts.toList() + ends.toList()).distinct().sorted()
    val offsets = HashMap<Int, Int>(wanted.size * 2)
    var cp = 0
    var utf16 = 0
    for (target in wanted) {
        while (cp < target) {
            utf16 += Character.charCount(text.codePointAt(utf16))
            cp++
        }
        offsets[target] = utf16
    }
    val chapters = (0 until chapterCount).map { index ->
        val obj = array.getJSONObject(index)
        val chapterTitle = obj.getString("title")
        val start = offsets[starts[index]] ?: 0
        val end = offsets[ends[index]] ?: text.length
        val raw = text.substring(start, end).trim()
        val lines = raw.lines()
        val body = if (lines.firstOrNull()?.trim() == chapterTitle) lines.drop(1) else lines
        Chapter(chapterTitle, body.map { it.trim() }.filter { it.isNotEmpty() })
    }
    return Book(
        id = "import-${System.nanoTime()}",
        title = title,
        author = parsedAuthor?.takeIf { it.isNotBlank() } ?: "本地导入",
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
