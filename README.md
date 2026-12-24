# 栈View · StackView

> 一个 **flash、lite、低占用、好看、好用** 的原生 **漫画 + 小说** 阅读器。Windows 与 Android 双端，本地优先，支持导入开源阅读书源与独立的异次元图源轨。

**当前状态（2026-12-24）：原型第六轮 · 掌阅白 + 纸页边缘质感 + 跟手翻页 + 双内容/PC 同步。** Android 真机已验证：M1 封面书架；白底 UI；纸白阅读底色 #F6F5F3（掌阅同款）+ 左右叠页阴影；内联菜单（设置/亮度再点还原）；护眼悬浮滤镜；8 种翻页（含 MIT 波浪，跟手拖动，跨章也动画）；目录/笔记/书签三 tab；书签、全文搜索；音量键、状态栏、OLED 纯黑、进度；《仙逆》13.67MB / 2095 章实测。Windows 原型已部分对齐（白底封面书架、分页阅读、chrome、目录/亮度/夜间/字号、键盘）。**双内容定位回归漫画 + 小说**，漫画阅读器仍未完成。**还不是可用的小说阅读器**：书源规则执行、EPUB/DOCX、SQLite 持久化尚未实现。

## 现在能看到的（原型，不是完成品）

- **Android 小说原型**：书架回到旧 M1 漫画 UI——白底、2 列大色块封面（灯/北/纸/仙 大字）、带封面的继续读卡、「在栈里」网格；保留 Deflect 品牌与本地 TXT 导入。打开书即全屏分页；**点中间呼内联菜单**（上一章—进度滑杆—下一章 + 目录/亮度/夜间/设置）；最左/最右边缘切章；右上 ⋮ 添加书签/全文搜索；三 tab 目录/笔记/书签。**点亮度**：同一块变为亮度滑杆 + 系统亮度 + 护眼模式 switch（再点亮度回中心菜单）；**点设置**：同一块变为快捷设置——A-/字号/A+/字体、4 档行距图标、5 主题色点、更多间距/更多背景、翻页方式/更多设置（再点设置回中心菜单）——其他设置都在全屏子页。**护眼模式 = 全屏暖色悬浮滤镜**（SYSTEM_ALERT_WINDOW，1000–6000K / 蓝光 0–80% / 背光 0–40%），不是“绿色主题”。**阅读纸白 = 掌阅同款 #F6F5F3 / #3A3938 + 四周纸页阴影与右侧叠页边（纯色底、无纸纹）**，UI 白 #F7F7F7。**8 种翻页**（仿真 MIT 波浪网格、左右覆盖、上下滑动、无动效、平移、淡入淡出、3D 翻转、缩放切换）；**跟手拖动**（≥18% 完成，否则回弹），**跨章也动画**；音量键翻页、显示系统状态栏、OLED 纯黑、进度 显示/隐藏×全书/本章×百分比/页码。书源双轨页；TXT 导入（《仙逆》2095 章实测、书名作者解析）。魅族 17 实测通过。
- **默认排版（依据 [阅读工效学调研](docs/research/reading-ergonomics.md)）**：霞鹜文楷 18sp、400 字重、1.8× 行高、2 字缩进、**0.4em 段距**、左右 24dp/上 26dp/下 54dp；标题随字号 1.5em；<360dp 边距 16dp、>32em 版心自动加边；纸白默认（bg #F6F5F3 / fg #3A3938，掌阅同款；UI #F7F7F7），深色/纯黑只作选项。文楷是用户偏好，不宣称“更科学”。
- **Windows 原型（部分对齐）**：白底 M1 封面网格书架、带封面的继续读卡、3 本小说；分页阅读（当前一章一页）、点中间的内联 chrome、目录跳章、亮度循环、夜间切换、字号循环、方向键/滚轮/空格、分层 Esc；`cargo build --release -p stackview-windows --offline` 通过，3 张截图已更新。**未接**：TXT 导入、书签/搜索、护眼悬浮窗、阅读设置子页、翻页动画/真正的章内分页、持久化；书源/设置导航只是视觉占位。
- **共享 Rust 内核**：两种书源/图源方言的解析、归一化、静态能力分级；TXT 编码识别、章节切分与字符偏移；26 项单测。
- **未做且不假装已做**：规则执行（CSS/XPath/JSONPath）、JS 沙箱、联网搜索/详情/目录、EPUB/DOCX、SQLite 持久化（进度/书签在内存）、**真实漫画阅读器/图源加载（仅完成图源解析与能力报告，不假装）**、笔记/划线、掌阅式 28 色自定义背景/上传背景图、自动阅读/听书、版心预设。仿真翻页是 MIT GoogleCurl 网格波浪（不是完整物理卷页）；>40 章的书全书页码回退为本章页码；当前没有滚动阅读模式。悬浮窗滤镜在前台覆盖其它应用界面，回后台自动移除；首次开启需授权。

