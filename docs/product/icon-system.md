# 漫栈 MangaStack · 图标系统 v1（M1）

> ⚠️ **保留图标资产，品牌语境已变（2026-12-24）。** 24 个图标仍是通用语义资产；D「破格」已作废，当前主标为 [页栈 PAGE STACK](../brand/stackview-identity.md)。后续按小说场景（导入、书源、图源等）再补图标。

> 2026-12-24 · 状态：M1 交付稿（可评审；真机复核待 M2）
> 24 个原创 SVG · 覆盖 32 个命名语义 · 24×24 viewBox · 1.8 描边 · currentColor
> 关联：[品牌方向决定](brand-direction.md) · [体验宪章](experience-charter.md) · [路线图](../roadmap.md) · [design_tokens.rs](../../crates/stackview-core/src/design_tokens.rs)
> 资源：[assets/icons/](../../assets/icons/) · 预览 [board-light.png](../../assets/icons/previews/board-light.png) · [board-dark.png](../../assets/icons/previews/board-dark.png) · [board-sizes.png](../../assets/icons/previews/board-sizes.png) · [zoom-16-light.png](../../assets/icons/previews/zoom-16-light.png) · [zoom-16-dark.png](../../assets/icons/previews/zoom-16-dark.png)

## 0. 一页结论

- **24 个 SVG** 在 `assets/icons/`：每个都是 24×24 viewBox、1.8 描边、`fill="none"`、`stroke="currentColor"`、圆头圆角、自包含；无文字、无字母、无外部字体/图片/脚本。
- **需求里的 32 个命名语义全部覆盖**（逐项见 §3.2）。24 个文件 = 32 语义 − 8 组归并：**2 组方向镜像**（`chevron`、`chapter-step`）+ **6 组同形异用**（`stack-add`、`chapters`、`page-progress`、`refresh`、`tune`、`download`）。没有漏项，也不是把不同目的地硬合并。
- 风格是 D「破格」+ E「页签」长出的 **「格位线 GRIDLINE ICONS」**：圆角格位（panel）+ 叠页/出格（offset）+ 页签（thumb index）。只借母题，**不复用品牌主标**作通用图标。
- 小尺寸不做独立变体：同一几何在 16 / 20 / 24 / 32 / 48px 直接使用。16px 实际像素 8× 最近邻复核 **24/24 通过、无裁切**（墨迹距 tile 边缘最小 1px），见 §7。
- 预览共 **53 张 PNG**：24×2 张 256×256 逐图标浅/深底 + 5 张板（浅底/深底联系表、实际尺寸、16px 放大 ×2）。
- 本稿未做：真机（Windows 100–200% DPI、Android 各厂商）像素/遮罩测试、Android VectorDrawable 与 Windows 资源生成、正式商标检索。**不声称已做**。

## 1. 设计目标与硬约束

### 1.1 要传达的

- **flash / lite / 低占用 / 美学 / 体验好**：16px 一眼读得出；笔画不抖、不加装饰；不靠颜色单独表意；空态、失败、离线也都有下一步。
- **编辑设计 + developer-tool 的成熟气质**：几何精确、留白克制、圆角统一；线宽只有 1.8 一档，不靠加粗或阴影做层级。
- **与 D/E 同源**：格位（漫画分格）+ 叠页（出格）+ 页签（索引/进度）。阅读器里漫画是主角，图标是工具：不画角色、不拟物、不做故事插画。

### 1.2 硬约束（来自任务）与本稿落实

| 约束 | 规定 | 落实（24 个文件逐一核对） |
|---|---|---|
| viewBox | 24×24 | 全部 `viewBox="0 0 24 24"` |
| 描边 | 1.8 | 根元素 `stroke-width="1.8"`；子元素不覆盖 |
| 填充 | none | 根 `fill="none"`；造型只用描边，无实心块 |
| 颜色 | currentColor | 根 `stroke="currentColor"`；文件内无任何 hex / rgb |
| 线帽 / 连接 | 圆 | `stroke-linecap="round"`、`stroke-linejoin="round"` |
| 原创 | 不用字母 / 折纸 / 便签 / 印章 / 猫 / 书签缎带 / 三横菜单等 | 见 §8 避让清单 |
| 无文字 | 图标内不得出现文字 | 无 `<text>`、无数字/emoji；`aria-label` 是不可见元数据 |
| 自包含 | 无外部依赖 | 无 `<image>` / `<script>` / `<style>` / 外部 href / 字体 |
| 只写指定文件 | 文档 + assets/icons 下 SVG/预览 | 本稿只新增 `docs/product/icon-system.md` 与 `assets/icons/` 下文件 |

## 2. 设计语言：格位线 GRIDLINE ICONS

### 2.1 四个母题（每个图标最多一个「出格」动作）

1. **格位（panel）**：24 网格内的圆角矩形，rx 2.0–3.8。把「一页 / 一个格位 / 一个条目」框起来：`search` 的镜框、`stack-add` 的前页、`page-progress` / `continue-read` 的页、`info` 的信息卡、`reading-mode` 的双页框。
2. **叠页 / 出格（stack / off-grid）**：在格位外再让一页露出 1–2 格。`stack-add` 的后页、`read` 右页上提 0.9、`download` 的托盘、`bookshelf` 的错落书脊。
3. **页签（thumb index）**：从书芯长出的短横签，长短错落。`chapters` 的 3 枚页签、`page-progress` 的进度圆钮、`tune` 的滑钮、`empty` 的虚线空位。
4. **一处「破格」**：每个图标只允许一个抢眼的动作（偏移 / 露边 / 星芒 / 破折），其余保持秩序；不叠加两个装饰。

