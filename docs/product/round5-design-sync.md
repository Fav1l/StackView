# 第五轮设计同步：双内容、封面书架、内联面板与护眼滤镜（2026-12-24）

> **2026-12-25 凌晨 第十一轮：全部移植 PTQFlipper** — 5 个 MIT 源文件整库入库；`PagedChapterReader` mode0 走 `PtqMode0Reader`（PTQBookPageView state/config/contents/onTurnPageRequest/tapBehavior/dragBehavior）。第十轮 clean-room 贝塞尔为历史。

> **2026-12-25 凌晨 第十轮：改用贝塞尔** — 用户指示 mode0 从 iReader 圆柱改成 clean-room `PageCurlBezierRenderer`（`PageCurlBezier.kt`）；第 8–9 轮的 cylinders/实测数字为历史，见 README 第十轮与 [开源核对](../research/pageturn-open-source-review.md)。

> **2026-12-24 晚·第九轮补记（Android 工作区）**：mode 0 时长 / 阈值已实测并进入代码——**tap 250ms**（249.5ms 总 / 232.9ms 稳）、**release 133ms LinearEasing**（264→0 66.7ms 线性 R²=.992 + 50ms 阴影淡出）、**取消 18% 阈值**（mode 0 所有 drag 都 complete）、阴影用 theme bg RGB。此前 §13.4 / §15.5 的「时长 / 阈值未知、420ms、≥18%」说法按 **§13.7 / §15.8** 更正；zone→anchor 表已解但几何未闭环，不得称 validated。见 [round5-design-sync.md](round5-design-sync.md) §13.7 / [immersive-reading.md](immersive-reading.md) §15.8。

> **2026-12-24 23:55 第八轮（Android 工作区，未提交）**：mode 0 仿真翻页已从 MIT `PageCurlWaveRenderer` 换为 `PageCurlCylinderRenderer`（`PageCurlCylinder.kt`；iReader native 恢复公式 + MuMu 60fps 实测构建的 iReader-style cylindrical curl，**不是 complete port / 不是 pixel-identical**）；其他 4 个模式不变，额外 3 种仍隐藏。**2026-12-24 23:50 用户选定 Logo：A「破格 OFF-GRID」**（旧 D）；App 已用 A，C「出格」及其他候选归档。见 [Logo 选项板](../brand/stackview-logo-options.md)。**Windows 仍第六轮；app 壳层 P0 仍下一轮。** 详见 [round5-design-sync.md](round5-design-sync.md) §13 与 [immersive-reading.md](immersive-reading.md) §15。


> **2026-12-24 22:55 第七轮（Android 工作区，未提交）**：以文末 **§12** 为准——翻页主列表回到掌阅五选（8 种说法作废，额外 3 种隐藏）；快捷 5 预设与夜间改为 纸白 / 羊皮纸 / 米灰 / 护眼绿 / 夜墨（夜间 = 纸白↔夜墨）；阅读 chrome 200ms、内部换面板 300ms；更多背景 19+19；书边可关 + 全幅贴边。
> **2026-12-24 22:05 静态逆向完成——色值冻结解除。** 最终 token 与边缘质感见 §11；§1 的“数值待定”措辞保留作过程记录。**翻页方式已扩为 8 种，拖动改为跟手，跨章也走同一动效**（§11.6；本文件旧处“5 选”以该节为准；**第七轮已收回五选，见 §12.4**）。
> 状态：规范增补（2026-12-24 21:50 后） · 编写：design-docs-sync · 范围：Android + Windows 设计规范，不改代码与截图。
> 上游决定：用户第五轮反馈——旧 M1 封面 UI 回归；亮度 / 设置改内联面板且再点还原；其余设置收进全屏子页；护眼是悬浮滤镜不是绿主题；过渡要跟手；产品是**漫画 + 小说双内容**。
> 基线：`658cfb2`（2026-12-24）。该提交的 Android 原型已实现封面网格、内联 chrome、全屏子页、护眼悬浮窗和 140–180ms 过渡；它仍是**暖纸**色板。Windows 已由 windows-sync 完成一轮构建 + QA 截图（部分对齐，缺口见 §10）。
> **色值冻结（2026-12-24）**：用户指出掌阅的白色有质感，不能靠简单取色，须等逆向静态分析。**本文不写、不冻结新的 Paper / 阅读默认浅色主题 / 任何 hex 或 RGB 色值**；分析结果出来后再补 token 表并逐对实算对比度。工作区中的临时白色试验值不是规范。旧文档里的暖纸色值自本轮起不再作为 app 壳与默认浅色阅读底的交付值（§1）。
> 权威：本文与四篇原文档的「第五轮」附录一致；冲突时以第五轮附录为准。已实现行为记录见 [immersive-reading.md](immersive-reading.md) §12（其中色值 / 旧描述由本同步取代）。

## 0. 一句话规则

1. **默认界面变白**（App 壳与默认阅读浅色主题），但白的色值、表面层级与质感**待静态分析后定**；暖纸底不得回归。
2. **书架回到 M1 封面网格**：`ContinueCoverCard` / `BookTile` / `BookCover`；不是书脊列表。
3. **亮度与快捷设置是底部 chrome 的内联状态**，不是 ModalBottomSheet；再点同一入口回到中心菜单。
4. **其他阅读设置进全屏 `ReaderSubpage`**；返回只关子页，不回退父面板状态。
5. **护眼模式是 SYSTEM_ALERT_WINDOW 全屏悬浮滤镜**（默认 1500K / 25% / 5%），不是绿色阅读主题。
6. **Chrome / 面板动效约 140–180ms**（退出 90–140ms）；减少动态效果时 0ms。
7. **点按区**：中心 34–66% 开合；左右边 `clamp(10% 宽, 44dp, 72dp)` 切章；其余左右区翻页。
8. **产品是漫画 + 小说双内容**：共享壳与封面书架语言；Text / Image 两轨的源、搜索、阅读与进度单位分开；不得再写「仅小说」。

## 1. 色板：方向已定，数值待静态分析

### 1.1 冻结状态

- **已定**：app 壳离开暖纸底；默认阅读浅色主题与 app 的白色要体现掌阅式的质感（表面 / 纸感 / 层次），不是把背景简单换成某个白值；旧的暖纸默认值不再交付。
- **未定**：`Paper`、`PaperDeep`、`Card`、`Hairline`、`SelectionBg`、`bg.slot`、`text.on-accent`、`text.on-rail`、`text.on-toast`，以及阅读默认浅色主题的 `bg / fg / secondary / tertiary / line / accent / accentText / selected / focus`、`cover.*` 的最终值。等静态分析给出精确 token 后再写入本节。
- **禁止**：在分析结果出来前，把任何临时 hex 写进规范、组件、测试断言或 README 并称为最终值；也不得恢复旧暖纸 token 作为默认。
- **已落定且与色值无关的**：品牌朱 / 墨 / 琥珀的方向不变（是否微调由分析一并决定）；五个阅读主题的**数量与角色**不变：默认浅色主题（代码当前显示名「纸白」；最终显示名随色值定）、暖黄、青绿、深灰、纯黑。暖黄是可选的阅读主题，不是 app 壳；「青绿」只是主题名，**不是护眼模式**。

### 1.2 需要最终给出的 token 角色

| 层 | token / 代码名 | 说明 |
|---|---|---|
| App 画布 | `color.bg.canvas`（`Paper`） | 书架 / 设置 / 书源等 app 壳底；取代暖纸底 |
| App 凹区 | `color.bg.sunken`（`PaperDeep`） | 骨架、禁用填充、进度轨道、分组 |
| App 表面 | `color.bg.surface`（`Card`） | 卡片 / 输入 / 菜单 / 面板；白底上必须仍可辨（见 §1.4） |
| App 细线 | `color.border.subtle`（`Hairline`） | 装饰分隔、卡片细线；不是控件边界 |
| App 选中 | `color.bg.selected`（`SelectionBg`） | 选中行 / 当前项；必须与文字角色一起复算 |
| App 文本 | `color.text.primary / strong / secondary / tertiary / disabled / on-accent / on-rail / on-toast` | `primary` 沿用现有品牌墨方向（由分析确认）；`on-accent` 等按最终值复算 |
| App 操作 / 状态 | `color.accent.*`、`color.action.*`、`color.status.*`、`color.border.control`、`color.focus.ring` | 朱 / 绿 / 琥珀语义不变；在白底上逐对复算 |
| 阅读默认主题 | `novel.theme.<default>.bg / fg / secondary / tertiary / line / accent / accentText / selected / focus` | 默认主题名与值待定；沿用五主题结构 |
| 封面 | `cover.background.{lamp,north,paper,fallback.0..5}`、`cover.glyph`、`cover.mark` | 沿用 M1 的灯 / 北 / 纸固定映射与 6 色稳定哈希；值在色板 pass 统一给出 |

### 1.3 白底不是自动通过

旧 §2.4 / §5.2 的对比度数字只对旧配色成立，**全部作废重算**，不得照抄。最终值落盘后至少重算：