![Android 书架：回归旧 M1 漫画 UI 的 2 列封面网格（魅族 17）](docs/assets/stackview-android-library.png)

![Android 沉浸式阅读：打开书即全屏，只有正文与进度](docs/assets/stackview-android-reader.png)

![Android 点屏呼出的内联中心菜单](docs/assets/stackview-android-chrome.png)

![设置：只在底部面板显示快捷设置（A-/字号/A+/字体、行距图标、色点、更多间距/更多背景、仿真翻页/更多设置），再点设置回菜单](docs/assets/stackview-android-quick-settings.png)

![亮度：内联面板（滑杆 + 系统亮度 + 护眼模式），再点亮度回中心菜单](docs/assets/stackview-android-brightness.png)

![护眼模式子页：滤镜颜色 1500K / 蓝光过滤 25% / 背光削弱 5% / 恢复默认](docs/assets/stackview-android-eye-settings.png)

![护眼模式开启：全屏暖色悬浮滤镜（截图变暖）](docs/assets/stackview-android-eye-on.png)

![更多设置：全屏子页（进度/音量键/全屏/状态栏）](docs/assets/stackview-android-more-settings.png)

![更多间距：全屏子页里的 5 条滑杆](docs/assets/stackview-android-spacing.png)

![翻页方式子页（图为旧版 5 选；代码已扩到 8 种）](docs/assets/stackview-android-page-modes.png)

![⋮ 更多菜单：添加书签 / 全文搜索](docs/assets/stackview-android-menu-more.png)

![三 tab 书内导航：目录 / 笔记 / 书签](docs/assets/stackview-android-toc-tabs.png)

![仿真翻页：MIT GoogleCurl 网格波浪中帧](docs/assets/stackview-android-curl.png)

![《仙逆》13.67MB / 2095 章导入成功（书名/作者解析）](docs/assets/stackview-android-xianni-library.png)

