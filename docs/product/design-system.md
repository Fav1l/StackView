# 漫栈 MangaStack · 设计系统（M1 实现基线）

> **2026-12-25 凌晨 第十一轮：全部移植 PTQFlipper** — 5 个 MIT 源文件整库入库；`PagedChapterReader` mode0 走 `PtqMode0Reader`（PTQBookPageView state/config/contents/onTurnPageRequest/tapBehavior/dragBehavior）。第十轮 clean-room 贝塞尔为历史。

> **2026-12-25 凌晨 第十轮：改用贝塞尔** — 用户指示 mode0 从 iReader 圆柱改成 clean-room `PageCurlBezierRenderer`（`PageCurlBezier.kt`）；第 8–9 轮的 cylinders/实测数字为历史，见 README 第十轮与 [开源核对](../research/pageturn-open-source-review.md)。

> **2026-12-24 晚·第九轮补记（Android 工作区）**：mode 0 时长 / 阈值已实测并进入代码——**tap 250ms**（249.5ms 总 / 232.9ms 稳）、**release 133ms LinearEasing**（264→0 66.7ms 线性 R²=.992 + 50ms 阴影淡出）、**取消 18% 阈值**（mode 0 所有 drag 都 complete）、阴影用 theme bg RGB。此前 §13.4 / §15.5 的「时长 / 阈值未知、420ms、≥18%」说法按 **§13.7 / §15.8** 更正；zone→anchor 表已解但几何未闭环，不得称 validated。见 [round5-design-sync.md](round5-design-sync.md) §13.7 / [immersive-reading.md](immersive-reading.md) §15.8。

> **2026-12-24 23:55 第八轮（Android 工作区，未提交）**：mode 0 仿真翻页已从 MIT `PageCurlWaveRenderer` 换为 `PageCurlCylinderRenderer`（`PageCurlCylinder.kt`；iReader native 恢复公式 + MuMu 60fps 实测构建的 iReader-style cylindrical curl，**不是 complete port / 不是 pixel-identical**）；其他 4 个模式不变，额外 3 种仍隐藏。**2026-12-24 23:50 用户选定 Logo：A「破格 OFF-GRID」**（旧 D）；App 已用 A，C「出格」及其他候选归档。见 [Logo 选项板](../brand/stackview-logo-options.md)。**Windows 仍第六轮；app 壳层 P0 仍下一轮。** 详见 [round5-design-sync.md](round5-design-sync.md) §13 与 [immersive-reading.md](immersive-reading.md) §15。

> **2026-12-24 22:55 第七轮（Android 工作区，未提交）**：阅读菜单 / 背景 / 翻页更新，以下旧说法作废——更多背景 5 主题 / 28 色、快捷 5 预设（暖黄 / 青绿 / 深灰 / 纯黑）、夜间 = 纯黑、翻页 8 种、翻页方式全屏子页、阅读 chrome 140–180ms。现为：更多背景 = 字体 19 + 背景 19 两组独立色盘（自动最高对比字色 / 实时对比读数 / 恢复纸白）；快捷 5 预设 = 纸白 / 羊皮纸（纹理）/ 米灰 / 护眼绿 / 夜墨（纯黑仍可经 `#000000` 到达；夜间 = 纸白 ↔ 夜墨）；主翻页列表回到掌阅五选、选择器改底部 `PageModeSheet`；chrome 200ms / 内部换面板 300ms；书边效果可关、chrome 收起时全幅贴边；新增 `ReaderGlyphs` 与草稿 `StackViewMark`「出格 OUT OF FRAME」。**app 壳层对齐（设置→我的、书源管理、书架头、底栏、空书架 crash）是下一轮、未做；Windows 仍第六轮。** 详见 [round5-design-sync.md](round5-design-sync.md) §12 与 [immersive-reading.md](immersive-reading.md) §14。

> **2026-12-24 22:05 修改：** 最终色值与纸页边缘已定（纸白 #F6F5F3 / #3A3938；UI #F7F7F7 / #FCFCFC / #E5E5E4）；见 [round5-design-sync.md](round5-design-sync.md) §11 与 [静态逆向报告](../research/ireader-background-static-analysis.md)。本文件早前“色值待静态分析”的附录以该节为准；翻页为 8 种 + 跟手 + 跨章动画。

> ⚠️ **部分保留（2026-12-24）。** 色彩 / 对比度 / 间距 / 无障碍基础仍适用；D 主标已作废。小说正文排版、阅读主题与版心以 [小说排版规范](novel-typography.md) 为准；漫画组件与截图不再代表当前产品。
>
> **第五轮（2026-12-24 晚）**：暖纸底 / 默认阅读浅色主题的色值暂停交付，待掌阅逆向静态分析后给定；motion 140–180ms、点按区等设计增补见文末 **§12** 与 [第五轮设计同步](round5-design-sync.md)。产品是**漫画 + 小说双内容**，不再「仅小说 / 漫画组件不代表当前产品」。

> 版本：v1.0 · 2026-12-24 · 状态：M1 实现依据（评审稿）
> 负责人：design-system-architect（task-6）
> 上游依据：[体验宪章](experience-charter.md) · [品牌方向决定](brand-direction.md) · [品牌第二轮探索](../research/brand-explorations.md) · [多源适配契约](../research/source-contract.md) · [路线图](../roadmap.md)
> 视觉锚点：M0 的纸 `#F4F0E7`、墨 `#191C19`、朱 `#D95C36` 与第二轮 D「破格」/ E「页签」（[Windows 壳](../../apps/windows/src/paint.rs)、[Android 主题](../../apps/android/app/src/main/kotlin/app/stackview/reader/ui/theme/Theme.kt)）。
> 配套：[组件规范](components.md)；图标系统与功能规范为 M1 并行交付物。
> 范围：颜色、字阶、间距、圆角、描边与阴影、动效、状态语义、双端平台差异、无障碍门槛、token 命名与本地实现边界。**不含**屏幕流程、图标造型、最终 Logo / 字标。

## 0. 读法与优先级

- **这是数值权威**：颜色只写 `color.*` 等语义 token，组件文档只引用 token，不在 Win32 / Compose 里另写十六进制值。语义 token 的值以本文为准；组件行为以 [组件规范](components.md) 为准；屏幕流程以功能规范为准；品牌主标/字标以 [品牌方向决定](brand-direction.md) 为准。
- **三层 token**：`brand.*` 是品牌原料（仅品牌图形与插画直接引用）→ `color.*` / `type.*` / `space.*` 是语义层（组件只能引用这一层）→ 组件私有别名（如 `button.primary.bg` 指向 `color.action.primary.bg`）。
- **事实边界**：本文的对比度数值按 WCAG 2.x 相对亮度公式在 2026-12-24 计算并保留两位小数；这不是真机或读屏器实测。Windows Narrator/NVDA、Android TalkBack、III 级中文 IME、系统高对比度与 200% 字体缩放仍是 M1 的验证项，未写成“已通过”。
- **方言控制**：M0 的 `#D95C36` 橙底白字（3.64:1）与 `#73776E` 次墨（4.02:1）不满足正文 4.5:1，本版已在保留原色相的前提下修订；完整差异见 §1.3。旧 M0 常量不得绕过 token 直接复用为文字/主按钮颜色。

## 1. 设计原则：五个词如何变成硬约束

| 原则 | 用户应感到 | 设计系统里的硬约束（可验收） |
|---|---|---|
| **Flash** | 先有回应，再完成 | 按下 100ms 内必有可见状态；hover 120ms；先显示本地内容再补网络；已有内容时刷新不换骨架；命中缓存不做淡入；任何动画不得阻塞首次可交互。 |
| **Lite** | 少，是具体的决定 | 单一强调色；阅读背景仅 4 个固定选项；每屏最多 1 个主操作；装饰色仅琥珀/金且受限使用；不用渐变、辉光、玻璃拟态；4 类动效之外默认无动效。 |
| **Aesthetic** | 纸、墨、一点柿橙 | 暖纸底 + 近黑墨 + 朱红点色（约 85 / 10 / ≤5 的面积感）；4px 网格；8 级字阶；16 圆角卡片；3:4 封面不变形；内容卡片靠表面色差 + 1px 细线分层。 |
| **Craft** | 失败、边缘、无障碍是主流程 | 空 / 加载 / 部分失败 / 全失败 / 离线 / 未解锁都有状态设计；错误文案回答“发生了什么 / 内容还在吗 / 下一步”；Windows 全键盘路径；Android 44–48dp 目标；2+2 焦点环；减少动效；对比度门槛见 §9。 |
| **Innovation** | 只拿走一步、一个等待或一个选择 | 入栈不弹确认（5s 撤销）；继续读 1 次点击直达；D「出格」只作为当前项/入栈反馈；章末用「章缝」停一下；不为创新新增控制条或设置。 |

### 1.1 品牌 D / E 到界面语言

| 品牌资产 | 在界面中的角色 | 允许的落点 | 禁止 / 失败条件 |
|---|---|---|---|
| **D「破格 OFF-GRID」** | 唯一主品牌母题 | 应用图标、启动（≤450ms）、空书架/空态、当前项「出格」、入栈反馈、封面缺失的格位 | 不加字母、不放进圆角方块里再组合、不改成渐变/描边/3D；不把 D 降格成通用功能图标。 |
| **E「页签 THUMB INDEX」** | 辅助索引语言（不入主标） | 书架分类 / 筛选的选中页签、目录与进度的页签形标记、空态辅助图形 | 不与 D 组合成一个新标；不把三签颜色当作可读性的唯一编码；不在启动页抢占 D。 |
| **纸 / 墨 / 朱** | 基色 | 全局画布、文字、主操作、选中、阅读进度 | 不引入蓝/紫/粉等第二强调色相；朱不用于装饰性大块；不用大面积渐变。 |
| **琥珀 `#EBA24E` / 金 `#F5BC6A`** | 品牌「后页」与仪式时刻 | D 的后页、启动、阅读器底部进度、章末小标记 | 不用于一般按钮、普通选中态、警告语义；不用于小号正文（对比度不足）。 |
| **空位 Slot** | 状态母题（`color.bg.slot`） | 空书架插画、未读槽位、封面缺失时的 3:4 格位 | 不当成错误/损坏；不加重描边；一屏最多出现一次主空位插画。 |
| **出格 Off-grid** | 选中与入栈母题 | 当前项左侧 3 DIP 朱条（1 DIP 内缩）；hover 时 ≤2 DIP 右让；入栈时 120ms 收拢 | 不做布局位移（只用 transform）；不循环；不拿来当进度条。 |
| **页签 Tab** | 分类/索引导航母题 | 选中页签向前探出 2 DIP；三级页签色仅配文字与形状 | 不用 E 做品牌主标；不让页签成为唯一状态线索。 |

