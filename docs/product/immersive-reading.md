# 沉浸式阅读：全屏、系统栏、翻页、音量键与进度

> **2026-12-25 早晨 第十二轮：PTQ 跨章同动画** — `PtqMode0Reader` 给 PTQ 虚拟页表前后接邻章页（`prevLastPage` / `nextFirstPage` + `boundaryOffset`），章末翻下一章、章首翻上一章均先播 PTQ 卷页再在回调里 `onChapter`；边缘点击切章在章首/章末页也交给 PTQ 动画，非章界保留直接切章。另新增根目录 [AGENTS.md](../../AGENTS.md) 归档产品理念与硬约束。第十一轮 `pageCount=pages.size` 直跳章界说法作废。

> **2026-12-25 凌晨 第十一轮：全部移植 PTQFlipper** — 5 个 MIT 源文件整库入库；`PagedChapterReader` mode0 走 `PtqMode0Reader`（PTQBookPageView state/config/contents/onTurnPageRequest/tapBehavior/dragBehavior）。第十轮 clean-room 贝塞尔为历史。

> **2026-12-25 凌晨 第十轮：改用贝塞尔** — 用户指示 mode0 从 iReader 圆柱改成 clean-room `PageCurlBezierRenderer`（`PageCurlBezier.kt`）；第 8–9 轮的 cylinders/实测数字为历史，见 README 第十轮与 [开源核对](../research/pageturn-open-source-review.md)。

> **2026-12-24 晚·第九轮补记（Android 工作区）**：mode 0 时长 / 阈值已实测并进入代码——**tap 250ms**（249.5ms 总 / 232.9ms 稳）、**release 133ms LinearEasing**（264→0 66.7ms 线性 R²=.992 + 50ms 阴影淡出）、**取消 18% 阈值**（mode 0 所有 drag 都 complete）、阴影用 theme bg RGB。此前 §13.4 / §15.5 的「时长 / 阈值未知、420ms、≥18%」说法按 **§13.7 / §15.8** 更正；zone→anchor 表已解但几何未闭环，不得称 validated。见 [round5-design-sync.md](round5-design-sync.md) §13.7 / [immersive-reading.md](immersive-reading.md) §15.8。

> **2026-12-24 23:55 第八轮（Android 工作区，未提交）**：mode 0 仿真翻页已从 MIT `PageCurlWaveRenderer` 换为 `PageCurlCylinderRenderer`（`PageCurlCylinder.kt`；iReader native 恢复公式 + MuMu 60fps 实测构建的 iReader-style cylindrical curl，**不是 complete port / 不是 pixel-identical**）；其他 4 个模式不变，额外 3 种仍隐藏。**2026-12-24 23:50 用户选定 Logo：A「破格 OFF-GRID」**（旧 D）；App 已用 A，C「出格」及其他候选归档。见 [Logo 选项板](../brand/stackview-logo-options.md)。**Windows 仍第六轮；app 壳层 P0 仍下一轮。** 详见 [round5-design-sync.md](round5-design-sync.md) §13 与 [immersive-reading.md](immersive-reading.md) §15。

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

- 持久化进度与设置/书签；全书页码后台计算（长书）；仿真翻页下一步按 page-turn-references 做 legado 式贝塞尔卷页（如需 GPL 之外，独立重写）；笔记/划线、上传背景图 / 任意取色器（19+19 内置色已在第七轮实现）；文本选择；无障碍实测；Windows 端同步。

## 12. 第五轮（2026-12-24 21:30 后）：用户反馈后——旧漫画 UI、内联面板、护眼悬浮滤镜

> **本节覆盖 §1、§10.2、§10.4 的冲突描述。** 用户反馈：设置与其他按钮割裂、设置/亮度不要弹窗、再次点击应恢复中心菜单、护眼是滤镜而非绿色主题且需悬浮窗、中点菜单/连续点击不丝滑、底部三 tab 切换卡、以及不喜欢“文学书脊”演示 UI、希望回到旧的漫画 UI。

