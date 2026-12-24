# 漫栈 MangaStack · 组件规范（M1 实现基线）

> **2026-12-25 凌晨 第十一轮：全部移植 PTQFlipper** — 5 个 MIT 源文件整库入库；`PagedChapterReader` mode0 走 `PtqMode0Reader`（PTQBookPageView state/config/contents/onTurnPageRequest/tapBehavior/dragBehavior）。第十轮 clean-room 贝塞尔为历史。

> **2026-12-25 凌晨 第十轮：改用贝塞尔** — 用户指示 mode0 从 iReader 圆柱改成 clean-room `PageCurlBezierRenderer`（`PageCurlBezier.kt`）；第 8–9 轮的 cylinders/实测数字为历史，见 README 第十轮与 [开源核对](../research/pageturn-open-source-review.md)。

> **2026-12-24 晚·第九轮补记（Android 工作区）**：mode 0 时长 / 阈值已实测并进入代码——**tap 250ms**（249.5ms 总 / 232.9ms 稳）、**release 133ms LinearEasing**（264→0 66.7ms 线性 R²=.992 + 50ms 阴影淡出）、**取消 18% 阈值**（mode 0 所有 drag 都 complete）、阴影用 theme bg RGB。此前 §13.4 / §15.5 的「时长 / 阈值未知、420ms、≥18%」说法按 **§13.7 / §15.8** 更正；zone→anchor 表已解但几何未闭环，不得称 validated。见 [round5-design-sync.md](round5-design-sync.md) §13.7 / [immersive-reading.md](immersive-reading.md) §15.8。

> **2026-12-24 23:55 第八轮（Android 工作区，未提交）**：mode 0 仿真翻页已从 MIT `PageCurlWaveRenderer` 换为 `PageCurlCylinderRenderer`（`PageCurlCylinder.kt`；iReader native 恢复公式 + MuMu 60fps 实测构建的 iReader-style cylindrical curl，**不是 complete port / 不是 pixel-identical**）；其他 4 个模式不变，额外 3 种仍隐藏。**2026-12-24 23:50 用户选定 Logo：A「破格 OFF-GRID」**（旧 D）；App 已用 A，C「出格」及其他候选归档。见 [Logo 选项板](../brand/stackview-logo-options.md)。**Windows 仍第六轮；app 壳层 P0 仍下一轮。** 详见 [round5-design-sync.md](round5-design-sync.md) §13 与 [immersive-reading.md](immersive-reading.md) §15。

> **2026-12-24 22:55 第七轮（Android 工作区，未提交）**：阅读菜单 / 背景 / 翻页更新，以下旧说法作废——更多背景 5 主题 / 28 色、快捷 5 预设（暖黄 / 青绿 / 深灰 / 纯黑）、夜间 = 纯黑、翻页 8 种、翻页方式全屏子页、阅读 chrome 140–180ms。现为：更多背景 = 字体 19 + 背景 19 两组独立色盘（自动最高对比字色 / 实时对比读数 / 恢复纸白）；快捷 5 预设 = 纸白 / 羊皮纸（纹理）/ 米灰 / 护眼绿 / 夜墨（纯黑仍可经 `#000000` 到达；夜间 = 纸白 ↔ 夜墨）；主翻页列表回到掌阅五选、选择器改底部 `PageModeSheet`；chrome 200ms / 内部换面板 300ms；书边效果可关、chrome 收起时全幅贴边；新增 `ReaderGlyphs` 与草稿 `StackViewMark`「出格 OUT OF FRAME」。**app 壳层对齐（设置→我的、书源管理、书架头、底栏、空书架 crash）是下一轮、未做；Windows 仍第六轮。** 详见 [round5-design-sync.md](round5-design-sync.md) §12 与 [immersive-reading.md](immersive-reading.md) §14。

> **2026-12-24 22:05 修改：** 最终色值与纸页边缘已定（纸白 #F6F5F3 / #3A3938；UI #F7F7F7 / #FCFCFC / #E5E5E4）；见 [round5-design-sync.md](round5-design-sync.md) §11 与 [静态逆向报告](../research/ireader-background-static-analysis.md)。本文件早前“色值待静态分析”的附录以该节为准；翻页为 8 种 + 跟手 + 跨章动画。

> ⚠️ **部分保留（2026-12-24）。** 通用按钮、输入、状态卡、Toast、无障碍规则仍可参考；漫画阅读页 / 图片预读等组件已过时。小说阅读与排版以 [小说排版规范](novel-typography.md) 为准。
>
> **第五轮（2026-12-24 晚）**：书架恢复 M1 封面网格；亮度 / 快捷设置改为内联 chrome；其他阅读设置进全屏子页；护眼为 SYSTEM_ALERT_WINDOW 悬浮滤镜。见文末 **§10** 与 [第五轮设计同步](round5-design-sync.md)。产品是**漫画 + 小说双内容**，漫画轨重新在范围内；旧的「漫画组件已过时」不再成立。

> 版本：v1.0 · 2026-12-24 · 状态：M1 实现依据（评审稿）
> 负责人：design-system-architect（task-6）
> 数值与颜色一律引用 [设计系统](design-system.md)；本文只规定组件结构、尺寸、行为、状态、平台映射与验收。图标引用图标系统，屏幕流程引用功能规范。
> 适用：Windows（Win32 / Direct2D / DirectWrite）与 Android（Kotlin / Jetpack Compose）。

## 0. 使用约定

- **组件只使用 design-system 的语义 token**：不硬编码 hex、字号、时长、间距。本文出现的 `color.*` / `type.*` / `space.*` / `motion.*` 均指设计系统中的 token。
- **共享名，不共享实现**：如 `Button` 在 Windows 是自绘 Win32 按钮 + UIA Button，在 Android 是 Compose 组件；两者必须产生相同的可访问结果与状态。
- **每个交互组件都要通过四种输入**：鼠标 / 键盘 / 触控 / 读屏；Windows 的 hover、右键、Tooltip 不得成为唯一入口；Android 的长按不得成为唯一入口。
- **先内容、后动效**：状态即时变化（≤100ms），动效只解释变化；任何动画都不阻塞输入。
- **M1 只做这里列出的组件与状态**；未列出的新组件必须先用本规范的分层归类并补 a11y / 深色 / 高对比度 / 减少动效检查。

## 1. 组件分层与清单

| 层 | 职责 | 组件 |
|---|---|---|
| **L0 Foundations** | 不可再分的视觉/语义原语 | `Icon`（图标系统）、`Surface`、`FocusRing`、`StateLayer`、`Divider`、`Scrollbar`、`CoverArt`、`Skeleton`、`ProgressBar`、`Tooltip` |
| **L1 Atoms** | 一个交互或一个信息单元 | `Button`、`IconButton`、`TextField`、`SearchField`、`Chip`、`Tag`、`SegmentedControl`、`Switch`、`Checkbox`、`Slider`、`KeyHint` |
| **L2 Composites** | 业务组合件 | `Card`、`Cover`、`BookshelfCard`、`SearchResultCard`、`ContinueReadingStrip`、`ChapterRow`、`SourceStatusRow`、`SectionHeader`、`StateCard`、`FailureStrip`、`InlineNotice`、`OfflineBanner`、`Toast`、`Popover` / `Peek`、`ContextMenu`、`Dialog`、`Sheet`、`ReaderChrome`、`PageJump`、`PageErrorBlock`、`ChapterEndCard`、`CacheRow` |
| **L3 Templates** | 由 L1/L2 组合的页面模板（流程和布局见功能规范） | `LibraryScreen`、`SearchScreen`、`DetailScreen`、`ReaderScreen`、`CacheScreen`、`SettingsScreen` |

本文按“基础 → 内容 → 状态 → 反馈/浮层 → 阅读器”展开；L3 只给组合约束，不重复功能流程。

## 2. 通用规则（所有组件适用）

### 2.1 尺寸与命中目标

