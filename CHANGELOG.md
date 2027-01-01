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
  选区起止手柄与工具条跟随、漫画阅读器 token 化顶底栏
- Windows V2：界面颜色改引 `stackview_core::design_tokens`；Screen::Discovery 重做为双轨编辑台
  （小说三栏 + 漫画三榜同屏，`← →` 切轨、`R` 刷新，两轨分别回投）
- 设计 token：`design/tokens.json` 单一真源，生成 Compose `Tokens.kt` 与 Rust `design_tokens.rs`

### Fixed
- Android 小说阅读器：PTQ 仿真翻页在 Main pass 消费指针，父层 `detectTapGestures` 收不到长按。
  改为在 `PointerEventPass.Initial` 自行计时，命中后才吞事件，翻页手感不变。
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
