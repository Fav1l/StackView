# 双源生态实证研究：开源阅读书源 × 异次元图源

> 日期：2026-12-24 · 负责人：lead · 状态：本轮实证结论文档，不是联网兼容性证明
> 样本来自用户提供的两个演示源；产品背景是栈View / StackView 从漫画转向小说阅读。

## 0. 结论先行

1. **异次元是漫画平台，其 848 条是图源（Image）；开源阅读 22 条是小说书源（Text）。** 两条轨必须分开：图源不进入小说搜索、书架或续读；不能因为样本里的 `bookSourceType` 偶尔混杂就把它当文本源。
2. **两生态是同一谱系的两个方言，不是同一份 JSON。** 开源阅读是嵌套对象（`ruleSearch.bookList`、`ruleToc.chapterList` 等）；异次元是扁平字段（`ruleSearchUrl`、`ruleChapterList`、`ruleBookContent` 等）。我们已将两者归一化到同一组 slot 名。
3. **能导入 ≠ 能联网搜索。** 按当前 Rust 静态审计（不含执行）：开源阅读 22 条中仅 4 条是声明式候选、17 条含脚本信号、1 条登录/验证门；异次元 848 条中 413 条声明式候选、384 条含脚本、20 条登录/验证、31 条规则不完整。全部候选都**未经在线实测**。
4. **轻悦时光不是开源阅读同源。** qysg 的书源以 `async function search/info/chapter/content` 的 JS 源码为主体，由 WebView 运行；不是 BookSource JSON。第一版不宣称兼容，也不为它引入 WebView。
5. **开源阅读官方仓库已因侵权公告清空**（2026-05-27）；喵公子版主仓已闭源、只发 HAP。我们只把公开早期 fork 的 `BookSource.ets` 当作模型证据，不能把它当作可合法分发的源内容来源。
6. **本轮只做了纯本地的解析、归一化、能力报告与 UI 接入演示；没有任何 HTTP 规则执行、JS 执行、登录或下载。**

## 1. 样本、哈希与编码

| 文件 | 大小 | SHA-256 | 说明 |
|---|---:|---|---|
| `docs/samples/yuedu-shuyuan.json` | 163,824 B | `00644eda44f0fcabcfc015a024480376638d5e7a381a2010aeedfca5aa797845` | 开源阅读书源数组，22 条 |
| `docs/samples/yiciyuan-74.json` | 1,673,244 B | `f0f8b0562c0cbb018d3a7de2a15b6dca27ba8467ff8bfa2275a73863942fc861` | 异次元图源下载物：纯 ASCII Base64 文本 |
| `docs/samples/yiciyuan-74.decoded.json` | 5,027,463 B | `de882e330d04d78a36360ad23916d09e06a0a263fabbfa3dbabb28c8a1d8cf35` | Base64 解码 → zlib 解压后的 JSON 数组，848 条 |

