# 沉浸式阅读：全屏、系统栏、翻页、音量键与进度

> 状态：第三/四轮 Android 原型已落真机（2026-12-24，魅族 17 · 1080×2340）。**第四轮变化见文末 §10，覆盖前文点击区、仿真翻页实现和设置入口的旧描述。**用户看过掌阅参考截图后明确要求；覆盖 [掌阅参考拆解](ireader-reference-review.md) 中此前把仿真翻页 / 音量键 / 系统状态栏 / 护眼 / 进度偏好列为 Defer/Drop 的决定——以用户本轮要求为准。
> 代码：`apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PrototypeApp.kt`、`VolumeKeyGate.kt`、`MainActivity.kt`。

## 1. 打开即是全屏

- 默认 `BookStyle.immersive = true`、`showSystemStatusBar = false`、`showProgress = true`。打开书后**没有顶栏、底栏、系统状态栏、手势条**，只显示正文（含章标题）与底部进度文字。
- ~~点屏幕中间（30%–70%）呼出/收起 chrome；点左 30% 上一页、右 30% 下一页。~~ **第四轮改为：中心 34–66% 开合菜单；最左/最右边缘（clamp(10% 宽,44dp,72dp)）上/下一章；其余左右侧翻页**（见 §10.1）。全屏模式下 chrome 是覆盖层，不重排正文。
- chrome 顶栏：`‹ 书架` · 书名/作者 · 主题 · 字号 · `目录` · `Aa`。底栏：`夜间` / `护眼` 快捷、`← 上一章`、`第 N / M 章 · 当前进度`、`下一章 →`。
- `全屏模式` 关闭时 chrome 常驻（非全屏）；`显示系统状态栏` 仍独立控制状态栏。
- 系统栏：`MainActivity` 已 `enableEdgeToEdge()`；沉浸模式用 `WindowInsetsControllerCompat` 隐藏状态栏与导航栏，并按主题深浅设置状态栏/导航栏图标明暗。开启「显示系统状态栏」时只显示状态栏，背景透明沿用书页底色，`WindowInsets.safeDrawing` 让正文避开状态栏。
- ModalBottomSheet 打开时会临时显示系统状态栏/手势条（对话框窗口）；关闭后恢复阅读器设置。

## 2. 夜间纯黑、护眼与快捷开关

- 5 个主题：纸白 `#F4F0E7`、暖黄 `#F3E4C3`、护眼绿 `#D9E6CF`、深灰 `#1E211E`、**纯黑 `#000000`**。
- 夜间 = 纯黑：OLED 像素不发光。真机截图用 Pillow 采样：背景主色 `(0,0,0)` 共 2,367,515 像素；状态栏图标自动转浅色。
- 护眼 = 护眼绿；真机主色 `(217,230,207)` = `#D9E6CF`。
- chrome 底栏有 `夜间` / `护眼` 快捷 chip；Aa 设置的主题色板与说明也明确标注「纯黑 #000000」。
- 所有文字配对已按原排版规范算过对比度：护眼 `#1E2A1C` on `#D9E6CF`、纯黑 `#DAD7CE` on `#000000`。

## 3. 音量键翻页

- `MainActivity.dispatchKeyEvent` → `VolumeKeyGate`（仅阅读页、未打开面板、`volumeTurn = true` 时启用）。
- 音量＋ = 上一页；音量− = 下一页；章内边界时跨到上一章/下一章。上下键事件都被消费，不弹系统音量 HUD、不改媒体音量。
- 真机 `adb shell input keyevent 25 / 24` 验证：26 号字第一章 2 页时，音量− 从第 1 页到第 2 页（底栏 17% → 33%），音量＋ 返回。
- 面板打开时 gate 关闭（`volumeActive = !showSettings && !showChapters`），因此不会在设置时翻页。

## 4. 五种翻页效果

| pageMode | 名称 | 行为 | 时长 |
|---|---|---|---|
| 0 | 仿真翻页 | **第四轮已换为 MIT GoogleCurl 网格波浪**（见 §10.3）；上一版弧形裁切已废弃 | 420ms |
| 1 | 左右覆盖 | 旧页不动，新页（不透明）从右侧滑入盖住旧页；向后翻从左侧滑入 | 280ms |
| 2 | 上下滑动 | 竖向整页滑动：旧页上移、新页从下方跟上；向后反向 | 280ms |
| 3 | 无动效 | 直接切换，无动画 | 0 |
| 4 | 平移翻页 | 两页一起水平移：旧页向左出、新页从右入 | 280ms |