### 2.2 数字规范

| 属性 | 值 | 说明 |
|---|---|---|
| 画布 | 24 × 24 | 所有文件 |
| 安全区 | 约 2.2–3.2 | 墨迹外缘一般 ≥2.2；16px 下最小留白 1px（见 §7） |
| 线宽 | 1.8 | 只有一档；16px 缩放后约 1.2px，仍可辨 |
| 圆角 | 格位 rx 2.0–4.0；细节点 r 0.95–1.9 | 同一图标内不混用直角 |
| 线帽 / 连接 | round / round | 端头自然圆润，无尖角 |
| 最小尺寸 | 16 px | 16 是下限；不要低于 16 |
| 默认尺寸 | 24 px | 按钮 / 导航默认 |
| 其他档 | 20（紧凑工具条）、32（大按钮）、48（空态/引导） | 同一 SVG，无变体 |
| 图标到文字/边框留白 | ≥4px（24 基准，`spacing::XS`） | 按钮内由容器保证；工具栏图标间距 ≥8 |

- 描边随图标等比缩放（SVG 默认行为）。**不要**单独改 `stroke-width`，也不要加 `vector-effect="non-scaling-stroke"`。
- 不使用填充、渐变、阴影、外发光。虚线仅一处例外：`empty` 的空书脊用 `stroke-dasharray="3 2.6"` 表示「空」。
- 不依赖颜色区分类别（见 §5、§10）。

## 3. 命名与语义覆盖（32 → 24）

### 3.1 命名规则

- 文件名 = 语义的 kebab-case、英文小写；**方向/状态不进文件名**。
- 代码符号建议：Android `ic_ms_<name>`（VectorDrawable）/ Compose `MsIcons.<Name>`；Windows 资源 `ICON_<NAME>`。
- 词表：`search, bookshelf, discover, stack-add, read, chapters, chapter-step, page-progress, chevron, close, more, refresh, skip, tune, grid, list, download, share, info, warning, empty, offline, continue-read, reading-mode`。
- 方向镜像、状态变体都不新增文件。

### 3.2 覆盖核对表（32 个命名语义 → 24 个文件）

| 需求语义 | 图标文件 | 使用形态 |
|---|---|---|
| 搜索 | `search.svg` | 原形 |
| 书架 | `bookshelf.svg` | 原形 |
| 发现 | `discover.svg` | 原形 |
| 收藏 / 入栈 | `stack-add.svg` | 未入栈 = 原形；已入栈 = plus→check（§5.1） |
| 阅读 | `read.svg` | 原形 |
| 章节 | `chapters.svg` | 原形 |
| 目录 | `chapters.svg` | 同形：章节目录 / 目录按钮 |
| 上一话 | `chapter-step.svg` | **水平镜像**（默认朝右 = 下一话） |
| 下一话 | `chapter-step.svg` | 原形（朝右） |
| 页码 | `page-progress.svg` | 原形；数字由 UI 文本承担，不进图标 |
| 返回 | `chevron.svg` | 原形（默认朝左） |
| 前进 | `chevron.svg` | **水平镜像**（朝右） |
| 关闭 | `close.svg` | 原形 |
| 更多 | `more.svg` | 原形（横向三点）；纵向菜单可旋转 90° |
| 刷新 | `refresh.svg` | 原形（旋转中动画见 §5.4） |
| 重试 | `refresh.svg` | 同形，文案用「重试」；失败项可强调 accent |
| 跳过 | `skip.svg` | 原形（双尖角） |
| 排序 | `tune.svg` | 同形（三轨三钮） |
| 筛选 | `tune.svg` | 同形（三轨三钮）；启用状态 accent |
| 网格 | `grid.svg` | 原形；与 `list.svg` 成对 |
| 列表 | `list.svg` | 原形；与 `grid.svg` 成对 |
| 缓存 | `download.svg` | 同形：缓存管理 / 已缓存 |
| 下载 | `download.svg` | 原形 |
| 分享 | `share.svg` | 原形（三节点） |
| 信息 | `info.svg` | 原形（证据卡，不用字母 i） |
| 警告 | `warning.svg` | 原形（圆角三角 + 叹号；叹号是标点不是字母） |
| 空态 | `empty.svg` | 原形（虚线空书架）；可放大到 48–96 |
| 离线 | `offline.svg` | 原形（单弧 + 点 + 斜杠） |
| 进度 | `page-progress.svg` | 同形（页内进度轨 + 圆钮） |
| 继续读 | `continue-read.svg` | 原形（页 + 播放三角） |
| 阅读模式 | `reading-mode.svg` | 原形（圆角双页框） |

### 3.3 为什么是 24 个而不是 32 个

- **方向镜像 2 组**：`chevron` ← 返回 / 前进；`chapter-step` ← 上一话 / 下一话。
- **同形异用 6 组**：`stack-add` ← 收藏 / 入栈；`chapters` ← 章节 / 目录；`page-progress` ← 页码 / 进度；`refresh` ← 刷新 / 重试；`tune` ← 排序 / 筛选；`download` ← 下载 / 缓存。
- 理由：同一动作或同一控件的不同文案，不需要两个重复图形；重复会提高维护成本，还会让同一控件出现两种形状。用 label / tooltip / 可访问名称区分语义，**不靠图标单独区分**。
- 相反，`search` / `discover` / `bookshelf` 等不同目的地没有硬合并；`skip` 与 `chapter-step` 明确分开（跳过此页 ≠ 下一话）。

