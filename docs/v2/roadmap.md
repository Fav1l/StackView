# StackView V2 · 本地路线与门禁

> V2 各阶段通过 Gate 后提交并打 tag。五个阶段已全部并入 `main`，仓库随后归档为只读；
> 旧 `main`（`a0ecdfb` 及其 101 个祖提交）作为新 `main` 的第一父链完整保留。

## V2-0 基线与真源
- V2 基线提交（含上一轮 P0）；开发期在独立本地历史上推进，收尾时以旧 `main` 为第一父链
  重接到 `main`（旧的 102 个提交全部保留为祖先，V2 五个提交逐一保持原树内容）。
- 新文档 `docs/v2/*`；旧 roadmap 归档到 `docs/archive/roadmap-pre-v2.md`，`docs/roadmap.md` 仅作指针。
- Gate：docs 链接 0 坏；旧分支/远程未变。

## V2-A 设计系统与组件（tag `v2-a`）
- 单一 token 源 `design/tokens.json` 生成 Compose `Tokens.kt` 与 Rust `design_tokens.rs`；对比度测试；`Theme.kt` 接入 tokens；`ui/kit` 组件；图标统一。
- Gate 实测：`python tools/gen_design_tokens.py --check` 一致；`python tools/check_design_tokens.py` 报 V2 surfaces 0 裸色；`cargo test -p stackview-core` 含 3 个 token 对比度/锚点测试通过。

## V2-B Android 壳层与发现/书架/我的（tag `v2-b`）
- 三主页面重做；删除全部“建设中”假入口；首页 LazyColumn/LazyRow；状态体系（loading/empty/error/stale）；来源与笔记接真实 core 数据；双轨文案与行为对齐。
- Gate 实测：AVD `stackview_api36` 实机截图（`analysis/stackview/v2-screens/03-home-novel.png`、`08-home-comic.png`、`09-library-empty.png`、`10-mine.png`、`11-source.png`、`12-notes.png`、`13-import-sheet.png`、`14-library-one-book.png`）；`uiautomator dump` 主导航节点均有 `content-desc`；`assembleDebug` / `testDebugUnitTest`（5 通过）/ `lintDebug` 全绿。

## V2-C 阅读器
- 文本：快速设置面板改为显式字体行、行距预设、五个具名纸样；PTQ 翻页下长按改用 `PointerEventPass.Initial` 自行计时（原先父层 `detectTapGestures` 被 PTQ 的 Main pass 消费，长按永不触发）。
- 字符级选区（2027-01-01 重做）：分页行携带真实正文区间 `[start,end)` 与段落缩进前缀；合成行（章号 / 标题 / 页脚）不参与选区，因此不再出现"选几个字、线画到页面最上面"；长按用超时等待（手指静止也计时）+ 按住拖动实时扩选；长按选词走平台 ICU（UAX#29，显式 zh locale，与系统文本选区同源），分词器把整行无标点连写当成一段时退成单字起选，绝不整行全选；起止手柄贴真实首尾字符、按字符拖动；高亮只覆盖选中区间、不染行首缩进；沉浸式选取：拖动过程只显示高亮与手柄，松手后才浮出操作条；浮条默认落在选区下方，选区进入页面下方四分之一或下方放不下时翻到上方（高度按实测自适应），含划线 / 复制 / 想法 / 取消；带想法的划线在朱线末端标一枚铅笔（内联 Material edit 字形 path，Apache-2.0，未引入 material-icons 依赖，13dp），与纯划线一眼区分。
- 漫画：顶部 chrome 换成 token 化 44dp 命中区 + 自绘 `ReaderGlyph`（夜间/目录/书签），底部 chrome 换 token、发丝线分界、上一话/下一话 48dp 命中；导航 sheet 保留章节/页格/书签三 tab。
- 审计补齐（2027-01-01，用户指出「标 ✅ 却跑不通」类问题后逐条实测）：
  - 本地书全文搜索此前完全失效：`searchCached` 只调 `online.search_cached`（Rust 只扫 `cache/chapters/*.txt`，仅在线阅读抓章才写），本地书 `onlinePaths` 为空导致命中全被丢弃。新增 Rust `library.search`（`storage.search_chapters`）直接检索 `chapters.content_text`，偏移按 Unicode 字符口径；Android 按来源分流（本地 `library.search` / 在线 `online.search_cached`），文案与空态按来源如实区分。AVD 实测搜 `0000` 命中「第 1 章 · 全文」，点击可跳转。
  - 划线/想法此前无法删除：Rust `highlight.delete` 早存在但全工程无 UI 调用，`NoteItem` 连 `id` 都没解析。「我的 · 笔记」补逐条删除（先本地摘除、失败回滚、成功后回写书列表计数）。AVD 实测 4 条 → 删除 1 条 → 3 条。