| 组件类 | Windows | Android | 备注 |
|---|---|---|---|
| 主/次按钮 | 36 高（CTA 44），水平 padding 16（CTA 20/24） | 48 高（CTA 52），水平 padding 20/24 | 胶囊 `radius.full`；`type.label` 13/20 600 |
| 图标按钮 | 可视 32 / 命中 32（触屏 44） | 可视 44 / 命中 48 | 图标 20；不得小于 24 命中（WCAG 下限）；工具条可 32 |
| 输入框 / 搜索框 | 36 高（搜索 44），padding 12/16 | 48 高，padding 14/16 | 圆角 `radius.md`（搜索可用 `radius.full`） |
| 列表行 | ≥48 高 | ≥56 高 | 整行可点；尾部图标命中独立 |
| Chip / Tag | 32 高（Chip），20 高（Tag） | 可视 36，命中 44（Chip）；Tag 20 | Chip 可点必须带勾选/边框变化，不只靠颜色 |
| 阅读器控件按钮 | 44 命中 | 48 命中 | 图标 24，仅阅读器控件内 |
| 卡片 | padding 16/20/24，圆角 16 | 同左 | 内容卡片无阴影 |

- 相邻可点目标之间 ≥8 DIP/dp；图标按钮四周至少保留 8 的不可点间隙。
- 命中区可大于视觉按钮，但**不得与邻居重叠**；不可用透明元素挡住内容。
- 所有按钮高度固定、文字可换行时容器自动增高（200% fontScale 不允许裁切）。

### 2.2 交互状态语法

| 状态 | 表现 | token | 备注 |
|---|---|---|---|
| Rest | 静息底色/文字 | 见各组件 | 无阴影 |
| Hover | 中性底叠 `bg.hover`；主按钮换 `action.primary.bg.hover` | Windows 指针 only | 不得只在 hover 才出现关键操作；Android 不出现 hover |
| Pressed | 叠 `bg.pressed`；主按钮换 `…pressed`；100ms | `motion.duration.press` | 按下立刻反馈；不缩放、不弹跳 |
| Focus-visible | 2 DIP `color.focus.ring` 实线 + 2 DIP 间隔；深色表面用 `focus.ring.on-dark` | `focus.width` / `focus.offset` | 键盘/读屏焦点才显示；指针点击不显示；绝不移除；被裁剪时改内描边 |
| Selected / toggled | 底色 `bg.selected` + 3 DIP 朱条 / 600 字重 / 可选勾选图标 | 见 `Chip`、`ChapterRow` | 颜色之外必须还有形状或字重 |
| Disabled | 整体 `opacity.disabled=0.40`，不可聚焦，读屏标记 disabled；提供原因（helper / Tooltip） | HC 下不用透明度：2px 虚线边 + `text.disabled` | 禁用控件不得承载唯一关键信息 |
| Loading | 标签后/前 16 图标 spinner，保留按钮宽度，防抖 100ms；`busy` + 可访问名称「…中」 | `ProgressRing` / `SourceStatusRow` | 乐观操作（入栈）不用 loading |
| Error | 边框 2 DIP `status.danger.solid` + 图标 + `type.body-sm` 文本 | `status.danger.*` | 不只变红；错误文案回答 3 件事 |

- Hover 120ms、press 100ms、状态切换即时；禁用状态立即生效。
- `opacity.disabled = 0.40`（Light/Dark）；HC 改为 1.0 + 虚线边。
- 焦点环几何：外扩 2 DIP 画 2 DIP 线；圆角跟随组件圆角 + 2 DIP；不遮盖相邻文字；列表/网格用 roving tabindex（一个 Tab 停靠点，方向键移动）。

### 2.3 键盘、指针、触控与读屏基线