### 3.4 24 图标索引（一句话构形 / 记忆点）

| # | 文件 | 中文名 | 构形 / 记忆点 |
|---|---|---|---|
| 01 | [search.svg](../../assets/icons/search.svg) | 搜索 | 圆角方格镜框 + 斜向手柄（镜框 = 格位，不做通用圆放大镜） |
| 02 | [bookshelf.svg](../../assets/icons/bookshelf.svg) | 书架 | U 形书架托 + 3 根错落书脊 |
| 03 | [discover.svg](../../assets/icons/discover.svg) | 发现 | 3 个格位 + 第 4 格亮起四角星（空位微亮） |
| 04 | [stack-add.svg](../../assets/icons/stack-add.svg) | 收藏 / 入栈 | 圆角前页 + 露出的后页 + 加号（叠页入栈） |
| 05 | [read.svg](../../assets/icons/read.svg) | 阅读 | 打开的书，右页比左页高 0.9（破格） |
| 06 | [chapters.svg](../../assets/icons/chapters.svg) | 章节 / 目录 | 书芯 + 3 枚长短错落页签 |
| 07 | [chapter-step.svg](../../assets/icons/chapter-step.svg) | 上一话 / 下一话 | 书脊 + 方向尖角（默认朝右 = 下一话） |
| 08 | [page-progress.svg](../../assets/icons/page-progress.svg) | 页码 / 进度 | 页框 + 两行字线 + 进度轨 + 圆钮 |
| 09 | [chevron.svg](../../assets/icons/chevron.svg) | 返回 / 前进 | 单枚圆头尖角（默认朝左 = 返回） |
| 10 | [close.svg](../../assets/icons/close.svg) | 关闭 | 两笔圆头交叉 X |
| 11 | [more.svg](../../assets/icons/more.svg) | 更多 | 横向三点（圆环） |
| 12 | [refresh.svg](../../assets/icons/refresh.svg) | 刷新 / 重试 | 圆角方环开口 + 箭头（格位旋转，不做通用圆环） |
| 13 | [skip.svg](../../assets/icons/skip.svg) | 跳过 | 双尖角（快进），与 chapter-step 区分 |
| 14 | [tune.svg](../../assets/icons/tune.svg) | 排序 / 筛选 | 三轨 + 三枚错位滑钮（页签） |
| 15 | [grid.svg](../../assets/icons/grid.svg) | 网格 | 2×2 圆角格位 |
| 16 | [list.svg](../../assets/icons/list.svg) | 列表 | 3 枚圆点 + 3 行文字线 |
| 17 | [download.svg](../../assets/icons/download.svg) | 下载 / 缓存 | 下箭头落入圆角托盘 |
| 18 | [share.svg](../../assets/icons/share.svg) | 分享 | 三节点连接（圆环节点） |
| 19 | [info.svg](../../assets/icons/info.svg) | 信息 | 圆角信息卡 + 一点一行（证据卡，不用字母 i） |
| 20 | [warning.svg](../../assets/icons/warning.svg) | 警告 | 圆角三角 + 叹号（无填充） |
| 21 | [empty.svg](../../assets/icons/empty.svg) | 空态 | U 形书架 + 2 个虚线空书脊 |
| 22 | [offline.svg](../../assets/icons/offline.svg) | 离线 | 单条 Wi‑Fi 弧 + 点 + 斜杠 |
| 23 | [continue-read.svg](../../assets/icons/continue-read.svg) | 继续读 | 页框 + 居中播放三角 |
| 24 | [reading-mode.svg](../../assets/icons/reading-mode.svg) | 阅读模式 | 圆角双页框 + 中缝 + 两页短字线 |

## 4. 逐图标规格（命名 · 用途 · 状态 · 平台差异）

> 通用规则见 §6；此表只写每个图标的差异点。图标均为 24 基准，Windows 用 px、Android 用 dp，数值相同。