- App：`primary / strong / secondary / tertiary / accentText` 对 `canvas / surface / sunken / selected / slot`；`accent.default` 对同组底（非文本 3:1）；`on-accent` 对主按钮静止 / hover / pressed；`border.control` 对 `canvas / surface`；`focus.ring` 对 `canvas / surface`；`status.*.fg` 对各自软底、`status.*.solid` 对画布（非文本）。
- 阅读默认主题：`fg / secondary / tertiary / accentText / accent / focus` 对 `bg`；上述文本角色对 `selected`；**selected 行上的所有文字角色都按文本门槛**。
- 新出现的配对：**白主题色点在 chrome 底上的边界 / 选中环 ≥3:1**；选中勾 vs 色点底；遮罩 / 亮度最低档下的正文与任何仍承载信息的元数据；封面字 vs 每个封面底（大字 ≥3:1，小字 ≥4.5:1）；app 白底上 `Card` 与 `Paper` 的表面可分（见 §1.4）。
- 门槛：正文 / 小字 ≥4.5:1；大字（≥24px 或 ≥18.66px 600）≥3:1；非文本 UI / 控件边界 / 焦点 ≥3:1；HC 正文 ≥7:1。禁用文字可豁免，但不得承载必要信息。
- 透明度只用于状态层 / scrim；白底不要用淡 alpha 把文本或控件边界「大概能读」。旧版 `line` 不是控件边界，白主题色点同样不得只用它。

**临时值预检的两类坑（非规范值，仅提醒最终分析要处理）**：① 默认浅色主题的 `tertiary` 直接放在 `selected` 底上，可能低于 4.5:1——要么加深，要么 selected 行不用 tertiary；② 亮度最低档的遮罩会把 `secondary / tertiary` 压到 4.5:1 以下——要么提高下限，要么在最低档只让正文等必要内容出现，不得宣称「全档位全部通过」。

### 1.4 白底后的表面层次

- 白底上 `Card` 与 `Paper` 的色差会很小；**可点击的继续读卡等容器必须有 1dp `border.subtle` 或以 `bg.sunken` 分层**，不能只靠 1–2% 的底色差；不使用投影 / 渐变 / 辉光补层次。
- 封面是内容色，不是 UI 强调色。旧「纸 / 墨 / 朱 85 / 10 / ≤5」面积规则**不适用于封面网格**；app chrome 仍克制，彩色面积由用户内容带来。
- 旧 `reader.bg.paper`（暖纸默认）不再作为默认阅读底；漫画 / 图像图文阅读器同样跟随「默认浅色以白为准」的 final token。深色 / HC 旧表本轮未重审，不可用来推导新白色。

## 2. 书架：M1 封面网格回归

### 2.1 布局（Android 手机）

- 页面：`Paper` 底、左右 22dp、可纵向滚动；顶部 `DeflectMark` 38dp + 「栈View」23sp + 副标 `STACKVIEW · 长篇小说阅读器`（8.5sp）与状态胶囊「本地书架 · 离线可读」。
- 眉题 `PERSONAL LIBRARY · 本地书架`（10sp，AccentDark）→ 标题「我的书架」30sp → 副标「把想看的故事，收进自己的栈。」14sp。
- **`ContinueCoverCard` 第一块**（全宽）→ 若刚有提示，显示可关闭 `NoticeCard` → 「在栈里」行：标题 16sp + 数量 11sp + 右端 `＋ 导入本地 TXT` 胶囊 → **2 列封面网格**。
- 网格：2 列、列距 12dp、行距 16dp；每项为 `BookTile`（封面 + 两行内标题 + 一行元数据）；最后一行只有一项时仍占半宽。下方 1dp 细线 + 一行说明（演示样章 / 导入算法 / 进度仅内存等事实）。
- 底部导航仍为 3 个 M1 图标：**书架 / 书源 / 设置**；选中用 `bg.selected` + 600 字重 + 图标墨色，不靠颜色一类线索。
- `BookRow` 书脊列表**不再被 `LibraryScreen` 调用**；`CoverCard` / `ContinueReadingStrip` 的旧书架用法作废（组件可保留在别处，不用于本屏）。
- 双内容下：同架可放小说与漫画；每项必须有类型可辨的标识 / 语义（小说与漫画的章节元数据格式不同），但**共用一个封面网格视觉语言**。漫画封面有真实图片时用图片，否则用同一 `BookCover` 字形 fallback（§10）。

### 2.2 `ContinueCoverCard`（代码旧名 `ContinueCard`）

| 项 | 规格 |
|---|---|
| 容器 | 全宽、圆角 20dp、padding 16dp、`color.bg.surface` + 1dp `border.subtle`（白底必须）；整卡可点，无嵌套按钮抢点击；无投影 |
| 眉题 | 「继续读」10sp 600，`accent.text`，字距 0.08em |
| 封面 | `BookCover(big=false)`，78×104dp（约 3:4），圆角 14dp |
| 文本列 | 书名 22sp 600（1 行省略）；作者 · 当前章 12sp `secondary`；「第 n / m 章 · 全书 NN%」12sp；1 行省略 |
| 进度 | 3dp 轨道 `bg.sunken`，填充 `accent.default`，最低可见 2%；配可读文本，不只靠条 |
| 主动作 | 胶囊「继续读 →」，`action.primary.bg` + `text.on-accent`，13sp 600；视觉高约 32–36dp，**命中补足 ≥44/48dp**；整卡也触发同一动作 |
| 语义 | 单个可访问按钮，名称包含书名与「继续读」；封面图装饰（与标题重复），`STACKVIEW` 字标不进读屏 |

### 2.3 `BookTile`

- 列宽自适应的 2 列成员；整个 tile 可点（1 个目标）。
- 顶部 `BookCover(big=true)` 全宽、**aspectRatio 0.76**、圆角 14dp；下方 8dp 空隙；书名 14sp 600、最多 2 行、行高 19sp；再 3dp 后 10.5sp `secondary` 元数据「当前章名 · NN%」（1 行）。
- 不额外加白色卡片底 / 阴影；封面本身就是内容。按下用状态层（不改布局、不缩放）。
- 语义：`Button` + 「《书名》，当前章，NN%」；不要只读封面字。
- Windows：同组件与 token；窗宽足够时 3 列（Windows 原型当前为 3 列），不要拉伸封面比例。

### 2.4 `BookCover`（M1 字形封面）

- **字形**：取书名 `trim('《','》')` 后的第一个字素（扩展字形需按 grapheme 取，避免截断）；没有字则用「书」。居中；`big=true` 52sp（网格），`big=false` 38sp（继续读卡），500 字重，`cover.glyph`。
- **颜色来源**：固定映射「灯下客 → 朱红（`cover.background.lamp`）」「北岸来信 → 墨绿（`cover.background.north`）」「纸上星河 → 靛蓝（`cover.background.paper`）」；其余按 `book.id` 的稳定哈希落到 6 个 fallback 色（`cover.background.fallback.0..5`，沿用现有顺序，不随每次渲染变）。真实封面存在时用图片；**加载失败 / 无图**回退字形封面，不显示破图。
- **装饰**：右上淡圆点（`Paper` 22% alpha；big 22dp / small 14dp）；左下 `STACKVIEW` 品牌字标（8sp；big 网格上为装饰字标）。字标须用实色前景，**取消旧 62% alpha 的低对比写法**；若按普通小字交付，需 ≥4.5:1，或改底色 / 加深；若声明为 logotype（纯品牌字、不承载信息），必须在 a11y 标注中隐藏并记录例外。
- **对比**：字形是大字，须对 9 个封面底均 ≥3:1；小字标按上面的二选一。白底调色板落盘时一并复算封面 `cover.*`，不要因为「封面是彩色的」跳过。
- **退路**：字体 / 字形不可用时用「书」+ 纯色块；封面不得空白、不得破图；不新增渐变、纹理、阴影。

## 3. Chrome 面板状态机（内联，非模态）

### 3.1 状态

`chromeVisible: Bool` × `chromePanel ∈ { Center, Brightness, Quick }`；另有单选全屏子页 `subpage ∈ { Spacing, PageModes, Backgrounds, MoreSettings, EyeCare }` 和允许的 ModalBottomSheet `sheet ∈ { Toc, More, Search }`。

- 进入一本书：沉浸模式（默认）→ `hidden` + `Center`；非沉浸 → `visible` + `Center`。换书重置。
- 隐藏时再次由中心呼出，总是 `Center`；上次的 Brightness / Quick 不恢复。
- 子页打开时父面板 `chromePanel` 保持不变（用于返回）。

### 3.2 转移

| 当前 | 事件 | 结果 |
|---|---|---|
| 任意 | 点中心（34–66%，无子页 / sheet） | hidden → visible Center；visible（Center / Brightness / Quick）→ hidden + Center |
| visible Center | 点底栏「亮度」 | visible Brightness |
| visible Brightness | 点底栏「亮度」 | **visible Center（再点还原中心菜单）** |
| visible Quick | 点底栏「亮度」 | visible Brightness |
| visible Center | 点底栏「设置」 | visible Quick |
| visible Quick | 点底栏「设置」 | **visible Center** |
| visible Brightness | 点底栏「设置」 | visible Quick |
| 任意 visible | 点底栏「夜间」 | panel 不变；tone：当前纯黑 → 默认浅色主题；否则 → 纯黑 |
| visible Center | 点底栏「目录」 | 打开 Toc **模态 sheet**；chrome 状态与 panel 不变；关闭后仍回原 panel |
| visible Quick / Brightness | 点子页入口 | 子页覆盖全屏；父 panel 保留 |
| subpage | UI 返回 / 系统 Back | 关闭子页 → 父 chrome panel；焦点回触发控件 |
| visible（无子页 / sheet） | 系统 Back | **hidden + Center**（不是回 Center；再一次才退出） |
| hidden（无子页 / sheet） | 系统 Back | 离开阅读器 → 书架 |

`target == currentPanel ? Center : target` 是「亮度 / 设置」的统一函数；任何面板切换都留在同一块底部区域。

### 3.3 布局与约束

