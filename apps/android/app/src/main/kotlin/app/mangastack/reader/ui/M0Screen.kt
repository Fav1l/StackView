package app.mangastack.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mangastack.reader.ui.theme.*
import app.mangastack.reader.core.NativeCore

@Composable
fun M0Screen() {
    val rustLink = remember { NativeCore.linkLabel() }
    Box(Modifier.fillMaxSize().background(Paper)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            BrandHeader()
            Spacer(Modifier.height(28.dp))
            Text(
                text = "PERSONAL LIBRARY · 本地书架",
                color = AccentDark,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "我的书架",
                color = Ink,
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                lineHeight = 42.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(text = "把想看的故事，收进自己的栈。", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(18.dp))
            HeroCard()
            Spacer(Modifier.height(26.dp))
            Text(
                text = "M0 技术验证",
                color = Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "以可运行的双端骨架为准，不靠口头承诺。",
                color = Muted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(12.dp))
            MilestoneCard(
                index = "01",
                title = "共享内核",
                description = "Rust 1.100 · 图片 v7 transform 单测通过",
                status = "已验证",
                verified = true,
            )
            Spacer(Modifier.height(10.dp))
            MilestoneCard(
                index = "02",
                title = "Windows 壳",
                description = "Win32 + Direct2D + DirectWrite · 零 WebView",
                status = "已验证",
                verified = true,
            )
            Spacer(Modifier.height(10.dp))
            MilestoneCard(
                index = "03",
                title = "Android 壳",
                description = "Kotlin + Jetpack Compose · 原生界面与输入",
                status = "已验证",
                verified = true,
            )
            Spacer(Modifier.height(20.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "本地优先 · 不登录也能开始整理自己的书架",
                    color = Muted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(text = "M0 · 2026.12", color = Faint, fontSize = 10.5.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = rustLink,
                color = if (rustLink.contains("已连接")) Green else Muted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(10.dp))
            BottomNav()
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun BrandHeader() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LogoMark(Modifier.size(40.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "漫栈",
                color = Ink,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 28.sp,
            )
            Text(
                text = "MANGASTACK",
                color = Faint,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.1.sp,
            )
        }
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(PaperDeep)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(Green))
            Spacer(Modifier.width(6.dp))
            Text(text = "技术预览 · M0", color = Ink, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun LogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val radius = 11.dp.toPx()
        drawRoundRect(color = Accent, cornerRadius = CornerRadius(radius, radius))
        val bar = 2.7.dp.toPx()
        val barRadius = CornerRadius(1.3.dp.toPx(), 1.3.dp.toPx())
        drawRoundRect(
            color = RailText,
            topLeft = Offset(size.width * 0.28f, size.height * 0.27f),
            size = Size(size.width * 0.42f, bar),
            cornerRadius = barRadius,
        )
        drawRoundRect(
            color = RailText,
            topLeft = Offset(size.width * 0.28f, size.height * 0.45f),
            size = Size(size.width * 0.30f, bar),
            cornerRadius = barRadius,
        )
        drawRoundRect(
            color = RailText,
            topLeft = Offset(size.width * 0.28f, size.height * 0.63f),
            size = Size(size.width * 0.48f, bar),
            cornerRadius = barRadius,
        )
    }
}

@Composable
private fun HeroCard() {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(18.dp))
            .background(Card),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Accent))
        Column(
            Modifier.weight(1f).padding(start = 18.dp, end = 16.dp, top = 20.dp, bottom = 18.dp),
        ) {
            Text(
                text = "M0 / 基础骨架",
                color = AccentDark,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "先把地基打稳。",
                color = Ink,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 30.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Rust 共享内核 · Windows 原生界面 · Android 原生 UI。",
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Accent)
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "下一步：接入源 →",
                        color = RailText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                StackMotif(Modifier.size(96.dp, 70.dp))
            }
        }
    }
}

@Composable
private fun StackMotif(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = Color(0xFFE9DFCE),
            topLeft = Offset(0f, h * 0.12f),
            size = Size(w * 0.68f, h * 0.65f),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
        )
        drawRoundRect(
            color = Color(0xFFD9B69B),
            topLeft = Offset(w * 0.18f, h * 0.30f),
            size = Size(w * 0.70f, h * 0.68f),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
        )
        drawRoundRect(
            color = Accent,
            topLeft = Offset(w * 0.33f, h * 0.42f),
            size = Size(w * 0.67f, h * 0.58f),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
        )
        drawRoundRect(
            color = RailText,
            topLeft = Offset(w * 0.56f, h * 0.66f),
            size = Size(w * 0.22f, 2.5.dp.toPx()),
            cornerRadius = CornerRadius(1.25.dp.toPx(), 1.25.dp.toPx()),
        )
        drawCircle(
            color = Green,
            radius = 2.2.dp.toPx(),
            center = Offset(w * 0.36f, h * 0.16f),
        )
    }
}

@Composable
private fun MilestoneCard(
    index: String,
    title: String,
    description: String,
    status: String,
    verified: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Card)
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = index,
                color = AccentDark,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = title,
                color = Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            StatusChip(status = status, verified = verified)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.width(26.dp).height(3.dp).clip(RoundedCornerShape(50)).background(Accent))
        Spacer(Modifier.height(10.dp))
        Text(text = description, color = Muted, fontSize = 12.5.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun StatusChip(status: String, verified: Boolean) {
    val ink = if (verified) Green else Amber
    val bg = if (verified) GreenSoft else AmberSoft
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(ink))
        Spacer(Modifier.width(5.dp))
        Text(text = status, color = ink, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BottomNav() {
    val items = listOf("书架", "发现", "搜索", "缓存")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEachIndexed { index, label ->
            val active = index == 0
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) PaperDeep else Color.Transparent)
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "0${index + 1}",
                    color = if (active) Accent else Faint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    color = if (active) Ink else Muted,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun M0ScreenPreview() {
    MangaStackTheme { M0Screen() }
}