- **Windows 键盘**：Tab / Shift+Tab 走控件；Enter / Space 激活；列表/网格 ↑↓←→ 移动（roving tabindex）；Esc 关浮层/清空/退出；F6 切区；Ctrl+K 或 `/` 搜索；F 对当前封面卡入栈；G 页带；Ctrl+←/→ 切章；`?` 快捷键表。单字母快捷键只在焦点位于非文本控件时生效，输入框内一律让位给 IME。
- **Android**：系统返回优先关键盘 → 弹层 → 返回上一级；长按 500ms 打开上下文 Sheet；不支持 hover / 右键；所有操作可点按完成；TalkBack 使用 `contentDescription`、`stateDescription`、`Role`、`heading()`；合并卡片文字但保留内部按钮独立语义。
- **读屏不双读**：`Icon` 若配可见文字则标 decorative；封面 alt = 书名 + 封面；装饰图形隐藏；`KeyHint` 不读入正文。
- **动效**：状态即时；所有过渡按 [设计系统 §6](design-system.md#6-动效)；`减少动态效果` 下全部瞬时；`role=status` polite 播报成功/撤销，错误用 assertive 且不重复轰炸。

## 3. 基础组件

### 3.1 `Button`（按钮）

**变体**：`primary`（每屏最多 1 个实心主按钮）、`secondary`（1px `action.secondary.border` 描边、`action.secondary.bg` 底、`text.primary` 字）、`quiet`（无底；`accent.text` 字；hover `bg.hover`）、`danger`（仅确认对话框用 `action.danger.bg` + `text.on-accent`）、`icon`（见 IconButton）。

**解剖**：可选前导图标 16（与文字间距 `space.2`）→ 文案（`type.label`，13/20 600，1 行）→ 可选后导图标 / spinner。不使用仅图标无名称的按钮；纯图标用 IconButton。

**状态**：

| 变体 | Rest | Hover | Pressed | Focus | Disabled | Loading |
|---|---|---|---|---|---|---|
| primary | `action.primary.bg` + `text.on-accent` | `action.primary.bg.hover` | `action.primary.bg.pressed` | 2+2 焦点环 | opacity 0.40 | 保留宽度；前置 16 spinner + 原标签 + `busy`；不得重复提交 |
| secondary | `action.secondary.bg` + border.control + text.primary | 叠 `bg.hover` | 叠 `bg.pressed` | 同左 | 同左 | 同左 |
| quiet | 透明 + `accent.text` | 叠 `bg.hover` | 叠 `bg.pressed` | 同左 | 同左 | 同左 |
| danger | `action.danger.bg` + on-accent | `…hover` | `…pressed` | 同左 | 同左 | 同左 |

**行为**：
- 点击在 `pointerup` / Enter / Space 上触发一次；按下立即进入 pressed；不使用双击激活。
- `入栈` 是有状态的 toggle：按钮文案「入栈」→「已入栈」，图标从“页叠入”换为“页签已收”；`aria-pressed=true`；**乐观更新**：先改状态，再落盘；失败则回滚并给错误 Toast（带「重试」）。
- 入栈成功：封面向栈内收拢 2 DIP / 120ms（只 transform），底部 Toast「已入栈 · 撤销」5s；第一次可加「第一本，栈开始长起来了。」；不跳转、不弹全屏成功页、不弹确认框。取消入栈同样立即 + 可撤销。
- 危险按钮只在确认 Dialog 内出现；按 Esc / 点取消回退，默认焦点在「取消」上。
- Loading：`motion.delay.busy` 100ms 后才显示；按钮宽度不变；同一时间只允许一个提交。
- 文案用动词（「继续读」「重试」「入栈」「清理此书」）；不要「查看详情」里再找按钮；按钮文案不能只写「确定」。

### 3.2 `IconButton`（图标按钮）

- 尺寸：Windows 32×32 可视（命中 32，触屏 44）；Android 44×44 可视 / 48 命中；图标 20（阅读器 24），居中；圆角 `radius.md`。
- 背景透明或 `secondary`；hover 叠 `bg.hover`；pressed 叠 `bg.pressed`；焦点环同 Button。
- **必须有可访问名称**（如「更多操作」「返回」「关闭」）；Windows 鼠标悬停 500ms 显示 Tooltip，键盘聚焦立即显示；Android 不显示 Tooltip，名称由 TalkBack 读出。
- 不用于主要 CTA；不把多个 IconButton 当文字导航用（导航用标签 + 图标）。

### 3.3 `TextField`（输入）

**解剖**：外置 label（`type.label`）→ 输入框（36 Win / 48 Android，`radius.md`，`bg.surface`，1px `border.control`；左 padding 12/16）→ 可选 helper / error（`type.body-sm`，error 用 `status.danger.fg` + 警告图标）。

- 可交互边界必须 `border.control`（≥3:1），不能只用 `border.subtle`。
- 聚焦：边框变 `color.focus.ring` 或外扩 2+2 焦点环（由宿主画；原生 EDIT 只负责文本/IME，外框由宿主绘制）；**不得隐藏原生插入光标**。
- 错误：2 DIP `status.danger.solid` 边 + 图标 + helper；读屏关联 `describedby` + `invalid`；错误不改按钮位置。
- 禁用：`bg.sunken` + `text.disabled` + 禁用原因提示；只读用正常表面 + 可选中文本。
- 输入值不截断；单行允许横向滚动；最大长度按字段（搜索 120 字符）限制但给可见计数仅当接近上限；**不清空用户输入**。
- **Windows 必须用原生 EDIT / RichEdit**：IME 组合中不触发搜索；Enter 提交候选、无组合时才提交；支持 Ctrl+A/C/V/X/Z、选区、右键菜单、插入符位置；不要自绘可编辑文本。**Android**：Compose `BasicTextField` + 系统 IME；`imePadding` 保证聚焦时字段与首条结果可见；返回先收键盘。

### 3.4 `SearchField`（搜索框）

- 搜索页面顶部常驻（Windows 宽 ≤720；Android 全宽，左右 20）。高度 44（Win）/ 48（Android）；`radius.full`；`bg.surface`；1px `border.control`；前导 search 图标 20；占位「搜索漫画、作者或关键词」。
- 空 + 未聚焦：Windows 右侧显示 KeyHint「Ctrl K」/「/」；聚焦后不显示；Android 无快捷键提示。
- 有内容：尾部 Clear（关闭图标，命中 44）→ 清空并保持焦点；搜索中在尾部显示 16 spinner（`motion.delay.busy` 100ms 后）；**不用全屏 spinner**。
- 打开即聚焦：Windows Ctrl+K / `/` 聚焦并全选；Android 进入搜索页自动聚焦并唤起键盘。
- 防抖：`motion.delay.search` 200ms（180–250），**只在 IME 组合结束后计时**；输入第一字符即出本地结果；清空即回本地/初始态。
- 输入下方：一行「已启用源」Chip（默认全选；全部源未启用时就此内联显示「启用内置源」，不跳长设置、不报空结果）。
- 结果区由组件组合：本地结果标签「在书架中」→ 各来源 `SourceStatusRow` → `SearchResultCard` 列表；部分失败用 `FailureStrip`。
- 可访问：role searchbox / search；`aria-label=搜索`；结果数用 polite live region 聚合播报（「已找到 12 条，来自 2 个来源」）；Esc：先清空（有内容时）→ 再退出；Windows ↑↓ 移动结果焦点，Enter 打开详情，F 入栈；Android IME action = Search。
- 无结果/全部失败不在此组件内处理：交给 `StateCard` 与 `FailureStrip`。

### 3.5 `Chip` / `Tag` / `SegmentedControl` / `KeyHint`

- **Chip**（筛选 / 来源）：胶囊；Windows 32 高，Android 可视 36 / 命中 44；padding 12；未选：`bg.surface` + `border.control` + `text.primary`；选中：`bg.selected` + `text.strong` 600 + 勾选图标 + 3 DIP 底/边朱色标记（不只靠颜色）。role=toggle/checkbox；支持键盘 Space；`aria-pressed` / checked。
- **Tag**（状态/来源徽标）：20 高、`radius.xs`（4）、`type.caption` 11.5/16 600、左右 8；neutral=`bg.sunken` + `text.secondary`；success / warning / danger 用 `status.*.bg` + `status.*.fg`；**只能辅助，不承担唯一状态**；同屏最多 2 个。
- **SegmentedControl**（正序/倒序；网格/列表）：外壳 `bg.sunken` + `radius.full`；选中项 `bg.surface` + `text.strong` + 600 + 2–3 DIP 朱指示（E 页签前探 2 DIP）；选项 Windows 32 高 / Android 44；`role=radiogroup`，方向键切换；选中即生效，不弹确认。
- **KeyHint**（Windows 键帽，不作为独立触达入口）：20 高、`radius.xs` 4、`bg.surface`、1px `border.control`、`type.caption`；示例「Ctrl K」「Esc」「F」「G」；仅 Windows 显示；不进入读屏正文；`?` 打开快捷键表。

### 3.6 选择控件：`Switch` / `Checkbox` / `Slider`

- **Switch**：track 40×24（开=`accent.default`/关=`border.control`），thumb 20（`text.on-accent` / `bg.surface`），命中 44（Win）/ 48（Android）；反馈只改轨道/位置，不整卡闪动；`role=switch`；Android 不用 Material 默认配色，自绘 track。
- **Checkbox**：20×20，命中 44；选中用 `accent.default` 填充 + `text.on-accent` 勾；未选用 `border.control` 1.5–2 DIP；`role=checkbox`；错误态外框 `status.danger.solid`。
- **Slider**（页带 / 音量不需要）：track 4 高 `radius.full`，track=`border.subtle`，已选段=`accent.default`；thumb 20 直径 `bg.surface` + 2 DIP `accent.default` 边（焦点环 2+2）；命中 44；`role=slider`，可访问值文本「第 9 页，共 24 页」；步长 1（整数页）；键盘 ←→ ±1、PageUp/PageDown ±10、Home/End；Windows 上鼠标拖动，Android 触摸拖动（不拦截滚动手势）。

### 3.7 `Card`（通用卡片）

- 表面：`color.bg.surface`；1px `color.border.subtle`；`radius.lg`（16）；**无阴影**；padding 16（紧凑）/ 20（默认）/ 24（舒适宽屏）。
- 内容结构：标题（`type.h3` 16/24 600）→ 说明（`type.body-sm` 或 `body`，最多 3 行）→ 可选操作行（左 quiet，右 primary）；卡片内不嵌套可点卡片。
- 可点卡片：整卡只有一个主点击区（封面 + 标题区），不把整张卡包成按钮；hover `bg.hover`（或 1 DIP 内缩边框）；pressed `bg.pressed`；focus-visible 焦点环在卡片内侧 2 DIP（避免被滚动容器裁掉）；`role=group` 或列表项，主标题为可访问名称。
- 卡片不允许嵌套 focusable 的整卡同时又有内部按钮造成读屏重复；复合卡用“主点击区 + 独立尾部按钮”。
- 卡片不用于分层靠阴影；多层信息用留白与分隔线（`border.subtle`）。

### 3.8 `Cover`（封面）

- 严格 3:4；宽度由网格决定；`radius.md`（12）；`object-fit=cover` 只在图自身比例不同时居中裁切（不拉伸）；**不把标题压在封面图内**；不改变比例、不加倾斜/透视/阴影。
- 尺寸：网格最小 152 宽（约 203 高）；继续读缩略 48×64；详情大封面 168×224（Win）/ 128×171（Android）。
- 加载：先占位 `bg.sunken` + 固定 3:4 高；不产生布局位移。缓存命中 → 立即显示、**0ms** 淡入；首次解码 → 140ms 淡入（可失败关闭）；未缓存使用 `Skeleton` 3:4。
- 缺失/失败：`bg.sunken` 底 + 标题首字（`type.h2`、`text.strong`）+ 1 个 D 空位小方块（`bg.slot`，仅装饰）；不显示破图图标、不造假封面、不注入随机渐变。
- 进度：当前在读的封面底部可叠 3 DIP 进度条（`accent.default` 填充 / `border.subtle` 轨道），必须配文字进度；已读完可加 E 页签小标记；不遮盖标题。
- 可访问：`contentDescription` = 书名 + 「封面」；占位/骨架 `aria-hidden`；加载中读「正在加载封面」，失败读「暂无封面」；图片不携带源站 URL。

### 3.9 `ProgressBar` / `ProgressRing` / `Skeleton`

- **ProgressBar**：高度 4（阅读器页面顶部 2；封面内 3）；`radius.full`；轨道 `border.subtle`（或 `reader.progress.track`），填充 `accent.default`（阅读器 chrome 内 `reader.progress.fill`）；`role=progressbar` + `aria-valuemin/max/now` + `aria-valuetext`（如「第 9 页，共 24 页」）。不确定进度：仅 2 DIP 细线，`motion.duration.indeterminate` 1.2s linear 循环，只在当前加载区域、离开视口停止；减少动效 → 静态文字「正在加载…」。不显示假百分比。
- **ProgressRing**：16 或 20 直径、2 描边；只用于按钮/来源行/小范围；不确定旋转 900ms linear；`aria-busy`；不用于整页加载。
- **Skeleton**：仅用于无内容的首次加载；块几何 = 最终内容（封面 3:4、标题 2 行、meta 1 行）；`bg.sunken`（阴影不带 alpha），**无渐变扫光**、默认无闪动；`aria-hidden=true`；区域 `aria-busy=true` 并有可见/可读的「正在加载…」；加载完成后同位替换，不重排。已有内容刷新时**不用骨架**。
- 进度/骨架不得抢焦点；读取完成后焦点落在用户原来的位置。

---
## 4. 内容组件

### 4.1 `CoverCard`：`BookshelfCard` / `SearchResultCard`

共同骨架：`Cover`（3:4）+ 标题（最多 2 行，`type.body` 600，`text.strong`）+ meta 行（`type.caption`，`text.tertiary`；最多 1 行）+ 可选 `Tag`。圆角 16；in-card padding 12；卡片表面 `bg.surface`；1px `border.subtle`；**无阴影**；hover 不改封面尺寸、不放大图片。

| 变体 | 内容与顺序 | 状态标记 | 主点击 / 次操作 | 平台差异 |
|---|---|---|---|---|
| `BookshelfCard` | 封面 → 标题（2 行）→ 进度（1 行：「第 9 / 24 页」或「读到第 12 话」）→ 需要时来源轻标签 | 在读：左侧 3 DIP 朱条（内缩 1 DIP）+ 600 标题；已读完：E 页签小标记 +「已读完」Tag；未读：无条 | 点按卡 → 详情；Windows hover/focus 时底部显示 32 高快捷条「继续读 · 更多」，不覆盖封面；Android 长按 → 上下文 Sheet；F 入栈 | 桌面 2–6 列；Android 2–3 列；网格 gap 20/24 |
| `SearchResultCard` | 封面 → 标题（2 行）→「来源 · 最近更新 · N 话」（没有的字段省略，不显示未核实评分/热度）→ 若已有进度：「读到第 X 话 · 第 Y / Z 页」 | 已入栈：`Tag`「已入栈」+ 页签形标记；无结果时不渲染「0 条」假卡 | 点按卡 → 详情；Windows hover：快捷「入栈 / 更多」；F 切换入栈；Android 长按 → Peek 预览 Sheet / 上下文；不离开列表 | 搜索：同列网格；本地区域「在书架中」置顶；输入/悬停期间不重排，结果只追加到所属来源区域 |

- 卡片内主点击区 = 封面区 + 标题区（一个可访问按钮，名称 = 书名 + 进度摘要）；快捷操作必须是独立可聚焦按钮，不能用嵌套整卡 `<button>`。Windows 悬停出现的操作条在键盘聚焦时也出现（不可 hover-only）。
- 卡片加载中：3:4 骨架 + 2 行文字骨架 + meta 骨架，保持高度；快照布局换入；`aria-busy`。封面失败时按 `Cover` fallback，不在卡片上放整块错误。
- 搜索新增结果只插到自己的来源分组、不重排已读区域；需要锚定当前滚动位置，不允许正在悬停的卡片被顶走。
- 无障碍：卡片主标题是标题或按钮名；Tag 文本读入；来源名读入；状态如「在读，第 9 / 24 页」「已入栈」用 `stateDescription`；装饰条 null alt。

### 4.2 `ContinueReadingStrip`（继续读条）

- 书架第一屏顶部、存在未读进度时出现；**一屏最多 1 条**。
- 结构：`Cover` 48×64（圆角 12）→ 文本列：书名（`type.h3` 16/24 600，1 行）+「第 X 话 · 第 Y / Z 页」（`type.caption`）+ 2 DIP 进度条（`accent.default` 填充 / `border.subtle` 轨道）→ 尾部「继续读」文字按钮（桌面可点击；Android 整条即点）。
- 整条为主点击目标，**1 次点击直接回阅读器**，定位到上次页码 + 页内偏移；不先跳目录/详情；若该页已缓存，立即显示。点击 / Enter / Space 都触发。
- 键盘：可聚焦（整条一个按钮），名称「继续阅读《书名》，第 X 话，第 Y / Z 页」；`F` 不覆盖入栈（此条不是入栈钮）；读屏不读重复文字（内容合并为一条 accessible name）。
- 没有进度时不渲染，不放假数据；由书架空态/引导承担（「去发现」/「搜索」，见 `StateCard`）。
- 加载/失败：读取本地进度必须立即；远端刷新不影响已显示的本地进度；不显示 spinner 替代整条。

### 4.3 `ChapterRow`（章节行）

- 行高 Windows ≥48 / Android ≥56；左右 padding 12/16；整行可点 → 打开该话（无进度时从第 1 页起；有进度则向用户确认是否续读——具体见功能规范）。
- 布局：章节号/标题（`type.body`；当前项 600）→ 可选日期（`type.caption` `text.tertiary`）；尾部 `更多` IconButton，独立命中区；不再整个行再套按钮。
- 状态：**当前在读** = `bg.selected` + 左侧 3 DIP 朱条 + 标题 600 + state「当前阅读，第 9 / 24 页」；**已读** = `text.secondary` +「已读」标记（可加 E 页签形图标）；**未读** = 正常文字；**需要解锁** = 锁图标 + 「需解锁」（非点击打开阅读器，进入后显示 locked 状态）。状态不能只靠颜色。
- 打开时若目录很长：初始滚动到当前章（不闪屏）；已读折叠由功能规范定义；`aria-selected`/`current`；键盘 ↑↓ 移动、Enter 打开、ContextMenu 标记已读/未读；Windows `更多` 内包含「标记已读/未读」「查看章节信息」；Android 长按的上下文 Sheet 同内容。
- 切换正序/倒序用 `SegmentedControl`，记住选择；倒序时当前章仍在视口内。

### 4.4 `SourceStatusRow`（来源状态行）

- 展示每个来源的搜索/取数状态；位于该来源结果分组的上方或底部，也可汇总在搜索框下方。行高 36–44，无卡片阴影；`aria-live=polite`（只播报聚合变化）。
- 状态：`搜索中`（16 `ProgressRing` + 「搜索中…」）→ `已找到 N 条` → `0 条`（成功空，非错）→ `没有回应 · 重试`（`status.warning.fg` + retry quiet button）→ `限流中 · 12s 后可重试`（countdown；不显示“忽略”）→ `需要登录/解锁`（lock + 文字）。
- 来源名 + 状态文字 + 重试按钮必须可区分；重试只对失败来源，不能重置成功分组；重试进行中按钮保持宽度、显示 spinner + `busy`。
- 可展开查看失败原因的一句话（来自错误码的本地化文案，不显示 HTTP 原文或源站 HTML）。折叠只影响详情，不影响结果。

### 4.5 `SectionHeader` / `CacheRow`

- **SectionHeader**：h2（22/30 600）+ 可选数量（caption，等宽数字）+ 可选右侧 quiet 动作（排序/全部）；与内容间距 `space.3`–`space.4`；不加大块底色；无装饰图标；不在标题上放按钮组。
- **CacheRow**（缓存管理）：书名（body 600）+ 大小（caption 等宽数字，如「12.4 MB」）+ 右侧「清理此书」quiet 按钮；行高 ≥56；用 4 DIP 用量条（若展示占比）或仅文字；清理前不弹确认（可重新下载、不删进度），清理后立即更新 + Toast「已清理 12.4 MB · 阅读进度未变」，并播报。整本「清理全部」用 `Dialog` 确认，写清释放量 + 「阅读进度不会删除」。空缓存状态用 `StateCard.empty` 或简句，不用大插画。

## 5. 状态组件

### 5.1 `StateCard`（空 / 错 / 离线 / 未解锁 / 限流）

**两种尺寸**：默认状态卡（内容区居中，最大宽 420，padding 32/24，标题可用 `type.h2` 或 `h3`，正文 `body-lg`，主按钮 primary、次按钮 quiet）；`compact`（内嵌于卡片/阅读器，padding 16，无插画，标题 h3）。

**解剖**：可选品牌母题插画（**仅空书架**用 D 两墨格 + 空位 96–120 高；其他状态只用 24–32 图标）→ 标题（h3；空态可 h2）→ 正文（1–3 行；说清“内容还在吗”）→ 主按钮 → 次按钮 → 可选「详情」折叠（诊断号、失败来源列表）。不给错误配大笑脸/吉祥物；不使用循环动画。

**状态判定**：按 [设计系统 §7](design-system.md#7-状态模型与状态语义) 的优先级。`empty` 是成功结果；`failed` 是错误；`partial` 保留成功内容 + `FailureStrip`。

**文案矩阵**（`{…}` 为运行期插值；来源名需转义为纯文本）：

| 状态 / 错误码 | 标题 | 正文 | 主按钮 | 次按钮 |
|---|---|---|---|---|
| 空书架（empty） | 你的栈还空着 | 找到第一本，就从这里开始。 | 去发现 | 搜索 |
| 搜索无结果（empty） | 没有找到「{query}」 | 试试少一个字，或看看其他已启用的源。 | 换个关键词 | 重试失败源（有失败时） |
| 筛选/分类空（empty） | 这里还空着 | 换个筛选，或回到全部。 | 清除筛选 | — |
| 全失败（failed，无内容） | 这次没连上来源 | 已检查 {n} 个来源，都没有回应。你的书架与进度不受影响。 | 重试 | 查看已缓存（有缓存时） |
| 离线（offline） | 现在离线 | 书架、进度与已缓存的页照常可读；没缓存的页等联网后再加载。 | 重试连接 | 查看已缓存 |
| 未解锁 `entitlement_required` | 这一话需要解锁 | 请在来源站点按官方方式解锁后，回来再试一次；漫栈不会绕过付费或登录。 | 我已解锁，重试 | 返回目录 |
| 未登录 `auth_required` | 这个来源需要登录 | 在来源处登录后再试；漫栈不保存你的密码。 | 我已登录，重试 | 打开来源登录（若该源支持官方流程） |
| 访问受限 `access_blocked` | 来源暂时拒绝了访问 | 这个来源现在无法访问，自动重试也不会解决；可以稍后再来。 | 返回 | 稍后再试（手动） |
| 限流 `rate_limited` / `circuit_open` | 来源有点忙 | 约 {n} 秒后可重试；自动预读已暂停。 | 等待 {n}s…（禁用；到点变「重试」） | 返回 |
| 找不到 `not_found` | 没有找到这部作品 | 它可能已经下架或换了位置。 | 刷新 | 返回 |
| 空章 `empty_chapter` | 这一话暂时没有可读的页 | 页列表为空，可能还没发布完整；这一话不会被缓存。 | 刷新页列表 | 返回目录 |
| 适配器过期 `contract_drift` / `transform_unsupported` | 这个来源暂时读不出来 | 来源的页面结构或图片格式变了，需要更新适配器/应用；你的进度与缓存不受影响。 | 查看诊断（折叠） | 返回 |

- **未解锁 / 未登录**：不自动重试、不换源、不换镜像、不提示“换个源试试”；唯一官方解锁入口由来源能力声明决定。**不要把 locked 当空结果**。
- **partial**：不显示 StateCard；保留成功结果 + `SourceStatusRow` + `FailureStrip`（见 5.2）。
- **每张状态卡最多 2 个动作**；主按钮必须是用户可以立即做的那一个；没有更好动作时宁可只留「返回」。
- **a11y**：状态容器 `role=group`/`region` + `aria-label`；标题标 heading；用户操作导致的全屏状态替换时焦点移到状态标题（可读），恢复后回原触发点；空闲时变化用 polite live region；`busy` 时不要读两次；按钮名称含动作对象（「重试这些源」而不是「重试」多处重复）。
- **可复现**：每种状态至少要有开发入口（假数据开关或预览页，M1 验证用，不进发布 UI）。

### 5.2 `FailureStrip`（部分失败条）

- 形式：非模态横条，默认贴搜索结果分组底部或区块底部；`status.warning.bg` 软底 + `status.warning.fg` 文字 + 16 警告图标；padding 10/12；`radius.md`；不遮内容。
- 文案：「已找到 12 条；还有 1 个源没有回应。」+ 右侧 quiet「重试这些源」。可展开列出失败来源名与状态（简短）；不显示错误原文。
- 行为：不自动消失；点击重试仅重跑失败源，成功组和滚动位置保留；重试期间禁用按钮并显示 spinner；重试后更新条数或转为全部成功（条消失，不弹全屏）。
- 没有成功结果时，升级为 `StateCard` 全失败（不是 FailureStrip）。
- a11y：`role=status`、polite；重试按钮有明确名称；展开按钮 `aria-expanded`。

### 5.3 `OfflineBanner` / `InlineNotice`

- **OfflineBanner**：贴在内容区顶部（Windows 在内容列内、Android 在状态栏下方），高 36–40；`bg.sunken` 底、`text.secondary` 文本、offline 图标；文案「离线 · 显示本地内容」；可附文字按钮「查看已缓存」。不阻塞内容、不弹 toast、不遮挡首行；联网恢复后 200ms 内消失（减少动效即时）。仅全局一个；多个接口同时离线不叠加。
- **InlineNotice**：用于小型提示（如「清缓存不影响阅读进度」「该源已暂停自动预读」）；`status.*.bg` + `fg` 或 `bg.sunken` + `text.secondary`；左侧 16 图标；1–2 行正文 + 可选 quiet 动作；除非是非必要提示，否则不提供关闭；不覆盖关键信息。

## 6. 反馈与浮层

### 6.1 `Toast`（含撤销）

- 位置：桌面在内容区底部居中（避开 rail，距底 `space.6`）；Android 在底部导航上方 + safe area。宽 ≤480；`bg.toast`、`text.on-toast`；`radius.lg`；padding 12/16；`elevation.floating` + 1px 边。默认 1 行，最多 2 行；左侧可选 16 成功图标；右侧动作（如「撤销」）用 `text.on-toast` 600 + 下划线（不靠颜色）。
- **只用于可逆/非阻断反馈**；错误如果必须让用户决策，用 `InlineNotice`/`StateCard`，不用 Toast。每屏同时只显示 1 条；新 Toast 替换旧 Toast 并重置计时；不排队堆叠。
- 时长：普通成功 4000ms；含「撤销」5000ms；带「重试」的失败 8000ms。悬停或键盘焦点进入时暂停计时（Windows）；Android 开启 TalkBack 时有动作的 Toast 不自动消失；按 Esc（Windows，若焦点在 Toast）或点动作可关闭。
- 生命周期：入栈成功先更按钮，再出 Toast「已入栈 · 撤销」；点「撤销」→ 立即恢复未入栈并可再次操作 → Toast 替换为「已撤销」（2000ms）；撤销失败 →「没能撤销，再试一次」+ 重试；不能只靠 Toast 表达状态（按钮本身必须已变）。
- 动效：进入 180ms（位移 4 DIP + 淡入）/ 退出 140ms；减少动效：即时。
- a11y：`role=status` + polite（成功的入栈/撤销）；错误用 assertive 且只读一次；不抢焦点；动作按钮可 Tab 到；读屏文案包含操作对象（「已入栈《书名》，可撤销」）。

### 6.2 `Tooltip` / `Popover`（Peek） / `ContextMenu`

- **Tooltip**：仅 Windows 鼠标悬停 500ms 或键盘聚焦立即出现；内容只补充（不承载唯一信息）；`color.bg.toast` 底 + `text.on-toast`、`radius.sm`、padding 8/12、max 宽 240、`type.caption`；无交互内容；Esc / 移出 / 失焦即关；读屏通过 `describedby` 关联，不另成焦点。Android 不用 Tooltip。
- **Popover / Peek**：Windows 悬停封面卡 320ms 或聚焦后按 Space 打开；非模态、不抢焦点、不移动结果列表；锚在卡片旁，宽 ≤360，`bg.surface` + `border.subtle` + `elevation.floating` + `radius.lg`；内容：封面、2 行简介、章数/最新话、「开始读」「入栈」「详情」。移开、Esc、点击外部关闭并将焦点留在原卡（若由键盘打开则焦点进 Popover，Esc 回原卡）。Android 长按 → 用 `Sheet` 展示同样信息（无 hover Peek）；所有 Peek 动作也能在详情/更多里找到。
- **ContextMenu / 更多菜单**：Windows 右键、菜单键或「更多」IconButton；菜单项 32 高（触屏 44）、`radius.sm`、padding 4、`elevation.floating`；focus 进入菜单第一项，↑↓ 移动、Enter 激活、Esc 关闭并还原触发器焦点；破坏性项置底并加分隔线；禁用项说明原因；快捷键在右侧以 `KeyHint` 显示。Android 长按/更多 → `Sheet`，内容同。

### 6.3 `Dialog`（Windows）与 `Sheet`（Android / 共用模态契约）

- **共同契约**：模态，`bg.overlay` scrim；焦点陷阱；打开时初始焦点进对话框（确认类默认在「取消」）；Esc（Windows）或系统返回（Android）→ 取消；关闭后焦点回到触发者；`role=dialog` + `aria-modal` + 标题关联；**只用于高代价 / 不可逆动作确认或必须的短表单**，不用于可逆操作（入栈走 Toast 撤销）。
- **Dialog（Windows）**：居中，最大宽 480，`bg.surface`，`radius.lg`，padding 24，`elevation.modal`；标题 `type.h3`，正文 `type.body`；底部右侧：quiet「取消」+ 主按钮（危险动作用 `action.danger.*`）。不随内容抖动大小；长内容内部滚动，底部按钮固定。
- **Sheet（Android）**：底部滑入，顶部圆角 `radius.xl`（22），最大高 85%（保留 safe area），padding 20 + 底部 inset；拖拽把手 32×4 `border.control`，命中 44；标题 h3；选项列表行 ≥56；底部主操作全宽 48–52、次操作在其上或为 quiet；系统返回 / 预测性返回取消；平板宽屏居中最大 640。拖动只改变 transform，不改变焦点顺序。
- **示例（清缓存）**：标题「清理全部图片缓存？」；正文「将释放 84.2 MB 图片缓存；书架与阅读进度不会变。」；主按钮「清理 84.2 MB」（危险）；次按钮「取消」。清理完成后关闭对话框并给 Toast「已清理 84.2 MB · 阅读进度未变」。单本清理不弹窗，直接执行 + Toast。
- **禁止**：确认框里的按钮只写「确定 / 取消」而不说动作；把 toast 当确认；自动关闭确认框；在 Sheet 中放需要滚动的长表单却没有固定底部按钮。

---
## 7. 阅读器控件

### 7.1 `ReaderChrome`（顶栏 + 底栏）

- 覆盖层，不改内容位置；顶部条 56 高 + 顶部 safe inset；底部条 64 高 + 底部 safe inset；`reader.chrome.bg`（#121412 @ 92%）+ `reader.chrome.fg`；不随阅读背景/应用主题变色；不带渐变。图标 24、按钮命中 44/48。
- 顶栏：返回（←，带名称「返回」）→ 章节名（`type.h3`，1 行省略）→ 书名（`type.caption`，可省）→ 右侧「更多」（目录、阅读背景、减少动效等，菜单/Sheet 承载）。
- 底栏：左侧「目录」+「上一话」；中间页码按钮「9 / 24」（点击或 G 打开 `PageJump`）+ 2 DIP 进度条（`reader.progress.fill`）；右侧「下一话」；不可用的话/无下一话时禁用并写明原因。底栏不常驻显示网速、源 URL、内部状态。
- **显隐**：点中心切换；无操作 3000ms 自动隐藏（`motion.timeout.chrome-auto-hide`）；任何控件操作、菜单/Peek 打开、键盘焦点位于控件内 → 不隐藏；显隐 140ms 淡入/淡出。控件隐藏时必须从 Tab 顺序/读屏顺序移除（inert），但再按 Tab 会先显示控件并把焦点放到第一个控件。
- 键盘（Windows）：Space/PageDown/↓ 向下；Shift+Space/PageUp/↑ 向上；←→ 仅分页模式翻页；Ctrl+←/→ 上/下一话；G 页带；Esc 关闭菜单→否则退出阅读器；Ctrl+0 适应宽度；`?` 仅在非阅读中可选。手势/点按边缘翻页的规则由功能规范定义；所有功能必须有非手势替代。
- 读屏：返回、章节名、页码、目录、上一话/下一话、更多都需可读；页码按钮的 name 包含「第 9 页，共 24 页」；滚动/翻页后页码以 polite 播报（合并去抖）；不逐字播报图像内容，无替代文本时播报「第 N 页」。

### 7.2 `ReaderProgressLine` / `PageJump`（页带）

- **ReaderProgressLine**：贴屏底 2 DIP 高、左右贯穿；`reader.progress.track` / `reader.progress.fill`；不接收指针事件（`pointer-events:none`）；滚动时显示、停下 1200ms 后淡出（减少动效即时隐藏）；读屏不读它（改用页码文本）；不显示假百分比。
- **PageJump**：Windows 用锚在底栏页码上的 Popover，Android 用 `Sheet`；标题「跳到哪一页？」；`Slider`（1..N，当前项，可访问值文本）+ 可选页码输入（仅数字，回车确认）；可选横向页缩略条——**只用已缓存/已解码的页**，绝不因此新下载；没有缩略图就只显示滑杆，不用占位假图。取消/Esc 不改位置；确认后关闭、滚动到目标页、焦点回到阅读内容；保存进度。页数未知时不显示入口。

### 7.3 `PageErrorBlock`（单页失败）

- 占据该页原比例的位置（不塌陷、不改变滚动位置）；底可用 `reader.error.fill` 或与阅读底对比的表面；文案：「这一页没加载出来」；主操作「重试」（就地，仅重抓这一页）；次操作「跳过」（直接显示下一页/继续滚动，不再重试该页）；重试中在按钮上 16 spinner，不推出阅读器。
- 离线未缓存变体：「这一页还没缓存」+「联网后点重试；你的阅读位置已保存。」+「重试」/「跳过」；不自动无限重试。
- 失败**不影响**前后页、不弹全屏错误、不清空已加载页；重试沿用同一页位与焦点；读屏 polite 播报一次；页的 `contentDescription` 仍为「第 N 页，加载失败，可重试」。

### 7.4 `ChapterEndCard`（章缝）

- 滚动到本章末尾才出现，位于阅读列内（不是 Modal、不自动弹出），`bg.surface` + `radius.lg` 或纸面留白；padding 24–32；居中。
- 内容：「本话完」（`type.h2` 22/30 600）→「下一话：第 790 话 · 山雨」（`type.body-lg`）→ 主按钮「继续下一话」→ 次按钮「返回目录」；已是最后一话：「已追到最新」+「返回目录」。绝不自动跳话，不复制“下一话”以外的推荐。
- 显示前滚动到末尾即为合法触发（不弹窗）；点击主按钮才切章；切章时保留当前章节进度并优先显示目标页；返回时恢复位置。读屏把该卡作为 heading + 按钮组；按钮名称包含目标话名。

### 7.5 阅读背景与设置（最小范围）

- 入口：顶栏「更多」→阅读设置；只放：阅读背景（跟随主题 / 纸 / 墨 / 纯黑 / 纯白）、阅读模式（按作品首次三选一：向左翻 / 向右翻 / 向下滚动；详见功能规范）、减少动态效果（跟随系统 / 开 / 关）、预读（开关/窗口，见契约）。默认值必须已好用，不要求先设置。
- 背景切换立即生效、全局记忆、不重载当前页；切换时不清缓存、不丢位置。用 Sheet（Android）/ 小 Popover + 分段（Windows），选项以文字 + 预览小色块，不只靠色块。

## 8. 双端实现映射（参考）

| 共享组件 | Windows | Android |
|---|---|---|
| Button / IconButton | 自绘 Button（D2D 绘制状态层/焦点环）+ UIA Button/Invoke；hint 用 Tooltip | Compose `Surface`/`BasicText` 或 `Button` 自绘状态层；关闭 ripple 默认色；`semantics { role = Role.Button }` |
| TextField / SearchField | 原生 EDIT/RichEdit（子类化外框）；`WM_IME_COMPOSITION` 处理组合；`WM_KEYDOWN` 处理提交；UIA Value/Text | `BasicTextField`（`TextFieldValue`）+ 系统 IME；KeyboardOptions/Search action；`imePadding` |
| Cover / CoverCard | WIC/D2D 解码；固定 3:4 的 D2D 矩形；UIA 名称 | Compose async 图片 + 固定 `aspectRatio(3f/4f)`；contentDescription |
| Skeleton / ProgressBar | D2D 画块/线；UIA 进度值 | Compose 画块 + `progressSemantics()` |
| Tooltip / Popover / ContextMenu | 顶层 owner HWND 的 WS_POPUP 窗口；Esc / UIA 焦点还原 | `DropdownMenu` / `Popup` / `ModalBottomSheet`（长按代替 hover；无 Tooltip） |
| Dialog / Sheet | 模态 Dialog（owner 窗口；焦点陷阱；Enter/Esc） | `Dialog` / `ModalBottomSheet`；系统返回 / 预测性返回 |
| Toast | 顶部/底部自绘浮层 + UIA LiveRegion；不抢焦点 | Compose Snackbar 自绘表面 + `liveRegion`；TalkBack 下带动作时不自动消失 |
| ReaderChrome | 同一窗口的 D2D 覆盖层 + 命中测试；系统光标隐藏、键控显隐 | Compose `Box` 覆盖层 + `WindowInsets`；系统返回；触控命中 |
| 滚动条 / 滚动 | 原生 WHEEL / 触控板 / 原生滚动条（thumb ≥3:1） | Compose `verticalScroll`/Lazy 列表；系统边缘返回与滚动手势共存 |
| 读屏 | UIA 树 + Narrator/NVDA；`AutomationProperties.LiveSetting` | Compose semantics + TalkBack；`stateDescription`、`customActions` |

## 9. 验收清单（组件级）

- [ ] 每个 L1/L2 交互组件都有 Default / Hover / Pressed / Focus-visible / Disabled / Loading / Selected(if applicable) / Error(if applicable) 的可复现状态；高对比度与减少动态效果下都检查。
- [ ] 所有按钮可 Tab 到达，Enter/Space 触发；图标按钮有可访问名称；键盘不触发 hover-only 功能；弹层 Esc 关闭并还原焦点。
- [ ] 所有点击目标 Windows ≥32 DIP 指针 / 触屏 44，Android ≥48（下限 44）；360dp 与 200% 字体缩放下无重叠、无裁切。
- [ ] `SearchField` 在 Windows 中文 IME 组合中不误触发搜索，Enter 提交候选；Android 键盘不遮输入框和首条结果；清空/Clear 不丢焦点。
- [ ] 六类状态都有入口：空（空书架/搜索无结果/筛选空）、加载（骨架+细进度）、部分失败（成功结果 + FailureStrip）、全失败（StateCard + 重试）、离线（OfflineBanner + 页内占位）、未解锁（locked 文案/动作）；空与错不混。
- [ ] 入栈：无确认框，按钮立即变「已入栈」，Toast 5s 可撤销，撤销恢复；失败回滚且有重试。
- [ ] 阅读器：控件 3s 自动隐藏、不抢焦点、不藏在 Tab 顺序里；按 Tab 能重新显示；单页失败就地重试/跳过；章末卡不自动跳话；页码等宽数字不跳动。
- [ ] 浮层不移动内容；Peek 不抢焦点、不改变滚动；弹层关闭后焦点回原处；无嵌套按钮；读屏不重复朗读。
- [ ] 真实读屏/高对比度/真机 IME 的验证结果记录在 M1 验证日志（本文不声称完成）。

---

> 变更记录：v1.0（2026-12-24，task-6）建立组件分层、按钮/输入/卡片/封面/状态卡/Toast/浮层/Sheet/进度/阅读器控件的共享规格与双端映射。数值见 [design-system.md](design-system.md)。
---

## 10. 第五轮组件行为（2026-12-24 晚）

> 本节覆盖：§4.1 `CoverCard` / `BookshelfCard` 的书架用法、§4.2 `ContinueReadingStrip`、§6.3 的阅读设置 `Sheet`、§7.1 `ReaderChrome`、§7.5 的阅读背景设置。完整规则与证据见 [round5-design-sync.md](round5-design-sync.md)；已实现记录见 [immersive-reading.md](immersive-reading.md) §12。**色值待静态分析后定**：本节只用 token / 角色，不写新 hex；白底对比按 round5 §1.2–1.3 复算。

### 10.1 书架组件：`ContinueCoverCard` / `BookTile` / `BookCover`

| 组件 | 规格（Android 手机） | 备注 |
|---|---|---|
| **`ContinueCoverCard`**（代码旧名 `ContinueCard`） | 全宽、圆角 20dp、padding 16dp、`bg.surface` + **1dp `border.subtle`**；眉题「继续读」10sp 600 `accent.text`；`BookCover(big=false)` 78×104dp；书名 22sp 600、作者 · 当前章 12sp、章进度 12sp；3dp 进度线；胶囊主按钮「继续读 →」（`action.primary.bg` / `text.on-accent`）；整卡可点 | 白底必须有细线，不能只靠色差；无投影；封面与读屏重复时 aria-hidden |
| **`BookTile`** | 2 列网格成员；`BookCover(big=true)` 全宽 aspectRatio **0.76**、圆角 14dp；下方 8dp；标题 14sp 600 最多 2 行；元数据 10.5sp `secondary` 1 行；整项可点 | 列距 12dp、行距 16dp；末项独占半宽；不外加卡片底 / 阴影；语义「《书名》，当前章，NN%」 |
| **`BookCover`** | 首字素为字形（去书名号；空 → 「书」），big 52sp / small 38sp、500 字重、`cover.glyph`；big 22dp / small 14dp 右上淡圆点；左下 `STACKVIEW` 8sp 字标（实色，不用旧 62% alpha）；圆角 14dp | 固定映射：灯下客 朱红 / 北岸来信 墨绿 / 纸上星河 靛蓝；其余 id 稳定 hash 到 6 个 fallback 色；**值在最终色板 pass 用 `cover.*` 给出**；大字对 9 底 ≥3:1；小字标二选一（≥4.5 或 logotype 例外并隐藏语义）；无渐变 / 纹理 / 阴影；无图或失败回退字形 |

- **不再用**：`BookRow` 书脊列表作为书架；`ContinueReadingStrip` / `CoverCard` 的旧书架布局。它们不删除，但不在本屏调用。
- 顶部：`DeflectMark` 38dp + 「栈View」23sp + 状态胶囊；页面左右 22dp；标题「我的书架」30sp；`＋ 导入本地 TXT` 胶囊右对齐；底部 3 导航（书架 / 书源 / 设置），选中态需状态层 + 字重 + 图标色，不只靠颜色。
- 双内容：`BookTile` 可呈现小说与漫画，必须有类型标识和合法元数据；漫画有真实封面则用图，无图 / 失败回退字形封面。
- 可访问性：整卡 / 整 tile 一个按钮；名称含书名 + 动作 / 章节 / 百分比；装饰字标不进读屏；命中 ≥44/48dp（Windows 指针 32 DIP / 触屏 44）。

### 10.2 `ReaderChrome`：内联面板状态机（覆盖 §7.1）

状态：`chromeVisible` × `chromePanel ∈ {Center, Brightness, Quick}`；另有单选全屏子页（Spacing / PageModes / Backgrounds / MoreSettings / EyeCare）与允许的 ModalBottomSheet（Toc/More/Search）。

| 当前 | 事件 | 结果 |
|---|---|---|
| hidden | 点中心 34–66% | visible Center |
| visible Center | 点「亮度」/「设置」 | visible Brightness / Quick |
| visible Brightness | 点「亮度」 | **visible Center** |
| visible Quick | 点「设置」 | **visible Center** |
| visible Brightness / Quick | 点另一个 | 直接切 Brightness / Quick |
| visible 任意 | 点中心 | hidden + Center |
| visible 任意 | 点「夜间」 | panel 不变；非纯黑 → 纯黑；纯黑 → 默认浅色主题 |
| visible 任意 | 点「目录」或 ⋮ 更多 / 搜索 | 打开允许的 ModalBottomSheet；panel 与 chrome 不变 |
| 快捷设置 / 亮度任意入口 | 打开子页 | 全屏 subpage 覆盖；父 panel 保留 |
| subpage | UI 返回 / Back | 关子页 → 原 chrome panel |
| visible（无 subpage / sheet） | 系统 Back | hidden + Center |
| hidden（无 subpage / sheet） | 系统 Back | 离开阅读器 → 书架 |

- 转移函数：`target == chromePanel ? Center : target`（亮度 / 设置）。再次点同一个入口 = 回中心菜单，**不是**直接隐藏。重新呼出 chrome 总是 Center。
- 进入本书：默认沉浸 → hidden + Center；关沉浸 → visible Center。
- 顶栏：44dp ‹ 返回 + 书名 15sp 600 + 作者·主题·字号 10.5sp + 44dp ⋮；底栏：中心面板「第 n / m 章 · 进度」+「上一章 | Slider | 下一章」，四入口 目录 / 亮度 / 夜间 / 设置始终原地不动。
- **亮度 / 快捷设置 / 夜间不得用 ModalBottomSheet**；无 scrim、不压暗、不重排。只允许 Toc / 更多 / 搜索用 sheet。
- chrome 或 sheet 打开时 `VolumeKeyGate` 关闭。旧「阅读器控件 3s 自动隐藏」不再用于这套内联 chrome。
- 过渡：顶栏 140 fade + 180 滑入；底栏 120/160；panel 140 in / 90 out；tab 140 淡切。全部即时响应、无 bounce、无版心移动。**reduce-motion 必须 0ms（原型待补）。**

### 10.3 亮度面板与快捷设置行

**亮度面板（点亮度）：**
1. 亮度滑杆：视觉 40–100%；40% 最暗；只压正文层，不压 chrome / 子页 / sheet；默认 100%；即时；当前仅内存。
2. 「系统亮度」Switch：打开时只读一次系统亮度并禁用滑杆；**不写系统设置**；必须标清只读 / 跟随。
3. 「护眼模式」行：主标 + 副标「暖色滤镜 · 悬浮窗 · 可调颜色 / 蓝光 / 背光」+ › + Switch；Switch 走权限；› 进子页。

**快捷设置（点设置）：只有四行**

| 行 | 控件 | 规则 |
|---|---|---|
| 字体 | `A−` · 字号 · `A+` · 字体胶囊 | 14–26 步长 1，端点禁用；字体胶囊循环 霞鹜文楷 → 宋体 → 黑体；默认 18 / 霞鹜文楷 |
| 行距 | 4 个线距图标 +「更多间距」 | 1.5 / 1.8 / 2.0 / 2.3×；当前值就近语义高亮 + 选中态不只靠色；「更多间距」→ Spacing 子页 |
| 主题 | 5 色点（默认浅色 / 暖黄 / 青绿 / 深灰 / 纯黑）+「更多背景」 | 34dp 视觉；命中 ≥44/48；选中 2dp 环 + 勾；**白 / 浅色主题点必须用 `border.control` ≥3:1 边界，不能用 1dp `line` 淡线**；读屏含名称与选中；「更多背景」→ Backgrounds 子页 |
| 详情 |「翻页方式 ▸」+「更多设置 ▸」 | 左显示**当前模式名**（默认仿真翻页）；→ PageModes / MoreSettings 子页 |

- 不加「自动阅读 / 听书 / 笔记」等未实现入口；不造假开关。所有 pill / 色点 / 图标按钮视觉 34–40dp，需外扩命中到 ≥44dp（推荐 48）。
- 行内修改即时生效、仅本书（当前仅内存）；无确认 / 应用。200% 字体不裁切、可换行 / 滚动。

### 10.4 全屏 `ReaderSubpage` 与返回层级

- **不是 sheet**：全屏 `tone.bg` 实底、safeDrawing；顶栏 44dp ‹ + 标题 19sp 600 + 1dp `tone.line`；内容纵向滚动（20dp 边、上 12 / 下 24）；盖在 chrome 之上；底层 chrome / 正文拦截点按且对读屏 / Tab 顺序 inert；返回后焦点回触发控件。
- 返回 / 系统 Back **只关当前这一层**；父 `chromePanel` 与 chrome 可见状态保留。
- 只有 5 个：**间距设置**（5 滑杆：1.30–2.40× / 0–1.4em / 上 16–48 / 下 24–64 / 左右 16–40dp，恢复默认）、**翻页方式**（5 选一；420 / 280 / 280 / 0 / 280ms）、**阅读背景**（5 主题 + 名称 + 勾）、**更多设置**（进度显示 / 范围 / 格式、音量键、全屏、系统状态栏、恢复默认）、**护眼模式**（§10.5）。
- **Back 分层（一次只走一层）**：① 系统授权 / 设置页由系统处理 → ② ModalBottomSheet 关闭 → ③ ReaderSubpage 关闭并回到父 panel → ④ chrome 可见则关 chrome + Center → ⑤ chrome 隐藏则离开阅读器。返回箭头与系统 Back 同序；不得误翻页或改进度。

### 10.5 护眼模式组件（悬浮滤镜，不是主题）

- UI：亮度面板行（§10.3）+ 子页：标题说明 → Switch → 权限说明 → 滑杆 1000–6000K / 默认 **1500K**、蓝光 0–80% / 默认 **25%**、背光削弱 0–40% / 默认 **5%** → 「恢复默认」（回三默认值并**关闭**，需写明）→ AAO / Cochrane 2023 非医疗免责声明。
- Switch：`Settings.canDrawOverlays` → 已授权才启用；未授权 Toast + `ACTION_MANAGE_OVERLAY_PERMISSION`（包 URI），返回且已授权才 enabled=true；拒绝保持关闭。
- 窗口：`TYPE_APPLICATION_OVERLAY` / 旧 `TYPE_PHONE`；MATCH_PARENT；`NOT_FOCUSABLE | NOT_TOUCHABLE | LAYOUT_IN_SCREEN | LAYOUT_NO_LIMITS | LAYOUT_INSET_DECOR`；TRANSLUCENT；不抢输入。
- 生命周期：ON_START apply / ON_STOP 移除 / 设置变化 update / dispose 再移除；仅 app 前台；addView 失败须回滚开关并说明（当前实现待修）。
- **不是绿主题**：不改 `style.tone`；「青绿」是主题；「夜间」是纯黑主题；护眼与它们独立可叠加。不改系统亮度 / 色温；是视觉近似 + 亮度压暗，不是医疗设备。
- 无障碍：Switch 名称 / 状态 / 权限原因；滑杆值 / 单位；声明可见；减少动效不适用（非动画）。


### 10.6 点按区与验收要点

- `edge = clamp(0.10 × W, 44dp, 72dp)`；`x ≤ edge` 上一章、`x ≥ W−edge` 下一章、`edge < x < 0.34W` 上一页、`0.34W ≤ x ≤ 0.66W` 开合 chrome、`0.66W < x < W−edge` 下一页。例：360dp → 44dp（min）；600dp → 60dp；720dp+ → 72dp（max）。首 / 末章 no-op；拖拽 56dp 独立；子页 / sheet / 授权页不穿透；护眼 overlay 不抢点；无障碍另有按钮 / 滑杆 / 音量键 / 键盘。
- 验收：白底最终 token 与对比度已验；ContinueCoverCard / BookTile / BookCover 齐备且 1dp 分层；三态 chrome + 再点还原；四行快捷设置且不造假入口；五子页 + 返回层级；护眼默认值 / 权限 / 生命周期 / 非绿主题 / 免责声明；过渡 140–180ms + reduce-motion；点按区 360 / 600 / 720dp；双内容两轨不混。真实读屏与帧时间仍待实测，不写成已通过。

---

> 第五轮变更记录：2026-12-24 晚，design-docs-sync。新增 M1 封面网格组件、内联 chrome 状态机、快捷设置四行、全屏子页与返回层级、护眼悬浮滤镜契约；色值待静态分析后定。
