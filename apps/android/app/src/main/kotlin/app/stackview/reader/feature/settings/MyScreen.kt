package app.stackview.reader.feature.settings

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.data.LibraryRepository
import org.json.JSONObject

private val PaperBg = Color(0xFFF7F7F7)
private val Ink = Color(0xFF2B2A29)
private val Sub = Color(0xFF7A7773)
private val Accent = Color(0xFFC84B2C)
private val Line = Color(0xFFE5E1DC)

/** M2.3 壳层「我的」：真实能力页（内核健康 / 清缓存 / 按书覆盖说明 / 许可），不做构建日志壳。 */
@Composable
fun MyScreen(repo: LibraryRepository) {
    var health by remember { mutableStateOf<JSONObject?>(null) }
    var cacheMsg by remember { mutableStateOf<String?>(null) }
    var clearing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { health = repo.coreHealth() }

    Column(Modifier.fillMaxSize().background(PaperBg)) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text("我的", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("栈View · 双内容原生阅读器", color = Sub, fontSize = 12.sp)
            Spacer(Modifier.height(14.dp))
        }

        // 内核健康
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(Color(0xFFFCFBF9), RoundedCornerShape(10.dp)).padding(14.dp),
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

        // 清缓存（只清可再生区）
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(Color(0xFFFCFBF9), RoundedCornerShape(10.dp)).padding(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("清缓存", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    cacheMsg ?: "只清可再生缓存（页清单 / 图片索引）；书架、进度、书签与已导入内容不动",
                    color = Sub,
                    fontSize = 12.sp,
                )
            }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            Text(
                if (clearing) "清理中" else "清理",
                color = if (clearing) Sub else Accent,
                fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !clearing) {
                    clearing = true
                    scope.launch {
                        val n = repo.clearCacheOnly()
                        cacheMsg = if (n != null) {
                            "已清 " + n.first + " 条页清单 · " + n.second + " 条图片索引"
                        } else {
                            "清理失败，稍后再试"
                        }
                        clearing = false
                        health = repo.coreHealth()
                    }
                }.padding(8.dp),
            )
        }
        Spacer(Modifier.height(10.dp))

        // 按书样式说明
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(Color(0xFFFCFBF9), RoundedCornerShape(10.dp)).padding(14.dp),
        ) {
            Column {
                Text("阅读设置", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text("全局默认 + 按书覆盖：阅读器里改样式即同时更新本书覆盖与新书默认", color = Sub, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))

        // 许可
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(Color(0xFFFCFBF9), RoundedCornerShape(10.dp)).padding(14.dp),
        ) {
            Column {
                Text("开源许可", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text("霞鹜文楷 Lite（OFL 1.1，可选字体）· PTQFlipper（MIT，小说仿真引擎）", color = Sub, fontSize = 12.sp)
            }
        }
    }
}