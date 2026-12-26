package app.stackview.reader.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.data.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val NPaper = Color(0xFFFFFFFF)
private val NInk = Color(0xFF111411)
private val NSub = Color(0xFF5C5853)
private val NAccent = Color(0xFFC84B2C)
private val NCard = Color(0xFFF4F4F4)

/** 我的 · 笔记：划线与想法按书聚合（图4 样式：书名 + 更新时间 + 条数），点入看列表（最新在前）。 */
@Composable
fun NotesScreen(repo: LibraryRepository, onBack: () -> Unit) {
    var books by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var selectedTitle by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val o = withContext(Dispatchers.IO) { runCatching { repo.platformVerb("highlight.books") }.getOrNull() }
        val arr = o?.optJSONArray("books")
        books = buildList { for (i in 0 until (arr?.length() ?: 0)) (arr!!.optJSONObject(i))?.let { add(it) } }
        loaded = true
    }

    Column(Modifier.fillMaxSize().background(NPaper).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("←", color = NInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { if (selectedKey != null) selectedKey = null else onBack() }.padding(10.dp))
            Text(if (selectedKey == null) "笔记" else selectedTitle, color = NInk, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        if (selectedKey == null) {
            if (loaded && books.isEmpty()) {
                Text("还没有划线和想法\n长按正文选中句子即可划线或写想法", color = NSub, fontSize = 14.sp, modifier = Modifier.padding(24.dp))
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(books.size) { i ->
                    val b = books[i]
                    val title = b.optString("title")
                    val cnt = b.optInt("count")
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp)).background(NCard)
                            .clickable {
                                selectedKey = b.optString("book_key"); selectedTitle = title
                            }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title, color = NInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Text("划线/想法 " + cnt + " 条", color = NSub, fontSize = 12.sp)
                        }
                        Text(cnt.toString(), color = NAccent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(" ›", color = NSub, fontSize = 18.sp)
                    }
                }
            }
        } else {
            LaunchedEffect(selectedKey) {
                val o = withContext(Dispatchers.IO) { runCatching { repo.platformVerb("highlight.list", JSONObject().put("book_key", selectedKey!!)) }.getOrNull() }
                val arr = o?.optJSONArray("items")
                items = buildList { for (i in 0 until (arr?.length() ?: 0)) (arr!!.optJSONObject(i))?.let { add(it) } }
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(items.size) { i ->
                    val h = items[i]
                    val isThought = h.optString("kind") == "thought"
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(10.dp)).background(NCard).padding(14.dp)) {
                        Text((if (isThought) "想法 · " else "划线 · ") + "第 " + (h.optInt("chapter_index") + 1) + " 章", color = NAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(h.optString("quote"), color = NInk, fontSize = 15.sp)
                        if (isThought && h.optString("thought").isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(h.optString("thought"), color = NSub, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}