### 12.1 书架：回到旧 M1 漫画 UI 的语言
- `LibraryScreen` 重写：暖纸底 + `DeflectMark` + “栈View”；**带封面的继续读卡**（78×104 封面、标题/作者·章名/章进度、进度线、继续读主按钮）；**「在栈里」2 列大封面网格**（aspect 0.76、居中大字 灯/北/纸/仙、右上淡圆点、左下 STACKVIEW 小字、下方 书名 + 章名·百分比）。
- 书名首字作封面字，按固定色板（#C95B36 / #3F6B5C / #455D79 / #9A6A3F 等）取色：灯下客=朱红、北岸来信=墨绿、纸上星河=靛蓝；导入的《仙逆》用其它哈希色。保留 `＋ 导入本地 TXT`，状态标签改“本地书架 · 离线可读”。
- 继续沿用 3 个底部导航（书架/书源/设置）的 M1 图标。旧的“书脊”文字列表 `BookRow` 不再被 `LibraryScreen` 调用。
- **未恢复**：旧品牌名“漫栈/Off-Grid D”不用于主标（DEFLECT 已由用户上一轮确认）；漫画阅读器本身不恢复。

### 12.2 设置/亮度：内联面板，再点还原；其他进全屏子页
- `ReaderScreen` 改用 `chromePanel: Int`（0=中心菜单，1=亮度，2=快捷设置）。底部导航 `目录 / 亮度 / 夜间 / 设置` **始终在同一位置**；点亮度/设置是在底部区域**切换内容**，不弹 ModalBottomSheet；**再点同一个按钮回到中心菜单**（0）。
- chrome 面板由 `AnimatedContent` 做 140ms 淡切；上下 chrome 用 `AnimatedVisibility`（上下滑 1/3 + 淡入 160–180ms）。底部 tab 根布局也换 `AnimatedContent`（140ms 淡入淡出）。内容 tab 状态仍保留在各自屏幕内。
- **快捷设置面板**（点设置，底部出现）只展示：
  1. `A−` / 当前字号 / `A+` / 字体名按钮（点击轮换文楷→宋→黑）；
  2. 4 个行距图标（1.5/1.8/2.0/2.3×）+ `更多间距`；
  3. 5 个主题色点（选中带 ✓；当前主题高亮）+ `更多背景`；
  4. `仿真翻页 ▸` + `更多设置 ▸`。
  （未放「自动阅读」——尚未实现，不造假入口；需要时以后再补。）
- **亮度面板**（点亮度）只展示：亮度滑杆（40–100% 阅读页遮罩）、`系统亮度` switch（跟随系统时读一次 `SCREEN_BRIGHTNESS/255` 并禁用滑杆）、`护眼模式` switch + `›` 入口；仍保留最底部四导航。
- **全屏子页**（`ReaderSubpage`：顶栏 ‹ + 标题，自身按下层可消费点击，BackHandler 逐层关闭）包括：更多设置、更多间距、翻页方式、阅读背景、护眼模式。`更多设置`只放 进度显示/范围/格式、音量键、全屏模式、显示系统状态栏；更多间距仍是 5 滑杆；翻页方式为 5 选一；阅读背景为 5 主题。
- `ModalBottomSheet` 只在：目录/笔记/书签（`BookNavSheet`）、⋮ 更多菜单、全文搜索——这些在掌阅参考里本来就是 sheet。（旧的 `BrightnessSheet`、`SpacingSheet`、`ReaderSettingsSheet` 函数还留在文件里但已无调用，不再作为 UI 路径。）

### 12.3 护眼模式：SYSTEM_ALERT_WINDOW 悬浮滤镜
- 新增 `EyeCareOverlay.kt`：`WindowManager.addView(EyeCareTintView, TYPE_APPLICATION_OVERLAY)`，`FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`，匹配全屏；在 Canvas 上画暖色 tint + 黑色背光压暗。`AndroidManifest` 加 `<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW"/>`。
- 子页（护眼模式）：`护眼模式` switch；`过滤器颜色` 1000–6000K（默认 1500K）；`蓝光过滤比例` 0–80%（默认 25%）；`背光削弱强度` 0–40%（默认 5%）；`恢复默认`；说明它需悬浮窗权限且只在应用前台生效；含简短证据免责声明（AAO/Cochrane 2023，屏幕蓝光视网膜损害证据有限，不宣称医疗效果）。
- 开启时检查 `Settings.canDrawOverlays`；未授权则 Toast 并 `ACTION_MANAGE_OVERLAY_PERMISSION` 跳系统授权页，返回且已授权才置 enabled=true；ON_STOP 自动移除、ON_START 恢复（`LifecycleEventObserver`），避免离开 App 后仍被滤镜盖住。
- 默认值：温度 1500K、蓝光 25%、背光 5%；只调暖色与亮度，不改系统色温/系统亮度。之前'绿主题护眼'改为主题名「青绿」；`护眼模式` 现在是悬浮滤镜，**不是切换绿色主题**。
- 实测：用 `adb shell appops set app.stackview.reader SYSTEM_ALERT_WINDOW allow` 授权；开关后截图明显变暖；`dumpsys window` 可见 `app.stackview.reader` 的 `appop=SYSTEM_ALERT_WINDOW` 窗口；关掉开关/返回后消失。