**主标使用**：D 以 16 / 24 / 32px 三档使用（见 [品牌第二轮探索 §8.3](../research/brand-explorations.md)）；UI 内默认 24 DIP（rail 头部 32 DIP 留给启动/空态），四周留白 ≥ 标记宽度的 25%，不加阴影、不加圆角容器、不改色。深色环境用品牌给出的深色版（两格改纸白、空位深灰、朱叠保持朱 + 琥珀），不得直接把浅色版反相。

### 1.2 第一眼与惊喜时刻（由本文给出时长，组件规范给出行为）

1. **冷启动**：D 的「两格落位 → 空位微亮 → 朱叠滑出 → 琥珀后页跟随」，总时长 ≤450ms；可点击/按键跳过；一次会话只播一次；减少动效时直接静态。
2. **首次入栈**：封面轻微向栈内收拢 120ms + 按钮「已入栈」+ 底部 5s「已入栈 · 撤销」；第一次可加一句「第一本，栈开始长起来了。」，之后不再重复。
3. **当前项出格**：朱条/页签 120ms 滑入；不重排列表、不弹跳。
4. **章末**：滚到章末才出现 `ChapterEndCard`（本话完 + 下一话 + 一个主按钮），绝不自动跳话、不弹窗。
5. **空书架**：D 的两墨格 + 空位，配一句「你的栈还空着。找到第一本，就从这里开始。」；不摆假数据卡、不放轮播。

### 1.3 对 M0 / 体验宪章 v0.2 初稿的定稿修订

保留：暖纸、近黑墨、朱、rail、绿 / 琥珀软底、16 圆角卡片、胶囊主按钮、约 232 DIP 的 Windows rail；保留 M0 的“纸—墨—一点柿橙”方向。以下是为可达性、可实施性做的明确修订：

| M0 / 初稿值 | 问题 | 本版定稿 |
|---|---|---|
| 次墨 `#73776E` 作正文 | 纸 4.02:1、卡 4.38:1，未达 4.5:1 | `color.text.secondary #555A52`（纸 6.22、卡 6.78）；`brand.muted #73776E` 只留作装饰，不作正文 |
| 朱 `#D95C36` + 纸字作主按钮 | 3.64:1，未达 4.5:1 | 主按钮底 `#B54725` + `#FCFAF5` = 5.17:1；`#D95C36` 只作 `color.accent.default` 图形/选中色 |
| 绿 `#3D7A59` 作成功文字 | 软底 4.23:1、纸 4.47:1 | 成功文字 `#2F6548`（5.67 / 6.00）；`#3D7A59` 作图标与实心 `solid` |
| 琥珀 `#9A6A22` 作警示文字 | 软底 3.86:1、纸 4.14:1 | 警示文字 `#7C5419`（5.49 / 5.88）；`#9A6A22` 作图标与实心 `solid` |
| 中英混排加 0.15–0.25em 字距 | 破坏中文阅读节奏 | 中文 0 字距；仅西文 overline 加 0.08em；中英之间用半角空格 |
| 暗色只给 3 个值 | 无法直接实现 | 完整暗色语义 token（§2），并新增高对比度、阅读器专用色（§2.5） |
| 墨 `#191C19` 与 `#1F211D` 混用 | 角色不清 | `#1F211D` = 默认正文 `color.text.primary`；`#191C19` = 强标题 / rail 的 `color.text.strong` 与 `color.bg.rail` |

## 2. 色彩系统

### 2.1 使用规则（先于数值）

- **一个色相做强调**：朱是唯一的操作/选中色；绿、赭黄、深红只表达成功/警示/危险。**不引入 info 蓝色**：信息与离线使用中性墨/纸 + 图标与文字。
- **朱的三种用法**：`color.accent.default`（线条、选中条、进度填充、图形；不得作正文小字）→ `color.accent.text`（链接、文字按钮、小号强调；全部底色 ≥4.5:1）→ `color.action.primary.bg`（仅主按钮填充；= 深朱 `#B54725`，不是 `#D95C36`）。
- **`brand.amber` / `brand.gold` 不承担语义状态**：它们只出现在品牌图形、启动、阅读器进度与章末；状态警示用 `color.status.warning.*`（赭黄系）。
- **`color.border.subtle` 只做装饰分隔**（1.26:1）。任何需要用边界识别可操作控件的地方，一律用 `color.border.control`（≥3:1）；输入框、checkbox、switch、滑块、次要按钮均属此类。
- **颜色不是唯一线索**：选中项配 3 DIP 朱条 + 600 字重；错误/离线/锁定配文字与图标；链接在正文段落内加下划线；进度有数值文本。
- **透明度只用于两类**：状态层（hover/pressed 5–11%）与模态 scrim。内容表面与文字一律用实色；禁止用 alpha 混出“大概能读”的正文。
- **面积配比**：纸/表面约 85%，墨约 10%，朱及辅助暖色 ≤5%；一个视口通常只允许 1 个实心主按钮（其余用 secondary / quiet）。
- **图标**：`fill=none; stroke=currentColor`（见图标系统），颜色继承 `color.text.*` 或所在按钮的前景色；不得给图标单独上强调色，除非它就是状态图标。

### 2.2 品牌原料 `brand.*`（只给品牌图形/插画引用）

| token | 值 | 说明 |
|---|---|---|
| `brand.paper` | `#F4F0E7` | 暖纸，品牌底 |
| `brand.paper-deep` | `#ECE6D8` | 纸深一档 |
| `brand.card` | `#FCFAF5` | 卡片纸白 |
| `brand.ink` | `#191C19` | 品牌墨、rail 底、强标题 |
| `brand.ink-body` | `#1F211D` | 阅读正文墨（M0 INK） |
| `brand.vermilion` | `#D95C36` | 朱，D 前页、accent 图形 |
| `brand.vermilion-deep` | `#B54725` | 深朱，主按钮底 |
| `brand.amber` | `#EBA24E` | D 后页 / 启动的暖琥珀 |
| `brand.gold` | `#F5BC6A` | D 金边、阅读器进度 |
| `brand.slot` | `#ECE5D7` | D 的空位暖灰 |
| `brand.muted` | `#73776E` | M0 原 MUTED；仅装饰，**不作正文** |
| `brand.faint` | `#A3A69C` | M0 原 FAINT；仅装饰，**不作文字** |

### 2.3 语义 token：浅色（Light）与深色（Dark）

**背景 / 边框**

| token | Light | Dark | 用途 |
|---|---|---|---|
| `color.bg.canvas` | `#F4F0E7` | `#121412` | 应用画布、页面底 |
| `color.bg.surface` | `#FCFAF5` | `#1B1D1A` | 卡片、输入框静止、菜单、表面卡 |
| `color.bg.sunken` | `#ECE6D8` | `#0C0E0C` | 凹区、骨架底、禁用的填充、并排分隔 |
| `color.bg.slot` | `#ECE5D7` | `#2A2621` | D「空位」母题（空书架 / 未读槽 / 封面缺失） |
| `color.bg.rail` | `#191C19` | `#0E100E` | Windows 左栏、深色强调块 |
| `color.bg.rail-raised` | `#2A2E29` | `#1F221E` | rail 选中行底 |
| `color.bg.selected` | `#F8E7DE` | `#342720` | 选中行 / 当前章节 / 已选筛选项的底 |
| `color.bg.hover` | `rgba(31,33,29,0.05)` | `rgba(242,238,228,0.06)` | 中性表面的 hover 叠加层 |
| `color.bg.pressed` | `rgba(31,33,29,0.09)` | `rgba(242,238,228,0.11)` | 按下叠加层 |
| `color.bg.overlay` | `rgba(18,20,18,0.48)` | `rgba(0,0,0,0.62)` | 模态 scrim（Sheet / Dialog） |
| `color.bg.toast` | `#191C19` | `#2B2E2A` | Toast 底 |
| `color.border.subtle` | `#DED7C8` | `#2E332C` | 装饰性分隔、卡片细线（不作控件边界） |
| `color.border.control` | `#7F8479` | `#6B7265` | 输入框 / 次要按钮 / 分组边界（≥3:1） |
| `color.border.strong` | `#5A5F57` | `#8A9083` | 需要更强划分的边界（段落、卡组） |
| `color.border.on-rail` | `#343A33` | `#2A2E29` | rail 内的装饰分隔 |

**文字**

| token | Light | Dark | 用途 |
|---|---|---|---|
| `color.text.primary` | `#1F211D` | `#F2EEE4` | 默认正文、列表主文字、控件文字 |
| `color.text.strong` | `#191C19` | `#FCFAF5` | h1/h2/卡片标题、需要更强的强调 |
| `color.text.secondary` | `#555A52` | `#B5B7AC` | 说明、次级元数据、未选中导航 |
| `color.text.tertiary` | `#636860` | `#93978B` | 来源、时间等非关键元数据（≥4.5:1） |
| `color.text.disabled` | `#8A8E83` | `#666B61` | 仅禁用态文字（WCAG 豁免；不得承载必要信息） |
| `color.text.on-rail` | `#F2EEE4` | `#F2EEE4` | rail / 深色块上的文字 |
| `color.text.on-rail-muted` | `#9DA397` | `#9DA397` | rail 上的次级文字 |
| `color.text.on-toast` | `#F2EEE4` | `#F2EEE4` | Toast 文字与操作 |
| `color.text.on-accent` | `#FCFAF5` | `#121412` | 任何实心强调填充（主按钮、危险按钮、实心标签）上的文字 |