- 横向滑动（模式 0/1/3/4）或竖向滑动（模式 2）阈值 56dp；点击左右区翻页，边缘点击切章（第四轮）。
- 过渡使用 `Animatable` + `graphicsLayer`，用 `turning` 锁防止动画中连点。每页 `PageContent` 带 `tone.bg` 不透明背景（修正过覆盖模式透出旧页文字的问题）。
- 仿真翻页：第三轮为弧形裁切轻量近似；第四轮升级为 MIT GoogleCurl 网格波浪（见 §10.3），仍不是完整物理卷页。
- 已用 `animator_duration_scale=10` 放慢抓到中帧验证：覆盖、竖向、平移、仿真均能呈现过渡；验证后恢复 1。

## 5. 阅读进度自定义

- `showProgress`：显示 / 隐藏（隐藏后 chrome 也不显示进度）。
- `progressScope`：全书 / 本章；`progressFormat`：百分比 / 页码。
- 示例：纸白 `全书 67%`；`第 2 / 3 章 · 全书 67%`（chrome 底栏合并显示）；页码 `全书 第 2 / 3 页`、`本章 第 1 / 1 页`。
- 算法：分页模式 `fraction = (pageIndex + 1) / pageCount`；全书 `(chapterIndex + fraction) / chapterCount`。`scrollPx` 在分页模式记录 pageIndex 用于这次进程内回到同一页。
- 全书页码：对 ≤40 章的书，用同一分页器量出每章页数（缓存 `remember`），`bookPageBefore = 前面章节页数之和`、`bookPageTotal = 全部章节页数之和`。>40 章的书不计算全书页码（避免数千章同步测量卡 UI），该场景回退为本章页码；这是原型限制。
- 当 chrome 打开时，独立进度浮层隐藏，进度并入 chrome 底栏，避免覆盖正文；当 chrome 隐藏，进度文字在底部安全区。
- 改范围/格式时 `LaunchedEffect` key 带上 scope/format/bookPage 数值后，标签立即刷新；已修过「改了设置但不刷新」的 bug。

## 6. 分页实现与行高坑

- 用 `TextMeasurer` 把眉题、章标题、每段正文（缩进用两个 U+3000 前缀）、章末语切成真实行；每页按实际可用高度 = `BoxWithConstraints` 高 − 26dp 顶 − 54dp 底（安全区外）。
- **Android 单行 Text 会忽略 `TextStyle.lineHeight`**：原逐行 `maxLines=1` 渲染导致 1.8 行距掉成约 1.17。改为每行放进固定高度 `Box`（正文 `fontSize × 行距系数`、标题 36sp、眉题 16sp、章末 18sp），分页与渲染使用同一行高；18sp 正文行高 89px、26sp 129px，18 号下 1.8 行距已与旧滚动版一致。
- 分页锚点：每页记录起始字符（`startOffset`）；换字号/换字体时保持起始字符所在页。重新打开书时用 `chapterProgress` 反推页码（`ceil(progress × pageCount) − 1`）。
- 章末语若单独被挤到新的一页会被移除，不制造只有「本章完」的孤页。
- 限制：保存仍是内存（杀进程即丢）；无文本选择/复制；无滚动阅读模式（本轮按用户要求 5 种都为分页/翻页）；无 charOffset 级精确恢复；无自动翻页/听书；无亮度/版心。

## 7. 设置面板清单（Aa）

字体（霞鹜文楷/宋/黑）· 字号 14–26（A−/A+）· 行距 · 段距 · 段首缩进 · 阅读主题 5 色 · **翻页效果 5 选** · **音量键翻页** · **阅读进度**（显示/隐藏）· **进度范围**（全书/本章）· **进度格式**（百分比/页码）· **全屏模式** · **显示系统状态栏** · 更多间距 · 恢复默认。面板为单一可滚动底部 sheet，所有改动即时生效、仅本书生效（内存）。第四轮新增的中心菜单/更多菜单/亮度/搜索/书签/间距见 §10。