### 12.4 本轮实测/截图
- 新 M1 书架：[stackview-android-library.png](../assets/stackview-android-library.png)。
- 内联快捷设置：[stackview-android-quick-settings.png](../assets/stackview-android-quick-settings.png)；再点设置→中心菜单已实测截图相同。
- 内联亮度：[stackview-android-brightness.png](../assets/stackview-android-brightness.png)；再点亮度→中心菜单已实测。
- 护眼子页/滤镜开启：[stackview-android-eye-settings.png](../assets/stackview-android-eye-settings.png)、[stackview-android-eye-on.png](../assets/stackview-android-eye-on.png)。
- 全屏子页：[更多设置](../assets/stackview-android-more-settings.png)、[更多间距](../assets/stackview-android-spacing.png)、[翻页方式](../assets/stackview-android-page-modes.png)。
- 回归：设置→更多设置→返回→间距→返回→翻页方式→返回，均回快捷设置；再点设置回中心菜单；从亮度进护眼页并返回；无 FATAL/ANR logcat。

### 12.5 仍未做 / 风险
- 没有实测帧率数据来量化“顺滑”；这轮做了结构性的内联面板+动画+去弹窗，但滑动/滚动/大书切章的实际帧时间还需 `gfxinfo`/Perfetto 量化。三 tab 切换的 140ms 淡切是体感修复，不等于性能根因修复。
- 自动阅读仍无；更多背景在第七轮已为 19+19 色（无上传 / 取色器）；笔记/划线无；系统亮度只读一次；悬浮窗权限被拒绝时开关保持关闭；部分设备可能限制后台/悬浮窗。
- 旧 modal sheet 函数未清理（dead code），下轮可删；不持久化。

## 13. 第六轮（2026-12-24 22:00 后）：静态结论色值、纸页边缘、跟手翻页与更丰满的动效

> 覆盖 §12 的临时占位/旧色值说法及‘5 选’描述。完整设计规则见 [round5-design-sync.md](round5-design-sync.md) §11 与 [ireader-background-static-analysis.md](../research/ireader-background-static-analysis.md)。

### 13.1 掌阅同款：纯色底 + 边缘质感（不是纸纹）
- 静态：`theme_bg2.xml` DayBgColor `#F6F5F3` / DayFontColor `#3A3938` / `DayUseBgImg=false`；截图空白块 100% 同色、σ=0，无 grain。
- 复刻：`readingTones[0]` 纸白 = bg #F6F5F3、fg #3A3938、secondary #5D5C58、tertiary #6D6C67、line #DDDCD8、accent #D95C36、accentText #AD4321、selected #ECEBE7。
- `ReaderPaperEdges`：左 31 列内阴影 + 上/下 17 行淡影 + 右 31 列‘纸叠页边’条纹（#9C9991…#817E76…#C3C2C1，逐列实测 hex）；按 width/1080 缩放；只在纸白主题叠加。没有把 iReader 的纸纹/旧素材打进包。
- App UI 同步掌阅白：Paper **#F7F7F7**、PaperDeep #EFEFEF、Card #FCFCFC、Hairline #E5E5E4、SelectionBg #F0F0F0；Ink/Muted/Faint/Accent 保持原可访问色。对比度复算：fg 10.58、secondary 6.14、tertiary 4.83、accentText 5.35、Ink 15.15、Muted 6.60、Faint 5.33、OnAccent 5.17。
- ContinueCard 加 1dp hairline；纸张边缘是几何阴影不是随机噪声。