- 顶栏：‹ 返回 44dp；书名 15sp 600 + 作者 · 主题 · 字号 10.5sp；⋮ 更多 44dp。底栏：中心面板为「第 n / m 章 · 进度」+「上一章 | Slider | 下一章」，其下固定四入口 目录 / 亮度 / 夜间 / 设置（active 高亮）；brightness / quick 面板**替换中心面板内容**，四入口行原地不动。
- **亮度、快捷设置、夜间绝不打开 ModalBottomSheet**；无 scrim、不压暗正文、不重排、不移动四入口坐标。目录 / 笔记 / 书签、⋮ 更多、全文搜索沿用 ModalBottomSheet（它们是掌阅参考中本就有的 sheet），并是仅有的 scrim 入口。
- 面板切换用 `AnimatedContent` 140ms 淡入 / 90ms 淡出（§7）；顶底 chrome 140–180ms。
- 打开 chrome 或任何 sheet 时 `VolumeKeyGate` 关闭（不翻页）；子页 / sheet 打开时下层正文不接收点按。
- 既有「阅读器控件 3s 自动隐藏」不再用于本轮内联 chrome（以实际实现的点按开合为准）；不要用自动隐藏把正在调的面板收掉。

## 4. 亮度面板与快捷设置行

### 4.1 亮度面板（点「亮度」）

| 行 | 内容 | 规则 |
|---|---|---|
| 亮度滑杆 | 左弱 / 右强图标 + Slider | 视觉 40–100%（40% = 最暗）；只压暗阅读正文层，不压 chrome / 子页 / sheet；默认 100%；即时生效；记忆目前仅内存 |
| 系统亮度 | 文本 + Switch | 打开时**只读一次**系统亮度（`SCREEN_BRIGHTNESS/255`，含下限钳制），禁用滑杆；不写系统设置、不做「假实时跟随」；辅助文字说明只读 |
| 护眼模式 | 「护眼模式」+ 副标「暖色滤镜 · 悬浮窗 · 可调颜色 / 蓝光 / 背光」+ › + Switch | Switch 走权限流程（§6）；› 与文本行进护眼子页；开关失败 / 拒绝保持关闭 |

- 仍保留最下方四入口，面板结束后没有额外「完成」按钮；即时生效。
- 不沿用旧版「0–100%、最暗只黑 40%」的参数；本轮明确有只读的「系统亮度」switch，但仍不写系统设置。

### 4.2 快捷设置（点「设置」）——只这四行

| 行 | 控件 | 行为 / 默认 |
|---|---|---|
| 1 字体 | `A−` · 当前字号数字 · `A+` · 字体名胶囊 | 字号 14–26，步长 1，端点禁用；字体胶囊点按轮换 霞鹜文楷 → 宋体 → 黑体，并显示当前字体名；默认 18 / 霞鹜文楷 |
| 2 行距 | 4 个线条密度图标（1.5 / 1.8 / 2.0 / 2.3×）+「更多间距」 | 选中 = `bg.selected` + 1dp `accent` 边 + 可读选中态（不只靠色）；点「更多间距」→ Spacing 子页。4 档为快捷预设；当前行距接近哪档就高亮哪档 |
| 3 主题 | 5 个色点：默认浅色 / 暖黄 / 青绿 / 深灰 / 纯黑 +「更多背景」 | 色点直径 34dp；选中 2dp 环 + 勾。**白 / 浅色点在白 chrome 上必须有 `border.control`（≥3:1）边界**，不得用 1dp `line` 淡线；读屏名含主题名与「已选中」。点「更多背景」→ 阅读背景子页。无 28 色 / 上传 |
| 4 详情入口 | 「翻页方式 ▸」+「更多设置 ▸」 | 左入口显示**当前翻页模式名**（默认「仿真翻页」；当前代码写死「仿真翻页」应改为跟当前值）→ PageModes 子页；右入口 → MoreSettings 子页 |

- 不加「自动阅读」「听书」「笔记」等尚未实现的入口；不造假开关。
- 所有行列：Android 点按命中 ≥44dp（推荐 48dp）；视觉 40dp 的 pill / 34–40dp 的色点 / 图标按钮必须通过最小触控尺寸 / 外扩命中补足，不缩小命中。Windows 指针 ≥32 DIP、触屏 / 触控板 ≥44。
- 行内任意改动即时生效、仅本书、当前只在内存；无「应用 / 确定」，无确认弹窗。
- 200% 字体缩放下：行高自动增长、可换行、不裁切；必要时面板内部可滚动。

## 5. `ReaderSubpage` 与返回层级

### 5.1 形态

- 全屏、`tone.bg` 实色底、safeDrawing insets；不是 ModalBottomSheet，不是新顶层页面，不显示 scrim。
- 顶栏：44dp ‹ 返回 + 标题 19sp 600；1dp `tone.line`；内容区纵向滚动，左右 20dp、上 12dp、下 24dp。
- 覆盖在 chrome 之上；底层 chrome / 正文必须**拦截点按**（pointer consume），不把事件漏给翻页；下层对读屏与前向 Tab 顺序不可达（inert），返回后焦点回打开它的控件。
- 子页返回 / 系统 Back 都只关当前这一层；**父 `chromePanel` 与 chrome 可见状态不变**。没有子页嵌套子页。

### 5.2 清单（仅这五个）

| 子页 | 入口 | 内容 |
|---|---|---|
| 间距设置（`SpacingPage`） | 快捷设置「更多间距」 | 5 条滑杆：行距 1.30–2.40×、段距 0–1.4em、上 16–48dp、下 24–64dp、左右 16–40dp；顶部「即时生效 · 当前字号」+「恢复默认」；下方说明行距 / 段距 / dp 语义 |
| 翻页方式（`PageModePage`） | 快捷设置第 4 行左 | 5 选一：仿真翻页（MIT 波浪网格，420ms）/ 左右覆盖（280）/ 上下滑动（280）/ 无动效（0）/ 平移翻页（280）；说明点按热点 |
| 阅读背景（`MoreBackgroundsPage`） | 快捷设置「更多背景」 | 5 个色点 + 名称 + 选中勾；仅 5 主题；说明没有 28 色 / 上传背景 |
| 更多设置（`MoreSettingsPage`） | 快捷设置第 4 行右 | 阅读进度显示、进度范围（全书 / 本章）、进度格式（百分比 / 页码）、音量键翻页、全屏模式、显示系统状态栏、恢复默认；不得再加掌阅 23 项长页 |
| 护眼模式（`EyeCarePage`） | 亮度面板护眼行 › / 标题 | 见 §6 |

### 5.3 返回顺序（一次返回只走一层）

1. **系统授权 / 系统设置页**（护眼权限）：由系统自己接收 Back；不额外关子页。
2. **ModalBottomSheet**（目录 / 笔记 / 书签、⋮ 更多、全文搜索）：sheet 先关；chrome 与 panel 不变。
3. **`ReaderSubpage`**：关子页 → 回到打开它的父 chrome panel。
4. **chrome 可见**（Center / Brightness / Quick）：关 chrome，panel 归 Center。
5. **chrome 已隐藏**：离开阅读器回书架（调用 onBack）。

后续：点击返回箭头与系统 Back 必须同序；焦点 / 读屏顺序不能停留在已关闭层；返回后不得意外翻页或改变进度。

## 6. 护眼模式：SYSTEM_ALERT_WINDOW 悬浮滤镜

### 6.1 它是什么 / 不是什么

- 一个**独立悬浮窗**的全屏暖色 tint + 黑色压暗层；叠在 app 及系统栏之上，不是阅读主题，不是「护眼绿」。
- **不是**主题切换：不修改 `style.tone`；点主题「青绿」不代表护眼；点护眼不改变主题色点。
- 「夜间」仍只管主题：在纯黑与默认浅色主题之间切换，与护眼开关独立；两者可以同时开。
- 不修改系统色温 / 系统亮度；只叠加视觉滤光。不是医疗设备 / 不宣称治疗或防近视。

### 6.2 参数与默认

| 项 | 范围 | 默认 | 说明 |
|---|---|---|---|
| 过滤器颜色 | 1000–6000K（3 位整数 Kelvin） | **1500K** | 用粗略黑体近似颜色，不是经校准的显示色温变换 |
| 蓝光过滤比例 | 0–80% | **25%** | 映射为暖色 tint 的 alpha（当前约为比例 × 0.55 × 255） |
| 背光削弱强度 | 0–40% | **5%** | 在 tint 上再叠黑色 veil（当前约为比例 × 0.7 × 255） |
| 恢复默认 | — | — | 回 1500K / 25% / 5%，并**关闭**（`EyeCareSettings()` 默认 enabled=false）；需在页内说明这一行为（当前代码即如此） |

- 子页顺序：说明标题 → 「护眼模式」Switch → 权限说明（SYSTEM_ALERT_WINDOW / 显示在其他应用上层、仅应用前台）→ 3 条滑杆 → 恢复默认 → 免责声明。
- 免责声明（可见文案，不藏帮助里）：「这是暖色滤镜 + 亮度压暗的近似，不是医疗设备；屏幕蓝光与视网膜损伤的证据有限（AAO / Cochrane 2023）；长时间阅读优先休息与眨眼。」

### 6.3 权限（Android）

- Manifest 声明 `android.permission.SYSTEM_ALERT_WINDOW`；这是特殊应用权限，**不是**运行时弹窗，不在启动时请求，只在用户主动打开护眼开关时走。
- 先 `Settings.canDrawOverlays(context)`；已授权才允许 `enabled=true`；未授权：Toast「开启护眼滤镜需要悬浮窗权限」+ 跳 `ACTION_MANAGE_OVERLAY_PERMISSION`（`package:<包名>` 的 Uri）。
- 从系统页返回后再次检查 `canDrawOverlays`：只有已授权才置 `enabled=true`；拒绝 / 返回未授权 → 开关保持关闭，不反复骚扰。
- 权限被系统 / 厂商撤回或 `addView` 失败时：不得显示为已开启；应回滚开关并给一句原因（当前实现的 `addView` 失败回滚仍待修，见 §10）。

