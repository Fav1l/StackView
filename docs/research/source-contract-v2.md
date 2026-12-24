# 双源导入契约 v2：开源阅读书源（Text）与异次元图源（Image）

> 状态：v2 设计提案（静态样本分析，**未做在线兼容性实测**）
> 日期：2026-12-24
> 输入：[source-sample-stats.txt](<E:/MangaStack/docs/research/source-sample-stats.txt>)、[yuedu-shuyuan.json](<E:/MangaStack/docs/samples/yuedu-shuyuan.json>)、[yiciyuan-74.decoded.json](<E:/MangaStack/docs/samples/yiciyuan-74.decoded.json>)
> 上位契约：[source-contract.md](<E:/MangaStack/docs/research/source-contract.md>)（v1 的网络、错误、缓存、健康与合规边界继续适用）

## 0. 范围与不可误读的三条结论

本文定义 v2 的**导入规则**设计：同一应用识别两种生态的 JSON 源配置，归一化成两种互不混淆的领域模型；规则只经共享内核取数、解析、缓存和报告，不代表已经实现。样本足以证明结构差异与风险，不足以证明任何源可成功抓取、页面可解析或内容合法。

1. **先分内容轨，再谈“源”**：开源阅读样本 22 条全部是 `ContentKind::Text` 文本书源；异次元是漫画平台，样本 848 条全部是 `ContentKind::Image` 图源，**即使其原始 `bookSourceType` 混有 `0`/`1`/`2`/`3`/`漫画`，也不得把其中 9 条 `0` 当小说**。内容轨由导入适配器/生态决定并持久化，不能由显示名、字段名 `bookSource*` 或 raw type 猜。
2. **结构不同，不能共用一套 rule 拍平器**：开源阅读是嵌套对象 `ruleSearch`、`ruleToc` 等；异次元是顶层扁平字段 `ruleSearchList`、`ruleChapterList`、`ruleContentUrl` 等。v2 用两个 dialect 编译器产出同一操作/实体语义，原始字段永不泄漏到 UI。
3. **导入不等启用，更不等兼容**：样本记录数只说明“读到了多少 JSON”。能力报告是静态分析；`live_tested` 必须为 `false`。禁止写“已兼容 848 条/所有源可用”。v2 导入能力是 v1 “仅内置源”边界的新增提案，需产品/法务确认后才进入发行范围。

## 1. 两生态样本：结构与计数证据

### 1.1 总体结构与原始启用字段

| 维度 | 开源阅读（Yuedu） | 异次元（Yiciyuan） |
|---|---|---|
| JSON 记录数 | **22** | **848** |
| 归一化内容轨 | **Text（全部 22）** | **Image（全部 848）** |
| `bookSourceType` 原值分布 | 数字 `0` × 22 | 字符串 `漫画` × 822；`2` × 12；`0` × 9；`1` × 4；`3` × 1 |
| 原始启用字段 | `enabled=true` 12；`enable` 0 | `enable=true` 848；`enabled` 0 |
| 搜索声明 | `searchUrl` 22；`ruleSearchUrl` 0；`ruleSearch` 22 | `searchUrl` 0；`ruleSearchUrl` 825；`ruleSearch` 0 |
| 发现声明 | `exploreUrl` 14；`ruleExplore` 13；`ruleFindUrl` 0 | `exploreUrl` 0；`ruleExplore` 0；`ruleFindUrl` 783 |
| 登录/头字段 | `loginUrl` 非空 4；`header` 非空 5 | `loginUrl` 非空 48；`header` 非空 0（另扫描发现 `httpUserAgent` 非空 474） |
| 规则形态 | 所有 22 条的 `ruleSearch`、`ruleToc`、`ruleBookInfo`、`ruleContent` 都是嵌套 JSON 对象 | 规则是顶层扁平字段，如 `ruleSearchList`、`ruleSearchName`、`ruleChapterList`、`ruleContentUrl`、`ruleBookContent`；无嵌套 `ruleSearch`/`ruleToc` |

**原始启用字段不可信、也不可直接继承。** 异次元 848 条 `enable` 全为 true，开源阅读 12 条 `enabled` 为 true；这只是样本原配置的状态。导入后统一 `normalized_enabled=false`、`ImportState::Quarantined`，能否启用由第 5 节的白名单/禁用策略决定。原始值保留在 `raw_enabled` 仅作审计。

### 1.2 规则语法的静态计数