### 13.2 翻页：跟手 + 跨章动画 + 8 种效果
- **根因**：默认 18 号时示例每章 1 页，滑到章界是直接换章；多页的《仙逆》一直有波浪动画。现已让**跨章也运行动画**：向前用下一章首页、向后用上一章末页作目标，动画完再调用 onChapter（向后传 initialProgress=1 落末页），无动效模式仍立即切。
- **跟手**：`dragProgress` 驱动渲染（0=原页，1=目标页）；拖动时旧页随手指停留，不会一划 1cm 就播完。松手 **≥18% 完成**并补动画，**<18% 回弹**；取消同样回弹。8 种动效（含新增 3 种）都跟手。
- 新增效果：**淡入淡出**（双 alpha 交叉）、**3D 翻转**（rotationY ±70°，alpha 交叉）、**缩放切换**（源 1→0.92 淡出，目标 0.92→1 淡入）。原有 仿真（MIT 波浪）/左右覆盖/上下滑动/无动效/平移保留；`pageModes` 共 8，快捷设置第 4 行文案「翻页方式 ▸」。
- 验证：默认 18 号《灯下客》第二章→第三章正向截图落定 100%；10× 慢动画反向上章中帧抓到 wave；normal 1× 用 1500ms 慢划，中途截图显示页面随手指停在中途；120px小划松手保持原页；多页《仙逆》滑动 midframe 仍是波浪。

### 13.3 Windows / 漫画+小说 / 规范同步
- Windows（windows-sync）：白底 M1 封面网格、继续读卡、分页阅读、chrome、目录、亮度循环、夜间、字号循环、键盘/滚轮、分层 Esc；`cargo build --release --offline` 通过并重拍 3 张截图。**部分对齐**：无 TXT、书签/搜索、护眼、编辑级设置、真正的章内分页、翻页动画、持久化；书源/设置导航是视觉占位。窗口 token `PAPER` 暂为 #F7F7F7 占位（可换最终值）。
- 产品定位改回 **漫画 + 小说** 双内容：书架/外壳共用 M1 封面语言，Text/Image 两轨源管理独立；**漫画阅读器（真实图源加载）未完成**，列回主线，不假称完成。设计规范多份文件已由 design-docs-sync 加第五轮附录与本轮 §11 色值/边缘/手势补丁。
- 文档：[round5-design-sync](round5-design-sync.md) · [ireader-background-static-analysis](../research/ireader-background-static-analysis.md) · [texture samples](../research/ireader-texture-samples/) · [阅读工效学](../research/reading-ergonomics.md)。
---

## 14. 第七轮（2026-12-24 22:20–22:55）：更多背景 19+19、羊皮纸、书边、五选翻页与 200/300ms 动效

> 状态：Android 工作区改动（未提交）；本轮只动阅读面 / 菜单 / 背景 / 标记。Windows **仍是第六轮、未改**；README、截图由 lead 处理。
> 证据：[ireader-pageturn-static-analysis.md](../research/ireader-pageturn-static-analysis.md) · [ireader-ui-motion-static-analysis.md](../research/ireader-ui-motion-static-analysis.md) · [ireader-app-surface-alignment.md](../research/ireader-app-surface-alignment.md) · [ireader-background-static-analysis.md §9](../research/ireader-background-static-analysis.md)。设计规范以 [round5-design-sync.md](round5-design-sync.md) §12 为准；这里记录实现锚点、验证与缺口。

### 14.1 「更多背景」：两排独立 19 色（不是 14 / 28）

- APK 静态：`array/custom_color_font_array`（19）与 `array/custom_color_bg_array`（19）——**两个独立调色板**；截图只露部分行，不是 14 色；旧文档 28 色也是错的。
- 实现 `MoreBackgroundsPage`（仍是全屏 `ReaderSubpage`，标题「更多背景」）：两个 7 列圆形色点网格（32dp），分别标「字体颜色」「背景颜色」与「掌阅 19 色」，按 APK 原顺序。
- 选背景：`customBg=色值`、`tone=0`；**若尚未选过字色（`customFg=0`）**，用 `defaultInkFor(bg)` 从 19 个内置字色里选对比度最高的一色。选字色只改 `customFg`；未选背景仍用纸白底。
- 页面顶部实时「字/底对比度 x.x : 1」：`<3`「太低，文字难读」、`<4.5`「偏低，建议换色」、否则「清晰」。
- 「恢复纸白」= `tone=0, customBg=0, customFg=0`。快捷 5 预设与夜间按钮都会清空自选（自选态 5 个预设不再显示选中）；自选 tone 名「自选」，secondary/tertiary/line/selected 由字色 alpha 派生。
- **未做**：上传背景图、自定义取色器。19+19 与自选值目前只在内存。