来源（2026-12-24 用本机代理拉取）：
- 开源阅读：[bitbucket.org/xiu2/yuedu/raw/master/shuyuan](https://bitbucket.org/xiu2/yuedu/raw/master/shuyuan)
- 异次元：[yck2027.vip/yiciyuan/tuyuans/json/id/74.json](https://www.yck2027.vip/yiciyuan/tuyuans/json/id/74.json)

异次元下载物的处理步骤可复现：文件开头为 `eNrs…`，全部是可打印 ASCII → 标准 Base64 解码得到 1,254,932 字节，前两字节 `0x78 0xda` → zlib 解压得到 5,027,463 字节 JSON 数组（848 条）。脚本：[decode_sample.py](../../tools/decode_sample.py)。

**为什么不把原始样本全量提交到 git：** 文件体积（解压 5 MB）且是第三方源清单，混有成人/灰产站点与时效性内容；仓库只保留可复现的抓取说明、哈希与聚合统计（`docs/samples/README.md`）。本地 `docs/samples/*.json` 已在 `.gitignore` 中排除，但保留用于复跑。

## 2. 结构对比

### 2.1 开源阅读 BookSource（22 条，全部 Text）

- `bookSourceType`: 22/22 为 `0`（文本）。`enabled`: 12 true / 10 false；10 条 disabled 的组名多含「人机验证-搜索」「搜索暂不可用」等。
- 嵌套规则对象：`ruleSearch{bookList,name,author,bookUrl,coverUrl,intro,kind,lastChapter,wordCount,checkKeyWord}`；`ruleBookInfo{tocUrl,init,downloadUrls,...}`；`ruleToc{chapterList,chapterName,chapterUrl,nextTocUrl,isVip,isVolume,updateTime}`；`ruleContent{content,nextContentUrl,replaceRegex,imageStyle}`；`ruleExplore{...}`。
- 顶层：`searchUrl`、`exploreUrl`、`loginUrl`、`loginUi`、`header`、`bookUrlPattern` 等。
- 一条真实样本（起点中文）的 `searchUrl` 就是 `@js:`; 有的搜索列表规则是 `<js> ... java.getElement(...) ...`。所以不能只看有没有 `searchUrl` 就认为可以声明式执行。

### 2.2 异次元 图源（848 条，全部 Image）

- 扁平字段（截取出现频率最高的）：`ruleSearchUrl`（825 条非空）、`ruleSearchList` / `ruleSearchName` / `ruleSearchNoteUrl` / `ruleSearchAuthor`、`ruleChapterList` / `ruleChapterName` / `ruleContentUrl`、`ruleBookContent`、`ruleChapterUrlNext`、`ruleFindUrl`（783 条）、`loginUrl` / `loginUrlResult`、`httpUserAgent`、`ruleSearchUrlNext`、`ruleBookContentDecoder`。
- 类型声明混杂：`bookSourceType` 为「漫画」822 条、字符串 `2` 12 条、`1` 4 条、`0` 9 条、`3` 1 条；`enable` 全为 true。虽然类型字段不齐，但**来源平台是漫画**，代码把所有 Yiciyuan 方言统一路由到 `ContentKind::Image`，同时保留 `declared_type` 供显示与审计。另有 21 条没有任何规则字段（空壳），仍被接收为 Image 并标记 `Incomplete`，不是丢掉或误当文本。

### 2.3 归一化映射（代码实现）

`crates/stackview-core/src/sources.rs` 将所有源映射到一组共享 slot，因此未来规则执行器只消费一种形状：

| 共享 slot 示例 | 开源阅读来源 | 异次元来源 |
|---|---|---|
| `search.url` | `searchUrl` | `ruleSearchUrl` |
| `search.list` | `ruleSearch.bookList` | `ruleSearchList` |
| `search.book_url` | `ruleSearch.bookUrl` | `ruleSearchNoteUrl` |
| `book_info.toc_url` | `ruleBookInfo.tocUrl` | `ruleChapterUrl` |
| `toc.list` / `toc.url` | `ruleToc.chapterList` / `chapterUrl` | `ruleChapterList` / `ruleContentUrl` |
| `content.content` | `ruleContent.content` | `ruleBookContent` |
| `explore.url` | `exploreUrl` | `ruleFindUrl` |
| `login.url` | `loginUrl` | `loginUrl` |

未识别但有用的字段（喵公子扩展 `jsLib`、`loginCheckJs`、`coverDecodeJs`、`ruleReview`、`exploreScreen` 等）目前被忽略，不作为已支持能力。

## 3. 能力静态审计（Rust 核心的真实输出）

口径：`crates/stackview-core/src/sources.rs::classify`。读取归一化后所有 slot 值；命中 `@js:`、`<js>`、`</js>`、`java.`、`@webview`、`<put`、`@put`、`javascript:` 任一即计入 `script_slots`；`loginUrl` 非空或组名含「人机验证/验证码/登录/login/captcha/账号」计入 `login_gate_hint`。`Readiness` 优先级：`Incomplete`（缺 8 个核心 slot 之一）→ `NeedsScript` → `LoginOrVerification` → `DeclarativeCandidate`。**这是静态审计，不是规则可执行性/联网成功证明。**

| 样本 | 总数 | DeclarativeCandidate | NeedsScript | LoginOrVerification | Incomplete |
|---|---:|---:|---:|---:|---:|
| 开源阅读书源（Text） | 22 | 4 | 17 | 1 | 0 |
| 异次元图源（Image） | 848 | 413 | 384 | 20 | 31 |

- 开源阅读的 4 条声明式候选：得奇小说网、快书网、天天看小说、就爱文学。**尚未联网验证**。
- 与字段级关键字扫描（`docs/research/source-sample-stats.txt`，例如 16 条源出现 `@js:`、11 条出现 `java.*`）的差异来自统计口径：前者是字段文本扫描，后者还看缺失 slot、登录门和优先级。以本表与 `source-probe-output.txt` 为准。
- 复跑：

```powershell
cargo test -p stackview-core
cargo run -p stackview-core --example source_probe -- docs/samples/yuedu-shuyuan.json docs/samples/yiciyuan-74.json
```

当前输出：22 accepted/0 rejected（Text=22）；848 accepted/0 rejected（Image=848，novel_text=0）。原始输出见 [source-probe-output.txt](source-probe-output.txt)。

## 4. 上游与相邻项目核对

### 4.1 开源阅读（Legado）官方仓库

- 地址：<https://github.com/gedoor/legado>
- 2026-12-24 克隆后只剩 `README.md` 和公告图片；README 是侵权公告，写明项目涉及侵权行为、承担相应法律责任、删除项目内容（提交日期 2026-05-27）。
- 结论：**不能再从官方仓库取得解释器代码作对照，也不应把它的源和内容当成可自由分发资源。** 我们的规则语法判断来自公开样本（用户提供的 BookSource JSON）与早期 fork 模型，不是对当前官方实现的复刻。

### 4.2 喵公子版（开源阅读鸿蒙/Flutter 系）

- 主仓 <https://github.com/mgz0227/legado-Harmony>：README 说明“由于盗版猖獗…鸿蒙版包括后续 Flutter 重构安卓、iOS 版将不再开源”，仓库只分发 HAP；早期赞助/联系信息与喵公子一致。
- 公开早期 fork <https://github.com/potter0124/harmony-ledago> 的描述为“归属 B 站喵公子，只做学习之用”。读取其 `entry/src/main/ets/database/entities/BookSource.ets`（884 个文件树）：字段结构仍与 BookSource 一致（`bookSourceUrl`、`bookSourceName`、`bookSourceType: 0 文本/1 音频/2 图片/3 文件`、`searchUrl`、`ruleSearch`、`ruleBookInfo`、`ruleToc`、`ruleContent`、`ruleExplore`），并带扩展：`jsLib`、`loginCheckJs`、`coverDecodeJs`、`ruleReview`、`exploreScreen`、`bookSourceGrade/Score`、`isTop` 等。
- 结论：**以 BookSource 嵌套 JSON 作为共同基线；喵公子扩展字段先识别/保留，不声称已支持 JS 库或段评。**

### 4.3 轻悦时光 qysg

- 仓库：<https://github.com/autobcb/qysg>，本地浅克隆提交 `9275f48`（2026-09-13）。README 自述：“一款多平台可用的阅读软件，通过 webview 来运行书源以达到多平台兼容的效果。”
- 其“书源”是 JS 模块：`async function search(key,page)`、`info(bookurl)`、`chapter(tocUrl)`、`content(url)`、`getfinds()`、`find(url,page)`、`pay`、`login`、`imagedecrypt`、`shouldOverrideUrlLoading` 等；正文允许 `img` 与 base64/`imageDecode`，依赖 Flutter JS bridge（`FlutterJSBridge`/`flutter_inappwebview`）。
- 结论：**与 BookSource JSON 不同源。** 要兼容 qysg 需要 JS 执行环境 + 大量宿主 API + 可能的 WebView；第一版不做，不能以“兼容其他源”名义静默降级成不执行。

### 4.4 其他参考

- 搜索时看到不少 Legado 系 fork / 兼容客户端（如 `LegadoTeam/legado`、`mgz0227/legado-Harmony`、iOS/桌面兼容项目等）；具体实现与许可证未逐一审计，只作为生态存在的线索，不作为契约依据。

## 5. 对 StackView 的决定

- **书源 / 图源分轨**：`ContentKind::Text` 只来自开源阅读/兼容 BookSource；`ContentKind::Image` 只来自异次元图源。小说搜索只查 Text；图源页独立、默认全禁用；绝不把 848 图源塞进小说搜索。
- **第一版兼容承诺**：解析、导入检测、能力报告、归一化；规则执行先做声明式候选（URL 模板、CSS/XPath/JSONPath、正则替换），未做；JS 沙箱只作后续路线，必须无宿主逃逸、可超时/可取消；WebView 登录、验证码、付费/DRM 绕过不做。
- **演示源**：用户指定暂作默认测试源。但不把 22 条/848 条全部自动启用：建议一键安装 `demo-test-pack`，只将经过精确哈希白名单的小量文本源列为可试运行，图源整个轨不默认启用（详见 [source-contract-v2.md](source-contract-v2.md) §5）。
- **版权**：书源只是规则；书的内容可能受版权保护。Legado 官方被清空的公告就是信号。我们不分发受版权保护的书籍正文、不自动绕过登录/付费/验证码、不内置大段源内容；本地导入只处理用户自己的文件。
- **真实边界**：本轮源码的 `source_probe` 只验证“能读两种 JSON 并给出静态分类”；没有网络请求执行；4 条/413 条候选的在线可用率未知。

## 6. 相关文件

- 代码：[sources.rs](../../crates/stackview-core/src/sources.rs) · [source_probe.rs](../../crates/stackview-core/examples/source_probe.rs) · [local_import.rs](../../crates/stackview-core/src/local_import.rs)
- 契约：[source-contract-v2.md](source-contract-v2.md)；样本统计：[source-sample-stats.txt](source-sample-stats.txt)、[source-probe-output.txt](source-probe-output.txt)
- 旧漫画时代 source-contract 已归档，仅作历史资料。
