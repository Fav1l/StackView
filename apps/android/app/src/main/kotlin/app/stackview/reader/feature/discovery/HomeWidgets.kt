package app.stackview.reader.feature.discovery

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.ui.accessibleClick
import coil.compose.AsyncImage

/** 首页共享视觉语言：卡片/行/区头/chips（漫画与小说两套首页复用同一词汇）。 */
// 与书架/阅读器/我的同一色盘（AGENTS §4 阅读视觉语言）：纸白底、墨、朱、发丝线；卡片一律白。
internal val Accent = Color(0xFFC84B2C)
internal val Ink = Color(0xFF111411)
internal val Sub = Color(0xFF5C5853)
internal val CardBg = Color(0xFFFFFFFF)
internal val HairLine = Color(0xFFDAD5CE)
internal val PaperBg = Color(0xFFFFFFFF)

@Composable
internal fun SectionHeader(title: String, subtitle: String) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, color = Sub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Text(
        title,
        color = Ink,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
internal fun BannerRow(items: List<DiscoveryItem>) {
    if (items.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { "sw-" + it.itemId + it.title }) { item ->
            Box(
                Modifier
                    .width(240.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFEAEAEA)),
            ) {
                if (item.coverUrl.isNotEmpty()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Text(
                    item.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                )
            }
        }
    }
}

@Composable
internal fun ComicCard(item: DiscoveryItem, onClick: () -> Unit) {
    val label = listOf(item.title, item.badge, item.updatedText).filter { it.isNotBlank() }.joinToString("，")
    Column(
        Modifier
            .width(110.dp)
            .accessibleClick(label = label, onClick = onClick),
    ) {
        Box(
            Modifier
                .size(110.dp, 150.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFEAEAEA)),
        ) {
            if (item.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val sub = listOf(item.badge, item.updatedText).filter { it.isNotEmpty() }.joinToString(" · ")
        if (sub.isNotEmpty()) {
            Text(sub, color = Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun NovelRow(item: DiscoveryItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = listOf(item.title, item.extra, item.updatedText).filter { it.isNotBlank() }.joinToString("，")
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardBg)
            .accessibleClick(label = label, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp, 70.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFEAEAEA)),
        ) {
            if (item.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.extra.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(item.extra, color = Sub, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.updatedText.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text("更新 " + item.updatedText, color = Sub, fontSize = 11.5.sp)
            }
        }
    }
}

/** 横滑卡片行（排行区用）。 */
@Composable
internal fun CardRow(items: List<DiscoveryItem>, onOpen: (String, String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.itemId + it.title }) { item ->
            ComicCard(item, onClick = { onOpen(item.itemId, item.title) })
        }
    }
}
