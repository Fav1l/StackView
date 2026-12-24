# MangaStack 多源适配层设计：SourceAdapter 契约与源隔离

> ⚠️ **已归档 · 漫画多源 v1。** 已被 [双源契约 v2](source-contract-v2.md) 取代：文本（开源阅读）与图源（异次元）分轨、两方言归一、能力分级与 demo-test-pack。

> 状态：v1 设计基线（评审稿）
> 日期：2026-12-24
> 平台：Windows、Android（原生 UI）
> 共享核心方向：Rust

## 0. 文档定位、路线修订与输入

本文是 MangaStack v1 的多源适配层设计基线：规定统一领域模型、`SourceAdapter` 读契约、能力声明、错误语义、镜像/重试/限流、图片 transform、两级缓存、健康检查、版本与隔离，以及后续远程源包和合规边界。它是实现契约，不表示这些功能已经实现。

**路线修订（2026-12-24）。** 按最新方向，应用采用“Rust 共享内核 + 原生 Windows/Android UI”。此前 Flutter/Dart 与“transform 只能位于纯 Dart”的假设撤回。本契约语言无关，文中的 Rust 只作为落地参考；原约束真正要保留的部分——图片 transform 位于共享核心、是确定性纯计算、双平台结果一致、不依赖复制第三方原生二进制——完整保留。

**输入资料。**

- [后续聚合漫画App_接口与源资料备忘.md](<C:/Users/LP-WIN-NXUNE/Documents/deepseek-harness/default-workspace/deliverables/后续聚合漫画App_接口与源资料备忘.md>)：记录了 10 个本地源适配器、直连源站/镜像的现状，以及栗子 v7 图片格式的观测：响应头 `x-amz-meta-image-enc-version: v7`、`seed` 为 uint32、默认加密前 65536 字节、xorshift32 参数 13/17/5。它是分析事实，不是代码授权或可复制许可。
- [使用说明_栗子助手.txt](<C:/Users/LP-WIN-NXUNE/Documents/deepseek-harness/default-workspace/deliverables/使用说明_栗子助手.txt>)：给出防限流默认值：前方约 12 页的滑动预读、图片请求约 280ms 间隔（约 3 QPS）、限流冷却 5s→15s→30s、图片缓存 500 MB 按最旧修改时间清理，以及清理缓存不丢阅读进度。

**从输入直接得到的约束。**

1. 源站协议差异很大（HTML、JSON、不同 ID 与分页），必须由适配器翻译为统一模型；不得把 HTML/DOM 或源站 JSON 泄漏给 UI。
2. 栗子官方 `/app/api/chapter/v3/<chapterId>` 是需登录接口，未解锁时返回 `4001`。它只能映射为“需要授权/未解锁”，不能自动重试解锁或绕过；公共详情与页图列表也不能偷换成未授权来源。
3. 资料中的 `api.manshe.top` 与栗子官方主域不同，资料未给出授权依据；且约 1/5 概率出现 10 秒 TCP 超时。它只能作为“授权与来源审查通过后的候选路由”的稳定性测试对象，不能因免 Token 返回就默认纳入。
4. 资料中的 `nativeDecryptChapterParams`、原生 `.so`、广告任务/激励查询、Root 解锁与完整性绕过等方案均不进入本设计，也不能成为实现依赖，详见第 14 节。

**非目标。** v1 不加载远程脚本、不提供源商店、不做批量爬取/整站镜像/内容再托管，不自动破解登录、付费、广告、验证码、设备绑定或区域限制，不把第三方反编译代码或二进制打包进应用。

**术语。** 源（source）：一个内容站点的适配单元；适配器（adapter）：把该源协议翻译为领域操作的内置模块；路由（route）：元数据接口的基址与策略；镜像（mirror）：同一路由的备用基址；候选（candidate）：一个页面图片计划中的一条可用图床地址及其 transform。

## 1. 决策摘要

| 编号 | 决定 |
|---|---|
| D1 | v1 只发布随应用编译、经评审的内置适配器；运行时不加载 JS/WASM/原生插件或远程解析器。 |
| D2 | 契约语言无关；`SourceAdapter` 只做翻译与组织取数，所有 HTTP、认证注入、重试、限流都由共享核心的 `FetchBroker` 统一执行。 |
| D3 | 领域引用包含 `sourceId`；同标题跨源不自动合并，不自动换源，不按页码迁移进度。 |
| D4 | `SourceManifest + capabilities` 是能力的唯一声明；UI 只依此启用操作，不按源名写分支。 |
| D5 | 所有失败抛出结构化 `SourceError`；“空结果”和“出错”严格区分，不返回半截页面列表。 |
| D6 | 只对瞬时网络/5xx/明确限流信号做有预算重试；403、登录、未解锁、内容漂移不自动重试，更不靠换镜像/伪装绕过。 |
| D7 | 全应用共享图片调度：默认两次图片请求启动至少间隔 280ms；安全预读为当前位置到前方 12 页，可取消、可合并、缓存优先。 |
| D8 | 图片 transform 在共享 image 模块内用纯计算实现，按 `id@version` 声明；只支持经评审的栗子 v7 xorshift 与内存 ZIP 成员变换；未知一律失败关闭。 |
| D9 | 章节页列表与最终图片分缓存；原子写、校验和、版本/鉴权分区；图片默认上限 500 MiB，清理缓存不删阅读进度。 |
| D10 | `SourceId` 永久稳定；适配器语义版、契约主版本、页列表缓存 schema、transform 版本分别管理，不热更新内置适配器。 |
| D11 | 健康状态按源、操作、路由被动汇总并驱动熔断；主动探测只做低成本公开检查，不后台频繁扫源。 |
| D12 | 后续远程源包必须有签名、权限清单和沙箱；只评估 QuickJS/WASM 等受限执行环境，绝不加载任意原生代码。 |
| D13 | 只接授权明确、条款允许的源和官方/获授权镜像；用户对自己的访问权、账号与合规使用负责。不绕过付费/广告。 |

## 2. 分层架构与 Rust 共享内核落地

### 2.1 分层与职责

```text
UI（原生 Windows / Android）  只认识领域模型、操作、状态事件
  │  submit / cancel / observe
  ▼
SourceRegistry                 校验 manifest、提供启用源与能力
  │
  ▼
SourceAdapter（内置）          请求构造 ＋ 响应解析 ＋ 领域映射
  │  SourceCall.fetch(SourceRequest)
  ▼
SourceRuntime ── FetchBroker ── Route / Mirror ── reqwest / TLS
  │                  │
  │                  └─ 超时、认证注入、重试、限流、熔断、重定向校验
  ├─ PageListCache（rusqlite）
  ├─ ImagePipeline ── built-in transform ── ImageCache（文件 + SQLite 索引）
  └─ HealthMonitor
```

| 组件 | 必须负责 | 禁止负责 |
|---|---|---|
| 原生 UI / 应用服务 | 展示领域对象；发起搜索、打开详情、读章；管理本地书架与阅读进度；显示状态与错误 | 拼源站 URL、解析 HTML、直接发 HTTP、直接读缓存目录、判断源专属业务码 |
| `SourceRegistry` | 启动时校验 manifest/契约；注册内置适配器；为 UI 提供能力与安全状态 | 静默跳过不兼容适配器 |
| `SourceAdapter` | 按契约构造 `SourceRequest`；解析上游响应；把业务码映射为领域错误；产出 `ImageResource` | 持有 HTTP 客户端；自行重试；直接读/写磁盘或 SQLite；读原始凭据；改全局设置；调用其他源 |
| `SourceRuntime` | 组织一次操作：校验请求、读缓存、调用适配器、写缓存、记健康事件、取消与预算 | 把源站细节塞进 UI |
| `FetchBroker` | 唯一出网点：origin/route 白名单、跳转校验、认证注入、超时、有限重试、限流、熔断、响应大小上限 | 解析领域模型、渲染、决定解锁 |
| `ImagePipeline` | 候选选择、下载到有界内存、按序 transform、图片校验、写图片缓存 | 猜测未知加密、调用原生库、访问 UI |
| 两个 Cache | 页列表/图片的键、失效、原子写、淘汰与清理 | 存放登录凭据、保存阅读进度、决定授权是否有效 |
| `HealthMonitor` | 汇总被动结果、生成状态、驱动冷却与探测建议 | 把失败当空内容；因失败删除书架或进度 |

依赖方向固定为：UI → registry/runtime → adapter/source api；adapter 只依赖 `source-api` 与领域类型，不依赖 UI、`reqwest`、`rusqlite` 或 image 模块。这样“只有一个 HTTP 层、只有一个共享缓存层”可以被 Cargo 依赖图检查，而不是只靠约定。

### 2.2 Rust 共享内核的推荐落点

建议 workspace 至少包含以下 crate（名字可调整，边界不要合并）：

| crate | 内容 | 关键约束 |
|---|---|---|
| `mangastack-domain` | `MangaRef`、`ChapterRef`、`ImageResource`、错误码等 | 无网络、无数据库、无 UI 依赖；可 `serde` 序列化 |
| `mangastack-source-api` | `SourceAdapter`、`SourceCall`、manifest、请求/响应 DTO、`SourceError` | 只定义接口；供内置适配器与未来宿主实现依赖 |
| `mangastack-source-builtin` | 经评审的内置适配器（v1 唯一实现来源） | 只依赖 `source-api`/domain；Cargo.toml 不出现 `reqwest`/`rusqlite` |
| `mangastack-source-runtime` | `FetchBroker`、调度、重试、熔断、健康、缓存服务、操作编排 | 唯一持有 `reqwest::Client` 与缓存连接；tokio 运行时 |
| `mangastack-image-transform` | 纯 Rust 的 v7、ZIP 成员变换，输入字节/元数据 → 输出字节 | 无 I/O、无全局状态、无 UI 或网络依赖；可独立做向量测试 |
| `mangastack-ffi` | 给 Windows/Android 原生 UI 的稳定桥 | 只传 DTO、操作句柄和事件；不暴露 Rust ABI 对象图 |

Rust 侧的具体建议：

- **异步**：共享内核持有一个 `tokio` 运行时；公开操作均为 `async fn`。预读使用 `JoinSet`/`TaskTracker` 管理，取消用 `tokio_util::sync::CancellationToken` 与 `tokio::select!`；不持有锁跨 `.await`。`rusqlite` 的同步调用放在专用 DB worker（mpsc）或 `spawn_blocking`，不得阻塞异步工作线程。
- **trait**：Rust 中对象安全的适配器注册推荐一个 `SourceAdapter: Send + Sync` trait（方法见第 4 节），用 `async-trait` 获得可在 `Arc<dyn SourceAdapter>` 上动态分发的方法；五个操作在不支持时返回 `Unsupported`，并由 manifest 再次门禁。这比多 trait 向上转型/`Any` 下转更适合注册表。
- **serde**：领域 DTO、manifest、错误码、缓存 payload 与 FFI DTO 统一用 `serde` 派生，跨语言键名固定为 `snake_case`，时间用 RFC 3339 UTC。读取上游 JSON 时默认忽略未知字段，枚举必须有 `Unknown` 兜底；不要对上游响应使用 `deny_unknown_fields`。FFI 边界使用独立稳定 DTO，禁止直接暴露内部类型或借用。
- **HTTP**：仅 `FetchBroker` 持有 `reqwest::Client`（连接池可全应用共享）。禁用 `reqwest` 内建的全局 cookie store，改为 broker 按 `(source_id, auth_scope, origin)` 管理的独立 cookie jar；默认手动处理重定向（`Policy::none` + 自己校验每一跳），不要依赖自动跟随的凭据转发规则。TLS 使用平台信任根或经验证的 rustls 方案，任何情况下都不设 `danger_accept_invalid_certs`。
- **缓存**：`rusqlite` 建议启用 bundled SQLite，`WAL` + `busy_timeout` + 单写者；模式迁移使用 `PRAGMA user_version`。页列表 JSON 存 SQLite，图片最终字节存应用私有文件目录、SQLite 仅存索引/大小/LRU 时间；不要将大图 BLOB 写入 `rusqlite`。缓存库与用户进度/书架库分开，确保清缓存不会碰进度。
- **FFI**：按当前原生 UI 评估的优先候选（Windows：C++20 Win32 + Direct2D/DirectWrite；Android：Kotlin + Jetpack Compose），Rust 构建 Windows `staticlib` + 稳定 C ABI（`cxx` 可选），Android `cdylib` 经 JNI 薄层或 UniFFI 生成 Kotlin 绑定（先做最小 spike 比较包体与依赖）。不暴露 Rust 对象图/借用。元数据走版本化 DTO；大图走本地缓存路径或受管字节缓冲句柄，不要 JSON/base64；操作要有 `job_id`、完成事件与 `cancel(job_id)`。FFI 边界不得让 panic 跨语言传播，需有 `catch_unwind` 或 `panic=abort` 的明确策略。
- **可观测性**：用 `tracing` 记录 `source_id`、`operation_id`、`attempt`、结果码与时延；URL query、Cookie、Authorization、响应正文和搜索词必须打码或不记录。

