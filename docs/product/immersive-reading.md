# 沉浸式阅读：全屏、系统栏、翻页、音量键与进度

> 状态：第三轮 Android 原型已落真机（2026-12-24，魅族 17 · 1080×2340）。用户看过掌阅参考截图后明确要求；覆盖 [掌阅参考拆解](ireader-reference-review.md) 中此前把仿真翻页 / 音量键 / 系统状态栏 / 护眼 / 进度偏好列为 Defer/Drop 的决定——以用户本轮要求为准。
> 代码：`apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PrototypeApp.kt`、`VolumeKeyGate.kt`、`MainActivity.kt`。

## 1. 打开即是全屏

- 默认 `BookStyle.immersive = true`、`showSystemStatusBar = false`、`showProgress = true`。打开书后**没有顶栏、底栏、系统状态栏、手势条**，只显示正文（含章标题）与底部进度文字。
- 点屏幕中间（30%–70%）呼出/收起 chrome；点左 30% 上一页、右 30% 下一页。全屏模式下 chrome 是覆盖层，不重排正文。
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
| 0 | 仿真翻页 | 旧页按弧形页边（`PageCurlShape`）裁切、左缘带横向渐变阴影，逐帧露出下面新页 | 420ms |
| 1 | 左右覆盖 | 旧页不动，新页（不透明）从右侧滑入盖住旧页；向后翻从左侧滑入 | 280ms |
| 2 | 上下滑动 | 竖向整页滑动：旧页上移、新页从下方跟上；向后反向 | 280ms |
| 3 | 无动效 | 直接切换，无动画 | 0 |
| 4 | 平移翻页 | 两页一起水平移：旧页向左出、新页从右入 | 280ms |

- 横向滑动（模式 0/1/3/4）或竖向滑动（模式 2）阈值 56dp；另有点击左右 30% 翻页。
- 过渡使用 `Animatable` + `graphicsLayer`，用 `turning` 锁防止动画中连点。每页 `PageContent` 带 `tone.bg` 不透明背景（修正过覆盖模式透出旧页文字的问题）。
- **仿真翻页是轻量近似**：弧形裁切 + 阴影，不是完整的物理卷页/网格变形；与掌阅的仿真翻页不是逐像素一致。此点已在设置面板和本文如实标注。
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

字体（霞鹜文楷/宋/黑）· 字号 14–26（A−/A+）· 行距 · 段距 · 段首缩进 · 阅读主题 5 色 · **翻页效果 5 选** · **音量键翻页** · **阅读进度**（显示/隐藏）· **进度范围**（全书/本章）· **进度格式**（百分比/页码）· **全屏模式** · **显示系统状态栏** · 恢复默认。面板为单一可滚动底部 sheet，所有改动即时生效、仅本书生效（内存）。

## 8. 真机验证（2026-12-24，魅族 17）

- `:app:assembleDebug` 通过；APK 27,052,079 B；安装成功。
- 默认打开书：无状态栏/无 chrome 的 18 号文楷全屏正文 + 「全书 67%」；点屏出 chrome；点右进入下一章；音量键回前一章。
- 设置 → 进度：依次切换本章/全书、页码，读到「本章 第 1 / 1 页」「全书 第 2 / 3 页」；26 号字第一章重排为 2 页（15 行 + 2 行）。
- 设置 → 显示系统状态栏：状态栏透明叠在纸白/纯黑上、图标自动反色；收起 chrome 仍保留；关闭后恢复全隐藏。
- 夜间快捷：主色 #000000；护眼快捷：主色 #D9E6CF。
- 5 种翻页效果均抓到中帧/落定帧；边缘 tap 与拖动翻页均通过；无崩溃 logcat。
- 截图：`docs/assets/stackview-android-reader.png`（默认沉浸）、`stackview-android-chrome.png`、`stackview-android-reading-settings.png`、`stackview-android-page-settings.png`、`stackview-android-night.png`、`stackview-android-eye.png`、`stackview-android-toc.png`。

## 9. 下一步（未做）

- 持久化进度与设置；全书页码后台计算（长书）；仿真翻页升级为真正卷页；文本选择/书签；亮度与版心；无障碍对 5 种效果与进度读屏的专门实测；Windows 端同步。