![Android 夜间：OLED 纯黑 #000000](docs/assets/stackview-android-night.png)

![Android 书源双轨与能力报告](docs/assets/stackview-android-sources.png)

![Windows 白底 M1 封面书架](docs/assets/stackview-windows-library.png)

![Windows 分页阅读器](docs/assets/stackview-windows-reader.png)

![Windows 内联 chrome](docs/assets/stackview-windows-reader-chrome.png)

更多证据：[Windows 书架](docs/assets/stackview-windows-library.png) · [书签 tab](docs/assets/stackview-android-bookmarks.png) · [全文搜索](docs/assets/stackview-android-search.png) · [平台品牌板](docs/assets/stackview-platform-board.png) · [四媒场景应用板](docs/assets/stackview-platform-scenes.png)。[沉浸式阅读记录](docs/product/immersive-reading.md) · [阅读工效学调研](docs/research/reading-ergonomics.md) · [翻页实现与许可](docs/research/page-turn-references.md) · [掌阅菜单拆解](docs/product/ireader-menu-reference.md)。

## 重新评估后的决定

完整决定见 [ADR-0002](docs/adr/0002-stackview-novel-pivot.md)。

- **名称与品牌**：栈View / StackView；用户反馈更喜欢旧 D 的抽象度后，以 D 的空位 / 滑出 / 叠层为种子重做平台级 v2：**01 偏转 DEFLECT**（墨座 + 纸色空位 + 45° 朱红方块 + 琥珀回声）。不绑书/页/文字/音频/视频；旧 Page Stack v1 与「破格」原图保留为历史备选。详见 [平台标识](docs/brand/stackview-platform-identity.md) 与 [品牌板](docs/assets/stackview-platform-board.png)。
- **阅读版式参考掌阅 iReader（只取优点）**：文楷 / 宋 / 黑、字号 14–26、行距 / 段距 / 缩进、5 主题、目录。不复制 23 项设置长页；自动阅读 / 听书仍 Defer/Drop，不照搬悬浮听、常驻页脚进度。**第三轮用户明确点名** 5 种翻页效果、音量键翻页、显示系统状态栏、OLED 纯黑、护眼与进度范围 / 格式，已覆盖此前 Defer/Drop 并落 Android 原型；详见 [掌阅参考拆解](docs/product/ireader-reference-review.md) 顶部更新与 [沉浸式阅读](docs/product/immersive-reading.md)。
- **第五轮（用户反馈后）**：书架恢复旧 M1 漫画 UI 的封面网格；设置/亮度改为**内联面板**（再点即还原），完整设置收进全屏子页；护眼改为有颜色/蓝光/背光参数的 **SYSTEM_ALERT_WINDOW 悬浮滤镜**；上下 chrome 与面板切换加 140–180ms 淡入/滑动，底部三 tab 加 140ms 淡入淡出。用户明确否定“文字书脊样式的小说演示 UI”，因此不再使用。
- **第六轮（2026-12-24 晚）**：静态逆向确认掌阅默认纸白是 `#F6F5F3` 纯色 + 四周纸页阴影/右侧叠页条纹（不是纸纹）；app UI 白 #F7F7F7。翻页增加 淡入淡出 / 3D 翻转 / 缩放 至 8 种，并改为**跟手拖拽**、**跨章也动画**；Windows 同步到部分对齐；产品定位与设计规范改回**漫画 + 小说双内容**。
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
- [阅读工效学证据与默认排版](docs/research/reading-ergonomics.md) · [翻页实现与许可调研](docs/research/page-turn-references.md) · [PlayLikeCurl MIT 许可](docs/licenses/PlayLikeCurl-MIT.txt) · [霞鹜文楷 Lite 许可](docs/licenses/LXGWWenKai-Lite.md)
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

1. **双内容（漫画 + 小说）**：书架共用 M1 封面语言；小说走文字分页，漫画走图源/图像轨（真实阅读器尚未完成，列回主线）。源失败不清书架、不丢进度。
2. **书源 / 图源分轨**：开源阅读 BookSource 是小说文本轨；异次元图源是漫画轨（Image），单独管理，不混入小说搜索/书源导入；不把 848 条图源默认启用。
3. **原生无 WebView**：Win32/Direct2D/DirectWrite 与 Compose；规则执行如做 JS，只能沙箱内，不允许宿主逃逸。
4. **不虚报兼容**：静态候选不是在线可用；每个源需能力报告 + `live_tested` 结果；不绕过登录/付费/DRM/验证码。
5. **版权**：不分发受版权保护的书籍正文/图片；不整包分发第三方源清单；本地导入只处理用户自己的文件。
6. **低占用要继续量**：Windows M0 空闲 115.6MB 未达 80MB；改版没有改变这个事实。

---

内部开发阶段，尚未选择开源许可证；依赖各自遵循其许可证。
