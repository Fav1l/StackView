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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** 漫画首页（栗子）：banner + 分类 chips + 三大排行。独立界面，与小说首页互不影响。 */
@Composable
fun ComicHomeContent(vm: ComicHomeViewModel, onOpenComic: (String, String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth()) {
        SectionHeader("漫画 · 栗子", "日漫排行 / 国漫排行 / 韩漫排行 + 分类")
        if (s.loading && s.rankSections.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent, modifier = Modifier.padding(24.dp))
            }
            return
        }
        BannerRow(s.swipers)
        // 分类 chips（冒险/恋爱/校园/古风/爆笑/科幻/热血）
        if (s.tags.isNotEmpty() || s.activeTag != null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (s.activeTag != null) {
                    item {
                        Text(
                            "‹ 全部排行",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Ink)
                                .clickable { vm.clearTag() }
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                        )
                    }
                }
                items(s.tags, key = { "tag-" + it }) { tag ->
                    val active = s.activeTag == tag
                    Text(
                        tag,
                        color = if (active) Color.White else Ink,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) Accent else CardBg)
                            .clickable { vm.loadTag(tag) }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    )
                }
            }
        }
        if (s.activeTag != null) {
            // 分类浏览结果
            SectionTitle("分类 · " + s.activeTag)
            if (s.tagLoading) {
                Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Accent)
                }
            } else if (s.tagItems.isEmpty()) {
                Text(
                    "该分类暂无结果",
                    color = Sub,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                )
            } else {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    s.tagItems.take(12).forEach { item ->
                        NovelRow(item, onClick = { onOpenComic(item.itemId, item.title) })
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        } else {
            // 三大排行（横滑卡片）
            s.rankSections.forEach { sec ->
                SectionTitle(sec.title)
                CardRow(sec.items, onOpen = onOpenComic)
            }
        }
        val err = s.error
        if (err != null && s.rankSections.isEmpty()) {
            Text(err, color = Sub, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        }
        Spacer(Modifier.height(8.dp))
    }
}