### 14.2 快捷预设：纸白 / 羊皮纸 / 米灰 / 护眼绿 / 夜墨

| 预设 | 依据 | 形式 |
|---|---|---|
| 纸白 `#F6F5F3` | theme_bg2 | 平色；默认 |
| 羊皮纸 | 用户截图 paper.jpg 类：均值≈232.5 / 216.2 / 182.5，σ≈4.5–5.0 | **textured** |
| 米灰 `#E6DED5` | theme_bg1 | 平色 |
| 护眼绿 `#CCDBBF` | theme_bg_huyan | 平色主题；**不是护眼滤镜** |
| 夜墨 `#393435` | theme_bg3 | 深色预设 |

- 旧 暖黄 / 青绿 / 深灰 / 纯黑 已不在快捷 5 色点。**纯黑仍可经「更多背景 → 背景颜色 #000000」到达**；**夜间按钮 = 纸白 ↔ 夜墨**（tone 4），不再说“夜间=纯黑”。
- 羊皮纸纹理：`readingTones` 的 texture 标记；自生成 `res/drawable-nodpi/reader_paper_grain.jpg`（1080×2340，实测均值≈231.7 / 215.7 / 182.1，σ≈4.8 / 4.5 / 4.8；**没有用 iReader 的 paper.jpg**）。`PageContent` 与仿真翻页离屏 bitmap 都叠该纹理（`renderPageBitmap` / `PageContent`），翻页中不丢。
- 注意：**只有默认纸白是纯色无 grain**；羊皮纸本身是纹理。不要写「掌阅全部主题都是纯色」。

### 14.3 书边效果：开关 + 自适应 + 全幅贴边

- `BookStyle.showPageEdges: Boolean = true`；「更多设置」新增**书边效果** 关闭 / 开启。`ReaderPaperEdges` 只在 `showPageEdges && !anySubpage` 时画（打开子页无边缘）。
- 自适应当前底：把实测 RGB 换算为相对纸白的压暗 α → `Color.Black.copy(alpha)` 叠加；浅 / 自选浅底获得同比例边缘，深色底更淡 / 几不可见；不再只限纸白主题。
- Chrome 收起时：edge Canvas 向上延伸 `safeTopInsetPx`、向下延伸 `safeBottomInsetPx`（`extendTop/extendBottom`），顶部淡影从物理 y=0 开始、底部到屏幕最后一行；chrome 展开时不延伸（由上下栏覆盖）。
- MuMu 1080×1920 验证：默认纸白 + 开 + chrome 收起，y=0 中央 `#DFDEDC`，y=3≈`#E3E2E0` … y=15≈`#F4F3F1`，y=18=`#F6F5F3`；关闭后 y=0 / x=0 回到 `#F6F5F3`；系统状态栏开时 y=0 仍 `#DFDEDC`。

### 14.4 翻页：主列表五选 + 底部 `PageModeSheet`

- `pageModes = 仿真翻页 / 左右覆盖 / 上下滑动 / 无动效 / 平移翻页`（iReader 顺序）。上轮额外 3 个（淡入淡出 / 3D 翻转 / 缩放切换）**已隐藏、不可达**，不是 iReader。
- 「选择翻页方式」从全屏 `ReaderSubpage` 改为 **底部 overlay**：25% scrim（点空白或向下图标关闭），底部 18dp 圆角面板；48dp 头、居中 16sp 标题「选择翻页方式」、44dp 关闭（ChevronDown）+ 1dp 分隔；横向滚动 69dp 宽卡（间距 14dp、左右 16/20dp），每张 66×88dp **Compose 自绘缩略图**（`PageModeThumb`）+ 12sp 标签；**选中 alpha 1.0，其余 0.4；无额外选中描边 / 勾**；360dp 下第 5 张在右边被裁出、可横滑。selected 语义仍需可读。
- 回退仍由 `showPageModes` 的 `anySubpage` BackHandler 处理（关 overlay → 父 panel）；父 chrome 状态保留。不引入 Ripple / 缩放 / 触感。
- **iReader 静态事实**：五种模式都是 native（`libUiControl.so` 的 `PageTurnView` JNI），Java 只壳 / 配置 / 事件；没找到可靠时长、曲线、阈值、阴影参数。**我们自己的**：仿真 420ms + MIT `PageCurlWaveRenderer`（非 iReader 几何）、其他 280ms、跟手拖动 / 松手 ≥18%、跨章动画。**这些不是掌阅数值**。
- **未对齐的语义**：iReader「上下滑动」切 `readMode`（中置信度：可能连续纵向滚动）；我们仍是纵向整页滑动。不要声称五感同款。