### 6.4 窗口与生命周期

- `TYPE_APPLICATION_OVERLAY`（API 26+；旧版 `TYPE_PHONE`）；`MATCH_PARENT × MATCH_PARENT`、gravity TOP|START、`PixelFormat.TRANSLUCENT`。
- flags：`FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS | FLAG_LAYOUT_INSET_DECOR`——**不可触摸 / 不可抢焦点**，全屏含状态栏，点按与键盘都穿透；不能挡住正文交互。
- `LifecycleEventObserver`：`ON_START` → 若 enabled 且已授权则 apply / update；`ON_STOP` → 移除；设置变化即时 update；`DisposableEffect` 的 onDispose 再次移除。离开 app、切后台、锁屏后 **不得**继续盖在别的 app 上。
- 单例 view，重复 apply 更新颜色 / alpha，不重复 add；hide 后置空。
- 悬浮层在 z 序上高于所有 app 内容（包括 chrome / 子页 / sheet）；它不吃事件。app 内亮度遮罩在它下面，两者叠加变暗是预期，须在 UI 说明中可理解。

### 6.5 验证（必须）

- 授权成功 / 拒绝 / 撤销后开关状态与真实 overlay 一致；`dumpsys window` 能看到对应 overlay 窗口，关闭 / 返回后消失。
- 切后台 / 回前台 / 旋转 / 息屏亮屏后 overlay 仍在（仅前台）且可调；无输入被吞、无焦点丢失。
- 开关护眼不改变主题名与色点；选择青绿不打开护眼；夜间与护眼同时开有效。
- 默认值与恢复默认行为可复现；免责声明可见。

## 7. 动效：chrome 与面板约 140–180ms

| 对象 | 进入 | 退出 |
|---|---|---|
| 顶栏 chrome | 140ms fade + 180ms 从上方滑入 1/3 | 100ms fade + 140ms 滑出 |
| 底栏 chrome | 120ms fade + 160ms 从下方滑入 1/3 | 90ms fade + 140ms 滑出 |
| 内联面板切换 | 140ms fade-in | 90ms fade-out |
| 底部三 tab 屏幕切换 | 140ms 交叉淡切 | 140ms |
| 阅读翻页 | 仿真 420ms；覆盖 / 上下 / 平移 280ms；无动效 0 | — |

- 本轮 140–180ms 约束针对 **chrome / 面板 / tab**；翻页的 280 / 420ms 是独立已定参数，不套用。品牌启动 450ms 上限也不属于 chrome。
- 不弹跳 / 不过冲 / 不排队/不阻塞输入；重复点击从当前值重定向；不改变布局 / 版心，不移动正文。
- 减少动态效果：所有 chrome / 面板 / tab / 子页过渡 = 0ms（直接到终态）；翻页用直接切换；不得隐藏信息或禁用控件。系统动画缩放 = 0 或用户设置减少动效都算。**当前 Android 原型还没有接 reduce-motion，验收前要补**。

## 8. 点按区：center 34–66%，edges clamp(10%, 44–72dp)

令 `W` 为阅读点按区宽度（安全 inset 后的内容宽），`edge = clamp(0.10 × W, 44dp, 72dp)`。优先级从左到右：

| 条件（`x` 为相对点按区左边） | 动作 |
|---|---|
| `x ≤ edge` | 上一章（无则 no-op） |
| `x ≥ W − edge` | 下一章（无则 no-op） |
| `edge < x < 0.34W` | 上一页 |
| `0.34W ≤ x ≤ 0.66W` | 开 / 合 chrome（并归 Center） |
| `0.66W < x < W − edge` | 下一页 |

- 示例边界：`W = 360dp` → edge = 44dp（min 生效）；`W = 600dp` → 60dp（10%）；`W = 720dp` → 72dp（max 生效）；`W > 720dp` → 仍 72dp。不得在窄屏把边缘区降到 44dp 以下。
- 页内不再有可切页时翻到上一 / 下一章（沿用已有 PageCurl 规则）；章切点处 no-op 不绕回。
- 拖拽翻页阈值 56dp（左右 / 上下按模式）与点按独立；`turning` 锁防连点。
- chrome / 子页 / sheet / 授权页打开时不得穿透到底层热点；护眼 overlay 是 NOT_TOUCHABLE，不改变热点。
- 无障碍：点按区不是唯一入口——顶栏 / 底栏有 上一章 / 下一章 / 进度滑杆；TalkBack 用户可用按钮；音量键与 Windows 键盘有独立路径。
- Windows 不做触屏百分比热点，沿用键盘 / 点击左右翻页与滚轮；平台差异只影响输入绑定，不改变「中心呼 chrome、左右翻页」的语义。

## 9. 无障碍清单（本轮新增）

- 所有 chrome / 面板控制：Android 命中 ≥44dp（推荐 48；下限 44）、Windows 指针 ≥32 DIP / 触屏 ≥44；图标 24dp 的视觉按钮要用透明 padding / 最小尺寸补足。
- active 状态至少双线索：选中底 + 字重 / 勾 / 图标或文字；亮度的 active 同时更新；夜间 active 对应当前纯黑主题。
- 面板切换与子页打开用 polite live region / 标题聚焦播报一次（如「亮度」）；不逐项念值；滑杆有名称 + 当前值 + 单位，颜色点读「主题，<主题名>，已选中」。
- 子页 / sheet 打开时，下层内容对读屏与前向 Tab 顺序不可达；返回后焦点回触发控件；焦点不因动画丢失。
- 减少动态效果 / 200% 字体：覆盖全部五主题、快捷设置、子页、护眼面板；面板可滚动、按钮不裁切、滑杆值可读。
- 读屏：护眼 switch 读「护眼模式，关闭 / 开启，需要悬浮窗权限」；拒绝权限要播报原因。
- 封面：`BookCover` 是装饰性时 aria-hidden（有同名标题时）；`BookTile` 单个语义含书名 / 章节 / 百分比；小字标不读。
- 白底专项：白主题色点必须靠 `border.control` + 选中环，不只靠颜色差；深色与浅色主题的点都要可辨；白底文字不再依赖低对比 hairline。


## 10. 双内容定位、两轨与 Windows 对齐状态

### 10.1 定位订正（覆盖宪章的旧「仅小说」）

- 产品是**漫画 + 小说双内容阅读器**（栈View / StackView），不是 novel-only。旧宪章中「仅小说」「不做漫画阅读界面」「图源只作管理、不建立漫画阅读入口」「书架应是书脊列表、不是封面墙」「不做封面大卡」等**范围条款全部撤销**；本轮恢复 M1 封面网格，并保留漫画阅读这条内容车道的产品范围。旧宪章的 novel 读法细节（charOffset、书源能力报告、默认可见性等）在 Text 轨继续有效。
- **共享**：app 壳、封面网格视觉语言（ContinueCoverCard / BookTile / BookCover）、来源管理的入口页、设置、无障碍与状态模型。
- **Text 轨（小说）**：Text 书源（开源阅读 yuedu）+ 本地 TXT（后续 EPUB/DOCX）；Text 源搜索、能力报告；阅读为可重排文字，进度 = 章节 + 字符 offset（不是页码）。本轮已实现的原型是此轨。
- **Image 轨（漫画）**：Image 图源（异次元）；图源导入 / 计数 / 启用 / 风险提示独立于 Text 轨；漫画详情 / 章节页图阅读是产品范围的一部分（本轮不假装已实现）。阅读器组件与 `reader.*` 旧规范继续归属该轨；不得把文字排版 HUD 的 charOffset 规则硬套给图片。
- **不混轨**：Image 图源不进小说搜索、不进 Text source 表；Text 书源不进漫画搜索；两个管理 tab、两套计数、两个导入入口；Image 图源默认禁用，单个启用 / 导入风险提示照旧；删除一轨不影响另一轨与进度。搜索按内容类型作用域分开，不给出跨类型合并的源结果。
- **类型可见**：书架 / 继续读 / 搜索结果必须有内容类型标识（徽标 / 元数据格式 / 语义），不靠用户猜；继续读显示各自的合法进度（小说：章 · %；漫画：话 · 页或已读 %），不要互借单位。
- **M1 封面 UI 的归属**：这是用户明确要求的共享书架语言（不是「把小说当漫画」）；但 Text 正文页仍然是纯文字排版，不加入图片 / 双页 / 长条图。不要用「漫画交互硬套文字」旧反模式去否定封面网格本身。


### 10.2 实现 / 对齐状态（2026-12-24 22:00；Windows 已由 windows-sync 构建 + QA 截图）

Windows 状态已由 windows-sync 确认：`cargo build --release -p stackview-windows --offline` 通过（`CARGO_HOME=E:\tools\cargo-direct`），并用临时 QA 截图验证了夜间主题、目录跳章、ArrowLeft 回上一章、亮度压暗、字号 22、逐层 Esc、Enter 继续读。**它是部分对齐，不是全量 parity。**

