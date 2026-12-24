# iReader 默认阅读底 / UI 白 · 静态逆向分析

> 任务日期：2026-12-24 · 分析者：ireader-texture-analyst（只做静态反编译 + 截图测量；**未改 app 代码、未 commit**）
> 输入：`C:\Users\LP-WIN-NXUNE\Downloads\掌阅.apk`（78,181,599 B，SHA-256 `7DEA3AFCF8793E01F8B5CDEA25EF1A72BF48BCD43CCD270331ABCF8166675281`，包名 `com.chaozh.iReaderFree`，versionName 8.7.5.2 / versionCode 80752）与 `C:\Users\LP-WIN-NXUNE\Downloads\S61224-*.png`。

## TL;DR（给设计 / 实现的结论）

1. **默认浅色阅读主题在 APK 里是 `assets/theme_bg2.xml`（`DayThemeName=@string/spirit`）**：`DayBgColor=-592397=#FFF6F5F3`、`DayFontColor=-12961480=#FF3A3938`、`DayInfoFontColor=#FF999999`、`DayInfoBgColor=#00000000`、`DayUseBgImg=false`。截图阅读页的主色块**逐字节等于** `#F6F5F3`，正文主色等于 `#3A3938` —— 这是屏幕上正在生效的主题，不是猜测。
2. **「质感」不是纸纹/噪点。** 页面内部（x=31…1048, y=269…1942）的众数是 `#F6F5F3`，且存在整段 20 行 × 1018 列 = 20,360 px **完全同色、标准差 0.000** 的空白；无颗粒、无 repeating tile、无内部晕影。
3. 用户看到的「质感」来自**四周的书页边处理**：左 31 px 内阴影（`#A3A2A1 → #F6F5F3`，等效黑 α 0.337）、上/下各 17 px 淡阴影（`#DFDEDC ↔ #F6F5F3`，α 0.093）、右 31 px **纸叠页边**条纹（最暗到 `#817E76`，α 0.476）。每列颜色在 1674 个页面行内恒定（零行间噪声）——这是几何/渐变，不是纹理图。
4. **UI 白 = `#F7F7F7`**（顶部栏、底部栏、背景选择面板都是这个值，不是 `#FFFFFF`，也不等于纸色 `#F6F5F3`）。分隔线 `#E5E5E4`；滑杆 `#E1E1E1` / `#EBEBEB`；菜单次级字 `#7D7C7B`、三级 `#B5B5B5`。
5. 带颗粒的纸纹图确实存在于 APK（`assets/bg2.png` 158×144 暖灰粒纹 σ≈2.1；`assets/bgfine.png` 80×80 细竖条；`assets/paper.jpg` 1080×1920 做旧黄纸），但**都是可选/旧主题资产，不在默认主题的配置里**；默认页面上也量不到它们。做「有纹理」的第二个主题时再用；**默认浅色不该加噪点**。

> **补记（2026-12-24 22:35，lead，用户纠正后）**：以上 1–5 只回答「默认主题」。用户指出「更多背景」里还有很多内置颜色后，重新查 `resources.arsc` 找到 `array/custom_color_font_array` 与 `array/custom_color_bg_array`，**各 19 色**（不是截图可见的 14 色，也不是 5 个预设）。默认主题结论仍然成立，但「掌阅自带很多背景」的完整答案是这 19+19 色盘，见 §9。

---

## 1. 方法与证据边界

| 项 | 值 |
|---|---|
| APK | `掌阅.apk`，78,181,599 B，SHA-256 见上；manifest package `com.chaozh.iReaderFree`；versionName 8.7.5.2 / 80752；minSdk 21 / targetSdk 30（apktool.yml） |
| 资源解码 | apktool 3.0.3：`java -jar apktool.jar d -s -f -o %TEMP%\ireader_apktool 掌阅.apk`（只解资源，不解 smali）；输出 `res/`、`assets/`、`AndroidManifest.xml`、`apktool.yml` |
| 代码抽样 | jadx 1.5.7 `--single-class com.zhangyue.iReader.theme.loader.ThemeManager`（classes6.dex） |
| 截图测度 | Pillow 12.3.0 + numpy 2.3.5，1080×2340 PNG，直接读 RGB，不做缩放/压缩 |
| 截图命名注意 | 文件名为 `…com.XuanJunly.iReader.png`，与 APK 包名 `com.chaozh.iReaderFree` **不一致**（可能是安装/克隆后的标签）。主题色与 APK 配置**逐字节吻合**，所以按「同一 iReader UI 家族」使用；这不是对包名同一性的证明。 |

派生样本与逐像素表：`docs/research/ireader-texture-samples/`（`edge-profiles.csv`、`edge-left-right-6x.png`、`edge-top-bottom-6x.png`、`optional-texture-tiles-3x.png`）。样本均由**截图测得色**或小尺寸（64 px）裁片重建/裁切，未收录完整版权资产。

---