**强调、操作、焦点**

| token | Light | Dark | 用途 |
|---|---|---|---|
| `color.accent.default` | `#D95C36` | `#E8734E` | 朱色图形、选中条、进度填充；**不作小字** |
| `color.accent.text` | `#AD4321` | `#F08763` | 文字按钮、链接、小号强调；全部浅/深底 ≥4.5:1 |
| `color.action.primary.bg` | `#B54725` | `#E8734E` | 主按钮静止底（配 `color.text.on-accent`） |
| `color.action.primary.bg.hover` | `#A13D1F` | `#F08763` | 主按钮 hover（仅 Windows 指针） |
| `color.action.primary.bg.pressed` | `#8F351C` | `#D95C36` | 主按钮按下 |
| `color.action.secondary.bg` | `#FCFAF5` | `#1B1D1A` | 次要按钮底（= surface） |
| `color.action.secondary.border` | `#7F8479` | `#6B7265` | 次要按钮 1px 边（= border.control） |
| `color.action.danger.bg` | `#A33A22` | `#D86B54` | 仅确认对话框中的危险主按钮 |
| `color.action.danger.bg.hover` | `#8C301D` | `#E6806A` | 危险按钮 hover |
| `color.action.danger.bg.pressed` | `#782717` | `#CE644D` | 危险按钮按下（与 ink 字 4.90:1） |
| `color.focus.ring` | `#AD4321` | `#F5BC6A` | 焦点环（2 DIP + 2 DIP offset；形成 3:1 以上） |
| `color.focus.ring.on-dark` | `#F5BC6A` | `#F5BC6A` | rail、Toast、阅读器控件等深色/反色表面上的焦点环 |

**语义状态**（`fg` 用于文字/图标，`bg` 用于软底提示，`solid` 用于实心点/大图标/描边；不得用 `bg` 当按钮填色配 `fg` 文字——需要按钮时用 fg 作文字 + 透明底，或用 `action.danger.*`）

| token | Light | Dark | 用途 |
|---|---|---|---|
| `color.status.success.fg` | `#2F6548` | `#8ED0A8` | 成功文字 / 成功图标 |
| `color.status.success.bg` | `#E2EDE2` | `#1D2F24` | 成功软底 |
| `color.status.success.solid` | `#3D7A59` | `#5BA77D` | 成功实心点 / 条形 / 图标（非文字） |
| `color.status.warning.fg` | `#7C5419` | `#EFC078` | 警示文字 / 部分失败 / 限流 / 未解锁提示 |
| `color.status.warning.bg` | `#F2E8CF` | `#342A18` | 警示软底 |
| `color.status.warning.solid` | `#9A6A22` | `#D19A43` | 警示实心点 / 图标（非文字） |
| `color.status.danger.fg` | `#A33A22` | `#F49B86` | 危险/失败文字、错误图标 |
| `color.status.danger.bg` | `#F7E2DA` | `#3B211B` | 危险/失败软底 |
| `color.status.danger.solid` | `#A33A22` | `#D86B54` | 危险实心点 / 图标（非文字） |

### 2.4 对比度证据（关键配对，实算）

计算方式：WCAG 2.x 相对亮度；2026-12-24。门槛：正文 4.5:1，非文本/大号 3:1。

| 配对 | Light | Dark |
|---|---|---|
| `text.primary` on `bg.canvas` | 14.27 | 15.98 |
| `text.primary` on `bg.surface` | 15.56 | 14.65 |
| `text.strong` on `bg.canvas` | 15.12 | 17.74 |
| `text.secondary` on `bg.canvas` / `bg.surface` | 6.22 / 6.78 | 9.11 / 8.35 |
| `text.tertiary` on `bg.canvas` / `bg.surface` | 5.02 / 5.47 | 6.21 / 5.69 |
| `accent.text` on `bg.canvas` / `bg.surface` / `bg.sunken` | 5.13 / 5.59 / 4.69 | 7.36 / 6.75 / — |
| `text.on-accent` on `action.primary.bg` / hover / pressed | 5.17 / 6.29 / 7.47 | 6.16 / 7.36 / 4.88 |
| `text.on-rail` / `on-rail-muted` on `bg.rail` | 14.84 / 6.65 | 16.49 / 7.39 |
| `status.success.fg` on `status.success.bg` | 5.67 | 7.91 |
| `status.warning.fg` on `status.warning.bg` | 5.49 | 8.37 |
| `status.danger.fg` on `status.danger.bg` | 5.29 | 6.96 |
| `accent.default` on `bg.canvas` / `bg.surface`（非文本 3:1） | 3.34 / 3.64 | 6.16 / 5.65 |
| `border.control` on `bg.canvas` / `bg.surface`（非文本 3:1） | 3.37 / 3.67 | 3.72 / 3.41 |
| `focus.ring` on `bg.canvas`（非文本 3:1） | 5.13 | 10.83 |
| `text.primary` on `bg.selected` | 13.51 | 12.44 |
| `accent.text` on `bg.selected` | 4.85 | 5.73 |

> 注：`accent.default` 在 `bg.sunken` 上为 3.05:1，刚刚过 3:1；只能用于图形，且不要在 sunken 上放细小图标。`text.disabled`（2.94 / 3.39）只用于禁用态，WCAG 豁免；仍须配图标/说明。未列出的新配对上线前必须补算。

### 2.5 高对比度（HC）覆盖

触发：Windows 系统高对比度（`SPI_GETHIGHCONTRAST`）或 Android `isHighContrastText` / 高对比度主题；用户设置只选「跟随系统 / 开 / 关」。HC 不再沿用品牌暖色，按系统明暗二选一：HC-Light 或 HC-Dark。所有正文 ≥7:1；控件边界 ≥3:1；不使用透明度表达状态（实色/2px 边框）；取消阴影；链接加下划线；焦点环 3 DIP；禁用态改虚线 2px 边 + `text.disabled`，不再用 0.4 透明度。

| token 组 | HC-Light | HC-Dark |
|---|---|---|
| `bg.canvas` / `bg.surface` | `#FFFFFF` | `#000000` |
| `bg.sunken` / `bg.slot` | `#F2F2F2` / `#E6E6E6` | `#0A0A0A` / `#262626` |
| `bg.rail` / `bg.rail-raised` | `#000000` / `#1A1A1A` | `#000000` / `#1A1A1A` |
| `bg.selected` | `#FFE9E2` | `#332400` |
| `bg.hover` / `bg.pressed` | `rgba(0,0,0,.08)` / `.14` | `rgba(255,255,255,.12)` / `.20` |
| `bg.overlay` | `rgba(0,0,0,.60)` | `rgba(0,0,0,.80)` |
| `bg.toast` / `text.on-toast` | `#000000` / `#FFFFFF` | `#1A1A1A` / `#FFFFFF` |
| `text.primary` / `text.strong` | `#000000` | `#FFFFFF` |
| `text.secondary` / `text.tertiary` | `#1F1F1F` / `#333333` | `#E8E8E8` / `#D0D0D0` |
| `text.disabled` | `#595959` | `#8C8C8C` |
| `text.on-rail` / `text.on-rail-muted` | `#FFFFFF` / `#E6E6E6` | `#FFFFFF` / `#D0D0D0` |
| `text.on-accent` | `#FFFFFF` | `#000000` |
| `border.subtle` / `border.control` / `border.strong` | `#767676` / `#000000` / `#000000` | `#8C8C8C` / `#FFFFFF` / `#FFFFFF` |
| `border.on-rail` | `#A6A6A6` | `#B3B3B3` |
| `accent.default` / `accent.text` | `#8F260A` | `#FFD24A` |
| `action.primary.bg` / hover / pressed | `#8F260A` / `#6F1805` / `#5A1203` | `#FFD24A` / `#FFE08A` / `#E6B93F` |
| `action.secondary.bg` / border | `#FFFFFF` / `#000000` | `#000000` / `#FFFFFF` |
| `status.success.fg` / `warning.fg` / `danger.fg` | `#1B5E3C` / `#7A4A00` / `#9B1C1C` | `#8FE3B3` / `#FFD27A` / `#FF9C8A` |
| `status.*.bg` | `#FFFFFF` | `#000000` |
| `status.*.solid`（只作图标/点） | 同对应 fg | 同对应 fg |
| `focus.ring` / `focus.ring.on-dark` | `#000000` / `#FFD24A` | `#FFD24A` / `#FFD24A` |

HC 下：危险操作按钮改为「透明底 + 2px `status.danger.fg` 边 + `status.danger.fg` 文字」；状态卡去掉软底，改为画布底 + 2px 状态色边；所有控件边界 2px；scrim 遮罩保持不透明深色。HC 的阅读器规则见 §2.6。

### 2.6 阅读器专用 token（不受应用主题的配色影响）

阅读器优先保证“图像和长时间阅读”，界面壳仍用纸 / 墨，不用主题的绿色或警示色干扰画面。阅读背景是用户可选项（默认跟随应用明暗）：纸 / 墨 / 纯黑 / 纯白；全局记忆，不按书记忆，不做自定义色盘。

| token | 值 | 说明 |
|---|---|---|
| `reader.bg.paper` | `#F4F0E7` | 纸；浅色主题的默认阅读底 |
| `reader.bg.ink` | `#121412` | 夜墨；深色主题的默认阅读底 |
| `reader.bg.black` | `#000000` | 纯黑（OLED / 全黑环境） |
| `reader.bg.white` | `#FFFFFF` | 纯白（强光环境） |
| `reader.chrome.bg` | `#121412` @ 92%（叠在页面上） | 顶部/底部控件条；任何阅读底上都统一 |
| `reader.chrome.fg` | `#F2EEE4` | 控件文字与图标（叠在最亮页面上仍 ≥12:1） |
| `reader.chrome.muted` | `#B5B7AC` | 次级控件文字 |
| `reader.chrome.hover` | `rgba(242,238,228,0.12)` | 控件 hover/焦点底 |
| `reader.chrome.pressed` | `rgba(242,238,228,0.20)` | 控件 pressed 底 |
| `reader.chrome.line` | `rgba(242,238,228,0.18)` | 控件内分隔线 |
| `reader.progress.fill` | `#F5BC6A` | 阅读器底部进度填充（金，品牌后页色） |
| `reader.progress.track` | `rgba(242,238,228,0.24)` | 阅读进度轨道 |
| `reader.placeholder.light` | `#ECE6D8` | 纸/白底上的页面加载占位 |
| `reader.placeholder.dark` | `#242824` | 墨/黑底上的页面加载占位 |
| `reader.error.fill` | `rgba(18,20,18,0.72)` | 页内失败提示底（叠图） |