| 图标（命名） | 用途（出现位置） | 状态 | 平台差异 |
|---|---|---|---|
| `search` 搜索 | 全局搜索入口（Windows 侧栏 / Android 顶栏）、搜索框前缀、空态「搜索」按钮 | 默认 / hover / pressed / focus / disabled（无可用源且无本地内容时）；输入非空时图标可切 accent | Windows 侧栏入口 tooltip 标 `/` 或 `Ctrl+K`；Android 点按即聚焦并唤起系统 IME，无 hover；20–24 |
| `bookshelf` 书架 | 书架目的地导航；空书架引导标题 | 默认 / 当前目的地（accent + 轻强调容器 + 字重）/ hover / pressed | Windows 左侧 rail 24；Android 底部导航 24；选中态有容器/字重，不只靠颜色 |
| `discover` 发现 | 发现目的地导航；空态「去发现」；无搜索词时的引导 | 默认 / 当前目的地 / hover / pressed；`path.spark` 可选 120ms 轻缩放（减少动态时静态） | Windows rail；Android 底部导航；24 |
| `stack-add` 收藏 / 入栈 | 搜索结果、详情、阅读器、章末「入栈 / 已入栈」；已入栈后再点 = 取消 | 未入栈 → hover → pressed → 已入栈（accent，plus 换 check，120–140ms）→ 取消；源不可用可 disabled；5s 撤销不靠图标 | Windows hover 才出快捷入栈 + tooltip「入栈（F）」；Android 点击一次轻触感、44dp、长按可移除；check 路径见 §5.1 |
| `read` 阅读 | 详情主按钮「开始读」、阅读入口、无进度时的开始读 | 默认 / hover / pressed / disabled（无章节）/ loading 不旋转 | Windows 主按钮 24；Android 24、44dp；有进度时主按钮改 `continue-read` |
| `chapters` 章节 / 目录 | 详情「目录 / 章节」、阅读器目录按钮、章节列表标题 | 默认 / hover / pressed / 目录面板打开时 accent；正序倒序不换图标，用文字 | Windows 工具条 24；Android 24；目录是主内容，不折叠进「更多」 |
| `chapter-step` 上一话 / 下一话 | 阅读器上一话 / 下一话、章末「下一话」、章节相邻跳转 | 默认（朝右 = 下一话）/ 镜像（上一话）/ hover / pressed / disabled（首话上一话、末话下一话 38%，不隐藏）；切章可 120ms 方向微移 | 仅 RTL 自动镜像；Windows tooltip 标 `Ctrl+← / Ctrl+→`；Android 44dp 单手区；见 §5.2 |
| `page-progress` 页码 / 进度 | 阅读器页码把手（「12 / 36」旁）、页带入口、章节 / 全书进度 | 默认 / hover / pressed / 拖动中（圆钮 accent，进度实时更新）；数字用等宽数字文本，不进图标 | Windows 按 G 打开页带、页码可点；Android 触控 ≥44dp、拖动轻触感；20–24 |
| `chevron` 返回 / 前进 | 返回（详情 / 设置 / 搜索）、上一级、前进、分页左右 | 默认（朝左 = 返回）/ 镜像（朝右 = 前进）/ hover / pressed / disabled（无历史） | Windows 24/20 + `Alt+←`；Android 优先系统返回手势，仍保留顶栏返回 24；仅 RTL 自动镜像 |
| `close` 关闭 | 关闭浮层 / 面板、清空搜索输入（16–20）、关闭搜索页 | 默认 / hover / pressed / disabled；输入框清空可用 16–18 | Windows `Esc` 对应 tooltip；Android 24、44dp；**取消**用文字，不用 close 代替 |
| `more` 更多 | 更多操作（卡片溢出）、阅读器更多设置、工具条溢出 | 默认 / hover / pressed / 展开中（accent 或旋转 90° 变纵向）；不常驻每张卡 | Windows 悬停才出现 + 右键 / 键盘菜单键；Android 长按上下文面板；24 |
| `refresh` 刷新 / 重试 | 刷新书架 / 发现 / 来源；失败项「重试」 | 默认 / hover / pressed / 旋转中（700–900ms 每圈，减少动态时停转 + 文案「正在刷新」）/ 失败（静止 + accent）/ disabled | Windows tooltip「刷新（F5）」；Android 下拉刷新交给系统组件；24/20；见 §5.4 |
| `skip` 跳过 | 阅读器「跳过此页」（图片失败 / 加载超时）、跳过引导 | 默认 / hover / pressed / disabled（无可跳过时）；不能替代 `close` 或 `chapter-step` | Windows 失败页就地操作；Android 44dp；24 |
| `tune` 排序 / 筛选 | 排序与筛选入口（搜索结果 / 书架工具条）、「筛选与排序」面板 | 默认 / hover / pressed / 已启用筛选（accent，可加数字徽标，不只靠颜色）；排序方式变化不换图标 | Windows 工具条 20–24；Android 底部 sheet；24 |
| `grid` 网格 | 视图切换的「网格」选项、封面墙密度 | 默认 / 选中（accent + 容器）/ hover / pressed；与 `list` 二选一 | Windows 工具条 20/24；Android 溢出菜单或工具条 24；选中项有文字标签 / 语义 |
| `list` 列表 | 列表视图（目录、搜索结果、历史）、紧凑列表模式 | 同 `grid`（成对） | 同 `grid` |
| `download` 下载 / 缓存 | 下载（明确离线下载）、缓存管理 / 已缓存状态、设置「缓存」 | 默认 / 进行中（文字百分比或 `page-progress`，图标不旋转）/ 已缓存（accent 或 check，配文字）/ disabled；缓存是缓存，不伪装下载任务 | Windows 设置 / 详情 24；Android 24、长按；16–24 |
| `share` 分享 | 分享作品链接 / 截图 / 文本、导出 | 默认 / hover / pressed / disabled（详情未加载）；成功后 Toast，不换图标 | Windows 系统分享 / 复制链接；Android 系统 ShareSheet；24 |
| `info` 信息 | 信息 / 关于、来源说明 / 证据卡、帮助入口 | 默认 / hover / pressed / 当前信息浮层（accent）；不用字母 i，用「证据卡」点 + 行 | Windows hover tooltip 补说明；Android 24；TalkBack 读「信息」 |
| `warning` 警告 | 警告 / 注意（非阻断）、清缓存确认、来源合规提示、部分失败 | 默认 / 强调（`AMBER` #9A6A22；与破坏性动作绑定时可 accent）/ disabled；**必须配文字**，不单独出现 | Windows / Android 24；16px 内联提示可用；不用于替代「全部失败」 |
| `empty` 空态 | 空书架、无搜索结果、无缓存、无历史等空态主图形（48–96）；可配 `search` / `discover` 按钮 | 静态；不循环闪烁 / 不无限动画；与空态文案同时出现；首次入栈后由内容替换 | Windows 居中 64–96；Android 64–96；16–24 也可用于行内；虚线是唯一例外 |
| `offline` 离线 | 离线状态横幅 / 状态条、无网络提示、来源不可达 | 默认 / 强调（amber）/ disabled；与「离线时书架和进度照常」文案一起，不反复弹窗 | Windows 状态条 16–20；Android 顶部 / 列表内 20–24；16px 可用 |
| `continue-read` 继续读 | 书架顶部「继续读」主按钮、详情主按钮（有进度时）、历史条目 | 有进度 = 默认；无进度 = 不显示（改 `read`「开始读」）；hover / pressed；点击直达上次页码 | Windows 焦点后 Enter；Android 44dp 单手可达；24，可 32 大按钮 |
| `reading-mode` 阅读模式 | 阅读器「阅读模式」入口（单页 / 双页 / 连续滚动 / 翻页方向）、设置对应项 | 默认 / 当前模式（accent）/ hover / pressed；菜单选中用文字 + 勾，不只靠图标颜色 | Windows 设置面板 / 阅读器控件 24；Android 底部 sheet 24；不常驻正文 |