## 2. APK 证据：默认主题配置与可选主题

### 2.1 默认候选 `assets/theme_bg2.xml`（383 B）原文

```xml
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<string name="DayThemeName">@string/spirit</string>
<int name="DayFontColor" value="-12961480" />
<int name="DayBgColor" value="-592397" />
<boolean name="DayUseBgImg" value="false" />
<int name="DayInfoFontColor" value="-6710887" />
<int name="DayInfoBgColor" value="0" />
<int name="ThemeWeight" value="-100" />
</map>
```

转换：`-592397 → 0xFFF6F5F3`（246,245,243）；`-12961480 → 0xFF3A3938`（58,57,56）；`-6710887 → 0xFF999999`；`0 → 0x00000000` 透明。

### 2.2 全部 `theme_bg*` 配置（apktool `assets/theme_bg*.xml` 解析）

| 文件 | DayThemeName | DayBgColor | DayFontColor | DayInfoFontColor | 用图 | ThemeWeight |
|---|---|---|---|---|---|---|
| theme_bg1.xml | @string/bookflavor | #FFE6DED5 | #FF524F4C | #FF3A342B | false | -98 |
| **theme_bg2.xml** | **@string/spirit** | **#FFF6F5F3** | **#FF3A3938** | **#FF999999** | **false** | **-100** |
| theme_bg3.xml | @string/charm | #FF393435 | #FF97938F | #FFE2DDD4 | false | -96 |
| theme_bg4.xml | @string/spring | #FFFFFFFF | #FFE2DDD4 | #FFE2DDD4 | true → `/assets/bg4.png`（**文件不存在**） | — |
| theme_bg5.xml | @string/sea | #FF001D29 | #FF637079 | #FF637079 | true → `/assets/bg3.png` | -95 |
| theme_bg_huyan.xml | @string/eye | #FFCCDBBF | #FF323B32 | #FF333333 | false | -97 |
| theme_bgfine.xml | @string/fine | （无 DayBgColor） | #FF38393A | #FF38393A | true → `/assets/bgfine.png` | — |
| theme_bg_yejian*.xml（10 个夜间/省电） | night1/2/3、省电等 | #FF000000 ~ #FF251C05 | — | — | false | -99 / +96…+99 |

要点：

- **`DayUseBgImg=false` 是主题明确声明「不用背景图」**，所以默认主题不会走贴图路径。
- 唯一带 `ThemeWeight=-100` 的配置是 `theme_bg2`，其余有 weight 的为 -99…-95 或 +96…+99（数字越小越优先的语义是**推断**；也有 `theme_bg4` / `theme_bgfine` 根本没写 weight）。**决定性的证据是截图**：页面 #F6F5F3 + 正文 #3A3938 与 theme_bg2 的 DayBgColor / DayFontColor 完全一致。
- `theme_bg4.xml` 仍引用 `/assets/bg4.png`，但 APK 的 assets 列表里无该文件（只有 bg1/bg2/bg3/bg5/bgfine/paper）→ 这些是**旧主题配置的残留**，进一步说明「theme_bg* 是配置、图片可选」。
- `assets/color.skin`（4,424 B）是一个嵌套小 APK（内含 AndroidManifest.xml / resources.arsc / classes.dex / 签名），属于皮肤包机制，和纸底颜色无关，别误当主题表。
- 代码侧：`classes*.dex` 字符串里有 `DayUseBgImg`、`DayBgImgPath`、`DayBgColor`、`DayFontColor`、`ThemeWeight`（classes5），`theme_bg`（classes3/5/6）；`com.zhangyue.iReader.theme.loader.ThemeManager` 负责**皮肤包**（常量 `DESC_THEME_DEFAULT_SKIN="经典白"`、`DESC_THEME_WOOD_SKIN="原木简约"` 等）。**默认纸底由哪个类读 `theme_bg*.xml`、何时读，我没有追到调用点**（只抽了 ThemeManager 一个类）。

---

## 3. APK 里的纹理资产（可选主题素材，不是默认底）

| asset | 字节 | 尺寸/模式 | 平均 RGB | 亮度标准差* | 颜色数 | 关联 theme_bg* |
|---|---|---|---|---|---|---|
| bg1.png | 3,995 | 128×128 P | (57.7, 51.7, 53.7) | 0.92 | 7 | 无直接引用（深灰细纹） |
| **bg2.png** | 6,327 | 158×144 P | (206.7, 203.1, 195.7) | 2.07 | 7 | **无**（暖灰粒纹，最像「纸纹」） |
| bg3.png | 2,285 | 128×128 P | (5.46, 28.46, 44.46) | 0.70 | 6 | `theme_bg5` ↓ / sea |
| bg5.png | 5,256 | 128×128 P | (235.5, 233.4, 228.6) | 0.87 | 28 | 无（浅米色细纹） |
| **bgfine.png** | 94 | 80×80 P | (246, 245, 235) | 2.00 (R) | **2** | `theme_bgfine` / fine |
| **paper.jpg** | 110,200 | 1080×1920 RGB | (229.4, 218.8, 182.0) | 3.91（亮度） | 1,528 | 无 theme_bg* 引用（做旧黄纸） |