- Gate 实测：
  - 选区：日志 `TextReader: longpress(initial) at y=310` + `analysis/stackview/v2-screens/25-reader-selection.png` 显示工具条与选区（真实长按路径，非注入假状态）。
  - 漫画 chrome：`23-comic-chrome.png`，UIA 显示 `返回书架 / 夜间模式：纸白 / 目录：章节、页格与书签 / 添加本页书签 / 上一话 / 下一话`。
  - 未完成：选区只在本页内生效（拖出页面不跨页扩选）；TOC 搜索面板未加关键词定位；PTQ 跨章中帧录屏未采集。

## V2-D Windows 对齐
- `ui_draw.rs` 全部颜色改引 `stackview_core::design_tokens::color`（含 6 色封面板），与 Android 同一 token 源。
- `Screen::Discovery` 由 text-only 初版重做为双轨编辑台：01 小说（猜你喜欢 / 热门分类 / 火热连载）与 02 漫画（日/国/韩三榜）在同一屏，`← →` 切轨、`R` 强刷、右上角刷新与返回书架；数据走真实 `platform.jiuai.channel` + `platform.jiuai.home` + `platform.lizi.rank` + `platform.lizi.home`，两条轨分别回投（慢的漫画网关不再拖住小说轨），失败显示真实错误文案。
- 内存/串线修复：关闭书或切换书时 `bump_gen()` + 清空 bitmap cache / pending 集合 / 封面键；`ImageReady`、`ImageDecodeFailed`、`BoundsReady`、`DiscoveryLoaded` 全部按 `job_gen` 丢弃过期响应（此前旧书页缓存会留存到下一本，长条漫因此额外背一份峰值）。
- Gate 实测（Release，DPI 144，AVD 无关）：
  - `--self-test`：`ok=true`，20/20 检查通过（IME/焦点/Tab 遍历/文楷集合等）。
  - `--bench`：`all_gate0_stress_pass=true`；`peak_ws=94.32MB`（≤100）、idle `63.18MB`（≤70）、`peak_bmp_cache=23.97MB`；漫画翻页 interval p95 `16.15ms`、长条漫滚动 p95 `16.90ms`（`max=81.27ms` 单帧尖峰仍存在）、import 主线程最大间隔 `22.14ms`；`errors=[]`。
  - 视觉：`analysis/stackview/v2-win-ui4/discovery-novel.png`、`discovery-comic.png`（1792×1286，含真实在线榜单）。
  - 未完成：Windows 端没有划线/想法；`Screen::Discovery` 卡片不可点进详情；100/150/200% 三档截图只覆盖当前 150%。

## V2-E 固化
- 证据与自检脚本、README/AGENTS/CHANGELOG 同步、APK 与 Windows release 本地构建；所有验证命令实跑并记录。未过项诚实列在 README。
- 收尾实测：docs 链接 0 坏；token 生成零漂移且 V2 surfaces 0 裸色；`cargo fmt --check` 通过；
  `cargo clippy --workspace --all-targets -- -D warnings` 通过；`cargo test --workspace`
  66 passed / 4 ignored（core）+ 5 passed（windows）；Android `assembleDebug` /
  `testDebugUnitTest`（5 通过）/ `lintDebug` 全绿。
- 仓库随后归档为只读；CI 配置保留，供 fork 使用。

## 明确不做
不换包名/品牌、不绕过登录付费 DRM、不做云同步/听书/自动翻页、不新增未经实测的数据源。