| 项 | Android（`658cfb2`） | Windows（已构建 + QA 截图；部分对齐） |
|---|---|---|
| 封面网格书架 | 已实现（旧暖纸；M1 字形封面；2 列） | 已实现：浅色 rail on paper、品牌 + 书架 / 书源 / 设置（**仅书架 active；书源 / 设置视觉占位、no-op**）；眉题 / 我的书架；继续读封面卡（灯封面 + STACKVIEW、灯下客、沈砚 · 第二章 旧信、第 2 / 3 章 · 全书 46%、进度线、继续读 →）；在栈里 3 本；3 个封面 tile（灯 / 北 / 纸 大字形、角点、STACKVIEW、标题 + 章 · %）。**没有 TXT 导入按钮** |
| 内联 chrome 状态机 | 已实现 Center / Brightness / Quick + 再点回 Center | **简化替代，不是完整三态**：点页面中心开合顶 / 底 chrome；顶栏 back + 书名 / 副标（当前主题 · 字号）；底栏 第 x/y 章 · 全书 % + 上一章 / 进度滑杆（点击跳章）/ 下一章 + 目录（TOC 跳转、当前高亮）/ 亮度（100→85→70% 循环压暗）/ 夜间（纸白↔纯黑）/ 设置（字号 18→20→22 循环）。**无 Brightness / Quick 内联面板、无快捷设置行、无「再点入口回 Center」** |
| 全屏子页与返回 | 已实现 5 个子页 + 分层 BackHandler | **未实现**阅读设置子页 / 排版；Esc 已验证逐层：TOC → chrome → 书架；无「子页 → 父 panel」层 |
| 护眼悬浮窗 | 已实现（SYSTEM_ALERT_WINDOW；默认 1500K / 25% / 5%） | **未实现**；Windows 没有同等的 SYSTEM_ALERT_WINDOW，后续若做需独立方案，不得照抄 Android 权限路径 |
| 点按区 / 键盘 | 中心 34–66%、edge clamp、音量键；已实现 | 左 / 右 thirds 翻页；滚轮 + ←↑ PgUp / →↓ PgDn / Space 翻页；Esc 逐层关闭；Enter 打开继续读；T / N / B / F 快捷键。**无触屏边缘切章、无音量键** |
| 动效 140–180 + reduce motion | 有 140–180ms 过渡；**reduce-motion 未接** | **翻页为瞬切，无翻页动画**；chrome 过渡时长与 reduce-motion 未统一验证 |
| 色板 | 旧暖纸；白色 / 阅读默认主题待静态分析后统一 | 仅 `paint.rs` 本地常量：`PAPER` 是**单个可替换占位值**（非最终，待 iReader-like texture / token 定），`SURFACE` 同步；**共享 core tokens 仍暖、未迁移**；Android / core 另轨迁移。不能写成已换白 / 已对齐 |
| 双内容 | 原型只有 Text 阅读；图源管理有数据 / 单轨；漫画阅读未实现 | 只有 novel 原型；漫画 / Image 轨未实现 |
| 其它缺口 | TXT 导入已做（含大书实测）；持久化未做，进度 / 设置仅内存；自动阅读 / 听书仍无 | **无 TXT 导入、书签、搜索、护眼、阅读设置子页**；书源 / 设置 nav 为 no-op；**进度不持久化，也不回写 continue 卡 / cover tiles**；阅读是 **page-per-chapter**，不是真正的章内分页；字距 / tone 状态仅 session；页面上有键盘提示文字；无持久化 |

**结论：Windows 现在「已构建 + QA 截图」，但仍不是完整对齐。** 最终 `PAPER` / 阅读默认主题 / texture 等静态分析 token 未落盘前，不把 Windows 的占位纸色或 Android 旧暖纸当作 final；两端最终都要按 §1 的最终 token 重算对比度。Windows 的测试记录是临时 QA 证据，不替代提交后的回归。

Windows 刷新截图：[书架](../assets/stackview-windows-library.png) · [阅读](../assets/stackview-windows-reader.png) · [内联 chrome](../assets/stackview-windows-reader-chrome.png)（2026-12-24 21:59 刷新；chrome 截图由脚本点中心呼出后捕获）。

## 11. 验收清单（第五轮）

- [ ] app 壳 + 默认阅读主题已换为**最终静态分析**后的 token；无旧暖纸底；无临时未定值混入；所有白底对已实算并记录。
- [ ] 书架：ContinueCoverCard + 2 列 BookTile + BookCover；每项可点、语义正确；白底下卡片有 1dp 细线 / 分层。
- [ ] chrome：三态 + 再点还原 Center；亮度 / 设置不弹 ModalBottomSheet；四入口不移动；目录 / 搜索 / 更多才是 sheet。
- [ ] 快捷设置四行齐全且只有这些；不造假入口；白 / 浅色主题色点有 ≥3:1 边界与选中勾。
- [ ] 五个 ReaderSubpage 全屏覆盖、背景不透明、拦截点按；返回逐层且父面板不变；下层语义 inert。
- [ ] 护眼：默认 1500K / 25% / 5%；权限允许 / 拒绝 / 返回都正确；ON_STOP 移除 / ON_START 恢复；不改主题；不是绿主题；声明可见。
- [ ] 动效 140–180ms（退出 90–140）；减少动态效果全部 0ms；无版心位移；真实帧时间如有需要另测，不把「结构改了」当性能通过。
- [ ] 点按区优先级与 clamp 正确，360dp / 600dp / 720dp 三档边界实测；首末章 no-op；不误吞音量键 / 不偷按。
- [ ] 无障碍：命中 ≥44/48、可访问名 / 状态 / 读屏播报、200% 字体、色不是唯一线索、主题色点与封面字对比通过；TalkBack / NVDA 仍未实测的要如实列。
- [ ] 双内容：不再称 novel-only；图像源不进小说搜索；两轨独立计数 / 导入 / 启用；书架类型可辨；Windows 状态诚实。

## 11. 静态逆向结论：最终色值与纸页边缘（2026-12-24 22:05）

> 证据：[ireader-background-static-analysis.md](../research/ireader-background-static-analysis.md) · 派生样本 `docs/research/ireader-texture-samples/`。分析的是 8.7.5.2 APK 资源 + 实机截图；截图包名与 APK 不一致这一证据边界仍成立。

### 11.1 结论：默认阅读背景是纯色；‘质感’来自四边阴影/叠页
- `assets/theme_bg2.xml`: `DayBgColor=-592397 → #F6F5F3`、`DayFontColor=#3A3938`、`DayUseBgImg=false`。截图 20×1018 空白块 100% #F6F5F3、σ=0：**默认无纸纹、无 grain、无 tile**。`bg2.png/bgfine.png/paper.jpg` 等是可选/未被默认主题引用，不上包。
- 质感 = 左 31px 内阴影（#A3A2A1 → #F6F5F3，α≈0.337）+ 上/下 17px 淡影（#DFDEDC → #F6F5F3，α≈0.093）+ 右 31px 纸叠页边条纹（最暗 #817E76，α≈0.476；**逐列 31 hex**，不是渐变）。参考分辨率 1080×2340。
- 转角未单独拟合；实现按逐边逐列/行赋值，按 `width/1080` 缩放。

### 11.2 最终 App 壳 token（代码已实现）
| role | colour | 说明 |
|---|---|---|
| `paper` | `#F7F7F7` | app 壳画布/顶部 chrome，iReader 顶部栏实测 100% 同色；不是 #FFFFFF |
| `paper.deep` | `#EFEFEF` | 选中/按压的浅灰层 |
| `card` | `#FCFCFC` | raised surface（iReader `colorPrimary`）|
| `hairline` | `#E5E5E4` | 分隔/卡片边界；白底上 ContinueCard 至少 1dp hairline |
| `selection` | `#F0F0F0` | 选中底 |
| Ink / Muted / Faint / Accent / ActionPrimary / OnAccent / RailText | 沿用原值（#1F211D / #555A52 / #636860 / #D95C36 / #B54725 / #FCFAF5 / #F2EEE4）| 不照搬 iReader 的 #999999/#B5B5B5 低对比文字 |

### 11.3 最终默认阅读「纸白」token
| role | colour |
|---|---|
| `bg` | `#F6F5F3`（iReader 同款，非暖黄）|
| `fg` | `#3A3938`（iReader 同色）|
| `secondary` | `#5D5C58` |
| `tertiary` | `#6D6C67` |
| `line` | `#DDDCD8` |
| `accent` | `#D95C36`（图形/进度，不作正文小字）|
| `accentText` | `#AD4321` |
| `selected` | `#ECEBE7` |

其余 4 主题（暖黄 / 青绿 / 深灰 / 纯黑）沿用前轮值。`护眼模式` 仍是悬浮滤镜，**不是**阅读主题。
旧暖纸 `#F4F0E7 / #1F211D` 默认值废弃；本轮 UI 白 `#F7F7F7` 取代此前的 `#FFFFFF` 猜测。

### 11.4 对比度复算（2026-12-24，WCAG 2.x 相对亮度）
- 纸白：fg/bg **10.58:1**；secondary **6.14:1**；tertiary **4.83:1**；accentText **5.35:1**；accent 图形 **3.48:1**（只作非文本/图形）。
- App 壳：Ink on Paper **15.15:1**；Muted **6.60:1**；Faint **5.33:1**；AccentDark **5.44:1**；OnAccent on ActionPrimary **5.17:1**。
- 文本均 ≥4.5:1；accent 不作正文小字。iReader 的 #999999 在 #F6F5F3 上仅 2.61:1，不采用为 info 文本角色（我们用 6D6C67 4.83:1）。

### 11.5 实现锚点（Android）
- `Theme.kt`: Paper #F7F7F7 / PaperDeep #EFEFEF / Card #FCFCFC / Hairline #E5E5E4 / SelectionBg #F0F0F0。
- `readingTones[0]`: 纸白 = 上表 11.3。
- `ReaderPaperEdges`（Canvas 覆盖层，仅 toneIndex==0）：左 31 列逐列；右 31 列逐列（=CSV right 7..37? 实际取值以代码 `paperRightEdge` 为准：从 #9C9991 到 #C3C2C1）；上/下 17 行逐行（#DFDEDC…#F5F4F2 / 反向）。按 `size.width/1080` 缩放；不修改 HUD/菜单。
- 可选旧纹理（bg2 σ≈2、bgfine 2px 条纹）不用于默认；如后续做，程序化生成无缝噪声（不打包 iReader 资产）。