\* 亮度标准差为 RGB 三通道算术平均后的 σ；逐通道 σ 见下。

- 全量 SHA-256：
  - bg1 `338ed04074ffe32fb5740494186c61f714c141a973a771a06ec32accaf5a4cc2`
  - bg2 `afda9ee6f73cb2ddf600dd83f49074353289398b8870c1d41b2795ccd4ae6c7b`
  - bg3 `0f51601ddecf612e344e87009a0c72aa8c2045133f07265b73b8f69e53dea69f`
  - bg5 `ca5ef1a0d8e9d8223c399bb3d28130ffe1aacc1b5a53dfaf0e0561f88c2dfa1c`
  - bgfine `f116b57f3a2b3fd02120b4356976dbf620459471d9bdec57b6f369d70d199387`
  - paper.jpg `bb28aebb1eefbe6ff00452848b559fee6e97f21c2bb6cd74d2b4fe6dee6abed3`
- **bgfine 的构造**：80×80，行与行完全相同，每 2 px 换一种颜色（`#F8F7EF` ↔ `#F4F3E7` 交替，2 px 周期），纯竖条 —— 不是颗粒。
- **bg2 的构造**：7 个调色板色，RGB 逐通道 σ = (2.12, 2.03, 2.10)，最小 200,197,189 / 最大 213,209,201 —— 低对比细粒。拼缝：上下边界平均绝对差 2.33、左右 2.36（≈σ，说明它**不是无缝 tile**，平铺会有接缝；若要程序化复现需做成无缝噪声）。
- **bg5**：28 色，σ≈0.9，最亮最淡的米色细纹；**bg1**：深炭灰细纹；**bg3**：深蓝海夜纹。
- **paper.jpg**：σ=(4.33,5.17,6.32)，角落约 (219,189,130)，中心 (230,212,176)，从边缘到中心有明暗变化（旧纸感），1512 色；同样**没有 theme_bg 引用**。

**判定**：`bg2.png` / `paper.jpg` 这类才是「有纹理的纸」。默认主题（theme_bg2）明确 `DayUseBgImg=false`，截图内部也 exactly flat → **默认浅色不是它们**。截图里的「更多背景」页面只看到字体色 / 背景色色点 + 「上传背景图」，没有看到「纹理」开关（未穷尽所有页面，这是观察边界）。

---

## 4. 截图测量（1080×2340）

样本：`S61224-19573380_com.XuanJunly.iReader.png`（干净阅读页）；交叉验证 8 张阅读页：`19061606`、`19573380`、`19581449`、`19582191`、`19584652`、`19585301`、`19592417`、`21043844`；另有 `19590696`（背景选择面板）。`19594318` 是**翻页中途的压暗态**（53.4% `#7B7A79`），`21053028` / `21055761` 不是浅色阅读页（无 #F6F5F3/#F7F7F7），不纳入默认底色结论。

### 4.1 页面几何（19573380）

| 区域 | 范围 | 主色 |
|---|---|---|
| 顶部 chrome（状态栏 + 标题栏） | y 0…251 | `#F7F7F7`（除图标/文字） |
| **纸页** | y 252…1959（1708 px 高，全宽 1080） | 内部 `#F6F5F3` |
| ├ 上边阴影 | y 252…268（17 px） | `#DFDEDC → #F6F5F3` |
| ├ 内部 | y 269…1942（1674 行） | `#F6F5F3` |
| └ 下边阴影 | y 1943…1959（17 px） | `#F6F5F3 → #DFDEDC` |
| 底部 chrome（工具条/手势条） | y 1960…2339 | `#F7F7F7` + 文字/图标 |

- x 方向：左阴影 x=0…30（31 px），内部 x=31…1048（1018 px），右页边 x=1049…1079（31 px）。
- **若按 3× density（1080 px ≈ 360 dp）换算**：左/右 31 px ≈ 10.3 dp，上/下 17 px ≈ 5.7 dp（density 是假设，APK 是通用资源，不是从截图反推的唯一值）。

### 4.2 页面内部均匀性（「有没有纹理」的直接检验）

- 整屏最大单一色：`#F6F5F3`，占 58.04%（1,466,705 px）。其余是 `#F7F7F7` chrome 24.89%、正文 `#3A3938` 5.45% 等。
- 内区 x=31…1048 × y=269…1942：`#F6F5F3` 占 **86.07%**；剩余 = 文字与抗锯齿。**1018/1018 列、1674/1674 行的众数都是 `#F6F5F3`**。
- 存在 **689 行「整行内部无文字」**（x=31…1048 全是 #F6F5F3）。抽查 y=1923…1942 共 20 行×1018 列 = **20,360 px，全部 `#F6F5F3`，标准差 0.000**。
- 因此：**内部颗粒振幅 = 0，内部晕影 = 0，重复贴图 = 0**。不是「取中心一点就下结论」：内区逐列/逐行众数与空白行都支持同一结论。
- 8 张阅读页在锚点 x=0/15/30/40、y 中点，以及 x=1040/1048/1049/1060/1079 的像素**完全相同**（见 4.3 数值）→ 这是稳定帧，不是某次翻页的过渡阴影。