## 5. 关键状态与动效

### 5.1 `stack-add`：未入栈 → 已入栈

- 未入栈：`color::INK`（暗底 `color::RAIL_TEXT`）描边 + 加号可见。
- 已入栈：描边切 `color::ACCENT`，`path.plus` 换为 check：`M6.9 13.3l2.1 2.1 4-4.5`（24 网格）；120–140ms 内切换两笔，不缩放整枚图标。
- 点击后：0 步确认、乐观更新、5 秒「已入栈 · 撤销」提示（体验宪章）；不弹确认框、不跳页。取消同理，回到加号。
- 禁用：来源未加载 / 不可用 → 38% 不透明度且不可点，不改图形。
- 触感：Android 一次轻触感（`HapticFeedbackConstants.CONFIRM` 级别）；Windows 无震动。
- 状态不只靠颜色：加号 / 勾的形状 + 文案「已入栈」。`stack-add.svg` 内 `path.plus` 带 class 钩子，供状态切换 / 动效定位。

### 5.2 `chapter-step` 与 `chevron` 的方向镜像

- `chapter-step.svg` 默认朝右 = **下一话**；**上一话** = 水平镜像。`chevron.svg` 默认朝左 = **返回**；**前进** = 水平镜像。
- 镜像方法：CSS `transform: scaleX(-1)`；或 SVG 包一层 `transform="translate(24 0) scale(-1 1)"`；Android VectorDrawable `android:autoMirrored="true"`，Compose `Modifier.scale(-1f, 1f)`；Windows 仅在 RTL 语言下镜像。
- **不要**因为「漫画向左翻 / 向右翻」设置去镜像 `chapter-step`：翻页方向是内容行为，上一话 / 下一话的语义固定，用文案说清。
- 禁用态：首话的上一话、末话的下一话 = 38% 不透明度，**保留位置不隐藏**，避免布局跳动。
- 切章：按下 120ms 内朝目标方向轻移 1px 或 0.96 缩放；减少动态时取消。

### 5.3 选中 / 激活 / 禁用（通用）

- 底部导航 / rail 选中：`currentColor = color::ACCENT` + 轻强调容器（accent 8–10% 或设计系统 accent container）+ 文字加粗；**不只靠颜色**。
- 工具条 toggle（`grid` / `list`）：选中项有背景 + accent 图标；按下 100ms（`motion::PRESS`）。
- 禁用：整枚 38% 不透明度，保留形状；不用 accent 低透明度（会像可点）。
- hover：Windows 在命中区内给 surface 变化（120ms，`motion::HOVER`）；Android 用 ripple / state layer，无 hover。

### 5.4 加载与旋转

- `refresh` 是**唯一允许持续旋转**的图标：700–900ms 每圈，linear 或 ease-in-out，从 12 点方向起转。
- 减少动态（`prefers-reduced-motion` / Android animator duration scale 0）：不旋转，静态 `refresh` + 文案「正在刷新」。
- 其他图标不做循环动画：`discover` 的 `path.spark` 最多一次 120ms 轻缩放；`stack-add` plus→check 120–140ms；`chapter-step` 120ms 轻移。
- 骨架 / 进度用文字或 `page-progress`，不要让图标假装加载（不把 `search` 转成 spinner）。

### 5.5 空 / 离线 / 警告 / 重试 的搭配

| 状态 | 图标与组合 | 文案 / 动作 | 不该做的 |
|---|---|---|---|
| 空书架 | `empty` 48–96 + `discover` / `search` 按钮 | 「你的栈还空着。找到第一本，就从这里开始。」 | 不摆假封面、假进度 |
| 搜索无结果 | `empty` 或小号 `search` + 改词 / 检查已启用源 | 「没有找到「xxx」…」 | 不显示「没有数据」四个字了事 |
| 部分源失败 | 行内 `warning` 或 `refresh` 16–20 + 「还有 N 个源未返回 · 重试」 | 保留已到结果 | 不清空已有结果 |
| 离线 | `offline` + 「当前离线，书架与进度照常」 | 不反复弹「网络错误」 | 不把离线当全部失败 |
| 单页失败 | 就地 `refresh`（重试）+ `skip`（跳过此页） | 不退出、不丢位置 | 不整屏错误覆盖已读内容 |
| 清缓存确认 | `warning` + 释放量 + 「阅读进度不会删除」 | 需确认、显示释放量 | 不删进度、不惊吓 |

