# Changelog

本项目没有正式版本号。里程碑与验收证据以 [docs/v2/roadmap.md](docs/v2/roadmap.md) 为准。

## [未发布] — 2027-01-01

### Added
- 共享 Rust 内核：SQLite schema v4（books / chapters / progress / bookmarks / settings / book_style /
  online_books / online_progress / reading_history / online_bookmarks / highlights）
- 平台直连适配器：栗子漫画、就爱文学（列表 / 排行 / 详情 / 目录 / 正文 / 搜索）
- Android：双轨发现首页、频道页（男生/女生）、在线阅读器（并入书架同款 TextReader）、
  已缓存章节全文搜索、在线书签、划线 / 想法、我的 → 笔记
- Android V2：三主页面重做（发现 / 书架 / 我的）、书架双列网格与单入口「入栈」导入、
  来源状态与笔记接真实 core 数据、阅读器快速面板（显式字体行 / 行距预设 / 具名纸样）、
  选区字符级手柄与松手后贴选区浮条、漫画阅读器 token 化顶底栏
- Android 全文搜索分两条通路：本地书走新增的 Rust `library.search`（检索全书
  `chapters.content_text`），在线阅读走 `online.search_cached`（只覆盖已抓取章节）
- Windows V2：界面颜色改引 `stackview_core::design_tokens`；Screen::Discovery 重做为双轨编辑台
  （小说三栏 + 漫画三榜同屏，`← →` 切轨、`R` 刷新，两轨分别回投）
- 设计 token：`design/tokens.json` 单一真源，生成 Compose `Tokens.kt` 与 Rust `design_tokens.rs`

### Fixed
- Android 小说阅读器：PTQ 仿真翻页在 Main pass 消费指针，父层 `detectTapGestures` 收不到长按。
  改为在 `PointerEventPass.Initial` 自行计时，命中后才吞事件，翻页手感不变。
- **Android 小说选区整组重做**（此前 README 标 ✅ 但实际多处失效）：
  - 「选几个字、红线画到页面最上面」：章号 / 标题 / 页脚等合成行的正文偏移都是 `0`，
    任何选区都会命中它们。分页行改为携带真实正文区间 `[start,end)`，只有 `PAGE_BODY`
    且 `end > start` 的行参与选区。
  - 长按永不触发：手指静止时收不到指针事件，改为超时计时而非事件驱动。
  - 只能整行选：改为字符级命中，长按选词起选、按住拖动实时扩选、起止手柄按字符调整；
    段首缩进前缀不计入正文偏移，不再被一起染色。
  - 沉浸式选取：拖动过程只显示高亮与手柄，松手后才浮出操作条；浮条默认落在选区下方，
    选区进入页面下方四分之一或下方放不下时翻到上方。
  - 长按选词改为显式走平台 ICU（UAX#29，zh locale）：`TextLayoutResult.getWordBoundary`
    读的是 `TextPaint.textLocale`（系统 locale），中文下会把整句当一个 token。
- 带想法的划线在朱线末端标一枚 13dp 铅笔（内联 Material `edit` 字形 path），与纯划线区分。
- 本地书全文搜索此前完全失效：`searchCached` 只调 `online.search_cached`，Rust 侧只扫
  在线阅读的 `cache/chapters/*.txt`，本地书命中全被丢弃。新增 Rust `library.search`
  直接检索 `chapters.content_text`（偏移按 Unicode 字符口径），Android 按来源分流。
- 划线 / 想法此前无法删除：Rust `highlight.delete` 早存在但无 UI 调用，`NoteItem` 连 `id`
  都没解析。「我的 · 笔记」补逐条删除（先本地摘除、失败回滚、成功后回写书列表计数）。
- Windows：关闭 / 切换书籍后旧页位图缓存与在途解码任务残留（引入解码代际，
  `ImageReady` / `ImageDecodeFailed` / `BoundsReady` / `DiscoveryLoaded` 按 `job_gen` 丢弃过期响应）。
- Windows：漫画网关慢时不再阻塞小说轨（发现页两条轨分别回投）。

### Performance（Windows Release，150% DPI）
- 峰值 WS `94.3MB`（红线 ≤100）、空闲 `63.2MB`（≤70）、位图缓存峰值 `23.97MB`。
- 150 页漫画翻页帧间隔 p95 `16.15ms`；长条漫（1.2 万–2 万 px，5 张）滚动 p95 `16.90ms`，
  仍存在 `81.3ms` 单帧尖峰。
- `--self-test` 20/20 通过；`--bench` `all_gate0_stress_pass=true`。

### Known issues
- 见 README「已知问题」与 [docs/v2/roadmap.md](docs/v2/roadmap.md) 各阶段的「未完成」条目。