以下为 `source-sample-stats.txt` 中“字段级命中 / 使用该语法的源数”原值；不同项目可重叠，**不是可运行数量**。字段级未列出的项记 `—`（不是 0）。

| 语法线索 | 开源阅读：字段命中 / 源数 | 异次元：字段命中 / 源数 |
|---|---|---|
| xpath | 18 / 19 | 2295 / 828 |
| js_at（`@js:`） | 8 / 16 | 850 / 361 |
| java（`java.*`） | 10 / 11 | 205 / 118 |
| jsonpath | — / 5 | 1582 / 203 |
| css | — / 4 | 217 / 98 |
| js_tag（`<js>`） | 2 / 6 | 60 / 34 |
| regex_## | — / 21 | 14 / 11 |
| put | — / — | 67 / 66 |

解读：两生态都远非“纯 CSS 选择器”。开源阅读 22 条中，21 条出现 `regex_##`、16 条出现 `@js:`、11 条出现 `java.*`；异次元 361 条出现 `@js:`、118 条出现 `java.*`、828 条出现 XPath（统计口径见原文件，可重叠）。**所以导入报告必须给出“按层级支持/缺失”而不是总说 848 条可用。** 开发/验收只应使用合成 HTML/JSON fixture；若要进入真实网络测试，必须另行 opt-in，并记录单源结果。

### 1.3 风险标签与人的因素

- `bookSourceGroup`：开源阅读含“人机验证”的 8 条、含“搜索暂不可用”的 6 条；异次元分组出现 `18`（17 条）、`漫画🔞`（12 条）、`💰【付费不能看】`（41 条）等。
- 异次元名称/分组按关键词粗筛：含 `🔞` 66 条、含“禁漫” 37 条；这只是标签线索，不是完整内容分级，也不是可发布白名单依据。样本中还存在疑似灰产/未授权抓取源，不能把“它写在样本里”当作可运营授权。
- 任何自动筛选都只是 `risk_flags`；必须有人工白名单与禁用规则。不能把“848 条里大部分是稳定组”当成批量启用理由。

## 2. ContentKind 分轨与归一化实体

### 2.1 两种内容轨的硬隔离

```rust
pub enum ContentKind { Text, Image }
pub enum Ecosystem { Yuedu, Yiciyuan }
pub enum RuleDialect { YueduNestedV1, YiciyuanFlatV1 }
```

- **来源轨固定**：`Ecosystem::Yuedu` → `ContentKind::Text`；`Ecosystem::Yiciyuan` → `ContentKind::Image`。导入适配器必须在读取 JSON 前由用户选择的文件/生态确定，不能因某条记录 `bookSourceType` 而异；跨轨文件应报 `E_CONTENT_KIND_MISMATCH`，不能自动转换。
- **模型分轨**：`TextBookRef/TextChapterContent` 与 `ImageComicRef/ImageChapterPages` 是不同聚合，不共享“书名/章节页”字段命名，不互相赋值。UI 的搜索结果、书架、历史、详情、阅读器都带 `ContentKind` 并走不同页面；需要公共壳时只用带标签的 `ReadableRef { Text(..) | Image(..) }` 作路由，不合并内容字段。
- **共享基础设施**：`SourceId`、`ImageResource`、`SourceError`、`FetchBroker`、调度器、缓存接口、健康模型与 v1 共用；共用的是基础设施，不是内容模型。v1 的 `MangaRef` 可视为 `ImageComicRef` 的既有别名，`ChapterPages` 可视为 `ImageChapterPages` 的既有图源形态；文本不套用它们。
- **禁止跨轨转换**：文本源的正文不能送 `ImagePipeline`；图源的页图不能当文本正文；同 title/author 的 Text 与 Image 也不能自动合并或互跳进度。

### 2.2 归一化实体（字段契约要点）

