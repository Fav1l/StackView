# 栈View · StackView

> 一个 **flash、lite、低占用、好看、好用** 的原生 **漫画 + 小说** 阅读器。Windows 与 Android 双端，本地优先，支持导入开源阅读书源与独立的异次元图源轨。

**当前状态（2026-12-25 · M 里程碑制）**：漫画与小说 **各占 50% 权重**，按 **M 里程碑**推进（路线与目标架构见 [ADR-0003](docs/adr/0003-dual-content-m-roadmap-and-target-architecture.md)，理念与硬约束见 [AGENTS.md](AGENTS.md)）。**M2.0 与 M2.1 均已完成并通过退出标准（Gate）**——正式主入口 `MainActivity` 已切到新的 `StackViewApp`（脱离 `ui.prototype`）：**DB 书架**（50/50 封面网格、自研页签滑轨筛选、跨类型继续读、TXT / CBZ / 图片文件夹 SAF 后台导入、空书架零崩溃、5 秒撤销移除）+ **小说阅读器**（`char_offset` 真锚点、PTQ 全量仿真与跨章同动画 + 其余四种翻页、纸白/19+19/五预设/纸边/五卡选择器/护眼，样式与进度落 SQLite）+ **真实漫画阅读器**（页漫连续跨章 `HorizontalPager`、条漫章缝连续滚动 + `BitmapRegionDecoder` 长图切片、页内比例进度恢复）。**下一子项 M2.2**（Windows 原生双阅读器与 Gate 0 清账）；M2.3 再做全局 `书架/源/我的` 三 tab、按书设置覆盖与 `PrototypeApp.kt` 留档文件退役。M1 视觉资产全部迁入保留。

**2026-12-25 双端技术栈审计**：[ADR-0005](docs/adr/0005-windows-desktop-stack-audit.md) 决定 Windows **继续 Win32 纯 Rust 自绘**（分发为**安装版 + 便携版**，单 exe 非硬指标）（WinUI 3 自包含在本机零交互 6 秒内 `0xC000027B` 崩溃，C#/C++ 同偏移；WPF UIA 最好但空闲 WorkingSet 162MB、无 trim/AOT）；[ADR-0006](docs/adr/0006-android-stack-audit.md) 决定 Android **继续 Kotlin + Jetpack Compose**（CMP 对 Android 零增益、Flutter/RN 违反原生红线；缺口在工程纪律不在栈）。合并门禁见 [docs/ci-gate.md](docs/ci-gate.md)（Rust fmt/clippy/test + Android assemble/lint/单测 + Markdown 链接/空白 + `ci-gate` 汇总）。**工程流程**（任务卡 / 门禁矩阵 / 发布 / 复盘 / AI 失败模式库）见 [docs/process](docs/process/README.md)；本轮审计的 14 份独立子代理报告与运行时证据存档见 [docs/audit/2026-12-25-stack](docs/audit/2026-12-25-stack/README.md)。

## 现在能看到的（原型，不是完成品）

- **当前主入口（M2.1 正式 feature 壳）**：新书架（`feature/library`）直接读写 Rust SQLite——`小说 2 · 漫画 3` 同架显示、页签滑轨筛选、SAF 三种本地导入、5 秒撤销移除、真封面缩略图；小说进 `feature/reader/text`（文楷 18sp、纸白与纸页边缘、`char_offset` 精确进度、PTQ 跨章卷页），漫画进 `feature/reader/comic`（页漫/条漫、长图切片、模式切换保锚点）。下列 M1 期截图多为历史设计参考，最新实测证据图见 [M2 路线与验收记录](docs/roadmap.md)。

> **验证环境**：下方 M1 期截图来自第三方模拟器 MuMu（**auxiliary only**）。2026-12-25 起主验证环境固定为 **Android Studio Emulator（AVD `stackview_api36`）**，Android 冒烟门禁 14/14 在 AVD 上通过（见 [验证环境策略](docs/process/android-emulator-policy.md)）。**模拟器通过不等于真机通过**，相机/NFC/蓝牙/GPS 等按需真机验证。