### 14.5 动效：chrome 200ms、内部换内容 300ms（覆盖 §12/§13 的 140–180ms）

- 顶栏 chrome：`AnimatedVisibility` 200ms 从上方滑入 + fade（decelerate ≈ LinearOutSlowIn）；退出 200ms 反向。**48dp、icon-only**：仅 back + more；标题 / 作者副标不再显示。
- 底栏 chrome：整块 200ms（`slideInVertically { it }` + fade，FastOutSlowIn 近似 accelerate-decelerate；退出 200ms 反向）。四入口行固定，不随内容高度移动。
- 内部 Center / Brightness / Quick 切换：`AnimatedContent` 300ms `fadeIn(initialAlpha=0.3)` + `fadeOut`，并 `animateContentSize(tween(300))` 做高度 + alpha 近似；iReader 是两个 ValueAnimator，本实现**不保证逐像素相同**，只作为近似。
- 范围：本轮只改阅读 chrome / 内部面板；底部三 tab 的 140ms 淡切未在此改动中重定；翻页 420/280/0ms 独立。reduce-motion 仍要求 0ms（原型尚未接，验收补）。

### 14.6 图标与标记：ReaderGlyphs、最终「破格 OFF-GRID」

- 新增 `ReaderGlyphs.kt` 原创 Compose 线稿族：`Menu / Sun / Moon / Gear / ChevronDown`；底栏四入口与翻页方式关闭箭头使用它，替换 `☰ ☀ ☾ ⚙` 文字 / emoji 与亮度 `☀/☼`。**不是 iReader 资产**。
- **2026-12-24 23:50 用户已选定 Logo：A「破格 OFF-GRID」（旧 D）。** 用户质疑旧「偏转 DEFLECT」后曾短暂用 C「出格 OUT OF FRAME」草稿；App 已改回 A：`StackViewMark`（`DeflectMark.kt`）画旧 D geometry（`mark-d` from `d-off-grid.svg`），Android launcher foreground 用深色变体，Windows `draw_brand_mark` 已切 A 并重拍截图。**C 及其他候选（B/D/E/F）归档，不是当前标记**。未复制 iReader logo / 商标。README / 品牌文档由 lead 更新。

### 14.7 未做 / 下一轮（不得写成已对齐）

- 本轮只做 Android 阅读面 / 菜单 / 背景 / 标记；**app 壳层整体对齐未做**（P0，见 [ireader-app-surface-alignment.md](../research/ireader-app-surface-alignment.md)）：设置 tab 仍是构建日志（应改「我的」30sp 头 + 16sp 平铺行），书源仍是两张研究卡（应改真实管理列表），书架首屏品牌 / 眉题 / 口号 / 状态胶囊过重且仍有「长篇小说阅读器」旧副标，底栏仍是灰胶囊 + 单色 22dp 图标 / 文字字形（应 24dp / 实心选中 / 第三 tab「我的」/ ≥48dp / navigationBarsPadding），**空书架 `books.first()` 会 crash**。
- 上传背景图 / 取色器未做；持久化未做；Windows 仍第六轮（未改）；真实漫画阅读器 / 图源加载仍未完成；README / 截图由 lead 收口。

### 14.8 本轮验证 / 证据边界

