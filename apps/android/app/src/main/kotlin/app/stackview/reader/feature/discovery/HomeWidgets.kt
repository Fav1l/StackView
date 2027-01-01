package app.stackview.reader.feature.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.stackview.reader.ui.accessibleClick
import app.stackview.reader.ui.kit.SvBadge
import app.stackview.reader.ui.kit.SvHairline
import app.stackview.reader.ui.theme.SvTokens
import coil.compose.AsyncImage

/** V2 home vocabulary: every card uses the same cover ratio, type scale and hit target. */

private fun metaLine(item: DiscoveryItem): String =
    listOf(item.badge, item.updatedText, item.extra)
        .mapNotNull { it.trim().takeIf(String::isNotEmpty) }
        .joinToString(" · ")

@Composable
private fun CoverSurface(
    item: DiscoveryItem,
    modifier: Modifier = Modifier,
    radius: Int = 10,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(radius.dp))
            .background(SvTokens.Colors.Panel),
    ) {
        if (item.coverUrl.isNotBlank()) {
            AsyncImage(
                model = item.coverUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        } else {
            Text(
                item.title.trim().take(1).ifBlank { "栈" },
                color = SvTokens.Colors.Faint,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** Novel lead card: 120×160 cover + real platform fields, no invented summary. */
@Composable
internal fun NovelLeadCard(item: DiscoveryItem, onClick: () -> Unit) {
    val label = listOf("头条", item.title, item.extra, item.updatedText)
        .filter { it.isNotBlank() }
        .joinToString("，")
    Column(
        modifier = Modifier
            .padding(horizontal = SvTokens.Size.Gutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(SvTokens.Radius.Md))
            .background(SvTokens.Colors.Surface)
            .accessibleClick(label = label, onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            CoverSurface(
                item,
                modifier = Modifier.width(116.dp).aspectRatio(SvTokens.Size.CoverRatio),
            )
            Spacer(Modifier.width(SvTokens.Space.Lg))
            Column(Modifier.weight(1f)) {
                Text(
                    "今日头条",
                    color = SvTokens.Colors.AccentText,
                    fontSize = SvTokens.Type.LabelSize,
                    lineHeight = SvTokens.Type.LabelLine,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    item.title,
                    color = SvTokens.Colors.Ink,
                    fontSize = SvTokens.Type.PageTitleSize,
                    lineHeight = SvTokens.Type.PageTitleLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.extra.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        item.extra,
                        color = SvTokens.Colors.Muted,
                        fontSize = SvTokens.Type.MetaSize,
                        lineHeight = SvTokens.Type.MetaLine,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.updatedText.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "更新于 " + item.updatedText.trimStart('更', '新', ' '),
                        color = SvTokens.Colors.Faint,
                        fontSize = SvTokens.Type.LabelSize,
                        lineHeight = SvTokens.Type.LabelLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SvHairline()
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "开始阅读",
                color = SvTokens.Colors.Action,
                fontSize = SvTokens.Type.BodySize,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "→",
                color = SvTokens.Colors.Action,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Numbered editorial index row for hot lists. */
@Composable
internal fun NovelIndexRow(
    rank: Int,
    item: DiscoveryItem,
    onClick: () -> Unit,
    showRule: Boolean = true,
) {
    val label = listOf("第${rank}名", item.title, item.extra, item.updatedText)
        .filter { it.isNotBlank() }
        .joinToString("，")
    Column(Modifier.padding(horizontal = SvTokens.Size.Gutter)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SvTokens.Radius.Sm))
                .accessibleClick(label = label, onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                rank.toString().padStart(2, '0'),
                color = if (rank <= 3) SvTokens.Colors.AccentText else SvTokens.Colors.Faint,
                fontSize = SvTokens.Type.MetaSize,
                lineHeight = SvTokens.Type.MetaLine,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(28.dp),
            )
            CoverSurface(item, Modifier.width(42.dp).aspectRatio(SvTokens.Size.CoverRatio), radius = 6)
            Spacer(Modifier.width(SvTokens.Space.Md))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    color = SvTokens.Colors.Ink,
                    fontSize = SvTokens.Type.ItemTitleSize,
                    lineHeight = SvTokens.Type.ItemTitleLine,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOf(item.extra, item.updatedText).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        meta,
                        color = SvTokens.Colors.Muted,
                        fontSize = SvTokens.Type.MetaSize,
                        lineHeight = SvTokens.Type.MetaLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showRule) SvHairline(color = SvTokens.Colors.Hairline.copy(alpha = 0.7f))
    }
}

/** Two-column cover tile used by novel serial lists and comic genre results. */
@Composable
internal fun DiscoveryCoverCard(
    item: DiscoveryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadge: Boolean = true,
) {
    val label = listOf(item.title, item.badge, item.updatedText, item.extra)
        .filter { it.isNotBlank() }
        .joinToString("，")
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(SvTokens.Radius.Sm))
            .accessibleClick(label = label, onClick = onClick),
    ) {
        CoverSurface(item, Modifier.fillMaxWidth().aspectRatio(SvTokens.Size.CoverRatio))
        Spacer(Modifier.height(7.dp))
        Text(
            item.title,
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.ItemTitleSize,
            lineHeight = SvTokens.Type.ItemTitleLine,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = metaLine(item)
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBadge && item.badge.isNotBlank()) {
                    SvBadge(item.badge, accent = true)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    listOf(item.updatedText, item.extra).filter { it.isNotBlank() }.joinToString(" · "),
                    color = SvTokens.Colors.Muted,
                    fontSize = SvTokens.Type.MetaSize,
                    lineHeight = SvTokens.Type.MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Comic ranking card with the index number carved into the cover. */
@Composable
internal fun ComicRankCard(
    item: DiscoveryItem,
    rank: Int,
    onClick: () -> Unit,
) {
    val label = listOf("第${rank}名", item.title, item.badge, item.updatedText, item.extra)
        .filter { it.isNotBlank() }
        .joinToString("，")
    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(RoundedCornerShape(SvTokens.Radius.Sm))
            .accessibleClick(label = label, onClick = onClick),
    ) {
        Box {
            CoverSurface(item, Modifier.fillMaxWidth().aspectRatio(SvTokens.Size.CoverRatio))
            Text(
                rank.toString().padStart(2, '0'),
                color = SvTokens.Colors.OnAction,
                fontSize = SvTokens.Type.MetaSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(SvTokens.Radius.Xs))
                    .background(SvTokens.Colors.Ink.copy(alpha = 0.82f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            item.title,
            color = SvTokens.Colors.Ink,
            fontSize = SvTokens.Type.ItemTitleSize,
            lineHeight = SvTokens.Type.ItemTitleLine,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = listOf(item.badge, item.updatedText).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(3.dp))
            Text(
                meta,
                color = SvTokens.Colors.Muted,
                fontSize = SvTokens.Type.MetaSize,
                lineHeight = SvTokens.Type.MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