## 6. 平台差异（Windows / Android）

### 6.1 尺寸与渲染

| 项 | Windows | Android |
|---|---|---|
| 默认 | 24px；紧凑工具条 20px；状态行内 16px | 24dp；紧凑 20dp；状态行内 16dp |
| 大尺寸 | 32 / 48（空态、引导；空态可 64–96） | 32 / 48dp；空态可 64–96dp |
| 高 DPI | 100–200% 按系统缩放矢量渲染（16px 基准在 150% 下为 24 设备像素） | 按 density 渲染（16dp = 48px @3x） |
| 实现 | 直接嵌 SVG / 解析 path；颜色由 `currentColor` 继承 | VectorDrawable 或 Compose `ImageVector`：`fillColor` 透明、`strokeColor` 白 + tint；`android:autoMirrored="true"` 仅 chevron / chapter-step |
| 预栅格化 | 不推荐；若必须，另做 16/20/24/32/48 × DPI 位图（本稿未生成） | 不推荐；优先矢量 |

### 6.2 交互与触控

- **Windows**：hover 120ms surface 变化 + tooltip（含快捷键）；键盘 focus 2px accent 焦点环；命中区 ≥24×24（`component::KEYBOARD_HIT_MIN`）；鼠标 / 滚轮 / 右键 / 键盘菜单键；无触感。
- **Android**：触控目标 ≥44dp（`component::TOUCH_MIN`），图标仍 24dp；点击 ripple / state layer 100–120ms；长按上下文面板；无 hover；轻触感仅关键确认（入栈、切章边界）；系统返回优先于顶栏返回。
- **图标按钮的可访问名称**：嵌入按钮时以按钮的 `aria-label` / `contentDescription` / `AutomationProperties.Name` 为准。SVG 自带 `role="img" aria-label="中文名"` 只作兜底；按钮已有名称时给 svg 加 `aria-hidden="true"`，避免双重播报。

### 6.3 方向性

- 仅 `chevron` 与 `chapter-step` 支持镜像（RTL）；其余图标不镜像（含 `skip`、`share`、`download`）。镜像不改变线宽 / 圆角。
- 中文 / 英文界面默认 LTR，不需要镜像。`more` 可在纵向菜单里旋转 90°（唯一允许旋转的非动效情形）。

### 6.4 状态颜色 token 与对比度

| 状态 | Light | Dark | 对比度（WCAG 相对亮度） |
|---|---|---|---|
| 默认 | `color::INK` #1F211D on `color::PAPER` #F4F0E7 | `color::RAIL_TEXT` #F2EEE4 on `color::RAIL` #191C19 | 14.27:1 / 14.84:1 |
| 默认（卡面） | INK on `color::CARD` #FCFAF5 | RAIL_TEXT on #232722 | 15.56:1 / 13.09:1 |
| 选中 / 强调 | `color::ACCENT` #D95C36 on PAPER | ACCENT on RAIL | 3.34:1 / 4.53:1 |
| 选中（卡面） | ACCENT on CARD | ACCENT on #232722 | 3.64:1 / 4.00:1 |
| 次要 / muted | `color::MUTED` #73776E on PAPER | `color::FAINT` #A3A69C on RAIL | 4.02:1 / 6.95:1 |
| 警告 | `color::AMBER` #9A6A22 on PAPER | 暗色用设计系统 amber 提亮值 | 4.14:1 |
| 成功 / 已缓存（如用） | `color::GREEN` #3D7A59 on PAPER | 暗色按设计系统 | 4.47:1 |
| accent 小字 | `color::ACCENT_DARK` #B54725 on PAPER | — | 4.74:1 |
| 禁用 | 当前色 38% opacity | 当前色 38% opacity | 不适用（禁用态）；不得作唯一状态线索 |

- 计算方式：WCAG 2.x 相对亮度公式，sRGB；静态 token 计算，**未做真机屏幕测量**。非文本图形门槛 3:1（SC 1.4.11）；正文 4.5:1。
- `ACCENT` 3.34:1 只够图形 / 大号；**正文小字用 `ACCENT_DARK`**。暗色若把 ACCENT 略提亮，以设计系统最终 token 为准（当前 `design_tokens.rs` 同值）。
- 深色背景的卡片 / 浮层用各自 token 再算一次；不要把浅底数值直接套到深色表面。

## 7. 小尺寸验证（16px）

### 7.1 方法（可复现）

1. 无头 Chrome（`--headless=new`、`--force-device-scale-factor=1`、`--hide-scrollbars`）以 **1× DPR** 把每个 SVG 直接渲染为 16×16 实际像素（不是先放大再缩），6×4 tile 截图（304×304）。
2. Pillow 裁出 16×16 原始像素格，**8× 最近邻**放大（未重采样）得到 128×128 复核格；浅 / 深底各一套 → `previews/zoom-16-light.png` / `zoom-16-dark.png`。
3. 另渲染 16/20/24/32/48 五档 1:1 实际像素 → `previews/board-sizes.png`；256×256 逐图标预览 48 张 → `previews/light-*.png` / `dark-*.png`；1440×990 联系表 2 张 → `board-light.png` / `board-dark.png`。
4. 量化检查：以与背景的 RGB 曼哈顿差 >30 判墨，计算 16×16 内 ink bbox 与四边留白；**24/24 在浅 / 深底均无裁切**，墨迹不触 tile 边缘。留白分布：1px ×17 枚、2px ×4 枚（chapter-step、more、list、offline）、3px ×3 枚（chevron、close、skip）。