### 11.6 翻页 / 手势追加（晚于 22:00 的代码，覆盖旧‘5 选’）
- 翻页方式 8 种：仿真翻页（MIT 波浪网格）、左右覆盖、上下滑动、无动效、平移翻页、**淡入淡出、3D 翻转、缩放切换**。旧 5 种不删。
- **跟手**：拖动中以 `dragProgress` 作为所有动画进度（含波浪网格/平移/新 3 种）；松手时进度 ≥18% 才完成并补齐动画，否则回弹到 0。1cm 小划不再直接播完整页。
- **跨章动画**：章界原先立即切章导致‘像没动画’；现向前取下一章首页、向后取上一章末页，走同一动效，动画结束再切换；无动效模式除外。
- 快速设置第四行文案改「翻页方式 ▸」（不是「仿真翻页”）。
---

## 12. 第七轮（2026-12-24 22:20–22:55）：更多背景 19+19、羊皮纸、书边、五选翻页与掌阅式动效

> 范围：**Android 阅读面 / 菜单 / 背景 / 标记**，工作区未提交（截至 22:55）。Windows **仍在第六轮、本轮未动**；真实漫画阅读器仍未完成。README 与截图由 lead 处理，本节只同步设计规范。
> 证据：[ireader-pageturn-static-analysis.md](../research/ireader-pageturn-static-analysis.md) · [ireader-ui-motion-static-analysis.md](../research/ireader-ui-motion-static-analysis.md) · [ireader-app-surface-alignment.md](../research/ireader-app-surface-alignment.md) · [ireader-background-static-analysis.md §9](../research/ireader-background-static-analysis.md)。静态结论来自 APK 8.7.5.2 资源 / dex / native 符号，截图包名与 APK 包名不一致的边界仍成立；不把静态推断写成真机实测。
> 覆盖：§4.2 快捷设置（5 色点 / 更多背景）、§5.2 翻页方式子页、§7 动效（阅读 chrome 的 140–180ms）、§11.6（8 种效果 / 旧 5 选）、以及 §2.4 的 STACKVIEW 字标旧 62% alpha 的说明。**§11 的最终 App 壳 token 与默认纸白 token 继续有效**；本轮只替换快捷预设并增加自选色。

### 12.1 「更多背景」= 两组独立 19 色，不是 14 / 28

- 静态证据：`array/custom_color_font_array` 与 `array/custom_color_bg_array` **各 size=19**（APK 原顺序）。**不是 14 色，也不是旧稿的 28 色**；截图只露出部分行造成 14 的错觉。
- 实现：`ReaderSubpage`「更多背景」内是**两排互相独立的 19-swatch 网格**（字体颜色 19 选 1 / 背景颜色 19 选 1；7 列圆形色点、当前值选中）。不是 19 个成对主题；默认 `纸白 #F6F5F3 / #3A3938` 仍不在这 19+19 数组里。
- **行为**：
  - 选背景 → `customBg=色值`，`tone=0`；若用户尚未选过字色（`customFg=0`），自动从 19 个内置字体色中取与该底**对比度最高**的一色并高亮。
  - 选字色 → 只改 `customFg`；没选背景时继续用纸白底。页面即时预览。
  - 顶部实时显示「字/底对比度 x.x : 1」：`< 3` →「太低，文字难读」；`< 4.5` →「偏低，建议换色」；否则「清晰」。
  - 「恢复纸白」→ `tone=0, customBg=0, customFg=0`。
  - 快捷设置的 5 个预设色点、夜间按钮都会**清空自选字/底色**；自选状态下 5 个预设色点不再显示选中。
  - 自选态 `tone.name = 自选`；secondary / tertiary / line / selected 由字色按 alpha 派生，强调色按底明暗切到橙 / 亮橙（实现近似，不改 19 色来源）。
- **未做**：上传背景图、任意取色器；自选字/底色不写盘（沿用原型内存）。不要把 `⊕ 上传背景图` 当作已实现入口。
- 旧的「快捷 5 主题就是全部」说明由本节覆盖：现在快捷 5 只是预设，更多背景里的 19+19 是另一层独立自选。

### 12.2 快捷设置：五个预设替换，羊皮纸是纹理不是平色

| 顺序 | 预设 | 说明 |
|---|---|---|
| 1 | 纸白 `#F6F5F3` | 默认；纯色平底（无 grain）；边缘质感仍由 §11 的纸页边提供 |
| 2 | **羊皮纸** | **textured**；用户截图（paper.jpg 类）均值≈232.5 / 216.2 / 182.5，σ≈4.5–5.0。**不是平色**；不可用单一 mean 色值替代 |
| 3 | 米灰 `#E6DED5` | theme_bg1 证据 |
| 4 | 护眼绿 `#CCDBBF` | theme_bg_huyan；**它只是主题，不是护眼模式**（护眼仍是悬浮滤镜） |
| 5 | 夜墨 `#393435` | theme_bg3；深色阅读预设 |

- **旧 暖黄 / 青绿 / 深灰 / 纯黑 四个快捷预设已移除**（旧稿与旧截图不再作 UI 依据）。**纯黑仍可到达**：在「更多背景 → 背景颜色」选 `#000000`。
- **夜间按钮**现在在 **纸白 ↔ 夜墨** 间切换（不是纯黑）；它也会清自选。护眼开关继续只控悬滤镜，不改主题。
- **羊皮纸实现**：我们**自己生成** 1080×2340 aged-paper grain：`res/drawable-nodpi/reader_paper_grain.jpg`，实测均值≈231.7 / 215.7 / 182.1、σ≈4.8 / 4.5 / 4.8；**没有打包 iReader 的 paper.jpg / 任何 iReader 图片**。纹理同时画在 `PageContent` 与仿真翻页的离屏 bitmap 上（翻页中不丢纹理）。
- 修正旧总则：**「默认主题是纯色、无纹理」只成立于默认纸白**；羊皮纸预设本身带纹理。不要把“纯色无 grain”推广到全部预设。

### 12.3 书边效果：默认开、可关、chrome 收起时全幅贴边

- `BookStyle.showPageEdges: Boolean = true`；UI 在「更多设置 → **书边效果**：关闭 / 开启」分段控件，**不是常驻不可关**。
- `ReaderPaperEdges` 不再仅按纸白常量绘制：把实测 RGB 换算成相对纸白的压暗 α，再以黑色 alpha 叠加到当前底；浅色 / 自选浅底得到近似比例边缘，深色底更弱 / 几不可见。自选色与边缘不冲突。
- **全幅**：chrome 收起时，edge Canvas 向上延伸顶部 safeDrawing inset、向下延伸底部 inset（`extendTop/extendBottom`）→ 顶部淡影从物理 y=0 开始、底部到屏幕最后一行。chrome 展开时延伸=0（上下栏盖住边缘，不会在菜单上方悬一条阴影）；打开子页时也不绘制边缘。
- 验证锚点（MuMu 1080×1920，Android 15，480dpi）：默认纸白 + 开 + chrome 收起：y=0 中央 `#DFDEDC`，y=3≈`#E3E2E0` … y=15≈`#F4F3F1`，y=18=`#F6F5F3`；关掉：y=0 / x=0 回到 `#F6F5F3`；系统状态栏开启时 y=0 仍 `#DFDEDC`（状态图标叠在上面）。
- 视觉口径：这是逐列几何阴影 / 叠页边，不是随机颗粒；羊皮纸的 grain 是另一层（§12.2）。

### 12.4 翻页方式：主列表回到掌阅五选；选择器改底部 overlay

- 主 `pageModes` 列表**只有 iReader 的 5 个、按顺序**：**仿真翻页 / 左右覆盖 / 上下滑动 / 无动效 / 平移翻页**。上轮新增的 **淡入淡出 / 3D 翻转 / 缩放切换已隐藏、不可达**（代码不在列表里），**不是 iReader 选项**；旧 8 种的说法作废。
- 「选择翻页方式」**不再是全屏 `ReaderSubpage`**，改为底部 overlay `PageModeSheet`（25% scrim，可点空白 / 向下图标关闭；返回仍走 `anySubpage` 关闭；父 chrome 状态保留）：48dp 头、居中标题「选择翻页方式」（16sp）、左侧 ChevronDown 关闭 44dp 命中、1dp 分隔；下面是**横向滚动**的 69dp 宽卡片，每张 66×88dp **自绘 Compose 缩略图**（非 iReader PNG 素材），图下 12sp 标签。**选中 alpha=1.0，其他 0.4；不加额外选中边框 / 勾**（selected 语义仍要可读）；360dp 宽时第 5 张在右缘被裁出、可横滑。不引入 Ripple / 缩放 / 弹簧 / 触感。
- **iReader 静态事实（8.7.5.2）**：五个模式全部是 **native `libUiControl.so` 的 PageTurnView JNI**（Java 层只是壳 / 配置 / 事件转发），五个模式各对应不同 native 对象；没有从 APK 找到可由 App 层调用的**可靠时长、缓动曲线、拖动阈值、阴影 / 网格参数**。
- **我们的数值 / 实现是我们自己的，不能写成 iReader 值**：仿真 420ms（MIT `PageCurlWaveRenderer`，非 iReader 几何），其它模式 280ms；拖动松手 ≥18% 完成、否则回弹；跟手与跨章动画沿用 §11.6。
- **已知差距**：iReader 的「上下滑动」会切 `readMode`，**可能**是纵向连续滚动阅读（中置信度）；我们的「上下滑动」仍是纵向整页平移翻页，不是连续滚动。仿真几何也不是 iReader 的。对外只说“五选名字 / 顺序对齐”，不要说“五感完全同款”。

