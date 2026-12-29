# Changelog

本项目没有正式版本号。里程碑与验收证据以 [docs/roadmap.md](docs/roadmap.md) 为准。

## [未发布] — 2026-12-29

### Added
- 共享 Rust 内核：SQLite schema v4（books / chapters / progress / bookmarks / settings / book_style /
  online_books / online_progress / reading_history / online_bookmarks / highlights）
- 平台直连适配器：栗子漫画、就爱文学（列表 / 排行 / 详情 / 目录 / 正文 / 搜索）
- Android：双轨发现首页、频道页（男生/女生）、在线阅读器（并入书架同款 TextReader）、
  已缓存章节全文搜索、在线书签、划线 / 想法（草稿，有已知问题）、我的 → 笔记
- Windows：Screen::Discovery 初版（仅 cargo check）

### Known issues
- 见 README「已知问题」与 docs/roadmap.md 的 M2.4 未完成清单。