- 静态来源见上述报告（APK 8.7.5.2；截图包名与 APK 不同，不能证明同一构建）。
- 书边 MuMu 1080×1920 像素锚点见 §14.3；其余为工作区代码 / lead 汇总的实现事实；本文件不新声称真机帧率、对比度重算或读屏回归。
- 工作区改动尚未提交；截图与 README 未由本文件修改。
---

## 15. 第八轮（2026-12-24 23:20–23:55）：mode 0 仿真翻页圆柱重构与 Logo 选项板

> 状态：Android 工作区改动（未提交）——本轮只改 **mode 0 仿真翻页**的渲染并做新研究；**其他 4 个模式不变，额外 3 种仍隐藏**；**Windows 仍第六轮、未改**；app 壳层 P0 仍下一轮；README / 截图由 lead 收口。
> 证据：[ireader-pageturn-native-deep.md](../research/ireader-pageturn-native-deep.md) · [ireader-pageturn-runtime-frames.md](../research/ireader-pageturn-runtime-frames.md) · [stackview-logo-options.md](../brand/stackview-logo-options.md)。设计规则以 [round5-design-sync.md](round5-design-sync.md) §13 为准。

### 15.1 实现替换：`PageCurlWave.kt` → `PageCurlCylinder.kt`

- 新 `PageCurlCylinder.kt` 的 `PageCurlCylinderRenderer` 已接到 `PagedChapterReader` 的 mode 0；旧 `PageCurlWave.kt`（MIT GoogleCurl / 64×48 正弦波）**不再被调用**，文件 / 许可保留为历史。
- 文字口径：**iReader-style cylindrical curl built from recovered native formulas + runtime measurements**；**不是 complete port，不是 pixel-identical**。旧文中的「MIT wave」描述均属历史。

### 15.2 两条 mode 0 路径

**A. 主要水平向前拖动**（`|totalY| < 0.30|totalX|`，forward）——按 iReader 运行时竖直折线模型：
- `fold = touchX − 56px`；折线左侧旧页不变形；24px 渐变折痕；`30% alpha`、1:1 水平翻转的旧页 ghost；258px 阴影槽（`0/.44/.58/1`，peak alpha .36）；新页从阴影起点才可见；plateau/shadow 宽度用运行时 §3.3 表按水平拖动比例插值。
- backward 水平不走这个模型（用 cylinder 路径）；iReader prev 方向没有 runtime 测量。

**B. 斜向 / 角落拖动与点击** —— clean-room 圆柱网格（`PageCurlCylinderRenderer`）：
- forward 锚点右侧 / backward 左侧；top/bottom 由拖动起始 Y；合成路径 `dx=1.05W·p, dy=0.70H·p`；`D=|touch−anchor|`，`R=clamp(D/π, W/10, W/5)`，`A=anchor+((D+πR)/(2D))·(touch−anchor)`，P1/P2，`t→R·sin(t/R)`（`t≤πR`）/ `πR−t`，`drawBitmapMesh`，backface 为翻转底图；旋转线性渐变带 `±1.5R`。
- 斜向 / 角落是**合成 progress 路径**，不是 iReader 的逐点触摸映射 / 狗耳参数化；不声称等同。

### 15.3 iReader 证据（简要）

- **native**：mode 1 vtable `0x4963d8`，`Canvas.drawBitmapMesh` 圆柱网格；顶点映射 `0x10cbd4`，`R=clamp(D/π,W/10,W/5)`，卷心 / 折线端点，两次 mesh 绘制（前 / 背面 bitmap），阴影为旋转 linear gradient、法向 `±1.5R`（非 blur / 非 GL）。
- **runtime（MuMu 60fps，1080×1920，350ms 水平 swipe）**：折线严格竖直，`x_fold≈x_touch−56px`（约 70ms 后 ±3px）；旧页左侧逐像素不变；24px 折痕暗 46–54%；背面 1:1 水平镜像、约 30% 墨色、平台 0→242px；258px 不对称阴影槽、最低约 37% 暗、谷底 58%；**松手先把 fold 重置到约 264px，再 133ms 扫完；收尾无平台、折痕更浅**。斜向 / 右上 / 右下是弯曲狗耳。
- iReader 的动画时钟 / 时长 / 缓动 / 松手阈值未恢复（静态没有 Java duration/shadow caller，也没找到 tick loop）；阴影颜色/alpha 未知。

### 15.4 本轮 app 实测（MuMu 1080×1920）