### 2.3 不把“源隔离”误认为“安全沙箱”

v1 的内置适配器是随签名应用发布的受信任代码；上述边界解决的是依赖方向、故障隔离、命名空间和数据串源，不是对恶意内置代码的强安全隔离。对不可信第三方代码的强隔离只在第 13 节的远程源包方案中讨论。

## 3. 统一域模型

以下字段语义是语言无关契约；Rust 结构仅作表达参考，全部可 `serde` 序列化。`Option<T>` 表示未知/不提供；`Vec<T>` 为空表示“明确为空”，两者不可混用。

```rust
pub type SourceId = String;              // 例如 lizi；稳定、不可复用

pub struct MangaRef {
    pub source_id: SourceId,
    pub manga_id: String,                // 上游不透明 ID，始终按字符串处理
}

pub struct ChapterRef {
    pub manga: MangaRef,
    pub chapter_id: String,
}

pub struct ImageTransformSpec {
    pub id: String,                       // 例如 lizi-v7-xor，白名单内建值
    pub version: u32,                     // 例如 1，与 id 组成 id@version
    pub params: serde_json::Map<String, serde_json::Value>,
}

pub struct ImageCandidate {
    pub mirror_id: String,                // 必须属于 manifest 声明的候选来源
    pub url: url::Url,
    pub transforms: Vec<ImageTransformSpec>, // 按序执行；空表示原始图片字节
    pub expires_at: Option<chrono::DateTime<chrono::Utc>>,
}

pub struct ImageResource {
    pub candidates: Vec<ImageCandidate>,  // 按建议顺序，禁止并行赛马
    pub width: Option<u32>,
    pub height: Option<u32>,
}

pub enum PublicationStatus { Unknown, Ongoing, Completed, Hiatus, Cancelled }
pub enum ContentRating { Unknown, General, Mature }

pub struct MangaSummary {
    pub manga: MangaRef,
    pub title: String,
    pub alternative_titles: Option<Vec<String>>,
    pub authors: Option<Vec<String>>,
    pub tags: Option<Vec<String>>,
    pub description: Option<String>,       // 纯文本，已清洗；不是 HTML
    pub status: PublicationStatus,
    pub content_rating: ContentRating,
    pub cover: Option<ImageResource>,
    pub updated_at: Option<chrono::DateTime<chrono::Utc>>,
}

pub struct CreatorCredit { pub name: String, pub role: String }

pub struct MangaDetail {
    pub summary: MangaSummary,             // summary.manga 为规范化 ref
    pub original_title: Option<String>,
    pub publisher: Option<String>,
    pub creators: Option<Vec<CreatorCredit>>,
    pub notes: Option<String>,
}

pub enum ChapterOrder { Ascending, Descending } // 目录的固定阅读方向
pub enum ChapterKind { Normal, Special, Extra, Unknown }

pub struct ChapterSummary {
    pub chapter: ChapterRef,
    pub title: String,
    pub number_label: Option<String>,      // 仅展示，绝不用于排序/比较
    pub volume_label: Option<String>,
    pub kind: ChapterKind,
    pub published_at: Option<chrono::DateTime<chrono::Utc>>,
}

pub struct ChapterListPage {
    pub order: ChapterOrder,               // 本页及后续 cursor 始终遵循同一方向
    pub items: Vec<ChapterSummary>,
    pub next_cursor: Option<String>,       // null 表示没有下一页
}

pub struct PageEntry {
    pub index: u32,                        // 0..n-1，必须连续
    pub logical_key: String,               // 章内稳定逻辑键，不含签名/token
    pub image: ImageResource,
}

pub struct ChapterPages {
    pub chapter: ChapterRef,
    pub revision: String,                  // 页集合逻辑版本；见下
    pub pages: Vec<PageEntry>,             // 非空、完整、按 index 排序
}
```

**跨模型不变量。**

- **身份与隔离**：`MangaRef`/`ChapterRef` 始终携带 `sourceId`；`manga_id`、`chapter_id` 是不可解析的不透明字符串（即使上游是数字也保持字符串）。跨源不按标题或 ID 相等；阅读进度绑定到完整 `ChapterRef` 与 `page_index`。
- **未知与空**：`None` 不等于 0 或空字符串；`Some([])` 也不等于 `None`。无法确认的日期、数量和状态为 `None`/`Unknown`，不得伪造。成功空搜索可返回空列表；错误必须抛出 `SourceError`，不能返回空列表掩盖故障。
- **完整性**：一次成功操作要么给出完整结果，要么抛错。`ChapterPages.pages` 不得缺页或带占位 `ImageResource` 返回；`index` 必须恰好为 `0..len-1`。部分失败不能覆盖旧缓存。
- **章序**：`ChapterListPage.order` 声明该源目录的固定方向（升序：先读→后读；降序：最新→最早），所有分页一致。适配器按上游给出的顺序输出并声明，不按标题数字重排；`number_label` 只是显示文本。上一话/下一话由核心依 `order` 和已加载页计算，必要时先取下一页。
- **文本安全**：`title`、`description`、`notes` 等均为去除危险标记后的纯文本；适配器负责 HTML 实体解码、换行保留与去标签，UI 必须按文本转义渲染。禁止把源站 HTML/脚本原样透传给 UI。
- **时间**：有效时间统一为 UTC；只有日期而无时区时不得臆造具体时刻。
- **图片与内部 URL**：领域展示对象只暴露 `ImageResource`（供共享图片层解析），不把 `ImageCandidate.url` 或签名参数暴露给 UI/日志。封面和页图使用同一结构。
- **页列表版本**：`revision` 由适配器从上游版本/更新时间或规范化后的有序页逻辑键＋transform 规格派生；签名 URL 中会过期的 query token 不参与（否则每刷新一次都换版本）。页/顺序/transform 改变必须改变 `revision`；无法产生稳定值时以逻辑页键哈希兜底并记录诊断。
- **规范 ref**：`MangaDetail.summary.manga.source_id` 必须等于请求的 `source_id`；允许上游把旧 mangaId 重定向到同一源内的规范 ID，核心记录旧 ID→规范 ID 的别名映射并继续用规范 ref。跨源重定向一律 `contract_drift`，不跟随。

## 4. SourceAdapter 契约与调用规则

### 4.1 五个读操作与 Rust trait

语言无关层面，五类能力是：`search`、`discover`、`detail`、`chapters`（章节目录）、`pages`（章节页图计划）。它们全部是只读、幂等、可取消操作；v1 不定义登录、购买、评论、收藏等写操作。

Rust 注册表建议使用一个对象安全 trait（`async_trait` 将 Future 装箱）。未在 manifest 声明的操作由默认实现返回 `Unsupported`，由 registry 再门禁；和按能力拆分接口相比，这避免 Rust 的 trait 向上转型与 `Any` 下转问题，不改变能力语义：

```rust
#[async_trait::async_trait]
pub trait SourceAdapter: Send + Sync {
    fn manifest(&self) -> &SourceManifest;

    async fn search(&self, call: &SourceCall<'_>, request: SearchRequest)
        -> Result<SearchPage, SourceError>;
    async fn discover(&self, call: &SourceCall<'_>, request: DiscoverRequest)
        -> Result<DiscoverPage, SourceError>;
    async fn detail(&self, call: &SourceCall<'_>, request: DetailRequest)
        -> Result<MangaDetail, SourceError>;
    async fn chapters(&self, call: &SourceCall<'_>, request: ChapterListRequest)
        -> Result<ChapterListPage, SourceError>;
    async fn pages(&self, call: &SourceCall<'_>, request: ChapterPagesRequest)
        -> Result<ChapterPages, SourceError>;
}
```

适配器的实现约束：

- **无状态、`Send + Sync`**：适配器结构体不持有每用户可变状态；每次调用的上下文都通过 `SourceCall` 传入。不能使用进程级全局单例保存 cookie、缓存或“上次响应”。
- **只通过 `SourceCall.fetch` 取数**：入参是 `route_id + 相对 path + query + 允许的头 + 期望响应类型`，不是任意 URL。获取凭据、注入 Cookie/Authorization、绝对 URL 拼接、重试、重定向、超时全部由 `FetchBroker` 完成。适配器不能直接依赖/构造 `reqwest::Client`，也不能吞掉 broker 抛出的瞬时错误自行循环。
- **一个操作可以有多步取数**：例如详情页先查漫画再查分组；所有 `fetch` 共享该操作的剩余总时限、请求次数预算与取消令牌。预算耗尽抛 `budget_exhausted`；不得自己延时等待、起后台任务、发起扇出请求或绕过调度器。
- **解析与业务错误**：HTTP 非 2xx 由 broker 集中映射；2xx 中的源专属错误码（如 `code:201` 为成功、`4001` 为未解锁）由适配器解析并映射成 `SourceError`。未知业务码不能默认成功，也不能被吞成空结果。
- **禁止直接返回原始上游类型**：包括 `serde_json::Value`、HTML、`reqwest::Response`。必须产出领域对象或结构化错误。

### 4.2 SourceCall 与 FetchBroker 的数据契约

```rust
pub struct SourceCall<'a> {
    // source_id、operation、剩余 deadline、取消令牌、请求预算与 FetchBroker 引用由运行时注入
    // ...
}

impl SourceCall<'_> {
    pub async fn fetch(&self, request: SourceRequest) -> Result<BrokerResponse, SourceError>;
}

pub struct SourceRequest {
    pub route_id: String,                  // 必须在 manifest.routes 中声明
    pub path: String,                      // 仅相对路径；必须以 / 开头，不允许 ../ 或绝对 URL
    pub query: Vec<(String, String)>,      // 保留重复键；日志中脱敏
    pub headers: Vec<(String, String)>,    // 仅白名单：Accept/Accept-Language/Referer 等
    pub response_kind: ResponseKind,       // Json | Text | Bytes
}

pub struct BrokerResponse {
    pub headers: http::HeaderMap,
    pub body: bytes::Bytes,
    // 成功状态为 2xx；非 2xx、TLS、超时、超限等在 broker 内转成 SourceError
}
```

- `SourceRequest.route_id` 对应 manifest 的路由；基址、镜像、`max_response_bytes`、允许的请求头都由 manifest 决定。适配器提交的 `headers` 不得包含 `Cookie`、`Authorization`、`Host`、代理头或另一个源的凭据；运行时拒绝覆盖由 broker 管理的头。
- `SourceCall.fetch` 返回的字节是**完整、未变换的响应实体**；图片情况下后续由 `ImagePipeline` 读取响应头并执行 transform。适配器不接收图片二进制。
- v1 只允许 `GET`（`HEAD` 可作为内部优化，不暴露给适配器）；因所有领域操作只读，重试只针对幂等的 `GET`。任何非只读请求都不属于本契约。
- 每个 `SourceOperation` 在运行时创建一次截止时间与预算。适配器发起的每一步都消耗预算，`fetch` 返回后剩余预算继续生效。取消（离开页面、退出、切源、取消搜索）通过取消令牌传播到连接层；取消不得记为源故障。
- 元数据响应默认上限 4 MiB（按路由可调），达到上限必须返回 `invalid_payload`/`contract_drift`，不能无限读入内存。
- `SourceCall` 与 broker 的接口是未来远程脚本宿主 API 的同一语义边界：远程包也只能通过受控 `fetch` 使用网络，不能获得 socket/文件句柄。