**HC 阅读器**：阅读背景只提供纯白 `#FFFFFF` 与纯黑 `#000000` 两档；`reader.chrome.bg` 改为不透明 `#000000`，`reader.chrome.fg` 为 `#FFFFFF`，`reader.progress.fill` 为 `#FFD24A`，焦点环 3 DIP `#FFD24A`；`reader.chrome.muted` 用 `#E6E6E6`。

**阅读底对比**：纸 / 白底用 `reader.placeholder.light` + `color.border.subtle`；墨 / 黑底用 `reader.placeholder.dark` + `reader.chrome.line`。控件条始终用 `reader.chrome.*`，不随阅读底换色（这样任何页面颜色下都能保证对比度）。

---
## 3. 字体与排印

### 3.1 字体族（平台本地实现）

| 用途 | Windows（DirectWrite） | Android（Compose） | 说明 |
|---|---|---|---|
| UI 正文 / 控件 / 标题 | 首选 `Microsoft YaHei UI`；回退 `Microsoft YaHei` → `Segoe UI` → `Yu Gothic UI`；缺字走 DirectWrite 系统 fallback | `FontFamily.SansSerif`（系统 sans；实际为 Noto Sans CJK / 厂商字体） | 两端都不打包 CJK 字体；不为 UI 下载字体；不改变系统字体设置 |
| 西文 / 数字 | 与中文同一 family 的拉丁字形；数字启用 `tnum`（`DWRITE_FONT_FEATURE_TAG_TABULAR_FIGURES`） | 同 family；`FontFeatureSetting("tnum")`；不支持时数字列用等宽容器 | 页码、进度、日期、容量都用等宽数字，避免跳动 |
| 品牌字标 | 自绘轮廓（另行设计），**不用系统字** | 同左 | 不能用系统字体伪造字标；见 [品牌方向决定](brand-direction.md) |

- 字号、字重、行高、字距都来自 `type.*` token；字体族与字形栅格化是平台本地实现。Windows 的 DirectWrite 要提交 `DWRITE_FONT_WEIGHT_NORMAL` (400) / `SEMIBOLD` (600)，locale 用 `zh-CN`（英文 overline 可 `en-US`）。Android 用 `FontWeight.Normal` / `FontWeight.SemiBold`。
- 不使用合成粗体 / 斜体；中文字体没有真斜体，需要强调时用 600 或 `text.strong`，不用 oblique。
- 默认字体缩放：Android 必须按 sp 跟随系统 `fontScale`（到 200%）；Windows 按 per-monitor DPI 缩放（DIP），M1 至少验证 100% / 150% / 200% DPI；系统无全局字体缩放 API，不假装跟随。

### 3.2 字阶（`type.*`）

| token | 字号 / 行高（DIP 或 sp） | 字重 | 字距 | 用途 |
|---|---|---|---|---|
| `type.display` | 34 / 40 | 600 | -0.01em | 仅首次空态 / 品牌时刻；一屏最多 1 处，不用于常规页标题 |
| `type.h1` | 30 / 38 | 600 | -0.01em | 页面标题（我的书架、搜索结果标题） |
| `type.h2` | 22 / 30 | 600 | 0 | 区块标题（在读、来源分组、章末「本话完」） |
| `type.h3` | 16 / 24 | 600 | 0 | 卡片 / 对话框 / Sheet 标题、阅读器章节名 |
| `type.body-lg` | 14 / 22 | 400 | 0 | 长描述、简介、空态主句、正文阅读段落 |
| `type.body` | 13 / 20 | 400 | 0 | 默认正文、列表主文字、控件文本、来源名 |
| `type.body-sm` | 12.5 / 18 | 400 | 0 | 次级说明、错误详情、输入 helper / error |
| `type.label` | 13 / 20 | 600 | 0 | 按钮、字段标签、标签页、选中项；不用于长文本 |
| `type.caption` | 11.5 / 16 | 400 | 0 | 来源、更新时间、话数等元数据；不承载唯一关键信息 |
| `type.overline` | 10 / 14 | 600 | +0.08em | 仅少量西文 eyebrow（全大写）；中文不使用；不承载必要信息 |

- **字重只用 400 / 600**；标题用 600，不用 700/800。正文不用 500（Windows DirectWrite 的 Medium 与 Android 的 Medium 表现不一，统一成两档避免漂移）。
- **行高是 token 的一部分**，不得在单个组件里改小；`type.body` 以下行高 ≥1.45×；标题 ≥1.2×。
- 字号最小值：承载理解或操作的内容 ≥12.5；`caption` 11.5 只给非关键元数据；`overline` 10 只做装饰/西文眉题。任何状态、错误、按钮文案都不得小于 12.5。
- **截断**：封面卡标题最多 2 行、章节行标题 1 行、按钮 1 行、正文默认不限（详情简介可展开 ≤3 行）；用省略号并在可访问名称中保留完整文本；不裁掉半个字，不把标题压在封面图内。
- **排版**：左对齐（中文无两端对齐）；正文段落最大约 36em；不人为加中文字距；中文标点用全角，省略号用 `…`（不是三个句点）；中英文之间用半角空格（“搜索 Source 12 条”），不使用 `letter-spacing` 代替。
- **强调**：优先 `type.label` / 600，或 `text.strong`；正文内链接用 `color.accent.text` + 下划线；不靠斜体或颜色单独强调。
- **数字与单位**：`9 / 24`、`第 9 / 24 页`、`12.4 MB`、`2026-12-24`；数字列右对齐或固定宽度；加载中的占位数字不改变最终宽度。
- **换行**：窄屏（360dp）按钮文字可换 2 行或改为竖排按钮；不允许关键操作被省略号截成不可辨。200% 字体缩放下所有文本必须换行/增高，不允许固定高度裁切。

## 4. 间距、圆角、布局与尺寸

### 4.1 间距（4px 基准，8px 节奏）

| token | 值（DIP / dp） | 典型用途 |
|---|---|---|
| `space.1` | 4 | 图标与短标签、紧密组内 |
| `space.2` | 8 | 控件内元素、chip 间距、按钮内图标间距 |
| `space.3` | 12 | 输入框左右内边距、紧凑堆叠 |
| `space.4` | 16 | 列表内边距、卡片紧凑 padding |
| `space.5` | 20 | Android 页面边距、卡片默认 padding |
| `space.6` | 24 | 卡片舒适 padding、区块内间距、网格 gap（Windows / 宽屏） |
| `space.8` | 32 | Windows 页面边距、区块间距 |
| `space.10` | 40 | 大区块呼吸 |
| `space.11` | 44 | 触控目标参考高度（不是常规间距） |
| `space.12` | 48 | 空态上下留白、移动端触控行高 |
| `space.16` | 64 | 首屏空态 / 启动后的片刻留白 |

旧名兼容（与 `design_tokens.rs` 初始稿一致）：`XS=space.1`、`SM=space.2`、`MD=space.3`、`LG=space.4`、`XL=space.6`、`XXL=space.8`。**不要自造 10 / 14 / 18 等间距**；1 DIP 只用于描边。

### 4.2 圆角（`radius.*`）

| token | 值 | 用途 |
|---|---|---|
| `radius.xs` | 4 | Tag、KeyCap、微型角标 |
| `radius.sm` | 8 | Tooltip、小容器、菜单项 |
| `radius.md` | 12 | 输入框、封面、图标按钮、小卡片 |
| `radius.lg` | 16 | 卡片、Dialog、Toast、浮层菜单 |
| `radius.xl` | 22 | Android Sheet 顶部两角、大型面板 |
| `radius.full` | 1024（等效胶囊） | 按钮、Chip、搜索框；不得用于卡片 |

嵌套规则：外 `radius.lg`（16）内 `radius.md`（12）或更小；封面（12）放在卡片（16）里；不要用圆角“套娃”多一层；`radius.0` 只允许用于表格内单元格/全宽分隔。品牌 D/E 的 6 单位小圆角只属于品牌图形，不替换 UI 圆角。

### 4.3 布局 token 与断点

| token | 值 | 说明 |
|---|---|---|
| `layout.window.min` | 960 × 640 | Windows 窗口最小尺寸；再小不承诺布局 |
| `layout.content.max` | 1200 | 内容最大宽；更宽时增加留白，不放大字号 |
| `layout.gutter.win` | 32 | Windows 页面左右边距；960–1119 用 24 |
| `layout.gutter.android` | 20 | Android 页面左右边距 |
| `layout.section.gap` | 32（Win）/ 24（Android） | 主要区块间距 |
| `layout.rail.width` | 232 | Windows 完整左栏 |
| `layout.rail.narrow` | 212 | Windows 960–1119 窄栏（仍是文本 + 图标，不做纯图标） |
| `layout.rail.tablet` | 96 | Android ≥720dp 的 NavigationRail 宽 |
| `layout.reader.max` | 840 | 连续滚动阅读列最大宽；居中；超出用背景留白 |
| `layout.detail.max` | 1120 | 详情两栏最大宽 |
| `layout.form.max` | 720 | 设置 / 表单 / 搜索输入区 |
| `layout.dialog.max` | 480 | Windows Dialog 最大宽 |
| `layout.sheet.max` | 640 | Android Sheet 最大宽（平板时居中） |
| `layout.popover.max` | 360 | Peek / 浮层最大宽 |
| `layout.toast.max` | 480 | Toast 最大宽 |
| `layout.cover.grid.min` | 152 | 封面网格最小列宽（3:4 时为约 203 高） |
| `layout.cover.gap` | 24（Win）/ 20（Android） | 封面网格列间距 / 行间距 |