## 8. 真机验证（2026-12-24，魅族 17）

- `:app:assembleDebug` 通过；APK 27,052,079 B；安装成功。
- 默认打开书：无状态栏/无 chrome 的 18 号文楷全屏正文 + 「全书 67%」；点屏出 chrome；点右进入下一章；音量键回前一章。
- 设置 → 进度：依次切换本章/全书、页码，读到「本章 第 1 / 1 页」「全书 第 2 / 3 页」；26 号字第一章重排为 2 页（15 行 + 2 行）。
- 设置 → 显示系统状态栏：状态栏透明叠在纸白/纯黑上、图标自动反色；收起 chrome 仍保留；关闭后恢复全隐藏。
- 夜间快捷：主色 #000000；护眼快捷：主色 #D9E6CF。
- 5 种翻页效果均抓到中帧/落定帧；边缘 tap 与拖动翻页均通过；无崩溃 logcat。
- 截图：`docs/assets/stackview-android-reader.png`（默认沉浸）、`stackview-android-chrome.png`、`stackview-android-reading-settings.png`、`stackview-android-page-settings.png`、`stackview-android-night.png`、`stackview-android-eye.png`、`stackview-android-toc.png`。

## 10. 第四轮（2026-12-24 晚）：掌阅菜单、调研校准与《仙逆》长书实测

> 依据：用户 11 张掌阅截图 + `掌阅.apk`（versionName 8.7.5.2，manifest 包名 `com.chaozh.iReaderFree`；截图文件名包名 `com.XuanJunly.iReader`，不能证明同版本）→ [ireader-menu-reference.md](ireader-menu-reference.md)；阅读工效学 → [reading-ergonomics.md](../research/reading-ergonomics.md)；翻页算法与许可 → [page-turn-references.md](../research/page-turn-references.md)。
> **本节覆盖前文冲突描述**：§1 点击区、§4 仿真翻页实现、§7 设置入口。

### 10.1 点击区（覆盖 §1）
- 中心 34–66% → 开合菜单；左右侧 → 上一页/下一页；**最左/最右边缘** = `clamp(10% 屏宽, 44dp, 72dp)` → 上一章/下一章（用户对掌阅行为的说明）。滑动/音量键翻页保持不变；菜单和弹层打开时 `VolumeKeyGate` 关闭。
- 返回逐层关闭：ModalBottomSheet 先关面板；返回最终回书架。

### 10.2 中心菜单与弹层
- 顶栏：`‹` / 书名 + 作者·主题·字号 / `⋮`。底栏：`第 n / m 章 · 进度`，`上一章 | Slider | 下一章`，四入口 `目录 / 亮度 / 夜间 / 设置`。
- `⋮` → 添加书签 / 全文搜索 / 取消。书签 Toast 确认 + 重复页去重（相距 <2% 视为已有）；`目录` sheet 有「目录 / 笔记 / 书签」三 tab：目录正序/倒序+当前章高亮+初次定位当前章；书签显示章名/摘录/时间，可点击跳转和删除；笔记为空态「本书暂无想法 / 划线与想法功能尚未实现」。
- 亮度 sheet：40–100% 遮罩（只压暗阅读页，不改系统亮度）+ 护眼模式 switch（护眼绿 tone 2）。没有复制「系统亮度」开关（不做假开关）。
- 间距 sheet：行间距 1.30–2.40×、段间距 0–1.4em、上 16–48dp、下 24–64dp、左右 16–40dp，五条滑杆实时生效 + 恢复默认。
- 设置 sheet 仍是单页滚动：字体 / 字号 / 行距预设 / 段距预设 / 缩进 / 主题 / 翻页效果 / 音量键 / 进度 / 全屏 / 状态栏 / 更多间距入口。**没有复刻**旧图的 23 项长页、更多背景、笔记划线、悬浮「听」、自动阅读、听书；不虚构入口。