### 7.2 复核结论

- **24/24 通过**：16px 下形状可辨，无裁切、无糊成一团。最密的 5 枚是 `bookshelf`（3 根书脊）、`discover`（星芒）、`chapters`（3 枚页签）、`page-progress`（圆钮）、`empty`（虚线）；经放大目检仍能读出各自母题。
- 16px 的识别主要靠**轮廓与负形**，不靠细节：`discover` 的星芒、`chapters` 的页签、`empty` 的虚线是各自最后消失的特征。
- 未另做 16px 光学变体：24 枚全部通过，不需要；也不允许为了小尺寸改 1.8 描边。
- 证据图：

![16px 实际像素复核 · 浅底（8× 最近邻放大）](../../assets/icons/previews/zoom-16-light.png)

![16px 实际像素复核 · 深底（8× 最近邻放大）](../../assets/icons/previews/zoom-16-dark.png)

![实际像素尺寸 16/20/24/32/48](../../assets/icons/previews/board-sizes.png)

### 7.3 局限

- 只验证了 Chrome / Skia 在 1× DPR 的矢量栅格化；Windows Direct2D 与 Android 各厂商的 AA、DPI、字体缩放可能不同 → **真机 100–200% DPI 待测**。
- 16px 可辨性来自设计走查 + 像素复核，**不是用户测试数据**；M2 真机走查时复测。

### 7.4 小尺寸使用规则

- 16px 只用于状态行内 / 紧凑工具条；主按钮 / 导航 24；空态 48–96。
- 16px 不额外加粗描边；不改 `stroke-width`、不改 viewBox。
- 命中区不随图标变小：Android ≥44dp，Windows ≥24px（建议 40–44 的图标按钮容器）。

## 8. 避让清单（不做什么）

| 禁止 | 本稿做法 |
|---|---|
| 字母 / 字母变体 | 无字母；`info` 不用「i」，用证据卡；`chapters` 不以 E 为构形 |
| 折纸 / 折角 / 台阶 | 无折角、翻折；`read` 是展开书页 |
| 便签 | 不用便签形；`info` 是完整信息卡，无折角 |
| 印章 / 圆章 | 不用印章、印面 |
| 猫 / 吉祥物 / 人物 | 无角色 |
| 书签缎带 | 无 ribbon；进度用页内滑钮 / 页签 |
| 三横菜单 | 无等长三横；`list` 有圆点，`tune` 有滑钮，`chapters` 从书芯长签 |
| 通用竞品符号 | 不照搬任何阅读器 logo；全部几何自绘；搜索用格位镜框而非通用圆镜 |
| 品牌主标混用 | 不把 D「破格」两格朱叠当通用图标；不把 E 书芯页签主标直接复用（体验宪章：品牌「栈」标记不混作通用图标） |
| 文字 / 数字 / emoji | 无 `<text>`；页码 / 数字由 UI 文本承担 |
| 填充 / 渐变 / 阴影 / 描边加粗 | 全部无 |
| 外部字体 / 图片 / 脚本 | 全部无；`aria-label` 仅元数据 |
| 品牌色硬编码 | 只用 `currentColor`，由 token 决定 |
| 任意旋转 / 拉伸 / 改 viewBox | 等比缩放；仅 `more` 可旋转 90°，仅 chevron / chapter-step 可镜像 |
| 把图标当装饰插画 | 空态最多 96px；不叠渐变 / 发光 / 循环闪烁 |

## 9. 使用规范（Do / Don't）

**Do**

- 用 `currentColor` 继承语义色；24 默认、16 最小；按钮必须给可访问名称与 tooltip。
- 选中 / 已入栈 / 警告 / 离线同时用**形状 + 文案 + 容器**，不只靠颜色。
- Windows：hover + 焦点环 + 快捷键提示；Android：44dp 触控 + 长按上下文 + 轻触感。
- 动效只解释状态变化（100–220ms），尊重减少动态。

**Don't**

- 不要重绘、改线宽、改圆角、给图标加圆角方块底（品牌 tile 只给应用图标）。
- 不要用图标代替文字标签做主操作；`warning` 不单独出现；`empty` 不做加载；`download` 不表达「正在下载」进度。
- 不要把 `close` 当「取消」，不要把 `skip` 当「下一话」，不要把 `search` 转成 spinner。
- 不要镜像除 `chevron` / `chapter-step` 外的图标；不要给图标加彩色圆形 / 方形 chip（除非设计系统定义）。
- 不要为了「更大更醒目」把 16 的线宽加粗；不要用 `stroke-width` 做状态。

**组合与间距**

- 图标 + 文字标签：图标 24，间距 8（`spacing::SM`）；输入框内图标 20，距文字 8。
- 图标按钮：Windows 40×40 / 44×44 容器（命中区 ≥24），Android 44×44 或 48×48 容器；图标 20–24 居中。
- 工具栏多图标：间距 ≥8；分组用 1px `HAIRLINE` 或 16 间距，不用竖线+圆点堆叠。

## 10. 无障碍