- `ImportedSource { source_id, ecosystem, kind, dialect, display_name, homepage, raw_source, raw_enabled, enabled, state, raw_hash, capability }`；`enabled` 导入时恒为 false，`state` 见第 5 节，`raw_enabled` 仅审计。
- 共享基础设施：`SourceId`、`ImageResource`、`SourceError`、`FetchBroker`、中央调度/缓存/健康（均沿用 v1）；共享的是设施，不是内容模型。
- **Text 域**：`TextBookRef { source_id, book_key }`；`TextBookSummary { book, title, authors: Vec<String>, intro?, kind?, last_chapter?, word_count?, cover? }`；`TextChapterRef { book, chapter_key }`；`TextTocEntry { chapter, title, index, update_time?, is_vip?, is_volume? }`；`TextChapterContent { chapter, blocks: Vec<TextBlock>, next? }`，`TextBlock = Paragraph(String) | InlineImage(ImageResource)`。
- **Image 域**：`ImageComicRef { source_id, comic_key }`；`ImageComicSummary { comic, title, authors, intro?, kind?, last_chapter?, cover? }`；`ImageChapterRef { comic, chapter_key }`；`ImageChapter { chapter, title, index, parent_id?, parent_name?, next_url? }`；`ImagePage { index, image: ImageResource }`；`ImageChapterPages { chapter, revision, pages: Vec<ImagePage> }`。
- 所有 ID 不透明；未知用 `None`，不是空串；文本输出纯文本/结构性 `TextBlock`，图源输出 `ImageResource` 页计划；成功结果完整，失败抛 `SourceError`，不用空结果掩盖。`next*` 只做有限同章续页/目录续页，必须有预算与环路检测。


### 2.3 字段映射（方言归一到领域）

| 归一化语义 | 开源阅读（嵌套） | 异次元（扁平） |
|---|---|---|
| 源名 / 主域 / 原类型 | `bookSourceName` / `bookSourceUrl` / `bookSourceType` | 同名；`bookSourceType` 保留原值仅审计 |
| 搜索入口 | `searchUrl`（含 `{{key}}`、`{{page}}` 等） | `ruleSearchUrl`（样本常见 `{key}`、`{page}`） |
| 搜索结果列表/标题/作者 | `ruleSearch.bookList` / `.name` / `.author` | `ruleSearchList` / `ruleSearchName` / `ruleSearchAuthor` |
| 搜索结果详情/封面/简介 | `ruleSearch.bookUrl` / `.coverUrl` / `.intro` | `ruleSearchNoteUrl` / `ruleSearchCoverUrl` / `ruleIntroduce`（详情补充） |
| 详情 | `ruleBookInfo.*`（name/author/intro/kind/coverUrl/lastChapter/wordCount/tocUrl 等） | `ruleBookName/Author/Introduce/Kind/CoverUrl/LastChapter` |
| 目录 | `ruleToc.chapterList/chapterName/chapterUrl/nextTocUrl/updateTime/isVip/isVolume` | `ruleChapterList/Name/Url/Id/ParentId/ParentName/UrlNext` |
| 正文/页计划 | `ruleContent.content/replaceRegex/nextContentUrl` | `ruleBookContent`（文本源正文 / 图源页图选择器）、`ruleContentUrlNext`、`ruleBookContentDecoder` |
| 发现 | `exploreUrl`（JSON 分类）+ `ruleExplore.*` | `ruleFindUrl`（分类/发现入口） |

映射表是**语义期望**：未知字段进 `raw_source.extensions` 并出现 warning，不静默丢；未识别语义不得编造。具体 selector/URL 如何解析见第 3 节。

## 3. 规则语法能力分层

v2 是受限解释器；层级是**目标能力**，每条源由报告静态定级，未实现的层不得报“可用”。

| 层 | 输入线索 | 目标处理与限制 |
|---|---|---|
| L1 URL 模板 | `searchUrl` 的 `{{key}}`/`{{page}}`；异次元 `ruleSearchUrl` 的 `{key}`/`{page}`；`exploreUrl`/`ruleFindUrl` 分类链接 | 按 dialect 编译统一 `UrlTemplate`；变量只可进路径/查询指定槽位并 percent-encode；未知变量/缺模板报 `U_TEMPLATE`/`U_URL_UNRESOLVED` |
| L2 声明式选择器 | CSS 方言（`class.…`）、XPath（`//…`）、JSONPath（`$..`）、`@text/@html/@attr`、`@data-src` 回退 `src` 等；列表/字段选择 | 编译为只读 `SelectorPlan`；同响应复用 DOM/JSON；限制文档大小/深度/节点数；不支持则 `U_SELECTOR`，不得猜 |
| L3 受限正则/替换 | `regex_##`、`ruleContent.replaceRegex` 等 | 线性时间 regex（不可回溯）、限定匹配/替换次数与长度；回看/反向引用等不支持则 `U_REGEX`；禁止 ReDoS |
| L4 沙箱 JS（可选，默认关闭） | `@js:`、`<js>…</js>`、`java.*`、`put`、JS 生成 URL/正文/目录 | 仅独立无环境权限沙箱（v1: QuickJS/WASM 评估后择一）；host 只给受限只读函数，`fetch` 走 broker；`java.*` 不暴露 Java 反射/文件/网络/进程；状态仅单次操作；未知调用 `U_JAVA_API` |
| L5 明确不支持 | `loginUrl` 网页登录、`cookie`/`enabledCookieJar`、WebView、`java.startBrowserAwait`、验证码/人机验证、页面内脚本、任意原生/Java 扩展 | 不实现；不打开隐藏 WebView、不自动取 cookie、不打码；报告 `U_WEBVIEW_LOGIN`/`U_CAPTCHA`/`U_COOKIE_JAR`，相关操作禁用 |

