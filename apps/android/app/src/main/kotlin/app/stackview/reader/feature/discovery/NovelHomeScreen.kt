package app.stackview.reader.feature.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stackview.reader.ui.accessibleClick
import coil.compose.AsyncImage
import android.widget.Toast

/**
 * 小说首页（wap.92xs.info 频道页布局，2026-12-25 用户指认）：
 * 男生/女生切换 → 五按钮导航（占位）→ 猜你喜欢 → 热门分类（tabs+更多占位）→ 火热连载（更多占位）。
 */
@Composable
fun NovelHomeContent(vm: NovelHomeViewModel, onOpenNovel: (String, String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        // 顶层：男生 / 女生 频道切换
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChannelTab("男生", s.channel == "boy", enabled = !s.channelLoading) { vm.setChannel("boy") }
            ChannelTab("女生", s.channel == "girl", enabled = !s.channelLoading) { vm.setChannel("girl") }
        }
        // 五按钮导航（占位：子页面暂不实现）
        // 五按钮（分类/排行榜/男生/女生/完本）：图标全部本地自绘（HomeGlyphIcon），不再拉平台图标资源。
        // 子页面占位，点击仅提示。
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val navLabels = if (s.nav.isNotEmpty()) s.nav.map { it.first } else listOf("分类", "排行榜", "男生", "女生", "完本")
            navLabels.forEachIndexed { idx, label ->
                Column(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .accessibleClick(label = label) { Toast.makeText(context, label + "子页面建设中", Toast.LENGTH_SHORT).show() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HomeGlyphIcon(
                        glyph = channelNavGlyph(label, idx),
                        color = Ink,
                        modifier = Modifier.size(30.dp),
                        strokeDp = 2.0f,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(label, color = Sub, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if ((s.loading || s.channelLoading) && s.guess.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent, modifier = Modifier.padding(24.dp))
            }
            return
        }
        // 小爱猜你喜欢
        if (s.guess.isNotEmpty()) {
            SectionTitle("猜你喜欢")
            CardRow(s.guess, onOpen = onOpenNovel)
        }
        // 热门分类（tabs 按书架/发现同一款朱色下划线语言 + 更多占位）
        SectionTitleWithMore("热门分类")
        if (s.hotTabs.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                s.hotTabs.forEachIndexed { idx, tab ->
                    val active = idx == 0
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .accessibleClick(label = "$tab 分类", role = Role.Tab, selected = active) {
                                Toast.makeText(context, tab + "分类子页面建设中", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        Text(
                            tab,
                            color = if (active) Ink else Sub,
                            fontSize = if (active) 15.sp else 14.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.width(22.dp).height(3.dp).background(if (active) Accent else Color.Transparent),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(Modifier.padding(horizontal = 12.dp)) {
            s.hotItems.forEach { item ->
                NovelRow(item, onClick = { onOpenNovel(item.itemId, item.title) })
                Spacer(Modifier.height(8.dp))
            }
        }
        // 火热连载（更多占位）
        SectionTitleWithMore("火热连载")
        Column(Modifier.padding(horizontal = 12.dp)) {
            s.serialItems.forEach { item ->
                NovelRow(item, onClick = { onOpenNovel(item.itemId, item.title) })
                Spacer(Modifier.height(8.dp))
            }
        }
        if (s.error != null && s.guess.isEmpty()) {
            Text(s.error!!, color = Sub, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** 区头 + 更多占位（子页面建设中）。 */
@Composable
internal fun SectionTitleWithMore(title: String) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Ink, fontSize = 17.5.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "更多 ›",
            color = Sub,
            fontSize = 12.sp,
            modifier = Modifier
                .accessibleClick(label = "更多 $title") {
                    Toast.makeText(context, title + "子页面建设中", Toast.LENGTH_SHORT).show()
                },
        )
    }
}

/** 频道切换 tab（男生/女生）。 */
@Composable
private fun ChannelTab(label: String, active: Boolean, enabled: Boolean, onPick: () -> Unit) {
    Text(
        label,
        color = if (active) Color.White else Ink,
        fontSize = 16.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Accent else CardBg)
            .accessibleClick(label = "$label 频道", role = Role.Tab, enabled = enabled, selected = active) { onPick() }
            .padding(horizontal = 30.dp, vertical = 11.dp),
    )
}