- 水平 1600ms：`(1000,1200)→(100,1200)`，中帧 fold≈500；折痕 500–523（24px）；平台到≈585（≈62px）；阴影 586–772（≈186px）；阴影最低 L≈163 / 背景 246；旧页左侧不变。
- 斜向右上 3000ms：`(1040,260)→(400,900)`，p≈0.5 出现弯曲狗耳、翻起 backface 文字、折痕阴影；p≈0.3 只看到阴影，因为还没有顶点越过 πR。**p 控制几何阶段**。
- 这是我们的 app 检查（focus checked），不是 iReader 像素对账。

### 15.5 仍未知 / 不等同于 iReader

- 420ms / 280ms、≥18%、anchorTop（取拖动起始 Y 的近似）、斜向合成路径、松手继续 progress、backward 路径、阴影颜色都是我们自己的或未验证；iReader 的 release 会重置并丢 plateau。**→ 第九轮实测见 §15.8（tap 250ms / release 133ms 线性 / 阈值取消）。**
- zone→anchor 完整表未解；狗耳未被参数化拟合；其它 4 模式未重做验证；上一轮「上下滑动可能是连续纵向滚动」的差距仍在。**exact pixel equality / complete port 均不声称。**

### 15.6 Logo：用户已选定 A「破格 OFF-GRID」；C 及其他候选归档（2026-12-24 23:50）

- **用户已选定 A「破格 OFF-GRID」**（旧 D）；**App 已用 A**（`StackViewMark` 旧 D geometry、Android launcher 深色变体、Windows `draw_brand_mark` 已切 A）。C「出格」及其他候选（B/D/E/F）归档。
- 选项板留档：[stackview-logo-options.md](../brand/stackview-logo-options.md) · [stackview-logo-options.png](../assets/stackview-logo-options.png)。

### 15.7 未做 / 边界

- 只改 mode 0；其他 4 模式不变，额外 3 种仍隐藏。**Windows 仍第六轮**；**app 壳层 P0 仍下一轮**；README / 截图由 lead 收口；工作区未提交。
- 新研究仅作为证据，本次未改 research / brand 文档；本轮无新 performance / 对比度 / 读屏回归结论。
### 15.8 第九轮补记（2026-12-24 晚）：tap 250ms、release 133ms 线性、阈值取消

> 证据：[ireader-pageturn-native-deep2.md](../research/ireader-pageturn-native-deep2.md) · [ireader-pageturn-runtime-frames2.md](../research/ireader-pageturn-runtime-frames2.md)。**覆盖 §15.5 的「时长 / 缓动 / 松手阈值未恢复、420/280ms、≥18% 是我们自己的」**；其他模式不变。

- **Tap turn 250ms**：右区 tap 实测 249.5ms 总 / 232.9ms 显著稳定；两段式（0–83ms 加速 → 83–100ms 复位 → 100–150ms 近线性 R²=.968 → 133–233ms 阴影淡出）。mode 0 requestTurn 420→**250ms**（LinearEasing）。
- **Release / finish 133ms tail**：x 264→0 66.7ms 近纯线性 R²=.992 + ~50ms 阴影淡出 = **133ms**；不是 cubic；finish 260→**133ms** + `LinearEasing`。
- **阈值取消**：400ms 从 1000→end_x 50..950 全部 COMPLETE（无固定距离阈值）；仅 50ms 极快 D≤200 cancel，80ms D=200 complete（时间 / 采样效应）。mode 0 **complete 恒 true**，**不再用 0.18**。
- **zone→anchor 表已解但未闭环**：T20/T40/T60/T80 四表 + idx33 2×2 / 3×2 + anchor 状态表见 [round5 §13.7](round5-design-sync.md)；代入 P1/P2 得斜线 vs runtime 竖线 x=touch−56 → **不能称 geometry validated**。
- **阴影**：静态 alpha `[0,0,0.33,0.66]+50` → s8=1 `[0,0,21,42,50]/255`；颜色 = 主题背景 RGB（不是黑）；s8 未知 → runtime band profile stops；代码已改 theme bg RGB alpha stops。
- **仍未知**：s8、zone→anchor 几何语义；其余（anchorTop 近似、斜向合成 path、backward、松手继续 progress）照旧。