**断点**：`bp.compact <720`；`bp.medium 720–1119`；`bp.wide ≥1120`。

- Windows：≥1120 用 232 左栏；960–1119 用 212 窄栏；内容区 `layout.content.max` 居中。左栏不折叠成汉堡，不隐藏导航。
- Android：<720 用底部导航（3–4 个顶层目的地）；≥720 用 96 宽左侧 NavigationRail；≥1120 可做列表 + 详情两栏（M2 可选）；导航目的地具体集合以功能规范为准。
- 影响布局的尺寸：卡片 padding 16/20/24（紧凑 / 默认 / 宽）；列表行高 Windows ≥48、Android ≥56；封面网格用 `auto-fill` 式列数：360dp 至少 2 列、480dp 3 列、720dp 4 列以上。
- 横向不支持滚动（除页带、缩略图条）；正文与按钮在 360dp 下不能溢出；网格在宽屏时最多 6 列，之后增加左右留白。

### 4.4 尺寸与命中目标

| token | Windows | Android | 说明 |
|---|---|---|---|
| `size.hit.win` | 32 DIP（指针） | — | 桌面指针的最小可点范围；紧凑工具条也不低于 32 |
| `size.hit.touch-min` | 44 DIP（触屏模式） | 44 dp 下限 | 两端触屏都不能低于 44；Android 目标 48 |
| `size.hit.android` | — | 48 dp | 主要触控目标；可视控件可小于它，但命中区必须补足 |
| `size.hit.wcag-min` | 24 × 24 | 24 × 24 | WCAG 2.5.8 绝对下限，仅例外使用，不作默认 |
| `size.control.win` | 36 DIP 默认 / 32 紧凑 | — | 输入框、按钮、下拉、分段控件 |
| `size.control.android` | — | 48 dp | 输入框、按钮；小控件用 44 命中区包裹 |
| `size.button.win` | 36 默认 / 44 CTA | — | 主/次按钮同高；CTA 用在空态/详情主按钮 |
| `size.button.android` | — | 48 默认 / 52 CTA | 全宽 CTA 不矮于 52（含 48 命中） |
| `size.icon.sm` | 16 / 20 / 24 | 16 / 20 / 24 | 图标系统 24 viewBox 等比缩放；不拉伸、不旋转 |
| `size.cover.ratio` | 3:4 | 3:4 | 任何情况不变形、不裁标题 |
| `size.cover.thumb` | 48 × 64 | 48 × 64 | 继续读条、章节目录的小封面 |

- 相邻可点目标之间至少 8 DIP/dp 间隔；Android 底部导航每项 ≥48 高且可点区域跨整列。
- 命中区可大于可视控件（如 24 图标包进 44 命中区），但不能重叠到隔壁目标；不得用透明覆盖层遮住其他控件。

## 5. 描边、层级与阴影

### 5.1 描边

- `border.width.subtle = 1`（`color.border.subtle`，仅装饰）；`border.width.control = 1`（`color.border.control`，识别控件边界且 ≥3:1）；高对比度 2；`focus.width = 2`、`focus.offset = 2`（HC：3 / 2）。
- 1 DIP = 1 逻辑像素；在 100% / 150% / 200% DPI 下由平台换算，但**不得小于 1 物理像素**；禁止 0.5 DIP 描边。
- 不用双线边框；不靠描边做块面装饰；同一容器只保留一种描边色。
- 分割线：1 DIP `color.border.subtle`，只在内容之间，不贴屏幕边缘画双线。

### 5.2 阴影与层级（`elevation.*` / `z.*`）

| token | Light | Dark | 允许用于 |
|---|---|---|---|
| `elevation.0` | 无 | 无 | 所有内容卡片、按钮、表单、列表、顶部条、底部导航 |
| `elevation.floating` | `0 8px 24px rgba(25,28,25,0.14)` | `0 8px 24px rgba(0,0,0,0.48)` | Popover、ContextMenu、Tooltip、Toast（且必须同时有 1px 边） |
| `elevation.modal` | `0 24px 64px rgba(25,28,25,0.20), 0 2px 8px rgba(25,28,25,0.08)` | `0 24px 64px rgba(0,0,0,0.60)` | Dialog、Sheet（且必须有 1px 边或 scrim） |

- 内容卡片 **不使用阴影**；层次来自 `bg.surface` 的色差、`border.subtle`、留白和字阶。这是对 M0 的坚持，也是「轻薄」的一部分。
- 全部 UI 禁止：渐变（除图片内容本身）、辉光、玻璃模糊、内阴影、彩色投影、任意动效阴影。
- 浮层不能只靠阴影与背景区分：必须配 1px 边（或明显 scrim）。Windows 上若 D2D 实时模糊/阴影成本过高，可只画 1px 边 + 实色表面；Android 用 `graphicsLayer/shadowElevation` 时以 token 值为上限，不叠加 Material 的默认 elevation。
- `z.*`（逻辑层级，不直接等价于 Win32 窗口 Z 序）：`z.sticky=10`、`z.rail=15`、`z.reader-chrome=20`、`z.popover=30`、`z.sheet=40`、`z.dialog=50`、`z.toast=60`、`z.tooltip=70`。Windows 的原生弹出窗口归属同一个 owner HWND；Android 用 Compose 层级。

## 6. 动效

### 6.1 时长、缓动与延时 token

| token | 值 | 用途 |
|---|---|---|
| `motion.duration.instant` | 0ms | 状态切换；减少动效时全部落在这里 |
| `motion.duration.press` | 100ms | 按下 / 状态层 / 按钮底色 |
| `motion.duration.hover` | 120ms | hover 底色、出格指示条、入栈收拢 |
| `motion.duration.page-fade` | 140ms | 图片解码完成淡入（仅首次，不得用于缓存命中） |
| `motion.duration.exit` | 140ms | 浮层、Toast 退出 |
| `motion.duration.enter` | 180ms | 浮层 / Sheet / Toast 进入 |
| `motion.duration.brand` | 260ms | D 的朱叠滑出（仅启动 / 首次入栈的母题） |
| `motion.duration.max-startup` | 450ms | 启动品牌动画总时长上限；任何等待不超过它 |
| `motion.duration.hold-page-number` | 1200ms | 翻页后页码独立显示的停留 |
| `motion.duration.indeterminate` | 1200ms / 周期 | 细进度条的线性循环；只在小范围 |
| `motion.timeout.chrome-auto-hide` | 3000ms | 阅读器控件自动隐藏前的无操作时间 |
| `motion.delay.search` | 200ms | 搜索防抖（180–250 内）；IME 组合期不计时 |
| `motion.delay.busy` | 100ms | 异步操作超过 100ms 才显示 spinner，避免闪一下 |
| `motion.delay.hover-peek` | 320ms | Windows Peek 悬停延迟 |
| `motion.delay.tooltip` | 500ms | Windows Tooltip 悬停延迟 |

| easing token | 曲线 | 用途 |
|---|---|---|
| `motion.ease.standard` | `cubic-bezier(0.2, 0, 0, 1)` | 进入、颜色/状态变化、出格 |
| `motion.ease.exit` | `cubic-bezier(0.4, 0, 1, 1)` | 退出、淡出 |
| `motion.ease.emphasized` | `cubic-bezier(0.22, 1, 0.36, 1)` | 品牌滑出；**轻过冲仅限 D 母题**（视觉回弹 ≤2 DIP 等效），不得用于文字/布局 |
| `motion.ease.linear` | `linear` | 仅 indeterminate 循环 |

### 6.2 哪些可以动（白名单）

| 场景 | 动效 | 时长 / 曲线 | 约束 |
|---|---|---|---|
| 按钮 / 列表项 hover、press | 底色 / 状态层变化 | 120 / 100ms standard | 不做缩放、不做位移 |
| 选中项「出格」 | 左侧 3 DIP 朱条滑入；hover 行最多 2 DIP 右让 | 120ms standard | 只用 transform；不改布局；不弹跳 |
| 入栈 | 按钮状态 + 封面 2 DIP 向内收拢 120ms；Toast 进入 180ms | 100–180ms | 不做 200ms 以上庆祝动画；不挡操作 |
| 启动 | D 三拍（见下） | 总 ≤450ms | 任何输入可跳过；一次会话仅一次；减少动效=0 |
| 内容淡入 | 仅首次解码的图 / 新区域 | 140ms standard | 缓存命中 0ms；不整页淡入 |
| 浮层进出 | 120–180ms 淡入 + 4 DIP 位移；退出 140ms | enter / exit | 键盘操作不等待动画 |
| 阅读器控件显隐 | 140ms 淡入/淡出 | 140ms | 不移动内容，不改位置 |
| 翻页页码 | 显示 1200ms 后淡出 | 1200ms | 只在页码区域，不遮内容 |
| 不确定进度 | 细线 1200ms 线性循环 | 1.2s | 只在加载区域；离开视口停止；减少动效停 |

**启动时间线（D「破格」）**：0–90ms 左格落位（opacity 0→1、4 DIP 上移→0）；70–160ms 右上格落位；130–180ms 空位 `color.bg.slot` 亮起；150–410ms 朱叠从空位滑出（260ms，`emphasized`，视觉过冲 ≤2%）；190–410ms 琥珀后页跟随；310–450ms 主界面内容 140ms 淡入。总时长 ≤450ms；**点击、按键或无障碍焦点进入立即跳到终态**；一次会话只播一次；首次启动也可直接用静态标记（用户设置「减少动态效果」）。

**禁止**：循环的品牌动画 / 呼吸光 / 漂浮、封面缩放放大、弹跳 / 弹簧 / 磁吸、渐变扫光骨架、粒子 / 彩带、数字滚动 count-up、滚动联动视差、自动播放。任何动效都不能延迟输入响应；重复触发时从当前值重新定向，不排队。

### 6.3 减少动态效果（必须实现）