### 4.3 一个最简调用序列

```text
UI: open chapter 113 of source lizi
  → runtime: validate source/capability/auth → page-list cache lookup
  → miss: adapter.pages(SourceCall, ChapterPagesRequest)
       → call.fetch(GET route=api, path=/app/api/chapter/v3/113)
          → broker: allowlist → limiter → auth inject → reqwest send → map HTTP error
       → adapter parse JSON → map 4001 to entitlement_required / success to ChapterPages
  → runtime: write PageListCache only after integrity check → start prefetch window
  → ImagePipeline: candidate → fetch → lizi-v7-xor → validate → ImageCache
  → UI: render decoded image; show source badge; forward 12 pages during scroll
```

## 5. 能力声明与五类读操作

### 5.1 SourceManifest 与 capabilities

`SourceManifest` 是适配器随版本发布的不可变元数据，也是 UI 能力的唯一来源。v1 的 manifest 随应用编译；后续远程包（第 13 节）才需要签名加载。

```rust
pub struct SourceManifest {
    pub id: SourceId,                      // 永久稳定；永不复用给另一个站点
    pub display_name: String,
    pub adapter_version: semver::Version,  // 行为/解析器版本，语义化版本
    pub contract_major: u16,               // 本契约 v1 为 1
    pub page_cache_schema: u16,            // 章节页列表持久化结构版本
    pub min_app_version: semver::Version,
    pub capabilities: SourceCapabilities,
    pub routes: Vec<SourceRoute>,          // 元数据路由及获授权镜像
    pub image_origins: Vec<String>,        // 经评审的图床 origin 白名单（精确 origin 或受控后缀）
    pub allowed_transforms: Vec<String>,   // 允许的 transform id@version
    pub rate_policy: SourceRatePolicy,     // 仅可收紧默认值；字段见第 7、8 节
    pub cache_policy: SourceCachePolicy,   // 持久缓存/离线缓存/过期策略
    pub provenance: SourceProvenance,      // 官网、条款链接、授权评审记录；不是法律保证
}

pub struct SourceRoute {
    pub id: String,
    pub base_urls: Vec<url::Url>,          // 第一个为主，其余为同类备用镜像
    pub max_response_bytes: usize,
}

pub struct SourceCapabilities {
    pub search: Option<SearchCapability>,      // None = 不支持
    pub discover: Option<DiscoverCapability>,
    pub detail: Option<OperationCapability>,
    pub chapters: Option<ChapterListCapability>,
    pub pages: Option<PageCapability>,
}

pub struct SearchCapability {
    pub auth: AuthRequirement,             // None | Optional | Required
    pub paginated: bool,
    pub filters: Vec<SearchFilterSpec>,    // 每项固定 key + 可选值；UI 据此生成筛选项
}
pub struct DiscoverCapability { pub auth: AuthRequirement, pub channels: Vec<DiscoverChannelSpec> }
pub struct ChapterListCapability { pub auth: AuthRequirement, pub order: ChapterOrder, pub paginated: bool }
pub struct OperationCapability { pub auth: AuthRequirement }
pub struct PageCapability {
    pub auth: AuthRequirement,
    pub offline_cache_allowed: bool,      // 该源是否明确允许保留受保护页供离线读取
}
```

`SearchFilterSpec` 至少包含 `key`、`label`、`values[]{value,label}`；`DiscoverChannelSpec` 至少包含 `id`、`title`。`AuthRequirement` 的语义是：`None` 不需要登录；`Optional` 匿名可用，登录后可能返回更多内容；`Required` 没有有效会话时操作不可发起。**登录状态是运行时状态，不是能力**：未登录不会把 `Required` 能力从 manifest 中删掉，UI 应显示“需要登录”，而不是“该源不支持”。

能力规则：

- **真实**：声明某项能力就必须有实现和对应契约测试；不能为了“一并展示”声明后返回 `Unsupported`。没有实现就令对应字段为 `None`。`Unsupported` 只用于防御性分支或运行时发现被错误调用。
- **先门禁**：调用前先按 manifest 检查操作、`filters`/`channel_id` 和认证要求；能力缺失时不发网络请求。UI 不可发 `channel_id` 不在清单内的发现请求。
- **一次发布内不漂移**：能力、过滤项、频道和 auth 要求更改必须有新的 `adapter_version`；运行时不能根据一次响应临时增删能力。`min_app_version`、`contract_major` 在注册时校验，不兼容的适配器禁用并展示原因，不静默跳过。
- **无源专属 UI 分支**：UI 只读 manifest 的显示名、能力、认证要求、provenance 与健康状态；不能出现 `if source_id == lizi` 的协议或展示分支。
- **声明不是承诺可用**：`capabilities` 只表示“实现了/允许调用”；源站临时故障、登录失效、被限流由健康/错误状态表达。
- **契约字段可扩展**：同一 `contract_major` 内只允许新增可选字段并给默认语义；改字段含义、删除字段、改排序语义必须提升主版本。独立于源站的解析变化靠 `contract_drift` 健康状态暴露。

### 5.2 请求/响应 DTO

```rust
pub struct SearchRequest {
    pub query: String,                     // 已去除首尾空白；非空；不做拼音或翻译
    pub cursor: Option<String>,            // 仅由上一页 next_cursor 原样回传
    pub limit: Option<u32>,                // 建议页大小，可被适配器 clamp
    pub filters: std::collections::BTreeMap<String, Vec<String>>,
}
pub struct SearchPage { pub items: Vec<MangaSummary>, pub next_cursor: Option<String> }

pub struct DiscoverRequest { pub channel_id: String, pub cursor: Option<String>, pub limit: Option<u32> }
pub struct DiscoverSection { pub id: String, pub title: String, pub items: Vec<MangaSummary> }
pub struct DiscoverPage { pub sections: Vec<DiscoverSection>, pub next_cursor: Option<String> }

pub struct DetailRequest { pub manga: MangaRef }
pub struct ChapterListRequest { pub manga: MangaRef, pub cursor: Option<String> }
pub struct ChapterPagesRequest { pub chapter: ChapterRef }
```

所有操作共享的边界：

- `cursor` 和 `next_cursor` 是**操作级不透明 token**：仅对同一 source、同一操作、同一规范化 query/filters/channel（以及同一登录上下文）有效；换参数复用必须得到 `invalid_request`。UI 不得构造或解析 token；适配器负责编码/校验。`next_cursor == None` 才表示无下一页；空列表也可能带 `next_cursor`（稀疏页），不得把空列表当结束。
- `limit` 只是建议，实际条数可以更少；不能用它计算总页数。契约不保证总数，UI 不显示来源未提供的“共 N 条”。顺序以核心收到的顺序为准。
- 每次成功调用必须返回完整领域对象；遇到解析异常应抛 `contract_drift`，不能少字段凑一个对象。可选的未知字段可以为 `None`，但关键字段（ref、title、index 等）缺失即错误。
- 每一次调用都在同一个 `SourceOperation` 下运行：共享截止时间、取消令牌、请求预算；适配器不得用 detached task 提前返回后继续写状态。

### 5.3 `search`

- 请求：`SearchRequest`。核心先 trim；空串返回 `invalid_request`，不发网络请求。搜索词不自动翻译、不转拼音；由用户在源的语言环境内输入。
- `filters` 只能使用 `SearchCapability.filters` 声明的 key 与 value；核心在调用前校验未知 key/value 并返回 `invalid_request`，适配器仍需防御性检查。没有声明 filters 的源，空 map 是唯一合法值。
- 成功：`SearchPage.items` 保留源返回顺序（跨源聚合由 UI 分组，不重排）。`next_cursor` 只来自上一页；没提供下一页时为 `None`。
- 查询变更必须丢弃旧 cursor。分页过程中源站报参数失效时映射为 `invalid_request` 或 `contract_drift`，不能悄悄回第一页。
- 搜索返回的 ref 可被 `detail` 接收；若搜索结果与详情规范 ID 不同，由 `detail` 返回规范 ref 并建立同源别名。

### 5.4 `discover`

- 请求：`DiscoverRequest`。`channel_id` 必填，必须来自 `DiscoverCapability.channels`；不存在默认频道猜测。首页本身就是一个显式频道（例如 `home`）；排行榜各榜、分类各频道各用显式 `id`。
- 成功：`DiscoverPage.sections` 可以有多个编排区，区顺序和区内条目顺序均保留。分页的 `next_cursor` 延续整个频道页，不能丢 section 顺序。没有分页的频道首屏后 `next_cursor=None`。
- 不允许适配器把一个频道翻页得到的条目偷偷改为另一个频道；频道切换必须由用户重新选择/请求。

### 5.5 `detail`

- 输入一个 `MangaRef`（可经同源别名解析）；成功返回 `MangaDetail`。`summary.manga` 必须是同一 `source_id` 内的规范 ref；若上游改变/重定向 ID，返回新 ref 并由核心保存同源别名。禁止跨 `source_id` 重定向。
- `detail` 只负责元数据，不承诺包含章节列表；UI 需要目录时另行调用 `chapters`。如果源的同一响应同时包含二者，适配器也可用同一响应解析，但契约不依赖这一点；broker 可以合并同源同操作的并发只读 GET，不得共享跨用户响应体。
- 上游 404/明确“不存在”映射 `not_found`；被登录/付费挡住映射 `auth_required`/`entitlement_required`，不得用公开搜索摘要拼一个假详情。
- 缺失可选项写 `None`，不写空字符串占位；`description` 必须纯文本。

### 5.6 `chapters`

- 输入 `MangaRef` + `cursor`，返回 `ChapterListPage`。`order` 必须与 manifest 的 `ChapterListCapability.order` 一致，且从首屏到最后一页不变。适配器负责把上游的反向/混合顺序规范化成声明方向，**不能按标题数字重排**。
- `items` 包含源可列出的全部章节（含 special/extra）；不要因为未登录或未解锁就静默删掉章节，这些状态由后续 `pages` 的授权错误表达。
- 读取“下一话/上一话”时，核心依 `order` 与已加载条目计算；若需要跨分页，先取下一页。不要在 UI 用 `number_label` 做数值推断。

### 5.7 `pages`

- 输入 `ChapterRef`，成功返回非空、完整的 `ChapterPages`：`index` 必须从 0 连续递增，`pages.len()` 即总页数。缺页或 0 页不是合法的成功页列表；0 页映射 `empty_chapter`，不得缓存。
- **不下载图片**：返回的是页计划（候选 URL、镜像 ID、有序 transform、可选尺寸/过期时间），由 `ImagePipeline` 取图。适配器不得解析加密图片字节，也不能返回占位页假装成功。
- `logical_key` 在章内稳定且可供缓存寻址：优先使用上游页 ID/规范化路径，不含 token、签名或时间戳；没有稳定 ID 时用索引和 `revision` 绑定，但 `revision` 必须随页顺序/内容变化。
- `revision` 应优先来自上游更新时间/版本，否则由有序的 `logical_key`、候选身份（去除签名）和 transform 规格计算；不能用签名 URL 的 query 直接哈希。`revision` 改变时旧图片缓存自动成为不可达（以新 key 存取）。
- 候选按推荐顺序列出。每个候选必须属于 manifest 允许的图床 origin，并将所用 transform 写入 `transforms`（空数组＝原图）。不同镜像可以有不同 transform；运行时按候选分别处理，不把一个镜像的响应头/格式套到另一个。
- 授权/解锁失败：遇到未登录、未解锁、付费/广告门、验证码或 access block，分别映射 `auth_required`、`entitlement_required`、`access_blocked`；不得返回其它公开镜像的页图，也不得尝试把 4001 当瞬时错误重试。
- **URL 过期**：`expires_at` 已过或图像服务收到明确的过期签名错误时，运行时可使页列表缓存失效并**只重新调用一次 `pages`**（共享操作预算）；新的候选若仍失败按正常错误处理，不能无限刷新页列表。
- 旧的 `pages` 缓存可以作为访问已缓存图片的逻辑索引，但真正下载缺图需先确认候选 URL 未过期或刷新。缓存不能充当解锁凭据。

## 6. 错误分类与恢复语义

错误是契约的一部分。UI 只接收稳定错误码和有限的非敏感元数据，再映射本地化文案与操作；绝不展示原始异常、源站 HTML 或上游提示（它们可能包含不可信内容）。

