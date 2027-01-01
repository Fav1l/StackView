package app.stackview.reader.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.data.LibraryRepository
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject

private val PaperBg = Color(0xFFFFFFFF)
private val Ink = Color(0xFF111411)
private val Sub = Color(0xFF5C5853)
private val Accent = Color(0xFFC84B2C)
private val Line = Color(0xFFDAD5CE)
private val CardBg = Color(0xFFF4F4F4)
data class HistoryEntry(
    val onlineId: String,
    val kind: String,
    val platform: String,
    val title: String,
    val coverUrl: String,
    val chapterIndex: Int,
    val visitedAtMs: Long,
)
/**
 * M2.4 我的页：QQ 头像（q.qlogo.cn 直链）、源一级按钮、历史记录（合并+筛选）、内核状态、清缓存。
 */
@Composable
fun MyScreen(
    repo: LibraryRepository,
    homeMode: String = "parallel",
    onSetHomeMode: (String) -> Unit = {},
    onOpenSources: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenOnline: (platform: String, itemId: String, title: String, cover: String) -> Unit = { _, _, _, _ -> },
) {
    var health by remember { mutableStateOf<JSONObject?>(null) }
    var cacheMsg by remember { mutableStateOf<String?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var historyFilter by remember { mutableStateOf("all") }
    var qqBound by remember { mutableStateOf(false) }
    var qqUin by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        health = repo.coreHealth()
        val o = runCatching { repo.platformVerb("settings.get", org.json.JSONObject().put("key", "qq_uin")) }.getOrNull()
        val uin = o?.optJSONObject("value")?.optString("value") ?: ""
        if (uin.isNotEmpty()) { qqBound = true; qqUin = uin }
    }

    LaunchedEffect(historyFilter) {
        val filter = historyFilter
        val o = runCatching {
            repo.platformVerb("history.list", org.json.JSONObject().put("kind", filter).put("limit", 50))
        }.getOrNull()
        val arr = o?.optJSONArray("items")
        val list = buildList {
            for (i in 0 until (arr?.length() ?: 0)) {
                val it2 = arr!!.optJSONObject(i) ?: continue
                add(HistoryEntry(
                    onlineId = it2.optString("online_id"),
                    kind = it2.optString("kind"),
                    platform = it2.optString("platform"),
                    title = it2.optString("title"),
                    coverUrl = it2.optString("cover_url"),
                    chapterIndex = it2.optInt("chapter_index", 0),
                    visitedAtMs = it2.optLong("visited_at_ms", 0),
                ))
            }
        }
        if (historyFilter == filter) history = list
    }

    Column(Modifier.fillMaxSize().background(PaperBg).statusBarsPadding().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFFEAEAEA))) {
                    if (qqBound) {
                        AsyncImage(
                            model = "https://q.qlogo.cn/headimg_dl?dst_uin=" + qqUin + "&spec=640",
                            contentDescription = "头像",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(Modifier.fillMaxSize().background(Color(0xFFC84B2C)), contentAlignment = Alignment.Center) {
                            Text("栈", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(if (qqBound) "已绑定 QQ" else "栈View 读者", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        if (qqBound) "QQ 头像已加载" else "本地阅读 · 数据只在本机",
                        color = if (qqBound) Accent else Sub,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(CardBg, RoundedCornerShape(10.dp)).clickable { onOpenSources() }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("源管理", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(3.dp))
                Text("漫画图源 / 小说书源，双轨分离", color = Sub, fontSize = 12.sp)
            }
            Text("›", color = Sub, fontSize = 18.sp)
        }
        Spacer(Modifier.height(10.dp))
        // 笔记：划线与想法（按书聚合）
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(CardBg, RoundedCornerShape(10.dp)).clickable { onOpenNotes() }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("笔记", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(3.dp))
                Text("划线与想法 · 按书聚合", color = Sub, fontSize = 12.sp)
            }
            Text("›", color = Sub, fontSize = 18.sp)
        }
        Spacer(Modifier.height(10.dp))
        // 历史记录（合并 + 筛选）
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(CardBg, RoundedCornerShape(10.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("历史记录", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(3.dp))
                Text("漫画与小说合并显示", color = Sub, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("全部" to "all", "漫画" to "image", "小说" to "text").forEach { (label, key) ->
                    val active = historyFilter == key
                    Text(
                        label,
                        color = if (active) Color.White else Sub,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) Accent else Color.Transparent)
                            .clickable { historyFilter = key }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (history.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(50.dp), contentAlignment = Alignment.Center) {
                Text("还没有阅读记录", color = Sub, fontSize = 12.sp)
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                history.forEach { entry ->
                    Row(
                        Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(10.dp)).clickable {
                            onOpenOnline(entry.platform, entry.onlineId.split(":").last(), entry.title, entry.coverUrl)
                        }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp, 58.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFEAEAEA))) {
                            if (entry.coverUrl.isNotEmpty()) {
                                AsyncImage(
                                    model = entry.coverUrl,
                                    contentDescription = entry.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                (if (entry.kind == "image") "漫画" else "小说") + " · 第 " + (entry.chapterIndex + 1) + " 章",
                                color = Sub,
                                fontSize = 11.sp,
                            )
                        }
                        Text(
                            if (entry.kind == "image") "漫" else "文",
                            color = Color.White,
                            fontSize = 10.sp,
                            modifier = Modifier.background(
                                if (entry.kind == "image") Color(0xFF7B9AC8) else Color(0xFFB8846C),
                                RoundedCornerShape(4.dp),
                            ).padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(CardBg, RoundedCornerShape(10.dp)).padding(14.dp),
        ) {
            Column {
                Text("内核状态", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                val h = health
                val schema = h?.optInt("schema_version", -1) ?: -1
                val counts = h?.optJSONObject("counts")
                val line = if (h == null) "读取中…" else "schema v$schema · 小说 " + (counts?.optInt("text_books", 0) ?: 0) + " · 漫画 " + (counts?.optInt("image_books", 0) ?: 0)
                Text(line, color = Sub, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        // 首页自定义（用户指令 2026-12-25）：默认并列；独占时另一侧首页不加载。
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .background(CardBg, RoundedCornerShape(10.dp))
                .padding(14.dp),
        ) {
            Text("首页自定义", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text("并行预载小说与漫画两轨首页，在首页顶部切换；独占后只加载所选一轨", color = Sub, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("parallel" to "并列", "novel" to "仅小说", "comic" to "仅漫画").forEach { (key, label) ->
                    val active = homeMode == key
                    Text(
                        label,
                        color = if (active) Color.White else Ink,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) Accent else CardBg)
                            .clickable { onSetHomeMode(key) }
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(CardBg, RoundedCornerShape(10.dp)).padding(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("清缓存", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(cacheMsg ?: "只清可再生缓存；书架、进度、历史不动", color = Sub, fontSize = 12.sp)
            }
            Text(
                if (clearing) "清理中" else "清理",
                color = if (clearing) Sub else Accent,
                fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !clearing) {
                    clearing = true
                    scope.launch {
                        val n = repo.clearCacheOnly()
                        cacheMsg = if (n != null) "已清 " + n.first + " 条页清单 · " + n.second + " 条图片索引" else "清理失败"
                        clearing = false
                        health = repo.coreHealth()
                    }
                }.padding(8.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(CardBg, RoundedCornerShape(10.dp)).padding(14.dp)) {
            Column {
                Text("开源许可", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text("霞鹜文楷 Lite（OFL 1.1，可选字体）· PTQFlipper（MIT）", color = Sub, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}