- **检测**：Windows `SPI_GETCLIENTAREAANIMATION` 为 false 或系统「显示动画」关闭；Android `ValueAnimator.areAnimatorsEnabled() == false` 或 `Settings.Global.ANIMATOR_DURATION_SCALE == 0`；同时提供应用设置「减少动态效果：跟随系统 / 开 / 关」（默认跟随系统）。任一处开启即生效。
- **行为**：所有位移 / 缩放 / 淡入淡出 = `motion.duration.instant`（0ms）或最多 80ms 的 opacity；启动品牌动画跳过（直接显示终态 D）；骨架静默；indeterminate 改为静态文字（「正在加载…」）+ 静态小标记；Toast 直接出现；阅读器翻页、控件显隐、页码出现全部即时；禁用平滑滚动；不自动滚动（`autoScroll` 用 instant）。
- **不是减少功能**：时长变 0，但所有状态、焦点、文案、占位、按钮仍在；“减少动效”不允许把加载反馈或错误恢复一并删掉。
- **不闪**：任何内容都不超过 3 次/秒闪烁；不用闪烁提示错误。

---
## 7. 状态模型与状态语义

### 7.1 状态字段与优先级

每个内容区域（书架区块、搜索某个来源、详情、章节列表、某一页图）至少有：`content?`（本地/缓存/已到数据）、`loadState`（idle → loading → ready | empty | partial | failed | locked | offline | rateLimited）、`failures[]`（`SourceError.code` + `sourceId`，来自 [多源适配契约 §6](../research/source-contract.md)）。

**判定优先级（严格，从高到低）**：

1. **有可读内容（本地 / 缓存 / 已到达）** → 永远保留内容；网络更新只在顶部/底部显示轻量进度或 `FailureStrip`，不得整屏换骨架、不得清空已有结果。
2. **系统离线 / 无网络** → `offline`（本地书架、进度、已缓存页照常；未缓存页就地提示）。
3. **来源拒绝 / 需要授权**：`auth_required`、`entitlement_required`、`access_blocked` → `locked`（未登录 / 未解锁 / 访问受限）；**绝不**当空结果、绝不自动重试、不换源、不换镜像、不绕过。
4. **暂时不可用**：`rate_limited`、`circuit_open` → `rateLimited`（显示等待秒数；暂停预读；不给“忽略限流”按钮）。
5. **明确失败**：`network_transient`（重试预算用尽）、`upstream_unavailable`、`tls_error`、`not_found`、`empty_chapter`、`contract_drift`、`invalid_payload`、`transform_*`、`image_invalid`、`internal` → `failed` 或就地 `pageError`。
6. **成功但无内容**：空搜索、空书架、空筛选、空历史 → `empty`。**空 ≠ 错**。
7. **没有任何内容且正在首次加载** → `loading`（骨架 + `aria-busy`，不是 spinner 遮罩）。

`partial` 不是上述的替代项：只要存在 ≥1 个成功结果与 ≥1 个失败来源，就是 `partial`；只有全部来源都失败且没有任何内容才是 `failed`。部分失败**绝不能**显示成“没有找到”。

### 7.2 六类必须状态（及扩展示例）

| 状态 | 触发（例） | 位置与组件 | 主行动 | 禁止 |
|---|---|---|---|---|
| **空 empty** | 空书架；搜索 0 条；筛选 0 条；历史为空 | `StateCard.empty`（书架可用 D 空位插画）；筛选空用 `compact` | 去发现 / 搜索 / 换个关键词 / 清除筛选 | 摆假数据卡、假推荐、轮播；把空当错误 |
| **加载 loading** | 首次无缓存、`loading` | 固定比例 `Skeleton` + 顶部 2 DIP `ProgressBar.indeterminate`；`aria-busy` | —（可取消） | 全屏 spinner；假进度百分比；隐藏已有内容 |
| **部分失败 partial** | 搜索 12 条 + 1 个源超时；目录已加载 + 详情失败 | 保留成功内容；`SourceStatusRow` + `FailureStrip`「已找到 12 条；还有 1 个源没有回应。重试这些源。」 | 重试失败源 | 清空已成功结果；自动重排已有内容；弹全屏错误 |
| **全失败 failed** | 所有来源失败且无内容 | `StateCard.error`（可选来源列表） | 重试 | 显示「未找到」；暴露源站 HTML / 异常文本；无限自动重试 |
| **离线 offline** | 系统无网络 | 顶部 `OfflineBanner`（非模态、不反复弹）；未缓存页用 `PageErrorBlock`「这一页还没缓存」 | 重试连接 / 查看已缓存 | 阻断本地书架与进度；每个操作都 toast 报错 |
| **未解锁 locked** | `entitlement_required`、`auth_required`、`access_blocked` | `StateCard.locked`（warning/neutral tone，lock 图标）；阅读器内同款内联卡 | 我已解锁，重试 / 我已登录，重试（`access_blocked` → 返回） | 自动重试、换源、换镜像、绕过付费/登录；显示“无结果” |
| 限流 rateLimited | `rate_limited`、`circuit_open` | 行内倒计时提示 / `StateCard.busy`；按钮 48–60s 冷却后启用 | 倒计时结束后的「重试」 | 「忽略限流继续刷」；后台继续预读 |
| 找不到 / 空章 / 适配器过期 | `not_found`、`empty_chapter`、`contract_drift`、`transform_unsupported` | `StateCard.error` 变体；`empty_chapter` 不缓存 | 刷新 / 返回 | 用旧缓存冒充新内容；猜算法/猜路径 |
| 单页图片失败 | `image_invalid`、`transform_failed`、`network_transient` | `PageErrorBlock` 占用原页位，保持滑动位置 | 重试 / 跳过 | 整屏错误、退出阅读器、丢进度 |
| 文中权限/内容变化 | 读到一半 `entitlement_required` | 页内内联 `StateCard.locked`（保留之前已加载的页） | 我已解锁，重试 / 返回 | 回退到第一页；清空已读内容 |

**错误文案公式（所有状态通用）**：① 发生了什么（人话、不暴露异常/HTTP 原文/HTML）；② 内容还在吗（“你的书架与阅读进度不受影响”仅在属实时说）；③ 下一步做什么（一个明确动词）。不用「操作成功」「数据异常」「未知错误」；不责怪用户。示例：「这一话需要解锁。请在来源站点按官方方式解锁后，再回来试一次；漫栈不会绕过付费或登录。」按钮：「我已解锁，重试」。

**加载规则**：有本地/缓存内容就立即显示（≤1 帧），再后台刷新；首次加载使用与最终布局同尺寸的骨架，绝不因加载造成布局跳动；缓存命中不做淡入；异步操作超过 100ms 才出 spinner；不确定进度条仅在区域顶部；不使用“假百分比”；切换章节时保留上一屏直到目标章首屏可绘（或明确显示「正在打开第 N 话…」）；**任何 sourced 数据都不得在 UI 显示原始报错**。状态变化不抢焦点；需要播报时用 polite live region（用户主动操作后的错误可 assertive）。

## 8. Windows / Android 平台差异与本地实现边界

总原则：**同一套 token、同一套交互结果；平台各用本地的控件、输入、导航与无障碍 API 呈现。** 不允许“Android 一套设计、Windows 另一套设计”。

| 关注点 | Windows（Win32 / Direct2D / DirectWrite） | Android（Kotlin / Jetpack Compose） |
|---|---|---|
| **导航** | 左侧 rail：≥1120 为 232 DIP 文本+图标；960–1119 为 212 窄栏；选中 = `bg.rail-raised` + 3 DIP 朱条 + 600 字重；选中项 `color.focus.ring.on-dark`。使用原生标题栏 / 系统菜单 / 窗口组合键；不做自绘关闭按钮与汉堡菜单。 | 手机 `<720dp`：底部 NavigationBar（3–4 个顶层目的地，48dp 目标 + safe area）；`≥720dp`：左侧 NavigationRail 96dp；系统返回 → 上一级，预测性返回动画跟随系统；不自定义返回手势。目标集合以功能规范为准。 |
| **触控 / 指针** | 鼠标：hover 才出现次要操作（320ms Peek）；指针命中 ≥32 DIP；触屏模式或触控板大目标 44；指针 cursor 仅为 pointer/text/default。不使用长按作为唯一入口。 | 触控目标 ≥48dp（最低 44）；间距 ≥8；主要操作放在拇指可达的下半区；长按 = 上下文面板（500ms，可被系统关闭）；hover 不存在，不依赖 Peek。 |
| **键盘与焦点** | 全路径可达：Tab/Shift+Tab、Enter/Space、方向键（roving tabindex，列表/网格只停 1 个）、Esc、F6 切区、Ctrl+K 或 `/` 搜索、F 入栈、G 页带、Ctrl+←/→ 切章、`?` 快捷键表、菜单键。焦点环 2 DIP + 2 offset，键盘可见（`focus-visible`）、指针点击不显示；返回后可恢复原焦点与滚动位置；焦点不被遮挡。 | 外接键盘同样可达（Tab / 方向键 / Enter），可见焦点环；触控不显示焦点环；TalkBack 焦点顺序 = 视觉顺序；单个卡片用合并语义 + 独立操作按钮；给关键动作 `customActions`。 |
| **原生 IME** | 必须用原生 **EDIT / RichEdit** 承接文本：组合中（`WM_IME_COMPOSITION` / `GCS_COMPSTR`）不触发搜索，Enter 先提交候选、无组合时才提交；不拦截输入框内的单字母快捷键；支持选择、复制、粘贴、撤销、光标与候选窗；不改原生候选窗位置。 | `BasicTextField` + 系统 IME：`KeyboardOptions(imeAction=Search)`、`KeyboardActions(onSearch)`；`imePadding` / adjustResize，输入框和首条结果不被键盘遮挡；组合文本期间不触发搜索；返回先收键盘再退屏；不重绘候选。 |
| **安全区 / 窗口** | `layout.window.min` 960×640；标准标题栏与 Snap；每显示器 DPI（per-monitor v2），`WM_DPICHANGED` 重排；内容不贴边；全屏阅读保留控件安全留白；滚动条使用原生/窄样式（thumb ≥3:1），滚轮/触控板方向符合系统。 | edge-to-edge；`WindowInsets.safeDrawing` 处理状态栏、导航栏、挖孔/刘海；底部导航背景向下延伸到系统条；阅读器图像可全屏铺，但控件必须避开 insets；横屏挖孔同样处理；不用固定状态栏高度。 |
| **系统设置** | 主题跟随系统（`AppsUseLightTheme`）；高对比度 `SPI_GETHIGHCONTRAST`；减少动画 `SPI_GETCLIENTAREAANIMATION`；文本缩放由 DPI 承担；Narrator / NVDA + UIA（按钮、滑块、进度、实时区域、对话框）。 | `isSystemInDarkTheme()`；`isHighContrastText` / 高对比度主题；`ValueAnimator.areAnimatorsEnabled()`；系统 fontScale（sp）；TalkBack + Compose semantics；关闭 Material You 动态取色与默认 ripple；触感仅用于入栈/撤销/翻页确认（`HapticFeedbackType` 一次，尊重系统关闭）。 |
| **反馈与弹层** | 右键 / 菜单键 / 更多按钮 → ContextMenu；hover → Tooltip（仅补充，不承载唯一信息）；Peek 为无焦点抢占的 Popover，Esc/移出关闭；弹层是同一个 owner 的顶层窗口（键盘 / 焦点路径保持）。系统对话框只用于文件等系统交互。 | 长按 / 更多 → 底部 Sheet；Tooltip 不适用于触控；模态 Sheet 支持系统返回与预测性返回；Haptic 仅在确认动作。触控不触发 hover 状态。 |