### 4.3 四周页边（所谓的「质感」）— 逐像素值

取空白行/列众数（与文字无关）；完整表见 `ireader-texture-samples/edge-profiles.csv`。**所有内边列在 y 269…1942 的 1674 行内取值恒定**（每个颜色计数 1674）。

**左内阴影（x 偏移 0…30；x=31 起为 #F6F5F3）**

`#A3A2A1, #A7A6A5, #AEADAC, #AFAEAC, #B2B1AF, #B7B7B5, #B9B8B7, #BBBAB9, #C1C0BF, #C3C2C0, #C6C5C3, #C9C8C6, #CDCDCB, #D0D0CE, #D2D1D0, #D6D5D4, #D9D8D6, #DCDBD9, #E0DFDD, #E2E1DF, #E5E4E2, #E7E6E4, #EAE9E8, #ECEBE9, #EDECEA, #F0EFED, #F1F0EE, #F1F0EE, #F3F2F0, #F4F3F1, #F4F3F1`

- 以黑叠在 #F6F5F3 上的等效 α = 1 − R/246：x=0 **0.337**，x=5 0.256，x=10 0.195，x=15 0.130，x=20 0.069，x=25 0.024，x=30 0.008，x=31 0。
- 拟合：α(x) ≈ 0.337·(1−x/31)^1.5（误差约 1–2 个灰阶）；精确实现请用上表或 7 个 stop（x=0/5/10/15/20/25/31）。

**上边（y 偏移 0…16，对应 y=252…268；y=269 起 #F6F5F3）**

`#DFDEDC, #E0DFDD, #E2E1DF, #E3E2E0, #E5E4E2, #E6E5E3, #E8E7E5, #E8E8E6, #EAE9E8, #EBEAE9, #ECEBE9, #EEEDEB, #EFEEEC, #F1F0EE, #F2F1EF, #F4F3F1, #F5F4F2`

**下边（y=1943…1959，之后 y=1960 起 chrome #F7F7F7）**

`#F5F4F2, #F4F3F1, #F2F1EF, #F1F0EE, #EFEEEC, #EEEDEB, #ECEBE9, #EBEAE9, #EAE9E8, #E8E8E6, #E8E7E5, #E6E5E3, #E5E4E2, #E3E2E0, #E2E1DF, #E0DFDD, #DFDEDC`

- 上/下等效 α：边缘 **0.0935** → 0；都是 17 px；上、下几乎镜像（差 ≤1 灰阶）。
- 说明：上/下渐变的每行众数在每个 y 行上覆盖约 98–100%（部分行 ~94%），也就是**整宽统一**的横向条带。上边阴影与第一行正文重叠，但不改文字颜色（仍是 #3A3938）。

**右边「纸叠页边」条带（x=1049 起，偏移 0…30）**

`#9C9991, #9C9991, #E4E3E0, #F5F4F2, #F5F4F2, #F3F2F0, #F3F2F0, #F2F1EF, #F1F0EE, #DFDEDB, #98948D, #98948D, #DAD9D7, #E8E7E5, #E5E4E2, #E2E1DF, #DFDEDC, #D7D6D5, #AAA8A2, #94928B, #D0D0CE, #CECECC, #CCCBC9, #CAC9C7, #C8C7C5, #C7C6C4, #817E76, #A5A49F, #C2C1C0, #C3C2C1, #C3C2C1`

- 这是几条「深线 + 亮带」的叠页模拟：最暗 `#817E76`（α 0.476 @x=1075），两条 2 px 的 `#9C9991` / `#98948D` 折线，2 px 的亮带等。整体不是简单渐变，是一个窄页边图形。
- 该条带与左、上、下阴影都**贯穿整个页面高度/宽度并恒定**；它们不像翻页动画的瞬时阴影。
- 角落叠加方式（左+上、右+下）没有单独拟合；直接用「逐边逐列赋值」可以无歧义复现。

### 4.4 尺寸/位置概览（可直接对照验收）

| 锚点 | 值 | 含义 |
|---|---|---|
| (540, 1000 空白处) | `#F6F5F3` | 纸底 |
| x=0, 空白行 | `#A3A2A1` | 左阴影最强 |
| x=15 | `#D6D5D4` | 左阴影中点 |
| x=30 | `#F4F3F1` | 左阴影末 |
| x=1049 | `#9C9991` | 右边条带第一条深线 |
| x=1075 | `#817E76` | 右边条带最暗 |
| y=252 (中心 x) | `#DFDEDC` | 上阴影边 |
| y=1959 | `#DFDEDC` | 下阴影边 |
| 顶部栏区 | `#F7F7F7` | UI 白 |