- **方言**：YueduNestedV1 只读嵌套 `ruleSearch/ruleToc` 等；YiciyuanFlatV1 只读顶层扁平字段；最终都产出统一 `OperationPlan`，不可混用。
- **动态 URL**：`searchUrl` 可为 `@js:`；L4 关闭时无法静态确定 origin，标 `UNRESOLVED_ORIGIN`，不得用网络探测决定模板；启用 L4 后生成的新 origin 也必须落在预先声明的 allowlist（第 6 节）。
- **沙箱不是 Java/Legacy WebView**：不提供 `java.ajax` 任意 URL、文件、token、Toast/UI 或任意反射；`put`/`java.put` 仅限操作内临时变量。不能在 WebView 或系统 JS 引擎里跑 legacy 规则；必须有能力/内存/时长上限，否则不启动。
- **登录/风控**：`loginUrl` 非空（Yuedu 4、Yiciyuan 48）、`java.startBrowserAwait`、captcha 分组/标记只作为报告与禁用理由；用户只能到系统浏览器自行处理，不向源注入 cookie。v1 的绕过红线全部继承。


## 4. 导入校验与能力报告

### 4.1 导入管线（纯本地、无网络）

1. **文件级**：按 UTF-8（容忍 BOM）解析顶层 JSON 数组；限制文件（建议 ≤16 MiB 样本输入）与记录数（建议 ≤4,000）；拒绝非法 JSON、重复/缺失顶层数组。解码失败不得部分导入。
2. **确定轨**：先选定生态/适配器（本样本：`yuedu-shuyuan.json`→Yuedu/Text，`yiciyuan-74.decoded.json`→Yiciyuan/Image）。不允许从 `bookSourceType` 猜；类型不一致的记录进 `E_CONTENT_KIND_MISMATCH`，不得改轨。
3. **记录级 schema**：读取 `bookSourceName`、`bookSourceUrl`；保留 `bookSourceType` 等原始值。缺必需项进 rejected；可选字段缺失仅 warning。`bookSourceType` 允许数字/字符串并保留原始类型，不因混合类型崩溃。
4. **方言编译**：Yuedu 只接受嵌套 rule 对象；Yiciyuan 只接受扁平 `rule*`。缺搜索、发现、详情、目录、正文/页图的分别记 `missing_operation`，不能伪造能力。遇到未知字段/未知方言：`raw_source.extensions` 保留 + warning。
5. **静态安全/语法扫描**：逐条构建 `CapabilityReport`，统计 `js_at/js_tag/java/xpath/jsonpath/css/regex_##/put` 等；检查 URL scheme/占位符/主机、登录/WebView/验证码线索、未知运算符。扫描不得发请求、不得执行任何 JS。
6. **定状态**：所有新导入条目均 `state=Quarantined`、`enabled=false`；只做去重/别名。`raw_enabled` 仅记录。接着应用第 5 节白名单才可能变为 `Whitelisted`/启用。
7. **稳定 ID 与更新**：`source_id = stable_id(ecosystem || kind || canonical(bookSourceUrl) || normalized_name || conflict_salt)`；不用显示名做主键。`raw_hash=sha256(规则规范化原文)`；hash 变化视为新版本，回落到 Quarantined 并让旧缓存按 `raw_hash` 失效。

### 4.2 能力报告的最低字段