### 10.3 仿真翻页升级（覆盖 §4 的 0 行）
- 采用 **MIT** 的 `GoogleCurlGeometry + GoogleCurlRenderer`（AzukiReader-Next @ 5a09708b，源自 karankalsi/PlayLikeCurl @ 915a5a33）→ 移植为 `ui/prototype/PageCurlWave.kt`；许可全文 [PlayLikeCurl-MIT.txt](../licenses/PlayLikeCurl-MIT.txt)。
- 渲染流程：`ReaderPage` 行快照 → Android Paint 画成 `Bitmap`（WenKai Typeface 来自 `res/font`）→ `Canvas.drawBitmapMesh` 64×48 网格起伏 + 右侧渐变阴影；底页仍是 Compose `PageContent`。只在翻页时分配 Bitmap，420ms；`p>=1` 时不画 sheet。
- 上一版 `PageCurlShape` 弧形裁切已停止使用（类仍在文件里，未接到翻页路径）。**没有采用** legado 的 Canvas 贝塞尔卷页：其 GPL-3.0 会把整个 app GPL 化；只把 [page-turn-references](../research/page-turn-references.md) 当作移植规格。其余 4 种模式保持原实现。
- 用 `animator_duration_scale=10` 抓到中帧 [stackview-android-curl.png](../assets/stackview-android-curl.png)，验证后恢复 1。

### 10.4 默认排版校准（覆盖前文数值）
- 依据 reading-ergonomics：18sp（Rello CHI 2016，18–26pt 阅读表现最好；Wang 2019 中文临界字号）、400/600 字重、1.8× 行高（W3C CLREQ 1.5–2.0×）、2em 缩进、**段距 0.4em（原 0.6 改）**、左右 24dp、上 26dp、下 54dp。
- 章标题由固定 27/36sp 改为随字号：1.5em 字号 + 2em 行盒（18 号仍是 27/36）。段距按 sp 换算，随系统字体缩放。
- 屏幕宽度自适应：<360dp 左右边距最多 16dp；屏幕足够宽时按 32em 上限增加左右边距（CLREQ 17–40 字/行；宽屏建议 30–32em）。392dp 手机上 18sp 约 17–19 字/行。
- 字体保持霞鹜文楷 Lite 默认：是用户偏好，**没有证据说明它比其他字体“更科学”**；纸白默认，深色/纯黑只作选项，不跟随系统。
- 5 主题对比度由研究复算为 14.27 / 11.34 / 11.52 / 12.57 / 14.59:1（详见 reading-ergonomics）。

### 10.5 《仙逆》长书实测与修复
- 用户文件 `C:\Users\LP-WIN-NXUNE\Downloads\《仙逆》（校对版全本）作者：耳根.txt`（13,674,886 B）经系统文件选择器导入：**2095 章 · GBK · 本地 TXT**；从文件名解析书名「仙逆」、作者「耳根」。
- **修复 O(n²)**：原 `bookFromImportJson` 对每章调用 `charOffsetToUtf16` 从 0 扫全文；2080+ 章时 CPU 100% 跑了 90 秒以上没完。改为一次扫描建立边界偏移映射后，实测导入约 4 秒内完成，导入时显示「正在导入本地 TXT…」，书架上出现「已导入《仙逆》· 2095 章 · 本地 TXT · GBK」。
- 打开首章「卷首」正常；导入刚结束 PSS 约 251MB，打开后 Java Heap 41MB / PSS 155MB。
- 搜索 `http`（卷首站点推广）命中 2 条（卷首 + 第2088章 蓦然回首），点结果跳到全书最后一章 → 底栏「第 2095 / 2095 章 · 全书 100%」。
- 持久化仍未做：重装/杀进程后需重新导入。

### 10.6 新增截图
[中心菜单](../assets/stackview-android-chrome.png) · [⋮ 更多](../assets/stackview-android-menu-more.png) · [三 tab 目录](../assets/stackview-android-toc-tabs.png) · [书签](../assets/stackview-android-bookmarks.png) · [亮度](../assets/stackview-android-brightness.png) · [更多间距](../assets/stackview-android-spacing.png) · [全文搜索](../assets/stackview-android-search.png) · [波浪仿真中帧](../assets/stackview-android-curl.png) · [仙逆导入](../assets/stackview-android-xianni-library.png)

## 11. 下一步（未做）

- 持久化进度与设置/书签；全书页码后台计算（长书）；仿真翻页下一步按 page-turn-references 做 legado 式贝塞尔卷页（如需 GPL 之外，独立重写）；更多背景/笔记/划线/系统亮度；文本选择；无障碍实测；Windows 端同步。