### 8.1 哪些共享、哪些平台本地实现

**共享（本文 / 共享 token 模块）**：所有 `color.*` 十六进制与 alpha；`type.*` 字号/行高/字重/字距；`space.*`、`radius.*`、`layout.*`、`size.*` 数值；`motion.*` 时长、缓动、延时；`elevation.*` / `z.*` 语义；状态机、文案、对比度门槛与 44/48 目标；图标的 24×24 viewBox 与 1.8 描边（图标系统）。

**平台本地**：字体族解析与栅格化（DirectWrite vs Compose 系统字）、DIP↔px 与 sp 的换算、焦点环绘制、系统主题 / 高对比度 / 减少动效的读取、原生 IME、窗口/标题栏/安全区、滚动条与滚动行为、鼠标 hover / 长按手势、触感、读屏桥（UIA vs Compose semantics）、弹层宿主窗口管理、阴影的绘制方式。**平台本地差异不得引入新的颜色/字号/时长 token。**

## 9. 无障碍与对比度门槛

### 9.1 硬门槛

| 项目 | 门槛 | 验证 |
|---|---|---|
| 正文 / 控件文字 | ≥4.5:1（<24px，或 <18.66px 600） | §2.4 的关键配对；组件新增配对必须补算 |
| 大号文字（≥24px 或 ≥18.66px 600） | ≥3:1；本系统仍优先使用 4.5:1 配色 | 同上 |
| 非文本 UI（图标、控件边界、进度填充、选中指示、开关） | ≥3:1 | `border.control`、`accent.default`、`status.*.solid` |
| 焦点环 | 2 DIP 实线 + 2 DIP 间隔，比相邻颜色 ≥3:1；不裁剪、不被遮挡；不只靠 `outline: none` | 全键盘走查（Win）/ 外接键盘（Android） |
| 高对比度 | 正文 ≥7:1；控件边界与焦点 ≥3:1；实色、2px 边、无阴影；链接下划线 | §2.5 HC 表 + 系统 HC 开启截图 |
| 触控目标 | Android ≥48dp（最低 44）；Windows 指针 ≥32 DIP，触屏 ≥44；绝对下限 24（WCAG 2.5.8） | 真机 / 触屏 |
| 文本缩放 | Android fontScale 200% 不丢字、不裁切、不重叠；Windows 100/150/200% DPI | 截图对比 |
| 键盘 | 每个交互有 Tab 路径；无键盘陷阱；焦点顺序与视觉一致；Enter/Space 激活；Esc 关闭/返回；读屏可完成主要任务 | Windows 无鼠标走查 |
| 颜色不是唯一线索 | 选中 = 颜色 + 3 DIP 条 + 600 字重；成功/失败 = 图标 + 文字；缺失封面 = 字 + 图标 | 灰度截图 |
| 动效 | 无闪烁 >3 次/秒；prefers-reduced-motion 等价逻辑（见 §6.3）下全部即时 | 开/关系统动态效果 |
| 时间 | 无自动消失且不可撤销的提示；Toast 可暂停 / 读屏开启时不自动消失；无自动翻页 / 自动跳话 | 组件走查 |

### 9.2 语义契约（必须）

- **可访问名称**：每个图标按钮有名称（如“入栈”“更多”）；图标 `aria-hidden`，不双读；装饰性图形（D 空位、分隔线、骨架）不进入语义树。
- **角色/状态**：按钮 `Button`，开关 `ToggleButton` + `pressed`，页签/分段 `Tab/RadioGroup`，列表 `List/ListItem`，搜索框 `SearchBox/Edit`，进度可读 `value/min/max/text`，Toast 用 `Status/LiveRegion`（polite；错误可 assertive），Dialog/Sheet `role=dialog` + 可访问标题，Tooltip 与触发器 `describedby`。
- **标题层级**：页面 h1、区块 h2、卡片/对话框 h3；不跳级（视觉 h3 可以）；TalkBack/UIA 可导航标题。
- **动效与状态播报**：入栈 → “已入栈，可撤销”；搜索有结果 → “已找到 N 条，来自 M 个来源” 聚合播报，不逐条打断；部分失败只播报一次摘要；加载用 `busy` 状态，不反复朗读“加载中”。
- **键盘与读屏共存**：焦点变化不得无故抢焦点（除打开 Dialog/Sheet 的初始焦点）；关闭后返回触发者；列表虚拟化时焦点项保留；隐藏的阅读器控件必须从 Tab 顺序移除。
- **读屏测试**：Windows Narrator + NVDA 各跑 1 次主任务链（搜索→详情→入栈→继续读→重试一页）；Android TalkBack 跑同链；记录问题与修复（M1 待执行）。

### 9.3 当前验证状态（如实）

- 已做：§2.4 关键配对比值计算；静态 token 表与状态枚举；Motion / 触控尺寸定义。
- 未做：真实组件逐状态对比度扫描；Narrator / NVDA / TalkBack 实测；Windows 系统高对比度截图；Android 200% fontScale 截图；真机 IME 组合；Windows 150% DPI 下的 1 DIP 线宽实测。以上列入 M1 验收，不声称通过。

## 10. Token 命名、代码落地与平台本地边界

### 10.1 命名语法

- 全小写点号：`color.<role>.<variant>[.<state>]`、`type.<role>`、`space.<n>`、`radius.<name>`、`size.<class>[.<platform>]`、`layout.<name>`、`motion.<kind>.<name>`、`elevation.<level>`、`z.<name>`。
- 名称表达角色，不表达颜色：“`accent` / `danger` / `bg.selected`”，不要 `orange`、`paper2`。状态作为后缀：`color.action.primary.bg.hover`。
- 组件不得直接使用 `brand.*`；不得写裸 `#RRGGBB`、`rgba(...)`、时长常量或断点数字。组件私有别名必须指向语义 token（如 `button.primary.bg → color.action.primary.bg`）。
- 示例映射：`color.bg.canvas` ↔ Windows `Tokens::Color::Bg::Canvas` / Android `Tokens.Color.Bg.Canvas`；`space.4` ↔ `Tokens::Space::S4`；`motion.duration.press` ↔ `Tokens::Motion::Duration::Press`。两端命名可本地化，但 token 键必须逐字一致。
- 版本与变更：token 变更须走设计系统变更记录（新增/改名/改值 + 影响的组件 + 重新对比度验证）。删除/改语义 = 主版本；新增 = 次版本。禁止悄悄改值。

### 10.2 与现有代码的对接