### 12.5 动效：阅读 chrome 200ms、面板切换 300ms（覆盖 §7 的 140–180ms）

| 对象 | 新规则 | 证据 / 说明 |
|---|---|---|
| 顶部 chrome | **200ms** 从上方滑入 + fade，decelerate；退出 200ms 反向 | iReader `slide_in_top` / `slide_out_top`：`config_shortAnimTime` = 200ms、decelerate |
| 底部 chrome | **整块 200ms** 从下方 100% 自身高度滑入 + fade，accelerate-decelerate（实现用 FastOutSlowIn 近似）；退出同步 200ms | iReader `WindowBase` `options_panel_enter/exit`；不是逐按钮 stagger |
| 底部四入口内部换 Center/Brightness/Quick | **300ms** 内容高度 + alpha 一起变：`fadeIn(initialAlpha=0.3)` / `fadeOut` + `animateContentSize(tween(300))` | iReader 用两个 ValueAnimator 做高度 + alpha（alpha 从 0.3 起步）；Compose 是**近似**，高度动画不会逐像素一致；不是 140ms 纯交叉淡切 |
| 顶栏形态 | **48dp、icon-only**：仅 back + more；标题 / 作者 / 字号副标在菜单态移除 | iReader `read_menu_head` 48dp、运行时标题 GONE |
| 底部四入口 | 位置与结构不变：内容容器在上、四入口行固定在下；不随内容高度移动 | iReader `pop_adjust_bottom` 固定上下分区 |

- **范围**：被取代的是阅读 chrome / 内联 panel 的 140–180ms 旧规范。底部三 tab 的 140ms 淡切本轮未在改动事实中重定，仍按旧规范；页面翻页 420/280 / 0ms 独立，不套 chrome token。非阅读 app 壳层仍待下一轮。
- 动效仍须**减少动态效果 → 0ms**，不得延迟输入、不得移动正文 / 版心 / 四入口坐标、不得加 bounce / overshoot / stagger。

### 12.6 图标与标记：ReaderGlyphs、最终「破格 OFF-GRID」（原草稿出格已归档）

- 新增原创线稿图标族 `ReaderGlyphs.kt`（Compose 绘制）：`Menu / Sun / Moon / Gear / ChevronDown`。用于底栏四入口与翻页方式关闭箭头，替换旧 emoji / 文字字形（`☰ ☀ ☾ ⚙`、亮度 `☀/☼`）。**自己画的，不是 iReader 资产 / 字形**，符合 24dp 网格的线稿语言。
- **2026-12-24 23:50 用户已选定 Logo：A「破格 OFF-GRID」（旧 D）。** 用户质疑旧「偏转 DEFLECT」后曾短暂用 C「出格 OUT OF FRAME」草稿；现已改回 A：`StackViewMark`（`DeflectMark.kt`）画旧 D geometry（`mark-d` from `d-off-grid.svg`），Android launcher foreground 用深色变体，Windows `draw_brand_mark` 也切到 A 并重拍截图。**C 及其他候选（B/D/E/F）归档，不是当前标记**。未复制 iReader logo / 商标。README / 品牌文档由 lead 更新，本同步不改。

### 12.7 下一轮（未做，不得宣称完成）：app 壳层整体对齐

> 来自 [ireader-app-surface-alignment.md](../research/ireader-app-surface-alignment.md)（P0）；**本轮只改 Android 阅读面 / 菜单 / 背景 / 标记，以下均未实现**。

- **设置 tab 是构建日志** → 应改为「我的」：30sp 本地身份头、16sp 标题 / 12.5sp 摘要的分组平铺行（52 / 66 / 76dp、发丝线、分组留白）；“已接上 / 还没做”长段落移到「关于 → 构建状态」；不放假登录 / VIP。
- **书源是研究卡**（22 / 848 大数字、两个大卡、两处导入 CTA）→ 真实管理列表：`小说源 | 漫画源` 真实分段；两行行（16sp 标题 + 12.5sp 摘要 + 状态 / chevron）；不造未实现的启用 / 联网开关；单一导入入口。
- **书架首屏壳层过重**：品牌行 + 英文眉题 + 30sp 标题 + 口号 + 状态胶囊 + 20dp 卡堆叠；副标还写着过时的「长篇小说阅读器」。下一轮保留一个头部、ContinueCard 是唯一 20dp hero、移除英文眉题 / 口号 / 重复导入、导入动作 ≥44dp。
- **底栏 / 图标不是 iReader 语法**：当前整格灰胶囊 + 22dp 单色线稿；目标 24dp、未选中线稿 / 选中实心（需新绘 3 个实心态）、去掉整格底、第三 tab 改名「我的」、`navigationBarsPadding`、整格 ≥48dp；壳层文字字形（签 / 搜 / ⋮ / ⌕ / › / ＋）换自绘图标。
- **空书架会 crash**（`books.first()`）；需空态与加载 / 失败分离、两条真实动作；一级搜索入口（书架头）也仍是 P1 缺口。
- **Windows 仍在第六轮**（白底书架、继续读、分页、chrome、目录 / 亮度 / 夜间 / 字号 / 键鼠、分层 Esc）——本轮未动，仍无 TXT / 书签 / 搜索 / 护眼 / 子页动画 / 持久化 / 真正章内分页；**产品仍是漫画 + 小说双内容**，但真实漫画阅读器 / 图源加载依旧未完成。

### 12.8 验收追加

- [ ] 更多背景两排各 19（不是 14 / 28），独立选字 / 选底；选底且未选字时自动最高对比字色；对比读数与 3 / 4.5 阈值一致；恢复纸白；预设 / 夜间清自选；上传图 / 取色器明确未做。
- [ ] 快捷 5 预设名称 / 顺序 / 底色正确；羊皮纸有自生成纹理且入正文 + 仿真离屏；默认纸白仍纯色；旧 4 预设不再出现在快捷；纯黑经 `#000000` 可达；夜间=纸白↔夜墨。
- [ ] 书边开关可关；chrome 收起时 y=0 / 最后一行到底；展开无外伸；深色底更弱；MuMu 证据保留。
- [ ] 主翻页列表只有五选；旧 3 种不可达；PageModeSheet 为底部 overlay（48dp / 69dp 卡片 / 66×88 自绘 / 0.4 vs 1.0 / 无额外边框 / 360dp 第 5 张裁出可滑）。
- [ ] chrome 200ms、内部 300ms + 高度近似；顶栏 48dp icon-only；reduce-motion 0ms。
- [ ] ReaderGlyphs 为原创线稿；Logo 已定 A「破格 OFF-GRID」，`StackViewMark` 旧 D geometry 已接 header / launcher（Android 深色变体；Windows 已切 A）；C 及其他候选归档；未复制 iReader 资产。
- [ ] 下一轮 P0 清单登记在案且**没有**在本轮被写成已完成；Windows 仍写第六轮；README / 截图由 lead 收口。
---

## 13. 第八轮（2026-12-24 23:20–23:55）：mode 0 圆柱卷页重构、运行时逐帧与 Logo 选项板

> 范围：Android 仿真翻页（mode 0）及其静态 / 运行时研究 + Logo 选项；工作区未提交。**其他 4 个翻页模式不变，额外 3 种仍隐藏**；**Windows 仍第六轮、本轮未动**；**app 壳层 P0 仍下一轮、未做**；README / 截图由 lead 收口。
> 证据：[ireader-pageturn-native-deep.md](../research/ireader-pageturn-native-deep.md)（mode 1 native 深层逆向）· [ireader-pageturn-runtime-frames.md](../research/ireader-pageturn-runtime-frames.md)（MuMu 60fps iReader 实测）· [stackview-logo-options.md](../brand/stackview-logo-options.md) + [选项板图](../assets/stackview-logo-options.png)。
> 覆盖：§10.3 / §11.6 / §12.4 的「仿真 = MIT PageCurlWave / GoogleCurl 波浪网格」描述作废；旧 `PageCurlWave.kt` 不再接 mode 0、仅保留历史与 MIT 许可。新实现是 **iReader-style cylindrical curl built from recovered native formulas + runtime measurements**，**不是 complete port、不是 pixel-identical**。

### 13.1 代码落地：`PageCurlCylinderRenderer` 接管 mode 0

- 新文件 `apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PageCurlCylinder.kt`（`PageCurlCylinderRenderer`）；`PagedChapterReader` 的 mode 0 调用它。`PageCurlWave.kt`（MIT GoogleCurl 形状 / 原 64×48 正弦波）**不再被 mode 0 调用**，文件与许可保留为历史。
- **A. 主要水平的向前拖动**（`|totalY| < 0.30|totalX|`，仅 forward）→ 按 iReader 运行时测得的**竖直折线模型**：`fold = touchX − 56px`；折线左侧旧页**完全不变形**；24px 渐变折痕；opaque strip + **30% alpha、1:1 水平翻转的旧页 ghost**（宽度来自实测 plateau 表）；258px 实测阴影槽（stops `0 / .44 / .58 / 1`、峰值 alpha .36）；**新页从阴影起点才可见**。plateau / shadow 宽度按水平拖动比例查运行时 §3.3 表插值。
- **B. 斜向 / 角落拖动与点击** → clean-room **圆柱网格**：forward 锚点在右（backward 在左），top / bottom 由拖动起始 Y 选；合成触控路径由 progress 驱动（`dx = 1.05W·p`, `dy = 0.70H·p`）；`D=|touch−anchor|`，`R = clamp(D/π, W/10, W/5)`，卷心 `A = anchor + ((D+πR)/(2D))·(touch−anchor)`，折线端点 `P1/P2`；逐顶点 `t → d' = R·sin(t/R)`（`t≤πR`）否则 `πR − t`，`drawBitmapMesh`；底图翻过去显示镜像 backface；旋转线性渐变带 **±1.5R**（不是 blur）。
- **C. 方向边界**：只有 forward 水平拖动使用竖直折线实测模型；**backward 水平走圆柱路径**（iReader 的 prev 方向没有运行时测量）。主列表仍是 5 个模式（仿真 / 左右覆盖 / 上下滑动 / 无动效 / 平移）；上轮额外 3 种仍隐藏。