---

## 5. UI 白与 chrome 颜色（背景选择器 19590696 + 2 张面板截图）

| 角色 | 实测值 | 取样证据 |
|---|---|---|
| **UI 主白（chrome / sheet）** | **`#F7F7F7`** | 顶部栏 (y 80…210, x 300…500) 100%；可滚动面板区域 93.9%；字号/间距面板底部 71–93%；顶部 0…230 区域 95.9% |
| 次级抬升面 | `#FCFCFC`（`#FBFBFB` 同现） | 19061606 底部 HUD 条带 12.6% / 15.3%；**资源 `colorPrimary=#fcfcfc`** |
| 面板分隔线 | `#E5E5E4` | 19590696 y 1540…1640 带 1.0%（另见 `#FAFAFA` 少量） |
| 滑杆轨 / 未激活部分 | `#E1E1E1`（11.7%）、`#EBEBEB`（12.7%） | 19585301 y 1700…2000 |
| 正文/主字 | `#3A3938` | 阅读页 5.45%；面板标题与色板标签同色系 |
| 次级字 | `#7D7C7B` | 19590696 「更多背景」带 1.4% |
| 三级字 / 禁用 | `#B5B5B5` | 19590696 「字体颜色」小标签带 0.6% |
| 强调色文字（弱） | `#F2BFBC` | 「还原上次设置」带 1.2%（很淡的珊瑚色，对比度远不足正文） |
| 选中用色（色点） | 多种，见截图 | 字体色 7×2 + 背景色 7×2 色点；不是单一 token |

补充：

- `#F7F7F7` 在解码后的 `res/values/colors.xml` 里**找不到同名资源**（全 res 仅两处：`drawable/shape_ai_bottom_circle_bg.xml` 的 `#faf7f7f7`，以及 `layout/book_list__create_book_list_view.xml` 一个按钮 `#f7f7f7`）→ chrome 白多半是代码/布局硬编码或主题 attr；**以截图测值为准**。
- 资源里另有 `colorPrimary=#fcfcfc`、`chapter_menu_bg=#f7f6f3`、`read_menu_bg=#f9252020`、`menu_bg=#e8101010` 等；它们无法一一对应到本截图的具体控件，**不要把 `#fcfcfc` 当作 chrome 白**（实测 chrome 是 #F7F7F7，仅 HUD 次级面出现 #FCFCFC）。
- **对比度提示（延续设计系统门槛）**：`#3A3938` on `#F6F5F3` = **10.58:1** ✅；`#3A3938` on `#F7F7F7` = 10.76:1 ✅；`#999999` on `#F6F5F3` = **2.61:1** ❌（iReader 的 DayInfoFontColor，只适合非关键信息/大字号）；`#7D7C7B` on `#F7F7F7` = **3.89:1** ❌ 正文；`#B5B5B5` on `#F7F7F7` = 1.91:1 ❌。StackView 若要满足既有无障碍基线，次级/三级文字不能照抄这两个值当正文色，需保留现有 `#555A52` 等 ≥4.5 的角色，或只把它们用于占位/装饰。

---

## 6. 置信度：已证实 / 推断 / 猜测

| 级别 | 内容 |
|---|---|
| **已证实（配置原文 + 像素吻合）** | 默认主题配置 = theme_bg2；纸底 #F6F5F3；正文 #3A3938；DayUseBgImg=false；无内部纹理或晕影（std 0.000；空白整行）；四周渐变逐像素值；顶部/底部/面板 chrome #F7F7F7；分隔 #E5E5E4、滑杆 #E1E1E1/#EBEBEB；可选纹理资产及其尺寸、σ、哈希 |
| **强推断** | theme_bg2 是「默认」（ThemeWeight −100 最低；截图与它的两种颜色逐字节一致）；截图展示的是稳定阅读态而非翻页瞬态（8 张一致）；UI 白为 #F7F7F7 是设计上统一而非采样偶然（多屏/多区域出现） |
| **推测（未证实，不要当事实写）** | 页边阴影由谁绘制（`PageTurnView` 是 JNI 的，可能在 native；我没有追到 draw 调用，也没有在 res 里找到对应的 9-patch/gradient 文件）；可选纹理是否通过「更多背景」/服务端主题下发；iReader 对「更多背景」的精确交互。 |

---

## 7. StackView 复刻方案（只给方案，未改代码）

> 现状：`apps/android/.../ui/theme/Theme.kt` 的 `Paper=#F4F0E7`、`Card=#FCFAF5`；`PrototypeApp.kt` 的 `readingTones[0]` 为旧「纸白」；`docs/product/novel-typography.md` 已冻结「暖纸底 / 默认浅色主题」待本分析。下面给的是**替换候选**，最终仍需设计系统 owner 落盘（design-system.md 自称数值权威）。