- **Android 原型（第七/八轮）**：M1 封面书架（**用户已选 logo A「破格 OFF-GRID」** + 本地 TXT 导入）；点中间呼内联菜单。**顶栏只留返回 / 更多**；读菜单 **200ms** 整块进出（底栏从下方滑入 + 淡入；顶栏从上方滑入）；菜单内切面板 **300ms**（高度 + alpha 0.3→1）；底栏 目录/亮度/夜间/设置 换成**自绘线性矢量图标**。**点设置**：同位置切快捷设置——A−/字号/A+、字体、4 档行距、**5 个掌阅同款预设**（第 2 个羊皮纸带纹理预览）、更多间距/更多背景、仿真翻页/更多设置；**点亮度**：滑杆 + 系统亮度 + 护眼 switch。**纸白阅读** = `#F6F5F3` / `#3A3938` 平色 + 掌阅纸页边缘；**「更多背景」= 掌阅 APK 的 19 字体色 + 19 背景色**（独立两排、实时对比度、低对比警告、自动配字色、恢复纸白；上传背景图/自定义取色器未做）；**快捷 5 预设** = 纸白 / 羊皮纸 / 米灰 `#E6DED5` / 护眼绿 `#CCDBBF` / 夜墨 `#393435`；**羊皮纸 = 自研程序纸纹**（不是平色、不是掌阅图片素材）；**「书边效果」= 更多设置 里的关闭/开启开关**（默认开；全屏时贴到屏幕最上/最下，含系统状态栏 inset；关闭后回到干净底色）。**翻页方式 = 贴底五卡 overlay**（掌阅同序：仿真 / 左右覆盖 / 上下滑动 / 无动效 / 平移；横向滚动、选中 1.0 / 未选 0.4；额外淡入/3D/缩放已移出主选择器）；跟手拖动（≥18% 完成，否则回弹）、跨章也动画仍在。**护眼 = SYSTEM_ALERT_WINDOW 全屏暖色悬浮滤镜**（1000–6000K / 蓝光 0–80% / 背光 0–40%）。目录/笔记/书签三 tab、书签、全文搜索、音量键、显示系统状态栏、进度范围/格式。前几轮魅族 17 真机实测、本轮 MuMu 截图。
  **第八轮：仿真翻页（mode 0）已换成 `PageCurlCylinderRenderer`（按掌阅 native 0x10cbd4 圆柱映射 + MuMu 逐帧实测）：横向拖动=竖折线/24px 折痕/30% 镜像 ghost/258px 阴影；斜向拖动=圆柱 drawBitmapMesh 狗耳 + 背面镜像。旧 MIT GoogleCurl 正弦波不再用于 mode 0。**
- **默认排版（依据 [阅读工效学调研](docs/research/reading-ergonomics.md)）**：霞鹜文楷 18sp、400 字重、1.8× 行高、2 字缩进、**0.4em 段距**、左右 24dp/上 26dp/下 54dp；标题随字号 1.5em；<360dp 边距 16dp、>32em 版心自动加边；纸白默认（bg #F6F5F3 / fg #3A3938，掌阅同款；UI #F7F7F7），夜墨/纯黑只作选项。文楷是用户偏好，不宣称“更科学”。
- **Windows 原型（停在第六轮，本轮未同步）**：白底 M1 封面网格书架、带封面的继续读卡、3 本小说；分页阅读（当前一章一页）、点中间内联 chrome、目录跳章、亮度循环、夜间切换、字号循环、方向键/滚轮/空格、分层 Esc。**尚未同步第七/八轮**：新标、5 掌阅预设、19+19 背景、羊皮纸纹理、书边开关、五卡翻页选择器/新菜单动效、iReader 风格仿真卷页；也缺 TXT 导入、书签/搜索、护眼悬浮窗、阅读设置子页、翻页动画/真正章内分页、持久化。
- **共享 Rust 内核**：两种书源/图源方言的解析、归一化、静态能力分级；TXT 编码识别、章节切分与字符偏移；26 项单测。
- **未做且不假装已做**（截至 M2.1 完成）：联网书源规则执行（CSS/XPath/JSONPath/JS）、JS 沙箱、联网搜索/详情/目录/正文与在线图源加载（均归 M3，未做）；EPUB/DOCX 导入；**Windows 第七轮以后的同步与 Windows 漫画阅读器**（Windows 仍第六轮，M2.2 做）；全局 `书架 / 源 / 我的` 三 tab 壳与「我的」正式设置页、源管理页替换研究卡、`PrototypeApp.kt` 退役出主源码路径（M2.3，当前主壳为书架单页）；按书独立样式覆盖（当前小说样式全局持久化，M2.3 加按书覆盖）；漫画章内搜索/页缩略图目录与漫画书签面板（书签内核已通，阅读内 UI 面板留 M2.3）；笔记/划线（**不做空壳 tab**）；上传背景图 / 自定义取色器；自动阅读/听书；版心预设。历史卷页几何逆向数据（第 8/9 轮 iReader native 研究）见 [native 深挖](docs/research/ireader-pageturn-native-deep.md) 与 [深挖续](docs/research/ireader-pageturn-native-deep2.md)，当前 mode 0 UI 走全量 PTQFlipper 引擎，不使用那些旧近似数值。