### 6.1 错误形状与映射规则

```rust
pub struct SourceError {
    pub code: ErrorCode,                   // 稳定、snake_case；见下表
    pub source_id: SourceId,
    pub operation: Option<SourceOperation>,
    pub http_status: Option<u16>,
    pub upstream_code: Option<String>,     // 仅简短业务码，绝不放正文
    pub retry_after: Option<chrono::DateTime<chrono::Utc>>,
    pub diagnostic_id: String,             // 关联本地诊断日志
}
```

- Rust 内部可用 `thiserror` enum 保存 `source` 错误链；跨 FFI 只能投影上述 DTO 和固定错误码。不要用 `anyhow::Error` 穿过公开接口。`SourceError.code` 是 UI/测试/健康计算的唯一依据。
- **HTTP 层映射先做**：401→`auth_required`；403→`access_blocked`；404→`not_found`；429→`rate_limited`；5xx→`upstream_unavailable`；TLS 证书/主机名错误→`tls_error`；连接/读超时、DNS、连接重置→`network_transient`。只有源站明确给出文档化限流信号（如 `Retry-After` 或适配器物化的限流业务码）才可把 403 归为 `rate_limited`，普通 403 不自动重试，更不能换镜像再撞。
- **2xx 的源业务码由适配器映射**：资料中栗子的 `code:201` 是成功、`4001` 是未解锁，所以 `4001` 必须映射 `entitlement_required`（不是 `not_found`，也不是可重试网络错）。核心不得硬编码任何源业务码。未知业务码是 `contract_drift` 或 `invalid_payload`，不是成功。
- **会话刷新**：`auth_required` 可触发的“官方刷新一次”仅指宿主使用源方允许的 refresh token/OAuth 流程一次；失败即要求用户重新登录。不得重放用户名密码、抓取 cookie、伪造/窃取 token 或自动循环登录。
- 响应为 200 但是登录壳、验证码/人机校验、同意页、地区提示或访问提示时，按语义映射 `auth_required`/`access_blocked`，不要当 JSON/HTML 内容解析成功。
- 不把错误文本写进 UI；`upstream_code` 只允许短标识并清洗。`diagnostic_id` 指向的本地日志也不记录 Cookie、Authorization、完整 URL 的敏感 query、响应正文或搜索词。
- 已取消（用户离开、取消操作）不记作源失败，不算入熔断/健康统计。

### 6.2 错误分类表

| code | 含义 / 典型触发 | 自动重试 | 处理 |
|---|---|---|---|
| `invalid_request` | 空 query、未知 filter/channel、跨参数复用 cursor 等本地校验失败 | 否 | 修正请求；不污染源健康 |
| `unsupported` | 能力未声明、未实现的操作、没有受支持 transform | 否 | UI 应已隐藏/禁用；显示版本/配置不足 |
| `not_found` | 漫画或章节明确不存在、上游 404 | 否 | 显示已下架/不存在；可手动刷新 |
| `empty_chapter` | 页列表成功解析但 0 页，或缺页/索引不连续 | 否 | 本章暂不可读；**不缓存** |
| `auth_required` | 缺会话、401、会话过期 | 否（仅宿主可按源方正常 refresh 流程刷新一次） | 提示用户到官方渠道登录；不自动重放登录 |
| `entitlement_required` | 业务码表明未购买/未解锁/需完成官方授权（如 4001） | 否 | 告知需在源站合法解锁；绝不解锁/换源绕行 |
| `access_blocked` | 403、451、验证码/人机校验、区域/条款拒绝 | 否 | 停止该操作与自动预读；不换镜像、不换 UA、不用代理 |
| `rate_limited` | 429 或明确的限流业务信号 | 限定：尊重 Retry-After/冷却，且在预算内 | 显示冷却/重试时间并暂停预读 |
| `circuit_open` | 路由/源熔断器打开，当前禁止请求 | 否（到时刻后最多 1 个半开探测） | 显示暂时不可用与 `retry_after` |
| `network_transient` | DNS、连接/读超时、连接重置、离线 | 是，受预算约束 | 自动重试后仍失败则重试按钮 |
| `tls_error` | 证书过期、主机名不符、TLS 握手/信任库失败 | 否 | 安全错误；绝不关闭证书校验 |
| `upstream_unavailable` | 5xx 或源站明确临时维护 | 是，受预算约束 | 重试/等待恢复 |
| `contract_drift` | 2xx 但关键字段缺失/类型变化/未识别结构、跨源重定向 | 否 | 保留旧缓存降级展示（若允许）；提示适配器需更新 |
| `invalid_payload` | 截断、编码错误、超出响应上限、非预期压缩/内容 | 至多 1 次换合法镜像/候选 | 失败则显示；不写入缓存 |
| `transform_unsupported` | transform id/version 不在内建白名单，或缺少实现 | 否 | 提示适配器/应用需更新；不尝试原生脚本 |
| `transform_failed` | 缺必需响应头、seed/enc-bytes 非法、v7 解密失败、ZIP CRC/大小/加密错误 | 同候选否；可换另一已知 transform 的候选 1 次 | 显示图片不可用；不猜算法/key |
| `image_invalid` | transform 后仍不是允许的位图魔数/解码失败 | 同候选否；可换候选 1 次 | 占位图与重试；不缓存坏图 |
| `cancelled` | 用户离开、切换、取消 | 否 | 静默；不记源健康 |
| `budget_exhausted` | 操作请求次数/步骤预算耗尽 | 否 | 报通用失败；健康单列诊断 |
| `internal` | 本地缺陷或缓存存储异常（非源站责任） | 否，不循环 | 记录诊断；不降源健康 |

`contract_drift` 与 `invalid_payload` 分开：前者是**结构语义变了**（字段改名、缺少必需节点、响应成功但不可用），后者是**字节层异常**（截断、编码/大小问题）。前者禁止自动重试并应触发健康漂移提示；后者可能是某个镜像/CDN 坏副本，允许在总预算内换一个获授权镜像/候选验证一次。超过重试预算的临时失败必须变成 `rate_limited` / `network_transient` / `upstream_unavailable` 等终态，不能无限循环。

## 7. 镜像、重试与熔断

### 7.1 路由、镜像与候选

- **来源合法**：元数据镜像只能来自 `SourceManifest.routes[].base_urls`，且主域/镜像均经过来源授权评审；图床候选的 origin 必须在 `image_origins` 白名单内。不能从页面脚本、用户输入、未授予授权的第三方网关或“可用镜像列表”自动发现/添加镜像。`api.manshe.top` 在授权未确认前不得进入白名单。
- **路由**：`route_id` 选择一组同构 base URL。适配器只填相对 path；broker 做 URL 拼接、URL 编码和 path 归一化，拒绝绝对 URL、`//host`、`..` 越界和 scheme 注入。
- **镜像**：同一路由的 `base_urls` 是主/备镜像。按健康度和最近成功选择，优先主镜像；成功过的镜像短期 sticky，连续失败才降级；不并发“赛马”，不重试时立刻回到刚失败的镜像。
- **图片候选**：`ImageResource.candidates` 的每个候选有自身 URL 与 transform 列表；按顺序尝试。候选来源可以是不同获授权图床；不同候选的加密/编码可以不同，必须按各自声明的 transform 解释。不得把 A 候选的响应头用于 B 候选。
- **不换源**：上述镜像/候选均为同一源内部策略。源失败绝不自动切到另一个书源；换源只能由用户显式选择，不得把旧进度按页码复制到新源。
- **失败隔离**：单个镜像的失败只影响该路由的熔断状态与排序，不立刻禁用整个源；指标按 `(source_id, route_id)` 分别统计。源级健康按操作聚合并展示。

### 7.2 重试预算与退避

以下为**初始建议值**（来源于资料的实测经验；上线前用真实遥测校准，不能把它们当绕过服务端限速的授权）。可按路由收紧，不能无限放大：

| 请求类别 | 连接超时 | 读空闲超时 | 单操作总时限 | 最多尝试 | 说明 |
|---|---|---|---|---|---|
| 元数据（搜索/发现/详情/目录/页列表） | 3s | 8s | 25s | 5 次（首次 + 4 次重试） | 资料中 Lizi 网关约 1/5 会出现 10s TCP 超时，建议连接 2.5–3s、4–5 次；用总时限防止拖死 UI |
| 图片 | 4s | 15s | 60s | 3 个候选（含首次） | 请求由共享调度器串行/限并发，禁止为赶速度并行扇出或分段拉取绕过限速 |

- **退避**：按尝试次数做指数退避加 full jitter；初值约 300ms，逐次 600ms/1.2s/2.4s，单次等待上限 3s，且总等待不能超过剩余 deadline。**换镜像或候选前至少间隔 600ms**。资料中的 600ms 缓冲保留为最低间隔。
- **可重试集合**：仅 `network_transient`、`upstream_unavailable`、预算内的 `rate_limited`，以及在唯一的一次镜像替代中可验证的 `invalid_payload`。所有重试都是同一只读 GET 的重新尝试，受同一操作截止时间/请求预算约束。
- **不可重试**：`invalid_request`、`unsupported`、`not_found`、`empty_chapter`、`auth_required`（除宿主按源方正常 refresh 流程刷新一次外）、`entitlement_required`、`access_blocked`、`contract_drift`、`transform_unsupported`、`cancelled`。不得对它们通过换镜像、换 UA、换 IP、加代理、改 Referer 或换源来“重试”。
- **Retry-After**：优先于本地退避。若等待会超过当前操作 deadline，不阻塞等待，直接返回带 `retry_after` 的 `rate_limited`，并让该源的相应队列进入冷却；UI 可显示倒计时后再让用户触发。
- **重试放大保护**：每个源有独立的在途预算/退避状态；一次操作内多步 fetch 共同消耗预算；预读失败不补发等量请求。重试不另开新的调度额度。
- **读取完成再验证**：不把半截/超限响应当成功；已解析出部分章节/页的计划也不落地，见第 10 节。

### 7.3 限流冷却与熔断器

- **429 / 明确限流**：每个 `(source_id, route_id, bucket)` 记录连续限流信号。达到阈值（建议 2 次）后进入冷却，初始 5s，下一次 15s，再一次 30s，封顶 60s；连续成功若干次才归零。冷却期暂停该桶的自动预读，尊重 Retry-After；不立即重试，也不换镜像碰运气。
- **403 的处理**：普通 403 是 `access_blocked`，不是重试队列。只有上游给出明确的、可验证的限流信号（如 Retry-After 或文档化的限流业务码）才归 `rate_limited`；即使进入冷却，也不能用另一镜像/UA/代理继续请求。
- **熔断器**：按 `(source_id, route_id)` 维护 `closed → open → half_open`。连续 5 次“已用完重试预算且仍失败”的操作（或明确连接的连续失败）触发 open；开放 60s 后翻倍到最多 10 分钟（带抖动）。open 期间直接 `circuit_open` 并带 `retry_after`。到点后只允许 1 个 half-open 探测：成功 close，失败再次 open 并延长。半开不能并发多探。
- **失败计数口径**：一次用户操作只按最终结果计 1 次失败，避免“5 次尝试自动打满熔断”；限流冷却单独计。成功调用重置该路由的连续失败。缓存命中不算网络成功，也不重置熔断。
- **持久性**：v1 熔断状态只需内存 + 健康快照；应用重启后从 closed 开始，后续探测会重新发现。不得把 open 永久写死为“源坏掉”。
- **UI 状态**：open/冷却时提示等待时间；不要显示成内容为空。不给用户“忽略限流继续刷”的按钮。

### 7.4 重定向、凭据与传输安全