### 7.1 两套白要分开定义（这是这次分析最重要的区分）

| 用途 | 旧值 | 建议新值 | 备注 |
|---|---|---|---|
| app 壳 / chrome / 面板 / sheet 的底 | `#F4F0E7` / `#FCFAF5` | **`#F7F7F7`**（主要）、`#FCFCFC`（抬升面/卡片） | 实测 chrome 白；#F7F7F7 与纸 #F6F5F3 差 1–4 级，肉眼不明显但可测 |
| 阅读纸底（默认浅色） | `#F4F0E7` | **`#F6F5F3`** | 实测 86% 内区、std 0 |
| 阅读墨色 | `#1F211D` | **`#3A3938`** | 实测 10.58:1；比旧墨暖/浅 |
| 阅读 info 字 | — | `#999999`（可选，仅点缀） | 2.61:1，只可做非关键信息；不要当次级正文 |
| 阅读 info 底 | — | `#00000000` | 透明 |
| 分隔 | `#DED7C8` | `#E5E5E4`（装饰）；控件边界仍用 ≥3:1 的 `border.control` | 设计系统已规定低对比只做装饰 |
| 滑杆轨 | — | `#E1E1E1` / `#EBEBEB` | 实测；若需要 3:1 控件边界，沿用现有 `border.control` 覆盖 |
| 次级 / 三级字 | `#555A52` / `#636860` | 保留现有对比度合格值；`#7D7C7B` / `#B5B5B5` 只可做装饰/不可当正文 | 见 §5 对比度 |

`#F7F7F7` 到 `#F6F5F3` 的关系：纸面比 chrome **略暖、略暗**（R−1,G−2,B−4），这正是 iReader 的「白但不刺眼」：**不要把两者合并成一个 token**。

### 7.2 阅读页「纸质」框架（默认浅色主题必须做的那一层）

**纸面本体**：纯色 `#F6F5F3`。**不要**加 noise、噪声 shader、repeating paper tile、全页 radial vignette。

**边缘**（建议做成阅读视口的前置装饰层 / `drawWithCache` 绘制，位于正文之下或之上都不改字色；不从属任何正文排版；不覆盖 HUD 的 `#F7F7F7`）：

1. **左**：宽 31 px@1080（≈10.3 dp@3×）；水平渐变。stops（偏移px → 色）：`0 #A3A2A1 / 5 #B7B7B5 / 10 #C6C5C3 / 15 #D6D5D4 / 20 #E5E4E2 / 25 #F0EFED / 31 #F6F5F3`。或用等效黑 α：`0 0.337 → 31 0`，曲线 ≈ `0.337·(1−t)^1.5`。
2. **上**：17 px；`#DFDEDC`（α≈0.0935）→ `#F6F5F3`；stops：`0 #DFDEDC / 4 #E5E4E2 / 8 #EAE9E8 / 12 #EFEEEC / 16 #F5F4F2 / 17 #F6F5F3`。
3. **下**：17 px 镜像：`#F6F5F3` → `#DFDEDC`（见 §4.3 的精确 17 值数组）。
4. **右**：31 px「纸叠页边」，不是普通阴影：按 §4.3 的 31 个 hex **按列 1:1** 画（0–2 的 `#9C9991` 深线、`#E4E3E0`、2px 亮带……其中 `#817E76` 最深）。可做一个 31×1 的 `ImageBitmap`/`Brush` 拉伸到整高，一次性绘制；不要每帧重新算像素。
5. **层叠与几何**：四面都贴视口边界（或整页 frame 边界）。滚动阅读时建议「固定在视口」（否则滚到中段阴影会消失——iReader 的截图里它贯穿整页，等价于固定）。不要给整个页面加外投影/圆角；页面是满宽、切边的。

**这一步才能复现用户说的质感**：不是颜色采样，而是「暖白纸 + 四周书页内阴影 + 右侧纸叠边」。实测每列取值固定 → 用几何渐变、非噪声，才能和 iReader 对齐。

### 7.3 若还想要「纹理」— 只作为可选主题（不要放进默认）

APK 中真实存在的可选纹理特征（仅供程序化近似，不直接分发资产）：

- **暖灰粒纹（bg2 系）**：158×144 tile，均值 (207,203,196)，逐通道 σ≈2.1，7 级调色，范围 200–213；**原图不是无缝的**（接缝差≈σ）→ 程序化时用 value noise / Perlin 种子生成无缝图，保持 σ≈2，不要做大斑块。
- **细竖条（bgfine 系）**：80×80，`#F8F7EF` ↔ `#F4F3E7` 2px 交替（纯 1D 周期），不要做随机。
- **浅米细纹（bg5 系）**：128×128，均值 (235,233,229)，σ≈0.9，28 色 —— 最淡、最不干扰阅读。
- **做旧黄纸（paper.jpg）**：1080×1920，均值 (229,219,182)，σ_luma 3.9，角落偏暗；可程序化「米黄底 + 轻噪 + 轻微暗角」。