- [深色 / 浅色 / HC 语义 token 表](#23-语义-token浅色light与深色dark) 是 M1 的 source of truth。共享模块 [crates/stackview-core/src/design_tokens.rs](../../crates/stackview-core/src/design_tokens.rs) 已按本文新增 `semantic::{light,dark,hc_light,hc_dark}` 与对比度断言（2026-12-24 同步中）；两端 UI 只从共享 token 读取，不在 Windows `paint.rs` 与 Android `Theme.kt` 各存一份。若代码与本文不一致，以本文为准并在同一变更中同步。
- 现有 M0 常量映射：`PAPER→color.bg.canvas`、`PAPER_DEEP→color.bg.sunken`、`CARD→color.bg.surface`、`RAIL→color.bg.rail`、`RAIL_SOFT→color.bg.rail-raised`、`RAIL_LINE→color.border.on-rail`、`RAIL_TEXT→color.text.on-rail`、`RAIL_MUTED→color.text.on-rail-muted`、`INK→color.text.primary`、`HAIRLINE→color.border.subtle`、`ACCENT→color.accent.default`、`ACCENT_DARK→color.action.primary.bg`、`GREEN→color.status.success.solid`、`GREEN_SOFT→color.status.success.bg`、`AMBER→color.status.warning.solid`、`AMBER_SOFT→color.status.warning.bg`。
- 相对 M0 新增的语义值：`text.strong #191C19`、`text.secondary #555A52`、`text.tertiary #636860`、`text.disabled #8A8E83`、`text.on-accent #FCFAF5`、`accent.text #AD4321`、`action.primary.bg #B54725` 及其 hover/pressed、整套 dark / HC / reader token。**`MUTED #73776E` 与 `FAINT #A3A69C` 继续保留为品牌原料，但不再作正文文字 token**（对比度不足，见 §1.3）。
- 现有 `design_tokens.rs` 的 `typography` 数值（10 / 11.5 / 12.5 / 13 / 14 / 16 / 22 / 30）与本文一致；其余仍需按本文补齐的项：`display=34`；`space` 20 / 40 / 44 / 48 / 64；`radius` 4；`motion` 的 260 / 140 / 180 / 1200 / 3000 / 200 / 320 / 500 与 easing；`component::TOUCH_MIN=44` 保留为触控下限，Android 主目标按 48、Windows 指针按 32。
- 校验：新增一个对比度单元测试（读取 token 表，对 §2.4 的配对断言 ≥ 门槛；HC 断言 ≥7）；任意 token 改动使测试失败。M1 先以文档 + 手算为准；代码合并后以此为准。

## 11. 验收清单（M1）

- [ ] 两端只 import 共享 token，UI 代码 `git grep` 不到裸 `#` 颜色、裸时长 / 缓动 / 间距字面量（1 DIP 描边与 `0` 除外）。
- [ ] §2.4 的关键对比度全部达标；新增组件状态已补算；HC 表全部 ≥7:1（正文）/≥3:1（控件）。
- [ ] 六类状态（空 / 加载 / 部分失败 / 全失败 / 离线 / 未解锁）在搜索、书架、详情、阅读器各有可复现入口；空与失败不混；部分失败保留成功结果。
- [ ] Windows：960×640 与 150/200% DPI 截图无裁切；仅键盘走完“搜索→详情→入栈→继续读→重试一页→返回”；焦点环始终可见；中文 IME 组合输入不误触发搜索。
- [ ] Android：360dp 宽、200% 字体缩放无裁切；TalkBack 跑通主链；安全区/挖孔/横屏不盖控件；IME 不遮挡输入框与首条结果；底部导航 48dp 目标。
- [ ] 减少动态效果开启：品牌启动跳过，全部瞬时；高对比度开启：HC 主题生效、无透明暗示、2px 控件边。
- [ ] 阅读器：默认阅读底 + 4 个背景可选；控件条始终 `reader.chrome.*`；页图不变形；页码等宽数字不跳。
- [ ] 待办（M1 未完成）：真机/读屏器/系统 HC/200% 实测；Windows 1 DIP 线宽在 150% DPI 的实际观感；阴影在 D2D 上的实现取舍。

---

> 变更记录：v1.0（2026-12-24，task-6）建立 M1 基线；对 M0 颜色做可达性修订，新增 dark / HC / reader 三套 token、状态模型与双端边界。配套行为见 [components.md](components.md)。
---

## 12. 第五轮设计同步（2026-12-24 晚）——纯白方向、motion 140–180 与点按区

> 本节是第五轮增补，不重写上文。**冲突处以本节与 [round5-design-sync.md](round5-design-sync.md) 为准。** 已实现行为记录见 [immersive-reading.md](immersive-reading.md) §12。

### 12.1 色板：旧暖纸值停止交付；新值待静态分析

- 用户第五轮否决暖纸底，要求 app 与默认阅读浅色主题向掌阅的白 / 质感对齐；随后指出「掌阅有质感，单纯取色没用」。**具体色值须等逆向静态分析，本文暂不冻结任何新 hex。**
- 受影响旧条款：§1.2 Aesthetic 的「暖纸底」、§1.3 的「保留暖纸」、§2.2–§2.3 的 Light `Paper` / `Card` / `Hairline` 等值、§2.6 的 `reader.bg.paper` 默认，以及对应的旧对比度数字。**旧暖纸值不得再作为 app 壳或默认浅色阅读底交付**；token 名与角色仍有效。
- 待最终值的角色至少：`color.bg.canvas / sunken / surface / selected / slot`、`color.border.subtle`、`color.text.on-accent / on-rail / on-toast`、`text.*` 的复核、`novel.theme.<default>.*`、`cover.*`。分析结果出来前，不把临时 hex 写成规范值或测试断言；完整角色清单见 [round5-design-sync.md](round5-design-sync.md) §1.2。
- 保持：五个阅读主题的数量与角色（默认浅色主题、暖黄、青绿、深灰、纯黑）；暖黄是可选阅读主题，不是 app 壳；**青绿只是主题名，不是护眼模式**；品牌朱 / 墨 / 琥珀方向不变。旧 `reader.bg.paper` 暖纸不再作图像或文字阅读器的默认浅色底。
- 白后层次：`bg.surface` 与 `bg.canvas` 色差会很小；可点击容器须有 1dp `border.subtle` 或 `bg.sunken` 分层，不能只靠底色差，不用阴影 / 渐变。封面是内容色，旧「纸 / 墨 / 朱 85 / 10 / ≤5」面积规则不适用于封面网格；app chrome 仍克制。

### 12.2 对比度：旧表作废，值落盘后重算

- 旧 §2.4、§2.6、§9.3 的数值只对旧色板成立，**不可照抄**。最终值落盘后至少重算：
  - App 文本 `primary / strong / secondary / tertiary / accentText` 对 `canvas / surface / sunken / selected / slot`；`accent.default` 对同组底（非文本 ≥3）；`on-accent` 对主按钮静止 / hover / pressed；`border.control` 对 `canvas / surface`；`focus.ring` 对 `canvas / surface`；`status.*` 对各自软底 / 画布。
  - 阅读默认主题：`fg / secondary / tertiary / accentText / accent / focus` 对 `bg` 与 `selected`；selected 上所有实际使用的文字角色均按 4.5:1，**不得豁免 tertiary**。
  - 新增配对：白主题色点在 chrome 底上的边界 / 选中环 ≥3:1；选中勾对色点底；亮度最低档遮罩下的正文与仍在承载信息的元数据；封面字对每个封面底（大字 ≥3、小字 ≥4.5）；封面小字标若按普通文本交付则 ≥4.5。
- 门槛不变：正文 ≥4.5:1；大字 ≥3:1；非文本 ≥3:1；HC 正文 ≥7:1；HC 规则不动。透明度只用于状态层 / scrim。
- 临时值预检提示（不是最终值）：默认浅色主题的 `tertiary` 放在 `selected` 上、以及亮度最低档后的 `secondary / tertiary`，容易掉到 4.5:1 以下；最终 token 必须修正或限制使用，不得宣称「全档通过」。

### 12.3 动效（覆盖 §6.1 / §6.2 的阅读器条款）

| 对象 | 进入 | 退出 |
|---|---|---|
| 顶栏 chrome | fade 140ms + 从上方滑入 1/3，180ms | fade 100ms + 滑出 140ms |
| 底栏 chrome | fade 120ms + 从下方滑入 1/3，160ms | fade 90ms + 滑出 140ms |
| 内联面板切换 | fade-in 140ms | fade-out 90ms |
| 底部三 tab 屏幕 | 交叉淡切 140ms | 140ms |
| 阅读翻页 | 仿真 420ms；左右覆盖 / 上下滑动 / 平移 280ms；无动效 0ms | — |

- 复用 `motion.duration.enter` 180 / `page-fade` 140 / `exit` 140 的档位；如需新增 token 建议命名 `motion.duration.chrome-in = 180`、`chrome-out = 140`、`panel-in = 140`、`panel-out = 90`、`tab-fade = 140`。**chrome / 面板 / tab 的进入 / 退出必须在约 140–180ms（退出可 90–140ms）**；翻页 280 / 420ms 与品牌启动 450ms 上限是独立参数，不套用此窗。
- 不要弹跳 / 过冲 / 排队；从当前值重定向；不阻塞输入；不移动正文 / 版心 / 入口坐标。
- 减少动态效果：全部 chrome / 面板 / tab / 子页过渡与翻页直接到终态（0ms），不删信息、不禁用控件；系统动画缩放 = 0 或用户开减少动效均生效。**当前原型尚未接 reduce-motion，验收前补。**

### 12.4 点按区：center 34–66%，edges clamp(10%, 44–72dp)

令 `W` 为安全 inset 后的阅读点按区宽度，`edge = clamp(0.10 × W, 44dp, 72dp)`。从左到右的优先级：

| 条件 | 动作 |
|---|---|
| `x ≤ edge` | 上一章（首章 no-op） |
| `x ≥ W − edge` | 下一章（末章 no-op） |
| `edge < x < 0.34W` | 上一页 |
| `0.34W ≤ x ≤ 0.66W` | 开 / 合 chrome（归 Center） |
| `0.66W < x < W − edge` | 下一页 |

- 例：360dp → 44dp（min）；600dp → 60dp（10%）；720dp 及以上 → 72dp（max）。不得把边缘区降到 44dp 以下。
- 拖拽翻页阈值 56dp（按横 / 竖模式）与点按独立；`turning` 锁防连点；首末章不绕回。
- chrome / 子页 / sheet / 授权页打开时下层热点不接收；护眼悬浮窗 `FLAG_NOT_TOUCHABLE` 不改变热点。
- 无障碍替代：顶栏 / 底栏的上一章 / 下一章 / 进度滑杆 / 音量键 / Windows 键盘；点按区不是唯一路径。

### 12.5 书架与双内容对设计系统的改动

- 书架回归 M1 封面网格：`ContinueCoverCard` / `BookTile` / `BookCover`（详见 [components.md](components.md) §10 与 [round5 §2](round5-design-sync.md)）。2 列、封面 aspectRatio 0.76、圆角 14dp；继续读卡圆角 20dp。书脊列表 `BookRow` 不再用于书架。
- 产品为**漫画 + 小说双内容**。共享 app 壳 / 封面网格 / 来源管理入口；Text 轨（小说，章节 + 字符 offset）与 Image 轨（漫画，Separate Image 图源与阅读面）独立。不得再写「仅小说」「不做漫画阅读界面」；`reader.*` 图片阅读 token 保留给 Image 轨。详见 [charter §9](novel-experience-charter.md)。
- 封面是内容色；旧面积规则只约束 UI chrome 强调色。

### 12.6 验收追加

- [ ] 色板最终 token 已由静态分析落盘；无旧暖纸 app 壳 / 默认阅读底；旧对比度数字未抄入新表；白底对已实算并记录。
- [ ] chrome / 面板 / tab 过渡在 140–180ms（退出 90–140ms），reduce-motion 为 0ms。
- [ ] 点按区公式与优先级在 360 / 600 / 720dp 边界实测；边缘切换不误触翻页。
- [ ] 书架封面网格组件与 1dp 白底分层、白主题色点边界、封面字对比通过。
- [ ] 两轨内容没有混源 / 混搜索 / 混进度单位；Windows 状态如实标记（见 round5 §10）。

---

> 第五轮变更记录：2026-12-24 晚，design-docs-sync。暖纸默认值停止交付；白 / 阅读默认浅色主题色值待静态分析；本文件其他未冲突条款继续有效。