- 默认 HTTPS，并验证系统信任根。绝不关闭证书/主机名校验。若某个经评审的官方公共图床只有旧 HTTP 地址，必须在 manifest 中逐项声明允许明文、仅可无凭据的公共图片，且 UI 明示；任何带 Cookie/Token 的请求都不允许走明文。HTTPS→HTTP 降级一律拒绝（显式 legacy 公共图床除外）。
- 重定向默认**手动处理**（`reqwest::redirect::Policy::none()`）：最多 5 跳，每跳重新验证 scheme 与允许的 origin，任何跳转不出白名单；跨 origin 不转发 Authorization/Cookie；拒绝跳向未授权源或本地/内网地址。每一跳不得重置操作重试预算。
- 认证注入仅由 broker 在目标 origin 与 source 身份匹配时进行；cookie jar 按 `(source_id, auth_scope, origin)` 隔离。适配器/页面给出的 URL 不能携带跨源凭据。
- 全应用共享 `reqwest::Client` 连接池可复用底层连接，但不能使用共享 cookie store；cookie/凭据 header 必须逐请求按源注入。
- TLS 失败是安全错误，不做“忽略证书再试”。代理/镜像不得用于规避区域访问控制。

## 8. 限流与预读窗口

### 8.1 全应用中央调度器

- 所有元数据请求与图片请求都经同一共享调度器（`FetchBroker` + `ImagePipeline`）；UI、预读器、封面小图和源健康探测都不能绕过它。
- 初始默认限额如下（可用 `SourceRatePolicy` 收紧；不能放大为无限或忽略服务器信号）：

| 约束 | 初始默认 |
|---|---|
| 全应用图片请求启动间隔 | 至少 280ms；等效约 3 QPS 量级，按资料中的防限流值 |
| 全应用图片在飞 | 最多 2 个 |
| 单个源图片在飞 | 最多 1 个 |
| 单个目的 origin 在飞 | 最多 1 个 |
| 单源元数据在飞 | 最多 1 个（用户操作）；不跨源全局串行 |
| 全量整话预读 | 仍遵守以上全部限制，无例外通道 |

- **分层取最严**：全应用、源、origin 三层限制同时生效；同一源的两个请求必须同时满足源级与 origin 级。共享调度以源为公平队列，一个源的大预读不能饿死另一个源/用户当前页。`tokio::sync::Semaphore` + 每源队列可用于实现，但不要求绑死具体库。
- **优先级**：P0 当前可见页/用户明确打开；P1 相邻页预读与封面；P2 非可见缩略图/后台刷新。任何预读在 P0 排队时让位；取消 P1/P2 不取消其他调用方仍在等待的共享任务。
- **合并去重**：相同 `(source_id, auth_scope, chapter_id, logical_key, revision, transform_fingerprint)` 的并发图片读取合并为一个 in-flight 任务；相同章节页列表 key 的并发请求也合并。同一页在 UI 与预读同时请求不会发两次网络。共享任务的最后一个等待者取消时才取消底层请求。
- **缓存命中不占网络令牌**：页列表/图片缓存命中直接读本地，不进入网络队列；这使“看过多少补多少”不会重复联网。

### 8.2 默认安全预读

- 默认 `safe_preload = true`。设当前页索引为 `c`、总页数为 `n`，期望窗口为 `[c, min(c + 12, n - 1)]`：当前位置优先，向前方最多 12 页，已到章末截止。当前页本身由用户打开触发，其余为待预读。
- **滑动窗口**：当前页前移时重算窗口；离开窗口的未开始任务立刻丢弃，正在进行的非当前页任务若无其他等待者则取消；只有窗口内的未缓存页进入队列。队列长度有上限（约 12 个未开始页），不预留整章任务。
- **不跨章**：安全模式不预读下一话、上一话或其它章节目录；只有用户进入新章才拉新章页列表。
- **不整话全拉**：默认禁止一次预读整章。用户可以明确开启“整话预加载”，但它仍共用同一个限流器/熔断/缓存上限，没有更快的隐藏通道；未开启时不能自动升级为整章。
- **失败不滚雪球**：页面失败显示占位与重试按钮，不循环自动重拉；预读失败计健康/熔断，不做“失败后补发同样数量请求”。429/熔断时暂停队列，恢复按退避时刻。
- **前后台与切源**：应用退到后台、离开阅读页、切换到其它源时暂停/取消低优先级预读；切回后按当前页重算窗口。用户切源不会继续拉旧源图片。
- **内存/解码**：共享图片层可缓存解码后的热页，但必须有内存上限并在切章/后台释放；内存缓存不是持久缓存，不能替代第 10 节的磁盘两层缓存。
- **用户设置**：可减少预读（关闭、缩小窗口、限速）或显式请求整章加载；不能关闭服务端的 `Retry-After`，不能把全局限速设为无限制。

## 9. 图片 Transform 与 v7 / ZIP 解码（共享核心内）

### 9.1 位置与执行管线

transform 是共享核心里的纯计算模块：建议 crate 为 `mangastack-image-transform`，文件组织如 `src/transform/lizi_v7_xor.rs` 与 `src/transform/zip_entry.rs`。它不依赖 UI、网络、SQLite、FFI，也不知道源 ID；输入是字节、已校验的 transform 规格和必要的响应元数据，输出是字节或 `TransformError`。这保留了原约束的实质：共享核心内、双端一致、无原生外部库。

```text
ImageCandidate（按顺序尝试）
  → FetchBroker 下载：白名单、大小上限、完整字节、保留响应头
  → 取候选声明的 transforms（空数组 = identity）
  → 按序执行内建 transform registry(id, version, params)
  → 最终字节通过位图魔数/解码器白名单校验
  → 进入 ImageCache；UI 只拿解码后的图像
```

- 适配器只写 `ImageTransformSpec`，不得在适配器里解密、解 ZIP 或嗅探加密字节；UI 不接触 transform。这样 Windows 与 Android 共用同一份 Rust 实现与测试向量。
- transform 注册表只含随应用编译的 `id@version`。请求了未知 id/版本就 `transform_unsupported`（或在候选选择阶段跳过该候选）；没有动态加载、脚本回调、FFI、原生库或运行时注册。
- 每个候选按自己的列表独立处理；不要把某镜像的 `v7` 头用于另一个候选。若同一候选变换后仍有更多已声明步骤，可继续（例如先 v7 再 ZIP）；整个管线最多 4 步，所有中间/输出大小共享预算，防止嵌套包炸弹。
- 最终格式只接受经解码器白名单验证的位图（JPEG/PNG/WebP/GIF/AVIF 中实际支持者）；**拒绝**把 SVG、HTML、JavaScript、ZIP、PDF 等送入图片控件。`Content-Type` 不可信，以字节魔数和解码结果为准；但 200 的登录/验证码 HTML 应优先归 `access_blocked`/`auth_required`，不要简单当 `image_invalid`。
- 设置上限（初值，需实测）：单张编码响应 ≤ 64 MiB；ZIP 解压后 ≤ 64 MiB；解码像素数有上限（例如 80 MP）。超限错误，不强行分配内存。
- 一次尝试得到的最终字节才可进入缓存。中途失败不得写入/覆盖好缓存。

### 9.2 栗子 v7：xorshift32 解密

资料 §三 观测到：响应头含 `x-amz-meta-image-enc-version`、`x-amz-meta-image-enc-seed`、`x-amz-meta-image-enc-bytes`；v7 默认前 65536 字节加密，之后的原图字节不变。此变换是已获授权响应的传输编码还原，不是绕过访问控制；上线前仍需按第 14 节做法律确认。

**前置校验（全部满足才可调用）：**

- 仅当候选的 transform 明确含 `lizi-v7-xor@1` 时执行，不能凭 `Content-Type` 或“看起来像密文”自动猜。
- 响应头大小写不敏感，且必须唯一/无歧义。`version` 必须恰为 `v7`，否则 `transform_unsupported` 或 `transform_failed`；**不能猜 v6/未知版本**。
- `seed` 必须能以十进制解析为 **u32**（允许 `> 2^31`、允许 `0`）；`enc-bytes` 必须解析为 `usize`，满足 `1 ≤ enc_bytes ≤ buf.len()` 且不超过实现上限（建议 16 MiB；典型 65536）。不满足即 `transform_failed`。
- 响应必须是完整实体；若声明加密字节数大于实际长度、或按 Range 只拿到前缀，直接失败，不把截断结果当原图。
- 混淆只在 `[0, enc_bytes)`；`buf[enc_bytes..]` 一字节都不改。不要对每个分块重置 seed：密钥流必须从第 0 字节起连续推进。

```rust
const MAX_V7_PREFIX: usize = 16 * 1024 * 1024;

pub fn lizi_v7_xor(buf: &mut [u8], seed: u32, enc_bytes: usize) -> Result<(), TransformError> {
    if enc_bytes == 0 || enc_bytes > buf.len() || enc_bytes > MAX_V7_PREFIX {
        return Err(TransformError::InvalidV7Metadata);
    }
    let mut state = seed;
    for byte in &mut buf[..enc_bytes] {
        state ^= state.wrapping_shl(13);
        state ^= state >> 17;              // u32 为逻辑右移，禁用算术右移
        state ^= state.wrapping_shl(5);
        *byte ^= (state & 0xff) as u8;
    }
    Ok(())
}
```

实现说明：`u32` 的 `wrapping_shl` 自动丢弃 32 位以外高位，不能用有符号 `i32`/`i64` 右移或让 seed 被当作有符号数；Rust 应使用无符号类型，其它实现须用逻辑右移与 32 位掩码。数值来自响应头，而不是 URL、常量表或写死的 65536。

**独立测试向量（综合字节，不是漫画内容）：**

```text
seed = 0xFFFFFFFF, enc_bytes = 4
input  = 00 01 02 03 04 05 06 07
output = 1f fe 41 d9 04 05 06 07   // 前 4 字节被异或，后 4 字节不变
```

必测：`seed=0`；`seed=1`；`seed=0x80000000`；`seed=0xFFFFFFFF`；`enc_bytes < len`（尾段逐字节不变）；`enc_bytes == len`；`enc_bytes == 0`（拒绝）；`enc_bytes > len`（拒绝）；非十进制/负数/`u32` 溢出 seed；缺一个头/重复头；version 非 v7；未知 transform 版本；同一输入两次结果一致；篡改密文前缀后不可静默通过图片解码。测试只使用合成字节，不把受版权保护的样图存入仓库。

已知陷阱（来自资料）：`t2.yuhao.asia` 虽返回加密内容但不带 seed，不能作为本地 v7 候选；只在带 seed 且经授权的 `img.xn--49sp21ev1t.com` 等候选上按头解码。若该候选头缺失，报 `transform_failed`，绝不假定它未加密或转而使用另一候选的 seed。`$jp$`/`$jp$cf` 是页图路由前缀，适配器应在生成 `ImageCandidate` 的 URL 前将其规范化；它不是 transform，不参与加密版本判断。

### 9.3 ZIP 成员与 `zip-entry@1`

- 某些源可能以 ZIP 打包页图。只支持显式声明 `zip-entry@1` 的候选，参数必须二选一：`entry`（精确成员名）或 `index`（ZIP 中央目录常规文件 0-based 序号；适配器应优先用精确名字）。不支持通配符、正则或“自动找第一张图”。
- 使用纯 Rust 的 ZIP 库在内存 `Cursor<&[u8]>` 中读取；**绝不落盘解压**，不做路径拼接，也不启动系统解压器。只选出唯一的常规文件成员；目录、符号链接、加密条目与未知压缩方法一律拒绝。
- 校验 CRC 与解压后大小；解压前看声明大小、解压中按流计数，超过 `max_uncompressed`（初值 64 MiB）或压缩比过高（如 > 100:1）即中止。支持至少 stored/deflate；其它方法按库能力白名单，不支持就 `transform_failed`。
- 输出再交给最终位图校验；如果 ZIP 成员本身还是 ZIP，除非清单明确有下一步且不超步骤/预算，否则拒绝。
- 实现可位于 `src/transform/zip_entry.rs`，用 `zip` crate 解析；输入、参数、输出都是 owned 字节，不共享可变全局状态。

### 9.4 边界总结

- v1 的 transform 集合只有 identity、`lizi-v7-xor@1`、`zip-entry@1`。其它源（例如资料中依赖 `libmanxia_license.so` 的章节参数）**不纳入**；没有经审查的算法与合法依据就不实现。绝不从第三方 `.so`/DEX 复制解密逻辑或密钥。
- 任何“无法解码”场景都 fail closed：未知 transform、缺头、版本不匹配、坏 ZIP、魔数不对都不缓存、不显示错误解码的半张图、不尝试另一种未知算法。
- 算法/管线语义一旦发布，`id@version` 不变就不能改行为。修复语义变化必须新增版本并更新图片缓存 key；旧缓存不会命中新版本。
- 解码后的最终字节是缓存唯一内容；原始密文/中间 ZIP 只在一次处理的内存中存在（临时文件只能在受控原子写路径，清理同前）。