建议在「阅读背景 → 更多背景」里以独立主题提供，且保留 `DayUseBgImg=false` 的默认路径。若产品坚持默认就要「有纹理」，合理的目标是 **7.2 的页边框架**，不是 bg2 的颗粒。

### 7.4 实现/验收清单

- [ ] 默认浅色 token：`paper=#F6F5F3`、`ink=#3A3938`、`info=#999999`、`infoBg=#00000000`；app chrome `#F7F7F7`；抬升 `#FCFCFC`。
- [ ] 默认纸页内区采样 = `#F6F5F3`，至少一处 20×1018 空白 **σ=0.000**；全页无 period>1 的重复图案。
- [ ] 边缘锚点回归：x=0 `#A3A2A1`；x=15 `#D6D5D4`；x=30 `#F4F3F1`；x=1049 `#9C9991`；x=1075 `#817E76`；y=252/1959 `#DFDEDC`（1080×2340 参考分辨率；其他分辨率按 dp 缩放）。
- [ ] chrome 区（顶部 252 px / 底部 380 px）为 `#F7F7F7`；不要把纸色铺到 chrome，也不要把 chrome 白铺到纸面。
- [ ] 页边层不改变正文对比度（#3A3938 仍 10.58:1）；不遮挡点击/选择/长按菜单；HUD 出现时不被阴影覆盖。
- [ ] 若做可选纹理主题：用 σ/均值/周期复刻；不要把 bg2/paper.jpg 原图打进包。
- [ ] 次级文字若要照抄 `#7D7C7B` / `#B5B5B5`，先确认对比度不达标（3.89 / 1.91）→ 按设计系统门槛留在装饰层。

---

## 8. 复现命令（本机，路径为解码后的临时目录）

```text
# 资源解码（只解资源）
java -jar apktool.jar d -s -f -o %TEMP%\ireader_apktool "C:\Users\LP-WIN-NXUNE\Downloads\掌阅.apk"

# 主题表
python -c "import zipfile,xml.etree.ElementTree as ET; z=zipfile.ZipFile(apk); ..."
# → assets/theme_bg2.xml: DayBgColor=-592397, DayFontColor=-12961480, DayUseBgImg=false

# 页面统计（19573380）
# 内部众数 #F6F5F3；x=31..1048 & y=269..1942；y=1923..1942 σ=0；
# 左/上/下/右 逐像素 arrays 见 ireader-texture-samples/edge-profiles.csv
```

派生文件（都在 `docs/research/ireader-texture-samples/`）：

| 文件 | 说明 |
|---|---|
| `edge-profiles.csv` | 4 边逐像素：side, offset_px, hex, r,g,b, darkening_alpha_vs_246（左 32 行 / 右 40 行 / 上 29 行 / 下 33 行，均含 base 或 chrome 过渡） |
| `edge-left-right-6x.png` | 由众数色重建的左（x0…31）与右（x1049…1079）条带，6× 最近邻放大，无文字、无版权素材 |
| `edge-top-bottom-6x.png` | 上 252…268 与下 1943…1959 的众数色条带（含前后 chrome 过渡），6× 放大 |
| `optional-texture-tiles-3x.png` | 6 个候选纹理资产中心 64×64 裁片（3× 放大，仅示意；源文件仍在用户 APK 里） |

---

### 变更记录

- 2026-12-24：首次静态分析；默认主题 = theme_bg2（#F6F5F3/#3A3938，无背景图），「质感」= 四边页边阴影/纸叠边（非颗粒）；UI 白 = #F7F7F7。仅研究，无代码变更。

---

## 9. 「更多背景」19+19 内置色盘（2026-12-24 22:35 补记）

### 9.1 证据：两条资源数组，size 都是 19

`aapt2 dump resources`（`E:\tools\scratch\zhangyue-resources.txt`，559 行附近）：

```
resource 0x7f030027 array/custom_color_font_array
  () (array) size=19
    [0xff374234, 0xff44393a, 0xff454039, 0xff484848, 0xff212936, 0xff271010, 0xff000000, 0xfffffafa,
     0xffe2dbd2, 0xffd9c7c2, 0xffdcdfce, 0xffd0dfd1, 0xffb8d2cf, 0xffc0c0c0, 0xff8c8c8c, 0xff666666,
     0xff5f5353, 0xff3d4e4e, 0xff1f4353]
resource 0x7f030026 array/custom_color_bg_array
  () (array) size=19
    [0xff816768, 0xff7c7364, 0xff5e5e5e, 0xff20321a, 0xff333333, 0xff321010, 0xff000000, 0xfffffafa,
     0xffc0c0c0, 0xffdbd1c5, 0xffc5bbae, 0xffcacbbb, 0xffbacabd, 0xffb5ba9a, 0xffb69b94, 0xff688080,
     0xff6b7d65, 0xff596476, 0xff001623]
```