`CapabilityReport` 至少含：`source_id`、`kind`、`dialect`、`operations: Map<Operation, OpAvailability>`（Search/Discover/Detail/Toc/ContentOrPages，取值为 `Declared | NeedsSandbox | Unsupported | Missing`）、`syntax`（字段级/源级命中分开）、`tiers`（L1–L5 数量）、`risk_flags`（adult_label、gray_or_unknown、login_url、webview、captcha_hint、paywall 等）、`unsupported`（`U_JS_SANDBOX`、`U_SELECTOR`、`U_TEMPLATE`、`U_URL_UNRESOLVED`、`U_WEBVIEW_LOGIN`、`U_CAPTCHA`、`U_UNKNOWN_DIALECT` 等）、`warnings`、`live_tested=false`、`analyzer_version`。`Declared` 只是静态规则可编译，**不是运行成功保证**。

- 样本级报告至少显示：`total / accepted_structurally / rejected / kind_counts / state_counts / warnings / per-tier counts`。验收预期为 Yuedu: 22 Text（22 条有 name/url）；Yiciyuan: 848 Image（848 条有 name/url，raw `enable` 全 true 但启用数为 0）。`accepted_structurally` 不等于 `runnable`。
- UI 必须并列展示“结构成功 / 核心层候选 / 需要沙箱 / 不支持或禁用”，不能只用“已导入 848 条”暗示全部可用；不全的源可留在 quarantined 供看报告，但不可默认启用。


## 5. 演示源默认策略：一键安装的测试源包

### 5.1 硬规则

- **严禁**导入后默认启用 848 条或任一生态全量；`enable=true`、组名“稳定”、导入数量都不是启用授权。样本含大量成人/灰产/付费/登录/验证码标签（1.3），全量启用违背合规与设备风险边界。
- 为满足“暂作默认测试源”，提供单独的 `demo-test-pack`（测试用源包，不是生产内容目录）。用户明确点击安装并看过报告后，只默认启用包内 `default_allowlist` 的少量低风险源；其余 `Quarantined`/`Disabled`；没有“全部启用/启用 848 条”入口。
- `default_allowlist` 仅可包含同时满足：核心声明式规则（无 JS/沙箱）、无需登录/验证码/WebView/cookie、非成人/灰产/付费绕过、HTTPS/可解析 allowlist、人工逐条核对且无 blocking 的源。若没有，显示“0 条默认启用”，绝不凑数放宽。
- 白名单/禁用以**精确指纹** `{source_id, raw_hash}` 写入包 manifest，不按名字/URL 前缀/分组匹配；`deny > allow > quarantine`。规则 hash 变化即回隔离，不继承白名单。成人/灰产/付费绕过/登录/captcha/未知 JS 条目默认禁用；v2 不为它们提供批量启用或自动启用。

### 5.2 包与流程

测试源包含：`pack_id`、`pack_version`、`policy_version`、两份原文的文件 hash/计数/`kind`、`default_allowlist`（可空）、`deny_fingerprints`、`deny_reasons`、`review_ref`、`created_at`、`expires_at`。完整 848 条只作测试夹具，不无条件进入生产默认清单；安装后进入私有隔离库。

1. 来源管理/测试入口点“安装演示测试源包”：先显示 22 文本书源 + 848 图源、全量未启用、仅 N 条（建议 ≤5）默认白名单、来源/仅测试提示。
2. 确认 → 本地解码/校验 → 全部 `Quarantined`、`enabled=false`；此步无网络请求，不从 raw enabled 继承。
3. 应用白名单：精确匹配条目改为 `Whitelisted` 并默认启用（一键安装唯一自动启用集合）；其余 `Quarantined`/`Disabled`，风险条目 `Blocked`。
4. 隔离列表可看每条能力报告；静态通过且不在 deny 的条目才可逐条确认启用（显示来源/风险/测试标识），不批量全开。
5. 卸载/停用：清包引用与白名单启用状态，保留阅读进度、书架/历史引用（标来源不可用）和用户数据；缓存按策略清理。

**一键安装 ≠ 一键全启用。** 这样既满足“可一键安装为默认测试源”，又把默认自动启用限制在明确白名单内。


## 6. 网络与 SSRF 安全