## 10. 章节页列表缓存与图片缓存

### 10.1 两类缓存与键

缓存是共享 Rust 核心的可丢弃加速层，两个原生 UI 不各自维护一套缓存。**页列表缓存**保存已校验的 `ChapterPages`；**图片缓存**保存全部 transform 之后且通过位图校验的最终字节。两者分开存储、分开淘汰；原始 HTML/JSON 响应不持久化。

| 项 | 章节页列表 `PageListCache` | 图片 `ImageCache` |
|---|---|---|
| 值 | 完整 `ChapterPages`（序列化 JSON，含 revision、候选与 transform 规格） | 最终校验后的图片字节 + MIME/尺寸/长度/校验和 |
| 逻辑键 | `source_id, auth_scope, manga_id, chapter_id` | `source_id, auth_scope, manga_id, chapter_id, logical_key, revision, transform_fingerprint` |
| 另外保存 | `contract_major, page_cache_schema, adapter_version, fetched_at, fresh_until, stale_until, checksum` | `byte_len, checksum, mime, width, height, fetched_at, expires_at, last_access_at, rel_path` |
| 初始新鲜期 | fresh 24h；public 允许 stale 离线回退最长 30d；源策略可覆盖 | 遵守 `Cache-Control`；无指示时默认 fresh 7d；public 可 stale-if-error |
| 容量 | 小；例如最多 2 万行，按最近访问淘汰 | 默认 500 MiB；最旧访问/修改时间优先淘汰 |

- `auth_scope`：`public`（操作不要求登录）或本地不透明的账号槽标识（如 `source_id + local_account_slot` 的哈希）。绝不把 token 放进 key；绝不跨账号复用受保护缓存。
- `transform_fingerprint` 是有序 `(id, version, canonical params)` 的哈希；同图不同 transform 版本不共享 key。`revision` 用第 5.7 节规则产生，不能用签名参数；修订变化后旧图片自然不可达。
- 页列表条目读取时校验 `contract_major`、`page_cache_schema` 与 `adapter_version`；不匹配视为 miss 并清理，不误解析旧结构。图片缓存不依赖解析器版本，只依赖逻辑键、revision 与 transform 语义。
- 源策略 `cache_policy` 可禁止持久缓存、禁止离线读取、要求更短 TTL 或忽略 stale；`Cache-Control: no-store` 的响应不得写入任何持久层（内存热缓存也不保留）。

### 10.2 读取、刷新与失败回退

1. **页列表**：先做能力/认证门禁 → 查 key → 新鲜且仍满足认证上下文：直接返回且不发 `pages` 请求。过期：在线同步重取一次；成功后校验结构不变量、写新条目、替换旧条目。重取失败：若 manifest 允许公开内容离线回退且未超过 stale 期限，可返回旧页列表并带 `stale` 标记（UI 显示离线/过期提示），否则抛原错误。
2. **页列表直到成功才落地**：0 页、缺页、校验和错、解析失败均不缓存。失败时保留上一份成功条目，但不把它伪装成新鲜。`not_found`、`auth_required`、`entitlement_required`、`access_blocked`、`contract_drift` 等不进入持久化页列表缓存。
3. **图片**：先查最终字节；fresh hit 直接用，不占网络令牌。stale 时按源策略重取或带过期标记；miss 才走 `ImagePipeline`。图片失败、解码失败、校验和失败都不写入；旧好条目不因失败被覆盖或删除。
4. **缓存不授予授权**：每次阅读先校验当前认证上下文。登出、会话失效、`entitlement_required` 后，受保护页列表/图片立即不可访问（除非源明确提供且仍有效的离线许可）；不得拿旧缓存绕过登录、付费或区域限制。换账号是另一个 `auth_scope`。
5. **URL 过期**：图片候选的 `expires_at` 已过或明确过期签名错误时，允许按 5.7 节只重新拉一次页列表；若新列表仍失败，按普通错误，不无限刷新。
6. **条件请求**：v1 页列表重验证可直接重新执行 `pages`；若后续在 FetchBroker 增加 `If-None-Match`/`If-Modified-Since`/304 优化，应透明处理并保持返回值契约，不得把未见 304 的实现当成必需。

### 10.3 原子写、校验与并发

- **页列表**：`serde_json` 序列化 → SQLite 单个事务 upsert（payload、checksum、时间、版本一起写）→ 提交后才对读可见。读取时校验 checksum 与领域不变量（索引连续等）；损坏则删除该条并当作 miss，绝不让反序列化错误冒成 UI 崩溃。
- **图片**：在图片缓存目录同卷写 `tmp-<uuid>.part` → 完成后校验字节数/魔数/校验和 → `fsync` → 原子 rename 到哈希文件名 → 写 SQLite 索引。任何阶段失败删除临时文件，不覆盖旧文件。启动时清理残留 `.part` 与没有索引的孤儿文件；索引有记录而文件缺失则删记录并 miss。
- **完整性**：使用 SHA-256（或团队统一 BLAKE3；同一版本内固定一种）校验。写入时必须校验；读取可做快速长度/魔数检查，外加低频 scrub。损坏条目不进入显示。
- **single-flight**：同一 cache key 的并发读合并为一次加载（相同图片同时被 UI 与预读请求只下一次），等待者共享结果；只有最后一个等待者取消才取消底层任务。缓存命中不进入该合并队列。
- **不缓存错误**：错误响应、取消、0 页、transform 失败一律不写入持久缓存；可选的短期内存 negative cache 只用于防抖，不得跨账号/跨重启，且不得掩盖用户手动重试。

### 10.4 rusqlite 与共享缓存落地

缓存元数据可用独立 `cache.sqlite`（与存放书架/进度的 `user.sqlite` 分开），建议表结构：

```sql
CREATE TABLE page_list_cache (
  cache_key BLOB PRIMARY KEY, source_id TEXT NOT NULL, auth_scope TEXT NOT NULL,
  manga_id TEXT NOT NULL, chapter_id TEXT NOT NULL,
  adapter_version TEXT NOT NULL, contract_major INTEGER NOT NULL,
  page_cache_schema INTEGER NOT NULL, revision TEXT NOT NULL,
  payload BLOB NOT NULL, checksum BLOB NOT NULL,
  fetched_at INTEGER NOT NULL, fresh_until INTEGER NOT NULL, stale_until INTEGER NOT NULL
);
CREATE INDEX page_list_expiry ON page_list_cache(fresh_until);

CREATE TABLE image_cache (
  cache_key BLOB PRIMARY KEY, source_id TEXT NOT NULL, auth_scope TEXT NOT NULL,
  rel_path TEXT NOT NULL, byte_len INTEGER NOT NULL, checksum BLOB NOT NULL,
  mime TEXT NOT NULL, width INTEGER, height INTEGER,
  fetched_at INTEGER NOT NULL, expires_at INTEGER, last_access_at INTEGER NOT NULL
);
CREATE INDEX image_lru ON image_cache(last_access_at);
```

- 这是 schema 草案；落库前用 `PRAGMA user_version` 驱动迁移，并校验 `page_cache_schema`。图片文件按 `cache_key` 哈希命名放到应用私有 `cache/images/`；SQLite 中只存 `rel_path` 等索引，不存大 BLOB。
- **异步边界**：`rusqlite::Connection` 是同步且非 `Sync` 的。推荐一个专用 DB worker（`tokio::sync::mpsc` 命令队列）或在 `spawn_blocking` 中做短事务；开启 `WAL` 与合理 `busy_timeout`。单写者避免 `SQLITE_BUSY`，不要在持有连接/锁时 `.await`。
- 查询/写入函数与 HTTP 层共用同一个 `CacheService` 单例（Rust 内部由 `Arc` 共享）；原生 UI 只通过 core API 访问缓存，不能直接打开数据库改数据。
- **淘汰**：启动/定时统计 `SUM(byte_len)`；超过默认 500 MiB 时按最小 `last_access_at`（或最旧 mtime）淘汰未在使用的文件与索引，直到低于水位。`last_access_at` 可批量/节流更新，避免每次读图写 SQLite。Windows 占用中的文件可跳过，下次再清；缓存写失败不影响当前图片显示。
- **用户清理**：按书清理只删该书相关的 page/image 条目；全部清理只清缓存表与图片目录。**绝不删除 reading_progress、书架引用、设置、账号或凭据**。缓存被系统清理也不能损坏这些持久数据。
- **隐私/存储位置**：只写应用私有目录；受保护缓存同受 `auth_scope` 分区，登出时可按策略清该槽。磁盘快速缓存不等于下载库：系统/用户可能清理它，UI 不得承诺永久离线可用；真正下载功能若以后加入，需要单独合规与存储契约。

## 11. 适配器版本化与源隔离

### 11.1 版本字段与兼容规则

| 字段 | 语义 | 变更规则 |
|---|---|---|
| `SourceId` | 源的永久身份 | 一经发布不可改名/复用；显示名可变 |
| `contract_major` | 源适配器与核心之间的契约主版本；当前为 `1` | 删除字段、改语义/排序/错误约定等不兼容变更才加一；同一 major 只能增加有默认语义的可选能力 |
| `adapter_version` | 适配器请求构造/解析/映射行为的 SemVer | 任何行为或解析变化都递增；patch 只允许不改契约/缓存的修复 |
| `page_cache_schema` | 章节页列表序列化结构版本 | payload 结构变化递增；旧条目视为 miss，不尝试猜测迁移 |
| `transform id@version` | 图片变换语义版本（如 `lizi-v7-xor@1`） | 同一 id@version 发布后永不改变字节语义；修复行为必须升 version |
| `min_app_version` | 最低核心/应用版本 | 注册时校验；不兼容的适配器被禁用并显示需更新 |

规则：

- **v1 只有内置适配器**：manifest 与实现一起由签名应用更新交付，不支持从网络热更新、DLL/SO 动态加载、资源包里的脚本或“远程规则自动修复”。发现源站变了显示 `contract_drift`，等待下一次应用更新，而不是运行时自动重学。
- **注册时校验**：源 ID 格式、contract_major 是否被核心支持、manifest 与 trait 能力一致、allowed_transforms 均在内建 registry、路由/origins 合法、版本语义可比较。校验失败只禁用该源并记明确诊断，不能让整个应用崩溃；UI 对依赖它的书架项显示“源不可用/需更新”。
- **升级时缓存策略**：`adapter_version` 变化后，旧 `PageListCache` 条目视为 miss 并惰性清理；健康/熔断状态重置；`ImageCache` 不因适配器 patch 盲目全清，图片 key 由逻辑键+revision+transform fingerprint 决定。若升级改变逻辑键/revision，旧图片缓存自然不可达，由 LRU 回收。
- **不改历史身份**：升级不得悄悄重新解释旧 `MangaRef`/`ChapterRef` 或重映射阅读进度到另一个源。同源 ID 的别名映射可延续；无法解析的旧项保留为“源不可用”，由用户决定移除或手动处理。
- **源站协议漂移不是适配器版本**：上游改了字段最多通过 `contract_drift` 健康状态显示；不能在运行中把未知结构强行映射成成功。
- **FFI/DTO 版本**：原生 UI 拿到的 DTO 或事件外层带 `api_contract_major`；UI 只接受自己支持的版本，遇到不兼容应显示升级提示而非误解字段。缓存与 FFI schema 独立版本化，避免把缓存 schema 当 UI 契约。

### 11.2 源隔离要求