- 用户实机截图（2026-12-24 22:05 / 22:15 的「更多背景」「选择翻页方式」）只截到了可见行，所以看起来像 14 色；**资源表写的是 19**。用户纠正后按 19 全量实现。
- 这是**两排独立的可选调色板**：字体颜色 19 选 1、背景颜色 19 选 1。不是 5 个主题，也不是一对对绑定的 19 个主题。默认主题仍是 `#F6F5F3 / #3A3938`（不在 19+19 数组里）。
- 本轮没有找到/实现“上传背景图”或取色器；只落 APK 里能读到的两组内置色。
- 证据边界与 §1 相同：APK 包名 `com.chaozh.iReaderFree`；用户截图包名 `com.XuanJunly.iReader`。色值与两轮截图可见色一致，但“截图 App 与 APK 完全同一构建”仍未被证明。

### 9.2 StackView 落地（Android）

| 项 | 实现 |
|---|---|
| 色盘 | `ireaderFontColors` / `ireaderBgColors`（各 19 个 Long，APK 原顺序）→ 「更多背景」页两排 7 列圆形色点 |
| 默认 | `tone=0` + `customBg=0` + `customFg=0` → 仍是纸白 `#F6F5F3 / #3A3938`，边缘按原实测 |
| 选背景 | `customBg=色值`；若用户尚未选过字色，自动从 19 个字体色中取与该底对比度最高的一色并高亮 |
| 选字色 | 只改 `customFg`（没选背景则继续用纸白底）；页面即时预览 |
| 对比度 | 页面实时显示 `字/底对比度 x.x : 1`；< 4.5 提示“偏低，建议换色”，< 3 提示“太低” |
| 预设 | 快捷设置的 5 个主题色点仍是预设；点任一预设会清空自选字/底色。夜间按钮同样先清自选 |
| 恢复 | 「恢复纸白」= `tone=0, customBg=0, customFg=0` |
| 辅助色 | 自选态下 secondary/tertiary/line/selected 由字色按 alpha 派生；强调色按底色明暗切到可读的橙/亮橙 |
| 未做 | 上传背景图、任意取色器；文字颜色/背景色不写入磁盘（沿用本原型的内存状态） |

### 9.3 书边效果：个性化开关 + 全幅贴边

- **开关**：`BookStyle.showPageEdges: Boolean = true`（默认开启）。UI 在「更多设置」→「书边效果」`关闭 / 开启` 分段控件；不是常驻。
- **全幅**：阅读页 root 仍用 `windowInsetsPadding(safeDrawing)` 保证正文/菜单在安全区；`ReaderPaperEdges` 的 Canvas 以 `extendTop = 顶部 safe inset`、`extendBottom = 底部 inset` 画出边界，因此**全屏阅读（chrome 收起）时顶部淡影从 y=0 开始、底部到屏幕最后一行**。chrome 展开时使用 0 延伸，边缘被上下菜单栏覆盖（不出现“菜单上方悬着一条阴影”）。
- **自适应**：边值从截图实测 RGB 换算为“相对 #F6F5F3 的压暗 α”（`edgeDarkAlpha`），再以 `Color.Black.copy(alpha=…)` 叠加到当前底色：纸白上逐列结果与实测一致；其他自选浅色底获得同比例边缘；深色底上会较淡/不可见。
- **验收锚点（MuMu 1080×1920，Android 15，480dpi）**：
  - 默认纸白 + 边缘开 + chrome 收起：y=0 中央 = `#DFDEDC`，y=3 ≈ `#E3E2E0` … y=15 ≈ `#F4F3F1`，y=18 = `#F6F5F3`；x=0,y=0 为左侧阴影（与最上边叠合）；最底一行也是阴影色。
  - 关闭开关：y=0 和 x=0 均回到 `#F6F5F3`，整页无边缘条。
  - 自选深色：如 bg=`#816768`，像素逐值等于 `(129,103,104)`；自动字色 `#FFFAFA`，对比度 5.0:1。
  - 自选字 `#D9C7C2` + `#816768` 底：对比度 3.8:1，页面提示“偏低，建议换色”。
- 相关 UI 文案/标签用的 hex 来自 `Color.toArgb()`，避免浮点通道显示 ±1。

### 9.4 复现命令

```powershell
aapt2 dump resources 'C:\Users\LP-WIN-NXUNE\Downloads\掌阅.apk' > E:\tools\scratch\zhangyue-resources.txt
Select-String -Path E:\tools\scratch\zhangyue-resources.txt -Pattern 'custom_color_(bg|font)_array'
# 然后在 559 行附近读 size=19 的两条数组
```

### 变更记录（补）

- 2026-12-24 22:35：补 §9 —— 「更多背景」19+19 色盘资源证据、自选落地方案、书边开关与全幅贴边验收。
