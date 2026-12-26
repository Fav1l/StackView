package app.stackview.reader.feature.sources

import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PaperBg = Color(0xFFFFFFFF)
private val Ink = Color(0xFF111411)
private val Sub = Color(0xFF5C5853)
private val Accent = Color(0xFFC84B2C)
private val Line = Color(0xFFDAD5CE)

/** M2.3 壳层「源」：双轨分段 + 静态能力报告。联网执行引擎属 M3，此处如实标注，不伪造在线能力。 */
@Composable
fun SourceScreen(onBack: () -> Unit = {}) {
    var track by remember { mutableIntStateOf(0) } // 0=漫画(Image) 1=小说(Text)
    Column(Modifier.fillMaxSize().background(PaperBg)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("←", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onBack() }.padding(10.dp))
            Text("源", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text("平台直连 / 图源 / 书源 三类分离（AGENTS §3.2）", color = Sub, fontSize = 12.sp)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("漫画轨", "小说轨").forEachIndexed { idx, label ->
                    val active = track == idx
                    Column(
                        modifier = Modifier.weight(1f).clickable { track = idx }.padding(vertical = 8.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    ) {
                        Text(label, color = if (active) Ink else Sub, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.width(28.dp).height(2.dp).background(if (active) Accent else Color.Transparent))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        }
        val items = if (track == 0) imageCapabilities() else textCapabilities()
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            items.forEach { cap ->
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFFF4F4F4), RoundedCornerShape(10.dp)).padding(14.dp),
                ) {
                    Text(cap.first, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text(cap.second, color = Sub, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
            }
            Text(
                "联网搜索 / 在线阅读执行引擎属 M3，未接入。本页仅展示双轨静态能力口径，不伪造可用性。",
                color = Sub,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private fun imageCapabilities(): List<Pair<String, String>> = listOf(
    "本地导入（已可用）" to "CBZ / ZIP / 图片文件夹三入口，原文件只读，staging 原子发布",
    "图源规则（搜索兜底，M3 接入）" to "异次元第三方解析规则清单；不整包启用、不整包提交 git、永不进小说搜索",
    "平台直连（M3/M2.4 落地）" to "栗子 / 包子等平台自写 Rust 客户端直调，不经图源规则引擎",
)

private fun textCapabilities(): List<Pair<String, String>> = listOf(
    "本地导入（已可用）" to "TXT 编码识别 + 章节切分 + charOffset 锚点；EPUB/DOCX 列 M3",
    "书源规则（搜索/换源，M3 接入）" to "声明式规则执行引擎；与小说首页官方榜单无关",
    "平台直连（M3/M2.4 落地）" to "就爱文学等榜单平台直连适配器，与书源规则分离",
)