- **唯一出网层**：导入源的每次取数仍必须经 v1 `FetchBroker`；规则/网页解析不能开 socket、`data:`、`file:`、`ftp:`、`ws:`、`gopher:`、`javascript:` 或 shell。只允许 `http`/`https`；元数据/正文默认 HTTPS，禁止带 userinfo 的 URL。
- **origin 白名单**：先静态收集一个源的所有声明 URL、模板的字面 origin、图床候选；形成该源 manifest 的 allowlist（精确 origin/受控路径），安装前展示。运行时若 selector/JS 生成了未声明的 origin，返回 `origin_not_allowed`，不得自动放行或打开“信任所有”。不允许规则内联凭据、把变量插入 scheme/host。
- **SSRF 阻断**：DNS 解析与连接前校验所有地址，拒绝 localhost、回环、私有/保留网段（10/8、172.16/12、192.168/16、100.64/10、169.254/16、fc00::/7 等）、链路本地、组播、未指定地址、云元数据地址（169.254.169.254 等）及 IPv4-mapped 形式；拒绝 localhost 别名、数字 IP 变体（八进制/整数）和非常规端口。解析结果与连接绑定防 DNS rebinding；每次重定向重新校验。
- **重定向**：默认手动处理，最多 5 跳；每跳校验 scheme/origin/IP；跨 origin 不转发 Cookie/Authorization；HTTPS→HTTP 拒绝（v1 的经评审 legacy 公共图床例外不自动适用于导入源）。
- **大小/时间/数**：沿用 v1 连接/读超时与响应大小上限（元数据 4 MiB，图片 64 MiB）；文本/图片结果超限即 `invalid_payload`，不释放无限内存。
- **登录/Cookie/验证码**：不实现 WebView 登录、不建立自动登录 cookie jar、不读取浏览器 cookie、不执行验证码。`loginUrl` 仅作为 `requires_login` 标记；如用户从系统浏览器自行获得合法访问，也不把 cookie 抓进导入源。
- **无 WebView/JS**：不得把规则放进 WebView/原生 JS 引擎执行来“顺带拿 cookie”；L4 只能走独立受限沙箱（能力受控的 host API、无环境权限）。图片候选只能在已审核 origin/transform 内，未知 transform 失败关闭。

## 7. 限速、预读与缓存

- **导入源比内置源更保守**：所有导入源共用 v1 中央调度器与 v1 错误/重试预算。文本源每源最多 1 个在飞，默认请求启动间隔至少 500ms；图片源沿用默认全局启动间隔 280ms、全应用最多 2 个在飞、每源/每 origin 最多 1 个在飞，窗口见下。全应用总量与 `Retry-After`/429 冷却（5s→15s→30s，上限 60s）优先于任何源设置。
- **不信任源内限速提示**：`concurrentRate`（3 条）、`bookDelayTime`（9 条非空）、`bookSingleThread`（384 条非空）等只能读作“收紧提示”，解析失败用默认；绝不能用来提高速率或关闭全局限流。
- **不自动抓取**：导入 / 安装 / 能力报告不触发任何网络请求；不做整站爬取、书源校验批量请求或“导入即预热”。预读仅发生在用户打开图源章节后：默认当前页到前方 12 页、队列上限 12、不跨章、缓存命中不重复拉；文本源默认只按需取当前章，不预取全书。
- **缓存键含轨与规则版本**：`(content_kind, ecosystem, source_id, raw_hash, operation, 规范化请求参数)`；图片继续用 `(source_id, auth_scope, chapter_id, logical_key, revision, transform_fingerprint)` 并受 v1 500 MiB LRU 管理。`raw_hash` 改变即旧规则缓存不可达。
- **文本/图文缓存分开**：Text 的搜索结果/详情/目录/正文与 Image 的页列表/图片分表分区；建议初始 TTL：搜索 10min、详情/目录 1h、文本正文 24h、页列表 24h、图片默认 7d（受源/HTTP 可缓存策略与上限覆盖）。`Cache-Control: no-store` 不落盘；错误、401/403、验证码/登录页、空页列表、失败 transform 不缓存；清除缓存绝不动阅读进度。
- **续页预算**：`nextContentUrl`/`nextTocUrl`/`rule...UrlNext` 只能是有限链：同一操作最多额外 3 次续页请求，必须仍经限速/预算，检测重复 URL 环路；不得由续页无限扩散成整本下载。
- 复用 v1 的重试上限、熔断与错误分类；导入源发生 `contract_drift`/`U_*` 时按源/操作隔离，不自动换另一个生态或源。

## 8. 法律、版权与来源责任