- **命名**：每个 SVG 自带 `role="img"` + `aria-label="中文名"` 兜底；嵌入按钮时以按钮名称为准（`aria-label` / `contentDescription` / `AutomationProperties.Name`），装饰性 svg 加 `aria-hidden="true"`，避免双重播报。
- **图标按钮**必须有名称与可见 tooltip（Windows）/ 长按说明（Android）；高风险动作（清缓存、删除）必须配文字，不能只放图标。
- **对比度**：默认 14.27:1 / 14.84:1；强调 3.34:1 / 4.53:1；muted 4.02:1；amber 4.14:1；均 ≥3:1（WCAG 1.4.11 非文本）。`ACCENT` 不用于正文小字（用 `ACCENT_DARK` 4.74:1）；禁用 38% 不参与对比度门槛。
- **不单靠颜色**：选中 = accent + 容器 / 字重；已入栈 = check + 文案；警告 = 三角 + 文案；离线 = 斜杠 + 文案。
- **焦点**：Windows 2px accent 焦点环 + 2px offset（按设计系统）；不因图标小而去掉焦点。
- **触控**：Android ≥44dp（`component::TOUCH_MIN`）；Windows 键盘命中 ≥24（`KEYBOARD_HIT_MIN`）；图标 16 时命中区不变。
- **动效**：减少动态时停用旋转 / 位移，只保留即时状态切换。
- **高对比度**：currentColor 跟随系统前景；未做独立高对比度 SVG 变体，形状本身可辨。
- **语言**：`aria-label` 当前为中文；英文 / 多语言由 UI 层覆盖 label，不改 SVG。

## 11. 文件、统计与复现

### 11.1 交付文件

- `docs/product/icon-system.md`（本文档）
- `assets/icons/*.svg`：**24** 个，共 8,820 字节；文件名见 §3.4 索引（逐个可点）。
- `assets/icons/previews/*.png`：**53** 张，共约 676 KB。
  - `light-<name>.png` ×24 / `dark-<name>.png` ×24：256×256 画布，192px 图标居中，32px 留白；浅底 #F4F0E7 + 墨 #1F211D，深底 #191C19 + 纸 #F2EEE4。
  - `board-light.png` / `board-dark.png`：1440×990 联系表（24 图标 + 名称 / 中文 + 索引）。
  - `board-sizes.png`：1440×660，16 / 20 / 24 / 32 / 48 五档 1:1 实际像素，浅 / 深两段。
  - `zoom-16-light.png` / `zoom-16-dark.png`：1000×860，16px 原始像素 8× 最近邻放大（未重采样）。
- 另：`assets/icons/transparent/` 下 24 张 256×256 透明底 RGBA PNG 为后续补充（非本稿生成，不计入 53 张预览）。
- 渲染用 HTML 为临时脚本，不在交付范围；交付物只有上面三类。

### 11.2 复现命令（示意）

```bash
# 1) 用无头 Chrome 以 1x DPR 渲染联系表/像素板（HTML 内联 24 个 SVG）
chrome --headless=new --disable-gpu --hide-scrollbars \
  --force-device-scale-factor=1 --window-size=1440,990 \
  --screenshot=assets/icons/previews/board-light.png board-light.html
# 2) 16px 实际像素板：304x304 截图中按 48px 步长裁 16x16，再最近邻放大 8x
```

### 11.3 验收核对

- [x] 24 个自包含 SVG；24×24 viewBox；1.8 描边；`fill="none"`；`stroke="currentColor"`；圆头圆角
- [x] 覆盖 32 个命名语义（§3.2 逐项）；24 图形 = 32 − 8 组归并
- [x] 每个图标给出命名、用途、状态、平台差异（§4）
- [x] 256px 浅 / 深预览各 24 张 + 联系表 2 + 实际尺寸 1 + 16px 放大 2（共 53 PNG）
- [x] 16px 实际像素 + 8× 最近邻复核，24/24 无裁切（§7）
- [x] 无文字 / 字母 / 折纸 / 便签 / 印章 / 猫 / 书签缎带 / 三横菜单
- [x] 只写 `docs/product/icon-system.md` 与 `assets/icons/` 下文件
- [ ] 真机 Windows 100–200% DPI、Android 各厂商渲染 / 遮罩、TalkBack / Narrator 实读（M2 前）
- [ ] Android VectorDrawable / Compose ImageVector 与 Windows 资源导出（M2）
- [ ] 用户测试 / 可交互动效原型（当前为规范建议）

## 12. 未做与待验证

- 真机（Windows 100–200% DPI、Android xxhdpi/xxxhdpi 与厂商渲染差异）未测；本稿 16px 结论来自无头 Chrome 1× DPR 栅格化。
- Android VectorDrawable / Compose `ImageVector`、Windows Direct2D 资源未生成；本稿只交付 SVG 源 + 预览 PNG。
- 动效未做可交互原型；时长 / 缓动为规范建议（对齐 `design_tokens.rs` motion 与体验宪章），待原型验证。
- 未做商标 / 版权检索；不与品牌主标合并声明。品牌 D/E 仍为第二轮概念，未终稿。
- 暗色 `ACCENT` 若提亮，以设计系统最终 token 为准；本稿对比度按当前 `design_tokens.rs` 值计算。
- 16px 可辨性不是用户数据；需 M2 真机走查复测。

---

*漫栈 MangaStack · M1 图标系统 v1 · 2026-12-24 · 原创几何，无外部字体/图片/脚本；未做正式商标近似检索。*