### 13.2 iReader 证据：native 公式 + 60fps 实测

- **native（静态）**：mode 1 的 vtable **0x4963d8**；不是贝塞尔弧线 + blur，而是 **`Canvas.drawBitmapMesh` 圆柱卷页**：顶点变形 **0x10cbd4**；`R = clamp(D/π, W/10, W/5)` + 卷心 / 折线端点；子分网格（round(W/mx)+2 等，两格出血边）；两次 drawBitmapMesh（front + back bitmap）；阴影是沿折线旋转的线性渐变，折线法向延伸 **±1.5R**，两套 paint；**没有 GL / 纹理 / 顶点颜色 / blur**。未找到 Java 侧 duration / shadow 调用者，native tick 循环也未定位。
- **运行时（MuMu 60fps，1080×1920）**：水平拖 350ms swipe → 折线是**严格竖直直线**（斜率 0，最大残差 ≤1px）；`x_fold ≈ x_touch − 56px`（约 70ms 后稳定 ±3px）；旧页前脸逐像素不变。五层：旧页前脸 → **24px 折痕**（暗 46–54%）→ **背面平台**（旧页 **1:1 水平镜像**、墨约 30% alpha，宽度 **0→242px** 随进度）→ **258px 不对称阴影槽**（最低约 37% 暗，谷底在 58% 处，叠在新页上）→ 新页。拖动跟手；**松手会先把折线重置到约 264px，再用约 133ms 扫完；收尾段没有背面平台、折痕更浅（Lmin≈208）**。斜向 / 右上 / 右下是**弯曲狗耳**（折线轮廓实测，进度中角度变化）。
- 以上是 iReader 8.7.5.2 runtime；与我们自己的手势时长 / 阈值 / 收尾不同，不能混写成最终实现参数。

### 13.3 我们在 MuMu 1080×1920 的本轮验证

- 水平 1600ms 拖动 `(1000,1200) → (100,1200)` 的中帧：折线约 x=500；折痕 500–523（24px）；平台到 x≈585（约 62px）；阴影 586–772（约 186px）；阴影最低 L≈163、背景 L≈246；**旧页左侧不变**。
- 斜向右上拖动 `(1040,260) → (400,900)`、3000ms，抓 p≈0.5：出现**弯曲狗耳 + 翻起 backface 文字 + 折痕阴影**。p≈0.3 时只看到阴影，因为**还没有顶点越过 πR**——**p 控制几何阶段**，不要用「p=0.3 没有折痕」判失败；p≈0.5 才有 backface。
- 这是我们的 app 实测（focus checked），不是对 iReader 的像素比对；水平测试手势时长不同，不能把坐标 / L 值当作 iReader 原始测量。

### 13.4 诚实差距 / 未知（不能写成 fully aligned）

- iReader 的**动画时钟 / 时长 / 缓动 / 松手阈值**仍未恢复；我们的 **420ms / 280ms、≥18%** 是自己的；静态也没有找到 native tick loop。**→ 第九轮实测见 §13.7（tap 250ms / release 133ms 线性 / 阈值取消 / 几何未闭环）**。
- **zone → anchor 完整表**未解；我们的 `anchorTop` 取拖动起始 Y 是近似，不是 iReader 原查表。
- 斜向 / 角落的**触摸路径是合成 progress 驱动**，不是跟真实手指位置；iReader 狗耳曲线也未被我们参数化拟合，只做了 clean-room cylinder 近似。
- **松手行为不同**：iReader 实测会 fold 重置、去掉 plateau（133ms 收尾）；我们仍从当前 progress 继续动画；backward 方向也无 runtime 证据（用 cylinder 路径）。
- 阴影**颜色 / alpha 未恢复**；我们用的是调过的中性近似（水平槽 stops 已在 §13.1）。**不能主张 exact pixel equality / complete port**。
- 其他 4 模式未做新验证；上轮「上下滑动」语义差距（iReader 可能连续纵向滚动）仍在。

### 13.5 Logo：用户已选定 A「破格 OFF-GRID」；C 及其他候选归档（2026-12-24 23:50）

- **2026-12-24 23:50 用户已选定：A「破格 OFF-GRID」**（旧 D）。**App 已用 A**：Android `StackViewMark`（`DeflectMark.kt`）画旧 D geometry（`mark-d` from `d-off-grid.svg`）；Android launcher foreground 用深色变体；Windows `draw_brand_mark` 已切 A、截图已重拍。
- 选项板留档：[stackview-logo-options.md](../brand/stackview-logo-options.md) · [stackview-logo-options.png](../assets/stackview-logo-options.png)（A–F 同规则对比）。**C「出格 OUT OF FRAME」及其他候选（B/D/E/F）归档，不是当前标记 / 不是 final**。上一轮的 `StackViewMark` 草稿即候选 C，已作废。README / 品牌文档由 lead 更新。

### 13.6 未做 / 验收追加

- 范围提醒：本轮只动 mode 0 的渲染与相关验证；**Windows 仍第六轮**；**app 壳层 P0（我的 / 书源 / 书架头 / 底栏 / 空书架 crash）仍下一轮**；README / 截图由 lead 收口。
- [ ] mode 0 已接 `PageCurlCylinderRenderer`；`PageCurlWave.kt` 不再走 UI 路径（仅历史 + MIT 许可），旧「MIT wave」说法已标为历史。
- [ ] forward 水平：旧页左侧不变、24px 折痕、30% 镜像 ghost、258px 阴影（stops `0/.44/.58/1`，peak .36）、新页从阴影起点可见；plateau / shadow 用运行时表。
- [ ] diagonal / corner / tap 走 cylinder mesh：R 公式、A、P1/P2、`R·sin(t/R)` / `πR−t`、`drawBitmapMesh`、±1.5R 旋转渐变；p≈0.5 有 backface，p≈0.3 仅阴影可解释。
- [ ] 不写成「complete port / identical」：420 / 280ms、18%、anchorTop、合成斜向路径、松手继续 progress、backward 路径、阴影颜色都是我们自己的或未验证。
- [ ] 其他 4 模式不变；额外 3 种仍不可达；Logo 已定 A「破格 OFF-GRID」、App 已用 A，C 及其他候选归档。
### 13.7 第九轮补记（2026-12-24 晚）：tap 250ms、release 线性 133ms、阈值取消、zone→anchor 仍未闭环

> 证据：[ireader-pageturn-native-deep2.md](../research/ireader-pageturn-native-deep2.md) · [ireader-pageturn-runtime-frames2.md](../research/ireader-pageturn-runtime-frames2.md)。**覆盖 §13.4 的「时长 / 缓动 / 松手阈值未知；420 / 280ms、≥18% 是我们自己的」**：以下第九轮已实测并进入 mode 0 代码。其他 4 模式不变。

- **Tap turn = 250ms**：右区 tap 实测总 249.5ms（显著稳定 232.9ms）；两段式 x：0–83ms 加速 987→225，83–100ms 复位 225→280，100–150ms 280→0 近线性 R²=.968，之后阴影淡出至 233ms。取 **250ms token**；`requestTurn` mode 0 420→**250ms**（LinearEasing）。
- **Release / finish = 133ms tail**：turn1 松手 x 264→0 用 **66.7ms 近纯线性 R²=.992**；再约 **50ms** 阴影淡出 → **133ms**。不是 cubic。代码 finish 260→**133ms** + `LinearEasing`。
- **阈值取消**：400ms 横拖从 1000 到 end_x 50..950 **全部 COMPLETE**（D=50..950，共 12 点）→ 正常速度没有固定距离阈值。唯一 CANCEL 是 50ms 极快合成（D≤200 cancel，D=200 用 80ms 则 complete）→ 是时间 / 采样，不是产品阈值。代码 mode 0 **complete 恒 true**（`style.pageMode == 0 || dragProgress >= .18f`）→ **不再用 0.18**；其他模式不变。
- **zone→anchor 全表已解，但几何未闭环**：T20 `[0,5,2,0,5,2]`、T40 `[3,5,5,3,5,5]`、T60 `[3,4,5,3,4,5]`、T80 `[3,4,5,0,1,2]`（= (state+3)%6）；idx33 在 e2d94 真时 2×2 区 / 假时 3×2 区；anchor 0→(left,top)、1,2→(left,centerY)、3→(centerX,top)、4,5→(centerX,centerY)。**但把这套表代进 P1/P2 得到过 touch 的斜线，runtime 是 x=touch−56 竖线 → 公式 / anchor 语义仍未闭合，不能声称 geometry validated。**
- **阴影**：静态 alpha 数组 `[0,0,0.33,0.66]` + 50 → s8=1 时 `[0,0,21,42,50]/255`；颜色 = **主题背景 RGB（不是黑）**；s8 未知 → 用 runtime band profile stops。代码已改用 theme bg RGB + alpha stops。
- **代码 / 仍未知**：mode 0 requestTurn 250ms、finish 133ms LinearEasing、complete 恒 true、shadow 用 theme bg RGB；s8 仍未知，zone→anchor 的几何语义仍未闭环，其余近似（anchorTop、斜向合成 path、backward、松手继续 progress 等）照旧。