- **样本只是测试材料**：样本来自用户提供的历史源配置，包含指向第三方站点、成人/疑似灰产与可能的未授权抓取方式；仓库中的存在不构成授权、背书或再分发许可。不要将 848 条样本或完整规则集随生产版本默认分发；不要抓取/打包其指向的漫画或小说正文。
- **不做绕过**：不绕过登录、付费、VIP、广告、验证码、人机校验、地域/设备限制；不携带 cookie/登录态、不伪造 UA、不用代理池规避封禁；`loginUrl`/captcha 仅报告不支持。v1 合规红线全部继承（第 14 节）。
- **用户责任**：导入源仅表示用户可配置的阅读规则，不保证内容来源合法。用户须自行确认对站点/内容/账号有合法访问权并遵守条款与适用法律；不得用本导入功能规避付费或分发受版权保护内容。应用不托管/上传/再分发内容。
- **来源治理**：导入报告记录来源 URL、raw_hash、导入日期和用户确认；白名单经人工审核；发现侵权/灰产/条款禁止时通过禁用清单/更新下架该指纹，保留用户库记录但标为不可用。仅“技术能解析”不等于“获授权”。
- **隐私**：导入解析在本地完成；搜索词、阅读记录、URL 参数、Cookie/token 不写遥测；不上传源规则或用户库。日志只记源 ID/操作/错误码等脱敏字段；包诊断导出需用户主动。
- **非法律意见**：具体发布与地域合规由产品/法务逐项确认；v2 的测试源包不改变 v1 的 `source-contract` 合规承诺，相关 ADR 需要明文修订。

## 9. 可测验收与未实测声明

| 验收项 | 可执行断言（离线 fixture + fake transport/clock） |
|---|---|
| 两轨计数 | 导入 Yuedu fixture → 22 Text、0 Image、`bookSourceType` 0×22；导入 Yiciyuan → 848 Image、0 Text，绝不按 raw type 分出 Text。 |
| 结构映射 | Yuedu 22/22 的 `ruleSearch`/`ruleToc` 是嵌套对象；Yiciyuan 无嵌套 `ruleSearch/ruleToc`；Yuedu `searchUrl`=22、`ruleSearchUrl`=0；Yiciyuan `ruleSearchUrl`=825、`ruleFindUrl`=783；与原样字段一致。 |
| 统计报告 | 报告中的语法字段命中/源数与 `source-sample-stats.txt` 逐项一致（含 xpath 2295/828、js_at 850/361、java 205/118、jsonpath 1582/203 等）；不把字段命中当可运行源数。 |
| 导入健壮性 | 非法 JSON/BOM/缺 name/缺 URL/`bookSourceType` 数字与字符串混合分别得到 reject 或 warning；未知字段保留；不崩溃；导入阶段网络调用数必须为 0。 |
| 能力与轨隔离 | Text 结果不能进入 Image 页管线；report 每项 only Declared/NeedsSandbox/Unsupported/Missing；`live_tested=false`；`enable=true` 848 条归一后默认启用数为 0（未应用白名单时）。 |
| 测试源包 | 一键安装后仅 `default_allowlist` 的精确 (source_id, raw_hash) 条目启用；全量 848 无一键启用入口；deny 覆盖 allow；hash 更新回 Quarantined；卸载不丢进度。 |
| WebView/登录 | 4/48 条 loginUrl 标 `requires_login`；8 条 Yuedu 分组人机验证线索标 `captcha_hint`；无 WebView 创建、无 cookie 注入、无验证码请求；不自动启用这些源。 |
| SSRF 矩阵 | 127.0.0.1、::1、10.0.0.1、169.254.169.254、fc00::1、IPv4-mapped 地址、localhost 别名、八进制 IP、违规端口、重定向到私网、DNS rebinding 均被拒绝；未声明 origin 被拒；`file:`/`javascript:`/userinfo URL 被拒。 |
| 限速缓存 | 文本 1 在飞/≥500ms、图片 280ms/2 在飞/每源 1；429/Retry-After、熔断与预算生效；导入不取数；缓存键含 kind/raw_hash；`no-store` 不落盘；清缓存不丢进度。 |
| 边界/声明 | 测试均为合成 fixture 或公开许可数据；没有“已实测兼容”声明；没有把 848 条样本当生产默认源。 |

**未实测声明。** 本文只读取 JSON、解析结构和做静态统计，没有为任何样本源发出 HTTP 请求，也不判断其当前规则是否仍可解析真实页面。`CapabilityReport` 的 `Declared` 仅表示静态规则存在、在所选能力层可编译；真实连通性、解析成功率与页面合法性必须另行获得授权后逐源验证，并记录时间、来源与结果；验证前不得宣称“支持/兼容”该源。