![Android 书架：已选 logo A「破格 OFF-GRID」+ 双内容副标题 + M1 2 列封面（MuMu 1080×1920）](docs/assets/stackview-android-library.png)

![Android 纸白阅读：默认平色 #F6F5F3 + 纸页边缘，全屏时顶部淡影从 y=0 开始（MuMu 1080×1920）](docs/assets/stackview-android-reader.png)

![Android 内联中心菜单：顶栏只留返回/更多，底栏为自绘线性图标；200ms 整块进出](docs/assets/stackview-android-chrome.png)

![快捷设置：掌阅同款 5 个背景预设（第 2 个羊皮纸带纹理预览）、4 档行距、A−/字号/A+、仿真翻页/更多设置](docs/assets/stackview-android-quick-settings.png)

![亮度：自绘太阳线性图标 + 滑杆 + 系统亮度 + 护眼模式](docs/assets/stackview-android-brightness.png)

![护眼模式子页：滤镜颜色 1500K / 蓝光过滤 25% / 背光削弱 5% / 恢复默认](docs/assets/stackview-android-eye-settings.png)

![护眼模式开启：全屏暖色悬浮滤镜（截图变暖）](docs/assets/stackview-android-eye-on.png)

![更多设置：进度/音量键/全屏/状态栏，以及新增的「书边效果」关闭/开启开关](docs/assets/stackview-android-more-settings.png)

![更多间距：全屏子页里的 5 条滑杆](docs/assets/stackview-android-spacing.png)

![选择翻页方式：贴底五卡 overlay，掌阅同序，选中 1.0 / 未选 0.4，第 5 张横向滚动可见](docs/assets/stackview-android-page-modes.png)

![更多背景：掌阅 APK 的 19 个字体颜色 + 19 个背景颜色（两排独立；含对比度提示）](docs/assets/stackview-android-more-backgrounds.png)

![羊皮纸预设：自研 1080×2340 程序纸纹 + 纸页边缘（不是平涂，不是掌阅图片素材）](docs/assets/stackview-android-reader-parchment.png)

![⋮ 更多菜单：添加书签 / 全文搜索](docs/assets/stackview-android-menu-more.png)

![三 tab 书内导航：目录 / 笔记 / 书签](docs/assets/stackview-android-toc-tabs.png)

![仿真翻页（右上斜拖，p≈0.5）：圆柱 drawBitmapMesh 狗耳 + 背面镜像 + 折痕阴影](docs/assets/stackview-android-curl-corner.png)

![仿真翻页（横向拖动）：竖折线 + 24px 折痕 + 30% 镜像 ghost + 258px 阴影（实测层参数）](docs/assets/stackview-android-curl-horizontal.png)

![PTQ 仿真翻页跨章中帧（第2章末页卷向第3章，无瞬间跳章）](docs/assets/stackview-android-ptq-boundary-curl.png)

![《仙逆》13.67MB / 2095 章导入成功（书名/作者解析）](docs/assets/stackview-android-xianni-library.png)

![历史：早前的 OLED 纯黑夜间（现在快捷预设的夜间是夜墨 #393435；纯黑可在 更多背景 选 #000000）](docs/assets/stackview-android-night.png)

![Android 书源双轨与能力报告](docs/assets/stackview-android-sources.png)

![Windows 白底 M1 封面书架](docs/assets/stackview-windows-library.png)

![Windows 分页阅读器](docs/assets/stackview-windows-reader.png)

![Windows 内联 chrome](docs/assets/stackview-windows-reader-chrome.png)

更多证据：[已选 logo A「破格」多选板](docs/brand/stackview-logo-options.md) · [Windows 书架](docs/assets/stackview-windows-library.png) · [书签 tab](docs/assets/stackview-android-bookmarks.png) · [全文搜索](docs/assets/stackview-android-search.png) · [旧平台品牌板（历史）](docs/assets/stackview-platform-board.png) · [四媒场景应用板（历史）](docs/assets/stackview-platform-scenes.png)。研究：[沉浸式阅读记录](docs/product/immersive-reading.md) · [阅读工效学](docs/research/reading-ergonomics.md) · [翻页实现与许可](docs/research/page-turn-references.md) · [掌阅菜单拆解](docs/product/ireader-menu-reference.md) · [掌阅背景静态逆向](docs/research/ireader-background-static-analysis.md) · [掌阅翻页静态分析](docs/research/ireader-pageturn-static-analysis.md) · [掌阅菜单动效](docs/research/ireader-ui-motion-static-analysis.md) · [全应用对齐盘点](docs/research/ireader-app-surface-alignment.md) · [native deep2](docs/research/ireader-pageturn-native-deep2.md) · [runtime frames2](docs/research/ireader-pageturn-runtime-frames2.md) · [logo options](docs/brand/stackview-logo-options.md)。

## 重新评估后的决定

完整决定见 [ADR-0002](docs/adr/0002-stackview-novel-pivot.md)。

- **名称与品牌**：栈View / StackView。2026-12-24 晚用户质疑旧「偏转 DEFLECT」后要求多方案自选；我已出 A–F 多选板（[stackview-logo-options.md](docs/brand/stackview-logo-options.md)）。**用户已选定 A「破格 OFF-GRID」**（旧 D：两格墨守秩序 + 暖纸空位 + 朱红页叠滑出 + 琥珀边）——已换 App 书架头（`StackViewMark`）、Android 启动图标（深底纸白变体）与 Windows 顶栏标。B「偏转」、C「出格」、D 叠扇、E 缺口、F 叠圆留作历史备选；Windows 其余仍停在第六轮。
- **阅读版式参考掌阅 iReader（只取优点，但第七轮确认不能只取结构）**：掌阅是全局参照——阅读、菜单、背景、翻页选择器都按它的静态分析对齐；但**不复制其商标/logo、图片素材或代码**。掌阅 5 种翻页是 native，未恢复可信的时长/曲线/阈值；更多背景内置 19+19 色已实现；上传背景图/取色器未做。自动阅读/听书仍 Defer/Drop，不照搬悬浮听、常驻页脚进度。详见 [翻页静态分析](docs/research/ireader-pageturn-static-analysis.md)、[native 深挖](docs/research/ireader-pageturn-native-deep.md)、[逐帧实测](docs/research/ireader-pageturn-runtime-frames.md)、[菜单动效](docs/research/ireader-ui-motion-static-analysis.md)、[全应用对齐盘点](docs/research/ireader-app-surface-alignment.md)。
- **第五轮（用户反馈后）**：书架恢复旧 M1 漫画 UI 的封面网格；设置/亮度改为**内联面板**（再点即还原），完整设置收进全屏子页；护眼改为有颜色/蓝光/背光参数的 **SYSTEM_ALERT_WINDOW 悬浮滤镜**；上下 chrome 与面板切换加 140–180ms 淡入/滑动（第七轮按掌阅实测改为 **200ms 进出 / 300ms 内切**），底部三 tab 加 140ms 淡入淡出。用户明确否定“文字书脊样式的小说演示 UI”，因此不再使用。
- **第六轮（2026-12-24 晚）**：静态逆向确认掌阅**默认纸白** `#F6F5F3` 平色 + 四周纸页阴影/右侧叠页条纹（截图内无纸纹）；app UI 白 `#F7F7F7`。当时把翻页扩到 8 种并做跟手拖拽、跨章动画；Windows 同步到部分对齐；产品定位改回 **漫画 + 小说**。
- **第七轮（2026-12-24 深夜）**：① 「更多背景」用掌阅 APK 的 **19 字体色 + 19 背景色**（`custom_color_font_array` / `custom_color_bg_array`）；② 快捷 5 预设 = 纸白 / 羊皮纸 / 米灰 / 护眼绿 / 夜墨；**羊皮纸是自研程序纸纹**（截图实测 bg 均值 ~232.5/216.2/182.5、σ≈4.5–5.0；我们生成 1080×2340 JPEG，**不是掌阅原图**）；③ 「书边效果」成为 更多设置 的独立开关（默认开）；全屏时全幅贴顶，含系统状态栏 inset（MuMu 实测 y=0 有阴影）；④ 翻页方式 = 贴底 5 卡 overlay、主列表只留掌阅 5 种、选中 alpha 1 vs 0.4（额外 3 种移出）；⑤ 菜单 **200ms 进出 / 300ms 内切面板**、顶栏 icon-only、自绘 24dp 线形图标；⑥ **新原创候选 logo「出格 OUT OF FRAME」**上 App 顶栏 + Android 启动图标，旧偏转标/品牌板保留历史。证据：[背景逆向 §9](docs/research/ireader-background-static-analysis.md) · [翻页静态分析](docs/research/ireader-pageturn-static-analysis.md) · [菜单动效](docs/research/ireader-ui-motion-static-analysis.md) · [新标](docs/brand/stackview-mark-outofframe.md)。
- **第八轮（2026-12-24 深夜）· 仿真翻页真逆向**：用户指出 MIT 波浪不是掌阅仿真。`ireader-turn-analyst` 深挖 `libUiControl.so`：mode 1 是 **Canvas.drawBitmapMesh 圆柱卷页**（vtable 0x4963d8；0x10cbd4 逐顶点映射 d′=`R·sin(t/R)` 或 `πR−t`；R=clamp(D/π,W/10,W/5)；折线端点；网格；±1.5R 旋转线性渐变）。`curl-runtime-capture` 在 MuMu 60fps 实录 iReader：横拖是**竖直折线**（x_fold≈touch−56px）、24px 折痕、30% 1:1 水平镜像旧页 ghost、258px 阴影谷底 58%、松手重置再扫完；斜拖是**曲线狗耳**。据此新写 `PageCurlCylinderRenderer`（[PageCurlCylinder.kt]），mode 0 改为：横向=实测竖折层；斜向=圆柱 mesh + 合成 touch path；旧 [PageCurlWave.kt] 保留未用。**仍未知**：动画时钟/时长/阈值、zone→anchor 完整表、阴影颜色 alpha；我们的 420/280ms/18% 还是自定值，不宣称逐像素一致。**logo**：多选后用户选定 **A「破格 OFF-GRID」**（原旧 D）；已换 Android 顶栏/启动图标 + Windows 标。证据：[native deep](docs/research/ireader-pageturn-native-deep.md) · [runtime frames](docs/research/ireader-pageturn-runtime-frames.md) · [logo options](docs/brand/stackview-logo-options.md)。
- **第九轮（2026-12-24 深夜）· 补数 + logo 定案 A**：`ireader-turn-analyst` 第三轮：zone→anchor 全表、阴影 alpha 数组、`duration=|dx|/W×350ms`。`curl-runtime-capture` 第二轮：**tap 250ms**（两段、末段近线性）、finish 66.7ms 线性+50ms 尾迹、**正常拖无固定阈值**（400ms 拖至 50px 也 complete；仅 50ms 极快 D≤200 取消）。代码落地：mode0 tap 420→250ms、finish 260→133ms 线性、mode0 complete 不再用 0.18、阴影色=主题 bg RGB+实测 alpha 剖面。**用户选 logo A「破格 OFF-GRID」**：Android `StackViewMark` 改回 old D mark-d 几何、launcher 深底变体、Windows draw_brand_mark 同步 A 并重拍 3 图、Android 书架截图重拍。仍存矛盾：zone→anchor 表代入 P1/P2 与实测竖线不闭环（几何按实测，不按表）；动画 tick 未定位。
- **第十轮（2026-12-25 凌晨）· 改用贝塞尔**：用户说「改用贝塞尔吧」，并让看开源项目。mode 0 从 iReader 圆柱 renderer 改为 **clean-room 贝塞尔纸角卷页** `PageCurlBezierRenderer`（`PageCurlBezier.kt`）：`M→c1/c2→s1/s2→e1/e2→v1/v2` 的 cut/reveal/back 三条 quadratic Bezier 路径、Householder 镜像背面、越界重投影；cut 轮廓柔边+折线阴影（1.5dp/16dp）。已实测 1600ms 横拖 1200ms 中帧看到 cut 区翻到下一页；圆柱 renderer 留档未用。开源核对：**PTQFlipper (MIT) = Compose + 贝塞尔边采样 + drawBitmapMesh**（默认 distortionInterval 25、bezierEdgeDownSampling 50、6 条 shadow path）；详见 [开源核对](docs/research/pageturn-open-source-review.md)。[贝塞尔中帧](docs/assets/stackview-android-curl-bezier.png)
- **第十一轮（2026-12-25 凌晨）· 全部移植 PTQFlipper**：按用户「全部移植」，把 MIT 的 FantasticPornTaiQiang/PTQFlipper 5 个 Kotlin 源文件（96KB）整库复制入 app（包 `ptq.mpga.ptqbookpageview.widget`；`docs/licenses/PTQFlipper-MIT.txt`）。只改一处 API 签名 `dispatchDraw(Canvas?)→Canvas` 配新版 Compose。`PagedChapterReader` 的 `pageMode==0` 提前分流到 `PtqMode0Reader`：`PTQBookPageView(state=PTQBookPageViewState(pageCount=pages.size,currentPage=pageIndex) /* pageCount 第十二轮改为含邻章虚拟页 */, config=PTQBookPageViewConfig(pageColor=tone.bg,distortionInterval=20,bezierEdgeDownSampling=50))`；`contents{PageContent(...);refresh()}`；`onTurnPageRequest` 同步 anchor/跨章；tapBehavior 保留原 tap 区；dragBehavior 按官方示例；volume/progress 照旧。原 PageCurlBezierRenderer / PageCurlCylinder 留档不再走 UI。
- **第十二轮（2026-12-25 早晨）· 跨章同动画 + 理念归档**：① 修复用户反馈「每章最后一页没有效果，很割裂」——原先 `PtqMode0Reader` 只给本章 `pages`，章末 PTQ 直接回 `success=false`，代码立即 `onChapter` 切章无动画。现改为虚拟页表 `ptqPages = [上一章末页?] + pages + [下一章首页?]`（`boundaryOffset`），`currentPage = pageIndex + boundaryOffset`；邻章边界页用同一 `paginateChapter` 计算，保证与切章后的真实页一致。`onTurnPageRequest` / 音量键 `turn` 落到边界页后才 `onChapter(下一章, null)` 或 `onChapter(上一章, 1f)`，动画结束后 `key(book.id, chapterIndex, jumpNonce)` 无缝换成真实章页。② tap 保持原触区口径：中心 34–66% 开合菜单，左右 34%/66% 翻页，最远 `clamp(10%宽, 44dp, 72dp)` 切章——**正好在章首/章末页时边缘切章返回 false/true 交给 PTQ 播卷页**，非章界保持原先直接切章手感。③ MuMu 实测：第2章末页横滑→第3章 11 个 distinct 帧（含完整卷纸过渡），反向第3章→第2章亦有完整卷页；章末右边缘点击（x=1020）8 个 distinct 帧落到第3章首页，无崩溃（[跨章中帧](docs/assets/stackview-android-ptq-boundary-curl.png)）。④ 新增根目录 [AGENTS.md](AGENTS.md)：归档用户产品理念（不赶工期、不怕复杂、创新优先、每个细节自己设计，附原话与出处链接）+ 硬红线 + 已定案清单，README 已挂入口。
- **字体**：Android 原型内置 [霞鹜文楷 轻便版 Lite](docs/licenses/LXGWWenKai-Lite.md) Regular（OFL 1.1，13.95MB，debug APK 18.4→27.05MB）；因用户点名喜欢而先内置，如需更轻可改可选下载。
- **保留**：Rust 共享内核 + Windows 原生 Win32/Direct2D/DirectWrite + Android Kotlin/Compose；纸/墨/朱的视觉底座（纸白现在为掌阅同款 #F6F5F3）；设计系统色彩与无障碍基础。
- **漫画线不归档**：旧 M1 漫画 UI 的封面语言已回归为全应用书架；**真实漫画阅读器（图源加载）仍未完成，列回主线、不假称完成**。漫画时代的功能规范/体验宪章仍保留历史标记，其封面/Cover 设计语言按新规范适用。
- **书源与图源分轨**：开源阅读/喵公子系 BookSource 是小说文本轨（`Text`）；**异次元是漫画平台，848 条是图源（`Image`），永不进入小说搜索**。两套 JSON 方言归一后共享 slot。
- **能力报告先于启用**：导入成功 ≠ 可联网。实证样本的静态审计：开源阅读 22 条（4 条声明式候选 / 17 条含脚本 / 1 条登录）；异次元 848 条（413 / 384 / 20 / 31 条规则不完整）。均为静态审计，**未联网实测**。

## 源生态实证（一句话版）

| 生态 | 样本 | 结论 |
|---|---|---|
| 开源阅读 BookSource | 22 条，全部 Text | 嵌套 rule 结构；17 条含 `@js:`/`java.*`；只有 4 条纯声明式候选 |
| 异次元图源 | 848 条（Base64→zlib 后 JSON） | 扁平 rule 结构；**漫画图源**；413 条声明式候选；不能当小说书源 |
| 轻悦时光 qysg | README / 仓库 | `async function search/info/chapter/content` 的 JS + WebView 引擎，**不与 BookSource 同源**，首版不承诺兼容 |
| 喵公子版 | 公开早期 fork 的 `BookSource.ets` | 同一 BookSource 基线 + `jsLib/loginCheckJs/ruleReview` 等扩展；主仓已闭源只发 HAP |
| 开源阅读官方 | github.com/gedoor/legado | 仓库仅剩 2026-05-27 侵权公告；不能作为代码来源 |

证据与复现：[源格式实证研究](docs/research/source-format-study.md) · [统计输出](docs/research/source-probe-output.txt) · [样本说明](docs/samples/README.md) · [双源契约 v2](docs/research/source-contract-v2.md)。

## 快速验证

```powershell
# 共享内核：26 项单测
cargo test -p stackview-core

# 用本地下载的演示样本复跑源审计（见 docs/samples/README.md）
cargo run -p stackview-core --example source_probe -- docs/samples/yuedu-shuyuan.json docs/samples/yiciyuan-74.json

# Windows 原型 Release
cargo build --release -p stackview-windows
.\target\release\StackView.exe

# Android（JDK17 + Android SDK；JNI 见下）
cd apps/android
.\gradlew.bat :app:assembleDebug
```

Android JNI 交叉编译（需要 NDK；本机 NDK 30.0.16248370）：

```powershell
$env:ANDROID_NDK_HOME = "<SDK>\ndk\30.0.16248370"
cargo ndk -t arm64-v8a -t x86_64 -P 24 -o apps/android/app/src/main/jniLibs build --release -p stackview-jni
```

## 文档地图

- [ADR-0002：小说转向与双轨源](docs/adr/0002-stackview-novel-pivot.md) · [ADR-0001 技术栈（仍有效）](docs/adr/0001-native-dual-platform.md)
- [源格式实证研究](docs/research/source-format-study.md) · [双源契约 v2](docs/research/source-contract-v2.md)
- [小说体验宪章](docs/product/novel-experience-charter.md) · [小说排版与阅读视觉规范](docs/product/novel-typography.md)
- [StackView 平台标识：偏转 DEFLECT](docs/brand/stackview-platform-identity.md) · [品牌板](docs/assets/stackview-platform-board.png) · [旧 Page Stack（历史备选）](docs/brand/stackview-identity.md)
- [掌阅 iReader 参考拆解](docs/product/ireader-reference-review.md) · [掌阅最新菜单拆解](docs/product/ireader-menu-reference.md) · [沉浸式阅读：全屏 / 翻页 / 音量键 / 进度](docs/product/immersive-reading.md)
- [阅读工效学证据与默认排版](docs/research/reading-ergonomics.md) · [翻页实现与许可调研](docs/research/page-turn-references.md) · [PlayLikeCurl MIT 许可（旧 PageCurlWave，保留未用）](docs/licenses/PlayLikeCurl-MIT.txt) · [霞鹜文楷 Lite 许可](docs/licenses/LXGWWenKai-Lite.md)
- [第五轮设计同步：双内容 / 内联面板 / 护眼 / 封面书架](docs/product/round5-design-sync.md) · [掌阅背景与白底静态逆向](docs/research/ireader-background-static-analysis.md) · [纹理推导样本](docs/research/ireader-texture-samples/)
- [路线图](docs/roadmap.md)
- 漫画时代旧文档（历史参考）：`functional-spec.md`、`experience-charter.md`、`brand-direction.md`、`source-contract.md`、旧品牌 A–E；封面/Cover 设计语言已按第五轮规格回归。

## 仓库结构

```text
apps/windows/           Rust + Win32 / Direct2D / DirectWrite；白底 M1 小说原型（部分对齐 Android）
apps/android/           Kotlin + Jetpack Compose；漫画风 M1 小说原型 + 真 TXT 导入
crates/stackview-core/  共享内核：sources（双方言解析/归一化/能力报告）、local_import（TXT）、design_tokens、library_model、legacy image_transform
crates/stackview-jni/   Android 薄 JNI 桥（appId / coreVersion / importTxt）
docs/                   ADR、研究、产品、品牌、截图
tools/                  开发/取证脚本（source_probe、截图、图标生成；不进入发布物）
```

## 产品硬约束（继续生效）

> AI agent / 自动化协作者必读：[AGENTS.md](AGENTS.md)——归档了用户的产品理念（不赶工期、尽量创新、每个细节自己设计）、硬红线与已定案清单。

1. **双内容（漫画 + 小说）**：书架共用 M1 封面语言；小说走文字分页，漫画走图源/图像轨（真实阅读器尚未完成，列回主线）。源失败不清书架、不丢进度。
2. **书源 / 图源分轨**：开源阅读 BookSource 是小说文本轨；异次元图源是漫画轨（Image），单独管理，不混入小说搜索/书源导入；不把 848 条图源默认启用。
3. **原生无 WebView**：Win32/Direct2D/DirectWrite 与 Compose；规则执行如做 JS，只能沙箱内，不允许宿主逃逸。
4. **不虚报兼容**：静态候选不是在线可用；每个源需能力报告 + `live_tested` 结果；不绕过登录/付费/DRM/验证码。
5. **版权**：不分发受版权保护的书籍正文/图片；不整包分发第三方源清单；本地导入只处理用户自己的文件。
6. **低占用要继续量**：Windows M0 空闲 115.6MB 未达 80MB；改版没有改变这个事实。

---

内部开发阶段，尚未选择开源许可证；依赖各自遵循其许可证。