- **身份隔离**：所有领域引用、阅读进度、书架项、历史、缓存键、诊断都带 `source_id`。一个源不能返回另一个源的 ref；`MangaDetail` 跨源重定向即 `contract_drift`。相同标题/作者/封面的条目默认不合并，不做自动跨源去重。
- **存储隔离**：缓存文件放按 `source_id` 分区的私有目录（文件名哈希，不使用标题为路径）；SQLite 所有查询以 `source_id` 为必需参数。凭据与 cookie 不写进页面/图片缓存数据库。
- **认证隔离**：cookie jar、token、刷新状态按 `(source_id, auth_scope, origin)` 管理；不同源即使共用同一域名也不共享 cookie。凭据只存平台安全存储（Windows Credential Manager/DPAPI；Android Keystore），Rust 通过受控桥访问；不写 SQLite、日志、LLM/诊断导出或 UI 明文控件。
- **网络隔离**：适配器只能通过自己的 `SourceCall` 访问本源 manifest 白名单中的路由；不能调用另一个适配器、复用别源凭据、改全局 UA/代理或读取别源响应。重定向/跳域按 7.4 节不转发凭据。
- **故障隔离**：每源独立的在途队列、熔断器、重试预算与调度权重。一个源超时、解析崩、限流，不取消别源在飞任务，不把一个源的健康当成全部源的。跨源搜索应分别返回各源结果或各源错误，不因一个源失败让整页为空。
- **调度公平**：全应用图片节流是安全约束，但队列按源公平轮转，预读使用低优先级；任何单源不能饿死另一个源/用户当前阅读页。切源取消旧源低优先级任务，保留用户手动正在看的那一页（若仍有效）。
- **不可用时保留用户数据**：源被禁用、适配器被移除、健康失败都不删书架/历史/进度；UI 显示不可用，可重试或由用户手动移除。
- **日志脱敏**：日志/trace 的字段是 `source_id`、操作 ID、状态码、时延、attempt、错误码；URL 仅记录 origin+路径模板（不含 query），不记录响应正文、搜索词、Cookie、Authorization、图片 URL 的签名参数。
- **边界声明**：上述是架构性故障/数据隔离，不能替代对不可信代码的强沙箱；内置适配器按 v1 受信任代码审查。远程包见第 13 节。

## 12. 源健康检查

### 12.1 状态模型

健康是运行时状态，不是能力；按 `(source_id, operation, route_id)` 记录，再按源聚合显示。建议枚举：

```rust
pub enum HealthState {
    Unknown,          // 尚未观测
    Healthy,          // 最近成功，且无未恢复的失败
    Degraded,         // 临时失败/高错误率，仍在尝试恢复
    Cooling,          // 限流冷却或熔断 open（带 retry_at）
    AuthRequired,     // 该操作需要有效登录，当前会话缺失/过期
    AccessBlocked,    // 403/451/人机校验/区域限制等，非重试可解
    ContractDrift,    // 源站结构变化，需适配器更新
    Disabled,         // 被用户禁用或 manifest 已移除/不兼容
}
```

快照至少含：`source_id`、`operation`、`route_id`、`state`、`adapter_version`、`last_success_at`、`last_failure_at`、`last_error_code`、`consecutive_failures`、`retry_at`。UI 主要读 `last_error_code` 与 `retry_at`；状态枚举不包含任何上游文本。

### 12.2 被动观测（主来源）

- 每次**结束**的操作结果（在重试/退避处理后）记一条健康事件；缓存命中、用户取消不算网络成功或失败；`cancelled` 不计入失败。一次操作中的多次重试只产生一个终态事件，避免放大健康失败。
- 成功：更新 `last_success_at`→`Healthy`（若之前是 `ContractDrift`，需要一次成功新版本解析才恢复）；重置该 key 的连续网络失败。
- 瞬时网络/5xx 重试耗尽：`Degraded` 并累计连续失败；达到熔断阈值→`Cooling` 并设 `retry_at`。429/明确限流→`Cooling`；不自动当健康。
- `auth_required`→`AuthRequired`（UI 引导官方登录）；`entitlement_required` 是单章授权问题，不应把整源标成整体不可用，可在页面级提示，不计通用健康失败；`access_blocked`→`AccessBlocked`；`contract_drift`→`ContractDrift`（立即，不自动重试）；`tls_error`→`Degraded`/需诊断，但绝不“修复”证书。
- 非源责任：`invalid_request`、`unsupported`、`cancelled`、`internal`、`budget_exhausted` 不把源健康变差（应记诊断/指标）；`transform_*`/`image_invalid` 只影响对应操作/路由的健康，不能误报整个源所有操作都坏。
- 源级汇总：显示“某操作降级”而不是一律“源坏”。例如搜索成功但页图 `ContractDrift`，源列表可显示“部分不可用”。聚合规则采用能解释当前失败类别的分项；健康不替代错误码。
- 健康快照可短暂缓存但非权威：应用重启后可从未知开始重新被动学习；不能用过期健康拦截所有请求。`Disabled` 是用户/版本决策，与网络健康分开。

### 12.3 主动探测

- 默认**不做后台高频轮询**，避免把健康检查变成爬取或耗电。只有 manifest 明确提供 `health_probe`（允许匿名、低成本、无正文素材的公开只读端点及其验证规则）时才可主动探测；不能拿付费/登录页图片或搜索接口充数。
- 触发：用户在源管理页点“检测”或打开页面时发现某源超过健康缓存期（建议至少 30 分钟、带随机抖动）且应用在前台、网络可用；每次探测 1 个请求，走同一 `FetchBroker`、限流器、超时、熔断规则，不绕过。
- 探测成功只证明“该公开探针可用”，不伪证登录/页图；仍按操作分项。探测失败按真实错误归类；`ContractDrift` 则标记待适配器更新。探测不得绕过 `access_blocked`。
- 无 `health_probe` 的源只做被动健康；源管理页可显示“暂无主动探针”，而不是自动请求内容页。

### 12.4 健康状态的使用

- UI：源列表/详情显示 source badge 与小状态点；点开显示操作分项、最近成功、原因码、重试时间；“重试”只是再发一次符合规则的请求，不绕过冷却。
- 冷却/open 时，调度器直接返回 `circuit_open`/`rate_limited`，不排队死等；到 `retry_at` 由用户操作或单次半开探测恢复。
- 健康失败不删页列表/图片缓存、不删书架/进度、不自动换源。缓存只在允许的 stale 策略内降级显示，并明示可能过期。
- 运维/诊断导出只含聚合计数与脱敏字段；默认不上传。若以后做 opt-in 遥测，不能带阅读历史、搜索词或凭据。

## 13. 后续远程源包与脚本沙箱评估（v1 不实现）

### 13.1 v1 硬边界

v1 只发布随签名应用编译的内置适配器。没有源包下载、导入、远程规则、用户脚本或动态原生库；不为“以后也许用”而把 QuickJS/WASM 运行时预先打进安装包。任何源站协议变化通过适配器版本发版和 `contract_drift` 暴露，不能下发热补丁。即使将来做签名远程包，也永远不能携带 `.dll`/`.so`/JNI/FFI 原生扩展；平台原生代码只能随正式签名应用更新发布。

这是有意的产品边界：内置适配器可做代码评审、来源准入和回归测试；远程脚本会引入可执行第三方的供应链、隐私与法律风险，不能只加一个沙箱 API 就认为安全。只有 v1 契约、缓存、错误语义与内置适配器测试稳定后，才进入下列 v2 评估门。

### 13.2 远程源包的准入、签名与版本

若进入 v2，至少满足：

- **清单**：`SourcePackManifest` 含 pack/source 永久 ID、publisher、版号、`contract_major`、`min_app_version`、runtime ABI 版本、代码内容哈希、发布者签名、声明的 origins/routes、请求权限（仅网络域名/路径）、能力、来源与授权记录、内容分级/地区说明。清单与代码一起签名。
- **验签与发行**：应用只信任内置公钥/受管信任根；验证失败、未知 publisher、签名包被改、降级回滚、契约/运行时 ABI 不兼容均拒绝安装。远程源包不能自更新，更新由用户在应用内明确确认；扩大 origin/权限必须重新同意。安装用内容寻址的不可变版本目录，原子切换并保留上一版以便回滚。
- **人工准入不省**：签名只证明来源，不证明合法或安全。每包仍需来源授权/条款评审、威胁评审、行为与内容政策审核；不满足就拒绝上架。
- **撤下与禁用**：应用可通过随签名的状态/更新清单停用指定 pack（数据，不执行其代码）；用户的数据与进度不删除；提供报告/投诉渠道。
- **可先用声明式而非图灵完备**：若目标只需替换 URL/选择器，优先评估受限声明式（declarative）规则包（固定请求模板、受限选择器、白名单 transform）；无法表达时再考虑通用脚本。声明式也需同样的大小/请求/解析限制。

### 13.3 沙箱能力模型

远程源包不是“另一个内置适配器”。它运行在无环境权限的沙箱中，所有能力由宿主显式授予：

- **无直接网络**：脚本拿不到 socket/`reqwest`/DNS；只能调用宿主 `fetch(route_id, relative_path, query, allowed_headers)`。宿主 `FetchBroker` 仍做 origin/path 白名单、TLS、超时、限流、重试、熔断、cookie/token 注入与响应大小上限。脚本不能设置任意 URL、Host、Cookie、Authorization 或代理。
- **更强的防 SSRF**：仅允许清单中精确 origin/受控路径；默认 HTTPS；禁止 file/ftp/ws/gopher 等协议；禁止 localhost、回环、私有、链路本地、云元数据地址；每一跳重定向重新校验；解析 DNS 后连接需防止 DNS rebinding（把检查时的解析结果用于实际连接，或使用受控解析器）；不开放任意端口。内置 broker 也遵循这些网络边界。
- **无文件系统/进程/环境**：不能读写 SQLite/缓存目录/用户文件；不能启动子进程、FFI、JNI、动态库、环境变量、剪贴板、UI、通知或别的源。凭据仅由宿主在登录后保管；脚本永远拿不到 token/cookie，只能请求宿主代发；登出即失效。
- **无宿主状态**：不能直接读写缓存、健康或阅读进度；页列表/图片缓存仍由 `SourceRuntime` 管理。需要少量跨调用状态时，仅提供宿主管理的、按源分区且有上限的 KV（首选不需要）；每次调用不得依赖隐藏全局状态。
- **输出仍不可信**：宿主按同一领域 schema 校验脚本返回的 JSON（关键字段、页索引、URL origins、transform 白名单、文本清洗、大小上限）；脚本不能注册新 transform、返回 HTML 直通 UI、伪造错误码或自定义 UI。只允许内建 `id@version` transform，图片解码/校验仍在宿主。
- **同一五操作契约**：脚本实现 search/discover/detail/chapters/pages；能力、认证要求、错误分类、缓存与健康语义不变。v1 的 `SourceAdapter` 契约是它的概念模板。

### 13.4 资源限制（初值需压测）

- 每次调用：墙钟上限例如 500ms–2s；CPU/内存预算例如 16–32 MiB；递归/栈/输出大小上限；返回 JSON 的最大条目数与字节数；每个操作最多请求次数。超限立即中止并返回受限错误，不能把宿主拖死。
- 不能用单纯的 `tokio::time::timeout` 包住一个不可中断的循环就宣称超时安全：运行时必须支持 fuel/epoch 或 interrupt 回调，并有硬性内存限额；必要时在独立 worker/进程中运行。
- 所有网络请求仍受第 7、8 节的全局/源/origin/图片限流与熔断约束；脚本不能降低等待、提高并发或绕过 429。预读窗口由宿主控制。
- 每个源包单独的调度配额与熔断，不能占满共享队列；取消令牌传播到宿主调用。

### 13.5 QuickJS / WASM 方案评估

| 维度 | QuickJS 类 JS 解释器 | WASM 运行时（候选如 wasmi、Wasmtime 等，需平台 spike） |
|---|---|---|
| 隔离模型 | JS 堆/上下文隔离；引擎为 C，若包装层有内存安全漏洞可能越过沙箱；不能使用 Node/DOM API | 验证过的字节码 + 线性内存隔离；默认无环境权限，只能调用宿主显式导入的函数；不启用 WASI fs/net |
| 资源限制 | 需 interrupt handler + heap limit，且依赖嵌入层正确实现；超时硬杀较难 | 内存上限 + fuel/epoch 中断天然匹配；仍需防宿主导入接口滥用 |
| Windows/Android | C 库体积较小，但每平台交叉编译/绑定由 Rust 嵌入层负责，更新 C 引擎补丁要跟版本 | 可选纯 Rust 解释器，或需实测 Android 架构/体积/启动与 AOT/JIT 限制；必须先做双平台 spike |
| 作者体验 | JS 门槛低、适合处理 HTML/JSON；可用库需经过审计/裁剪 | 可用 Rust/C/Go 等编译到 WASM；工具链和 API 更受限；适合长期契约 |
| 风险与治理 | 引擎漏洞、绑定层漏洞、无限循环/内存；需要持续补丁、fuzz、崩溃隔离 | 运行时漏洞、宿主导入面；需要持续补丁与 fuzz；不能认为“WASM 绝对安全” |
| 结论 | 仅当平台 WASM 不可行时的备选；优先 curated 包，并叠加独立进程/worker 等隔离，不从 WebView 执行 | 若双平台 spike 通过，优先作为不可信第三方包的执行环境；运行时只选一个，不同时上两套 |

- 推荐路径：v1 无脚本；v2 先做 WASM（wasmi/Wasmtime 之类）在 Windows 与 Android 的构建、内存/中断、崩溃/取消、包体与启动的 spike；通过后再定。若不能通过，才评估 QuickJS 嵌入，且必须补上进程级隔离和独立审计。
- 无论哪种运行时：禁用任意文件、网络、环境、进程、动态库导入；不要启用 WASI 的文件/网络权限，否则会打破此边界。仅暴露最小 host ABI。宿主也不应提供可越权的 eval/动态 import 等 API；这不能替代引擎隔离。不要使用系统/WebView 的 JS 引擎来“图省事”。
- 必须对外部源包做威胁建模、模糊测试、逃逸/DoS 回归、依赖公告追踪与安全评审。沙箱只解决执行隔离，不解决来源合法性、版权与内容政策。

## 14. 合规边界、来源合法性与用户责任

### 14.1 来源准入

- 每个内置源和每个候选镜像都要通过来源/法律评审并留下可追溯记录：官方关系或书面授权、公开 API/条款依据、robots/自动化访问要求、地域限制、是否允许本地缓存、是否允许读取受保护内容、评审人和日期。manifest 的 `provenance` 是入口，不是“已授权”的法律证明。
- **公网可访问、能逆向或能免 Token 获取不等于获授权**。资料中 `api.manshe.top` 与官方主域不同且未给授权依据，因此不默认纳入；只能作为候选，通过评审后才能配置为公布路由，否则不启用。
- 只做用户明确触发的按需读取与同章有限预读，不爬全站、不批量下载归档、不做站群镜像、不将内容再托管/再分发。遵守源站条款、访问频率与 robots/API 规范；独立客户端不能以“用户自己点开的”为由无限制抓取。
- 使用诚实、可识别的 User-Agent（说明 MangaStack 与联系信息），不伪装成官方 App、浏览器或另一客户端以绕过访问控制。不隐藏自动化或绕过人机校验。
- 任何授权不确定、使用条款禁止的源/镜像不得进入发布清单；临时下架后保留用户库数据但标不可用。

### 14.2 明确禁止的实现（红线）

- 不绕过登录、会员/VIP、付费、付费章节、订阅、广告或每日任务：`4001` 只能提示 `entitlement_required`；不做自动解锁、重试解锁、伪造任务/激励完成、跳过广告验证或修改本地状态。
- 不绕过验证码、人机校验、设备指纹、完整性/反调试、区域限制、访问速率限制或封禁；不通过代理池、随机 UA、镜像轮换、重试风暴规避；`access_blocked` 不得“换条路试试”。
- 不复制、反编译、加载或打包第三方闭源二进制、DEX 或凭据：包括资料中的 `libmanxia_license.so`、`libmanxia_integrity.so`、`nativeDecryptChapterParams` JNI 和解密逻辑、广告任务/奖励查询接口、Root 解锁/完整性绕过。它们不进入 v1 代码、测试 fixture 或安装包。
- 不窃取、共享、硬编码其他用户 cookie/token/设备标识；不调用官方 App 的私有端点做伪装调用；不把来源页面上的登录/支付/奖励自动化。
- 不关闭 TLS 证书校验、不在明文 HTTP 上发凭据、不忽略 TLS 错误、不采集凭据明文日志。
- 不规避源站明确表示不允许的本地缓存或离线使用；`Cache-Control: no-store`、禁止缓存策略和受保护内容必须尊重。
- 不用“统一源解析”名义把所有来源合并成规避授权的单一超级源；不做全网站点目录/聚合搜索服务器。

### 14.3 用户责任与产品呈现

- MangaStack 是阅读器客户端，不托管、上传或分发漫画内容，也不提供绕过授权的内容；最终访问与使用由用户选择并承担遵守法域、版权与源站条款的责任。用户应只访问其有权阅读的内容，并仅使用自己的合法账号。
- UI 必须显示当前来源名称、来源主页/条款入口、是否需要登录及授权状态（例如“需在源站解锁”），不把源站内容伪装成应用自有。不得以“全网 VIP 免费看/去广告破解版”等文案宣传。
- 用户可在设置禁用源/清缓存/清历史；清理缓存不删除阅读进度。用户选择退出登录时清除该账号作用域的可访问缓存（除非源明确允许且仍有效的离线许可）。
- 权利人或用户投诉渠道应在产品可见；对确实无权的内容通过应用更新或签名源状态清单停用（不执行远端可执行代码），不删除用户本地书架/历史（仅标不可用）。
- 本设计不是法律意见；每个源、镜像、地域与内容类型的最终上线由法务/产品按适用法域逐项确认。未获批准的源不因技术可行而默认开启。

### 14.4 隐私与数据最小化

- 本地优先：搜索词、阅读历史、书架、进度的默认存储均为本地，不上传 MangaStack 服务；不建立账号云同步。若未来做跨设备同步，必须单独 opt-in、端到端考虑与隐私声明，不能拿现有契约默认开启。
- 凭据只进操作系统安全存储（Windows Credential Manager/DPAPI、Android Keystore），仅 `FetchBroker` 在受控的源/域名请求中使用；UI 不展示 token，日志/缓存/DB 不含认证凭据。退出登录/切换账号清会话。
- 日志与诊断：不记录搜索词、全文 URL 的 query、Cookie、Authorization、响应正文、图片 URL 签名参数；本地诊断可记录源 ID、操作、错误码、时延。遥测/崩溃上报默认关闭，开启前告知并脱敏。
- 页面缓存和图片缓存位于应用私有目录，按 `source_id` 和 `auth_scope` 隔离；登出/账号切换不可复用受保护缓存。最小化保留期限并允许用户清理。

### 14.5 许可证、算法与测试数据

- 只使用自己的代码实现。源资料中的接口、字段、算法观察只作为互通事实；不采纳“可直接照抄接口路径、Header、正则/反编译逻辑”的做法。需要逆向结论时走独立/清洁实现并做来源记档；绝不将第三方闭源代码、DEX、so 或提取的私密常量提交到仓库/安装包。
- 引用开源 crate（tokio、reqwest、serde、rusqlite 等）前审查许可证、传递依赖与公告追踪；保留 SBOM/许可清单。不要为了省事引入具有不明确/不兼容许可证的 ZIP/加密库。
- 测试不使用真实受版权保护的漫画页；使用合成字节、公开许可测试图或自建测试 fixture。测试 URL 不包含真实 token；文档不记录用户数据。
- **栗子 v7**：仅作为获得授权响应的传输编码还原，不改变授权状态、不绕过访问控制。若针对适用法域的法律评审认为其属于受保护的技术措施或条款禁止本地解码，则该 transform 停用并仅保留已获允许的内容；法务确认前不得发布。
- 不以“反编译只读研究”自动推导再分发权。需要分发客户端前对源代码来源、算法实现、素材与依赖许可证做最终签署。

## 15. 验收测试与待决事项

### 15.1 必须通过的验收矩阵

| 范围 | 验收点（建议用 fake transport + fake clock，不请求真实源） |
|---|---|
| 域模型/serde | 必填字段与不变量校验；未知可选字段不影响解析；枚举 `Unknown` 兜底；FFI DTO snake_case 与错误码稳定；UTC 时间；空值与空列表区分 |
| 适配器一致性 | 每个内置适配器跑同一 conformance suite：manifest 能力与实现相符；调用前能力门禁；不改跨源 ref；不返回半截；业务码映射（如 201/4001）；适配器 crate 无 `reqwest`/`rusqlite` 依赖；无全局可变状态 |
| FetchBroker | 重试矩阵（网络/5xx 重试，401/403/4001 等不重试）；总 deadline/尝试上限/退避/600ms 镜像间隔；Retry-After 与 429 冷却 5→15→30s；熔断 open/half-open 单探；跨域重定向剥离凭据、拒绝白名单外跳转；响应大小上限；broker 不因错误打印正文/敏感头 |
| 图片 transform | 第 9.2 节 Rust 向量及 seed/边界/截断/缺头/非 v7/尾段不变；ZIP CRC/加密/未知压缩/高压缩比/超大成员拒绝；未知 transform 失败关闭；最终魔数白名单；同字节输入在 Windows/Android 的 Rust 核心结果一致 |
| 两级缓存 | fresh 命中不联网；过期刷新与 stale 标记；revision 变后图片旧 key 不命中；`adapter_version`/schema 不符即 miss；`no-store` 不落盘；auth_scope 隔离与登出失效；坏 checksum 回退重取；并发 single-flight；500 MiB LRU 淘汰不删除进度；按书/全部清缓存不删进度 |
| 调度/预读 | 全局图片启动间隔 280ms、并发/单源/单 origin 上限；窗口 `[c, c+12]`、滚动取消、章末截止、不跨章；可见页 P0 优先；缓存命中不占令牌；整章模式仍受限；切换源/后台取消旧预读 |
| 健康/错误 | 每种错误归类与 UI 动作；取消不计失败、缓存命中不计成功；连续失败到熔断与恢复；被动观测为主，主动 probe 仅公开低成本且受限；健康失败不删用户数据 |
| FFI/原生 UI | Android 与 Windows 各跑通搜索→详情→目录→页图→图片缓存；操作可取消；UI 线程不阻塞；跨 FFI 不传借用/裸指针；切换账号/登出后受保护缓存不可访问；大图走文件/字节句柄不 base64 |
| 合规/回归 | 静态检查不存在奖励任务、Root、完整性绕过、native 解密 library、未授权来源白名单；测试 fixture 全部合成/公开许可；日志扫描无 token/搜索词泄漏；所有可发布源有准入记录 |

### 15.2 待决事项（进入实现前确认）

1. **原生 UI 与 FFI 形态**：当前优先候选为 Windows C++20 Win32 + Direct2D/DirectWrite、Android Kotlin + Jetpack Compose（以框架评估结论为准）；需最终确定 Windows C ABI/`cxx` 与 Android JNI/UniFFI 的组合，并做双端最小 FFI spike（含取消、panic 隔离与大图传输）后再锁 crate 细节。
2. **首批授权源清单与官方登录流程**：哪些源/镜像（包括 `api.manshe.top`）通过法律与条款评审；没有官方授权登录方案的源，v1 只提供公开能力，不绕过其登录/付费。
3. **数值参数校准**：3s 连接/25s 截止/5 次尝试、280ms、12 页、500 MiB、24h/7d TTL 均为输入资料与工程经验得出的初始值；用合成网络与真实遥测校准，并受源条款/限流上限约束。
4. **栗子 v7 与其它源加密的合法性**：v7 上线前法务确认；其它源（包括依赖 so 的章节解密）在缺少合法算法依据时不做。
5. **未来远程 pack 路线**：先做 WASM 双平台 spike，再决定 wasmi/Wasmtime 或是否退回 QuickJS+进程隔离；无论选什么，必须通过威胁建模、模糊测试和来源准入，v1 不预埋能力。
6. **受保护缓存与离线许可**：哪些源明确允许离线保存，是否需要额外 at-rest 加密与许可证过期；默认严格按 `cache_policy`，没有许可就不离线提供受保护内容。

---

**一页结论。** v1 用内置适配器、语言无关的五类只读契约与 Rust 共享核心；所有网络经同一 broker，所有图片经共享纯 Rust transform，页列表与图片分缓存，错误/健康/版本/隔离明确；合规红线先于技术可行性。v1 不引入远程代码，QuickJS/WASM 只作为后续经签名、受限能力与评审的候选执行环境。


