# ADR-0003：漫画/小说 50·50 平权、M 里程碑路线重设计与目标架构

- 状态：**已接受**（2026-12-25，用户明确授权「如果路线有问题可以再设计」）。
- 上位约束：[AGENTS.md](../../AGENTS.md) §1 产品理念。
- 修订与取代关系：
  - **继续有效**：[ADR-0001](0001-native-dual-platform.md) 的技术栈选择（Rust 共享内核 + Windows Win32/Direct2D/DirectWrite + Android Kotlin/Compose、无 WebView、薄 JNI / 同进程直链、原生 EDIT/RichEdit 输入、SQLite WAL 用户库与缓存库分离、性能门槛数值）。
  - **被本文取代**：ADR-0001 §7 的 M0–M4 里程碑清单、[`docs/roadmap.md`](../roadmap.md) 的 N1–N4 编号，以及把「第 N 轮修用户反馈」当作开发组织单位的推进方式（第 1–12 轮全部归入 M1 探索历史，映射见 §5）。
  - **不取消但重新排期**：ADR-0001 §5 的 **Gate 0** 与性能门槛。Gate 0 此前被跳过，本文把它设为 **M2 的硬性退出门**：未过 Gate 0 不得进入 M3。

## 1. 用户决策原话

> 「M几M几的推进，自行设计并推进相关工作，之前是有路线的，我们目前开发很乱，目前架构甚至都不是最终方案。我们的漫画和小说是各占权重50%的。」
>
> 「如果路线有问题可以再设计，我不赶进程，要达到完美」
>
> 「AGENTS.md该优化的优化，你自行进化」

这三句话定了四件事：**① 回到 M 里程碑，由 agent 自行设计并主动推进；② 漫画与小说各占 50% 权重；③ 当前原型架构不是最终方案，路线本身有问题就重设计；④ 不赶进程，以完美为验收标准。**

## 2. 路线诊断：为什么旧路线必须重设计，而不是照抄 ADR-0001

复盘仓库现状（2026-12-25 实测文件与代码），有七个结构性病灶：

1. **顺序倒置：先做 UI 外壳，后补地基。** 原 ADR-0001 的 M2 把「搜索→详情→目录→阅读→进度」在线闭环排在前面，本地 DB、本地导入落库、真实漫画阅读器没有成为前置硬门。结果走了捷径：UI 跑在 `remember` 内存假数据上。
2. **漫画被口头平权、实际无限顺延。** 旧 roadmap 写「图源轨独立阅读器（漫画）另立里程碑」，于是第 3–12 轮几乎全在打磨小说文本页：仿真换了四代引擎、背景色盘、菜单动效、Logo 多选；而漫画阅读器代码为 **0**、漫画导入为 **0**，`library_model::ReadingPosition` 只有 `char_offset`（漫画页根本存不了）。用户本次明确纠正：漫画与小说各占 50%。
3. **Gate 0 被跳过。** Win32 EDIT 中文/日文 IME 与 UIA、139 页长话 + 5 张长条图解码内存、Windows 115.6MB 内存基线拆解，这三项地基指标从未关闭，后续功能却已叠了十几轮。
4. **原型脚手架被当成正式产品代码库。** `PrototypeApp.kt` 已达 **170,490 B** 单文件，包名仍是 `ui.prototype`：书架、进度、书签、设置放在 `remember`（杀进程即丢）；切章依赖 `key(book.id, chapterIndex, jumpNonce)` 销毁重建整棵 Composable 树；重开书用 `chapterProgress` 百分比反推页码（`ceil(progress * pages) - 1`），**改字号后会偏句**；`pageMode == 0` 提前 return 后，函数下半截仍留着 Bezier/圆柱等不可达死分支。Windows `paint.rs` 同样靠硬编码 `PrototypeState`（3 本假书）。
5. **Rust 内核空心化，双端各写一套。** JNI 此前只有 `appId` / `coreVersion` / `importTxt` 三个动词；`importTxt` 只返回解析 JSON，不写库。`stackview-core` 没有 SQLite、没有书架/进度/书签存储、没有漫画导入；进度格式 Rust（charOffset）与 Android UI（float fraction）不一致。
6. **「第 N 轮」机制奖励表面修补。** 每轮追一个可见反馈（换标、换色、换卷页），缺乏「不过就不准往下走」的二元退出标准，导致旧方案靠顶部补记层层覆盖，文档与代码都越来越难判断哪个是真。
7. **占位与半成品混入交付。** 阅读器「笔记」是空壳 tab、设置 tab 是构建日志式列表、书源 tab 是研究报告卡、空书架存在 `books.first()` 崩溃隐患、Windows 停在第六轮。这与「要达到完美」直接冲突：宁可暂不放入口，也不摆空壳占位。

**结论**：不能简单把 ADR-0001 的旧 M2 文字复活。新路线必须 **先把目标架构与本地双内容闭环做到完美（M2），再接在线源生态（M3），最后压测发布（M4）**；Gate 0 并入 M2 硬门一并清账。

## 3. 目标架构（最终方案的方向）

明确声明：**当前 `ui.prototype` / `PrototypeApp.kt` / `paint::PrototypeState` 是 M1 探索脚手架，不是最终架构。** 它们验证了视觉与交互资产（Logo A、纸白与纸边、19+19、五预设、菜单节奏、五卡翻页、PTQ 仿真与跨章连续性），这些资产会迁移保留；脚手架代码本身在 M2 内按绞杀者模式替换并退役。

### 3.1 分层与数据流（单一事实源）

```text
┌─ Windows 原生壳 (Win32 / D2D / DWrite + 原生 EDIT/RichEdit + UIA) ─┐
│  feature 层：Library / ReaderText / ReaderComic / Sources / Settings │
│  状态层：Window State + Worker 线程消息回投 (PostMessage)，UI 线程零 IO │
└──────────────┬───────────────────────────────────────────────────┘
               │ 同进程直接调用 typed Rust API（不经 JSON）
┌──────────────▼───────────────────────────────────────────────────┐
│                    stackview-core（Rust 内核）                    │
│  command   版本化动词路由、参数校验、结构化错误、取消令牌(job_id)     │
│  domain    ContentKind(Text|Image)、Locator、Book/Chapter/Progress  │
│  storage   rusqlite(WAL)：library.db（用户库） / cache.db（缓存库）  │
│  local_import(TXT) / local_comic(CBZ/ZIP、图片目录)                │
│  sources / source-api  源方言解析、能力分级（禁 reqwest/rusqlite）   │
│  runtime   (M3 建) 唯一出网层 reqwest+rustls、限速/退避/熔断/缓存    │
└──────────────▲───────────────────────────────────────────────────┘
               │ 薄 JNI：版本化 JSON 信封 invoke(String)->String（仅小 DTO）
┌──────────────┴───────────────────────────────────────────────────┐
│                   Android 原生壳 (Kotlin / Compose)               │
│  core.bridge (NativeCore / CoreClient) + data (Repository 单源封装) │
│  feature 层：library / reader.text / reader.comic / sources / ...   │
│  状态层：ViewModel + StateFlow；Dispatchers.IO 调桥；UI 线程零 IO     │
└──────────────────────────────────────────────────────────────────┘
```

**铁律**：
- **UI 永远不拥有进度与书架事实。** 进度、书签、书架、阅读设置的真源在 `library.db`；`remember` 只保存菜单展开、按下态等纯 UI 瞬时状态。
- **UI 不解析上游源 JSON，适配器不碰网络与 DB。** 遵守 ADR-0001 §3.1：适配器只依赖 `source-api` 与领域类型，网络与写库只在 `runtime` / `storage`。
- **模块先内聚、按需拆 crate。** M2 在 `stackview-core` 内建 `domain` / `storage` / `local_comic` / `command` 模块（不预建空 crate）；当源执行器或图片管线规模上来时（M2.3–M3），再按依赖边界拆 workspace crates。
- **大图不跨桥拷贝。** Android 页图字节绝不走 JSON/Base64 或反复 ByteArray 过 JNI；Rust 返回页清单与文件路径，Kotlin 在后台线程用 `ImageDecoder` / `BitmapFactory(inSampleSize)` 按显示宽度采样解码进受控缓存。
- **取消与过期回写防护。** 所有耗时命令支持 `request_id` 与取消标志；Repository / Worker 校验「当前请求序号」后才更新 `StateFlow` / 重绘，旧请求结果不得覆盖新页面状态（离开章节即取消未完成任务）。

### 3.2 双内容统一领域模型（50/50）

- `ContentKind`：`Text`（小说/文字）与 `Image`（漫画/图像），序列化为 `text` / `image`，与源契约的双轨词汇一致。
- `Locator`（带 `unit` tag 的可判别联合，防止漫画/小说进度混写）：
  - `CharOffset { char_offset }`：小说以**字符偏移**为锚（不是页码，也不是百分比）。排版变化后用字符偏移重新找页，保证回到同一句。
  - `PageOffset { page_index, page_ratio }`：漫画以 `(页索引, 页内位置比例 0..1)` 为锚；页漫用整数页码，条漫滚动可用页内比例还原到同一格画面。
- `BookRecord` / `ChapterRecord` / `ProgressRecord` / `BookmarkRecord`：两者共用书架、历史、书签、导入元数据表结构，用 `kind` 列区分并加代码双重校验。
- 兼容与演进：旧 `library_model.rs` 保留不删（留作 M0 历史），M2 新代码一律使用 `domain.rs`。

### 3.3 三类存储分区：用户库 / 导入资产 / 可再生缓存（关键纠错）

旧构想把「解包页」也当缓存，清缓存会误伤本地漫画。本文明确**三个物理分区**：

| 分区 | 位置示例 | 内容 | 清缓存行为 | 生命周期 |
|---|---|---|---|---|
| **用户库 DB** | `<storage>/db/library.db`（WAL） | `books`、`chapters`、`reading_progress`、`bookmarks`、`settings` | **绝不动** | 用户数据，只有用户主动删书/清除数据才删 |
| **导入资产区** | `<storage>/imported/<book_id>/...` | CBZ/ZIP 解出的页图片实体、封面 | **不清除**（属于书本体） | 随书存在，删书时原子清理；原文件永不改动 |
| **可再生缓存区** | `<storage>/db/cache.db` + `<storage>/cache/` | 网络图片缓存、缩略图、页清单缓存、图片索引 | **随时可清，不丢进度/书架/本地书** | LRU（磁盘图片缓存目标上限 500 MiB） |

- 用户库用 `PRAGMA user_version` + 事务迁移，外键 `ON`，失败回滚。
- 导入事务性：TXT 解析 + 入库在**同一事务**完成，失败不留半本书；CBZ 先解到 `<storage>/imported/.tmp-<id>/` 临时目录，全部校验通过后原子改名发布并写库，任何失败/取消清理临时目录，不污染书架。

### 3.4 本地导入的安全与排序规则（漫画 50% 的地基）

- **TXT**：沿用 `local_import`（BOM / 严格 UTF-8 / chardetng 回退 / 章节正则 / 卷首保留），M2.0 增加「解析后直接事务写入用户库」入口；原 TXT 文件不移动、不修改、不删除。
- **CBZ / ZIP**：流式逐条读取 entry（`io::copy` 限长拷贝），不把整包读入内存。
  - **Zip Slip 防护**：使用 `enclosed_name()` 且自行再做一次分量检查（拒绝绝对路径、盘符前缀、`..` 分量、空文件名）。
  - **Zip Bomb / 资源上限**：条目数上限默认 20,000；单文件解压字节上限默认 256 MiB；整包解压总字节上限默认 4 GiB；单文件声明压缩比 > 200 且解压后 > 64 MiB 视为可疑炸弹拒绝。超限返回明确错误码，不留半成品。
  - **自然排序**：把文件名按「连续数字段 / 非数字段」切分比较——`1.jpg < 2.jpg < 10.jpg`，`第2话 < 第10话`；非数字段不区分大小写、平级时回退原文保证确定性。
  - **格式白名单**：`.jpg / .jpeg / .png / .webp / .bmp`；忽略 `__MACOSX/`、`.` 开头隐藏文件与非图片文件。目录内若有多个一级图片子目录且根目录无图片，按一级子目录分章（自然排序），否则全书一章（多章卷 CBZ 常见形态，规则明确可测）。
- **图片文件夹导入**：扫描所选目录内白名单图片，自然排序，**直接引用原文件只读路径**，不复制不移动；页路径失效时阅读器给「文件已被移动，请重新定位」就地恢复入口而非崩溃。

### 3.5 漫画渲染与内存硬规则（针对「完美」与长条图）

- **GPU 纹理尺寸上限**：Android GPU 单纹理常见上限 8192 或 16384 px；一张 1000×20000 的长条图若整图解码成 Bitmap，轻则无法上 GPU 纹理，重则直接 OOM。**条漫超长图必须使用 `BitmapRegionDecoder` 按可视区切片解码绘制**（或解码阶段按安全高度切片缓存），普通页图用 `inSampleSize` / `ImageDecoder` 按显示宽度采样。
- **解码内存预算**：阅读器解码后 Bitmap 驻留预算目标 **≤64 MiB**（ADR-0001 §3.3），用按字节计重的 `LruCache`；预读窗口默认前 4 页、平稳可扩到 8、绝对上限 12，离开页面/切章释放非窗口内大图引用。
- **跨章连续性（继承 M1 小说教训）**：漫画页漫翻页跨章与条漫跨章都不允许生硬闪跳。页漫跨章沿用翻页动画把下一章首页作为邻页预置；条漫跨章连续拼接（预读下一章页清单，章缝自绘分隔带但不中断滚动位置）——具体交互在 M2.1 自行设计并做原型中帧验证。
- **Windows 漫画**：WIC 解码 → `ID2D1Bitmap`，同样受内存 LRU 与缩放绘制预算约束，不一次性解码整章到内存。

### 3.6 桥接契约

- **Windows**：`stackview-core` 暴露 `CoreEngine` typed Rust API（内部 `Mutex` 保护连接，事务保证一致性），Windows worker 直接调用，不经 JSON。
- **Android JNI**：新增单一版本化信封入口：
  - 请求：`{"v":1,"verb":"core.init","args":{...},"request_id":"可选"}`
  - 成功：`{"ok":true,"v":1,"data":{...}}`；失败：`{"ok":false,"v":1,"error":{"code":"SNAKE_CASE","message":"人话中文"}}`
  - 现有 `appId` / `coreVersion` / `importTxt` 保留到 Kotlin 调用全部迁移完毕后再删。
  - 引擎生命周期：`core.init`（参数 `storage_dir`，来自 Android `context.filesDir`）幂等初始化进程内 Engine；后续所有动词自动使用同一存储根。M2.0 先落 `core.init` / `core.health` / `library.*` / `progress.*` / `import.*` / `cache.clear` 动词集。

### 3.7 Android 与 Windows 目标代码结构

Android（先在 `app` module 内严格分包与单向依赖，边界稳定后再评估拆 Gradle feature modules，避免过早增加构建配置负担）：

```text
app/src/main/kotlin/app/stackview/reader/
  MainActivity.kt                    薄宿主：系统栏、返回/按键、导航、core 预热
  core/bridge/                       NativeCore（纯 JNI 声明）+ CoreClient（信封/错误映射）
  core/model/                        DTO → UI 模型映射
  data/                              LibraryRepository / ProgressRepository / SettingsRepository（StateFlow 真源）
  feature/library/                   双内容书架（50/50 封面语言、筛选、继续读、导入）
  feature/reader/common/             共享阅读 chrome、菜单动效、进度 HUD、设置面板骨架
  feature/reader/text/               文本分页器（charOffset 锚）、翻页策略接口 + PTQ 适配 + 其余四模式
  feature/reader/comic/              漫画阅读器（页漫 + 条漫、缩放、采样与分块解码、缓存窗口）
  feature/sources/                   Text / Image 双轨源管理与能力报告（不再放研究报告长文）
  feature/settings/                  「我的」/ 全局设置 / 开源许可
```

PTQFlipper 的 5 个源文件继续留在 `ptq.mpga.ptqbookpageview.widget`（第三方原包名与 MIT 许可不动），由 `feature/reader/text` 的翻页适配器调用。旧独立 renderer（`PageCurlBezier.kt`、`PageCurlCylinder.kt`、`PageCurlWave.kt`）与字体/品牌历史文件按纪律留档在磁盘，不接 UI、不删除。

Windows（M2.2 起）：

```text
apps/windows/src/
  main.rs          Win32 消息循环、窗口生命周期、worker 完成消息分发
  worker.rs        后台线程调 stackview_core、取消令牌、PostMessage 回投
  library.rs       书架与导入界面（原生对话框 + 拖放）
  reader_text.rs   DirectWrite 正文排版、charOffset 锚点恢复
  reader_comic.rs  WIC 解码 + D2D 绘制、页漫/条漫、缩放、预读窗口
  controls.rs      Win32 EDIT/RichEdit 原生输入封装 + UIA 基础
  paint.rs         只保留纯绘制 helper 与品牌标；PrototypeState 在迁移后移除
```

## 4. 重设计的 M 路线图（现行唯一路线）

### 4.0 里程碑总表（M0–M4）

| 里程碑 | 状态 | 主题 | 小说 50% | 漫画 50% | 硬性出口（全部有证据才过） |
|---|---|---|---|---|---|
| **M0** | ✅ 已完成（归档） | 技术骨架 | Win32/Compose 壳、Rust APP_ID | 同左 + v7 transform 单测 | 双端可编译运行、JNI 探针通 |
| **M1** | ✅ 探索使命收口（代码定性为原型） | 视觉与交互语言探索 | 纸白/19+19/五预设/书边、内联菜单、五卡翻页、PTQ 全量仿真与跨章动画、文楷与排版 | 双内容定位确立、M1 封面语言与双轨源模型（静态） | 设计资产与规范落盘；**Gate 0 欠账显式转入 M2，不勾销** |
| **M2** | 🚧 **当前阶段** | 目标架构落地与本地双内容闭环 | 小说从内存原型迁到 Rust DB + charOffset 精确保存恢复；Android 与 Windows 正式文本阅读器 | 真实漫画导入、Android 与 Windows 原生漫画阅读器（页漫+条漫）从 0 到完美本地可用 | M2.0–M2.3 全过；Gate 0 全清；双端双内容杀进程原位恢复；清缓存不丢进度/本地书 |
| **M3** | ⏳ 未开始 | 双轨在线源闭环与生态扩展 | Text 声明式源执行、流式搜索→详情→目录→正文→持久进度、EPUB/DOCX | Image 图源轨独立管理与搜索、页清单/图片缓存/防盗链合规配置、漫画型 EPUB；两轨绝不串流 | 各轨 ≥1 条公开/授权源实测 `live_tested` 全链通；部分失败/超时/限流不丢进度；JS 沙箱未过安全门不开 |
| **M4** | ⏳ 未开始 | 极致打磨、压测与正式发布 | 10 万字单章/万章目录/200% 缩放/读屏全路径 | 长条巨图/千页大章/内存峰值/快速翻页压测 | ADR-0001 §5 性能预算 Release 实测全达标；许可/商标/签名/安装包完备 |

### 4.1 M2 子里程碑（每个子项都有二元退出门）

#### M2.0 · 内核契约、持久化与本地漫画导入底座（✅ 已完成，2026-12-25 实测过 Gate）
- **小说 50% / 漫画 50% 共同地基 + 各自导入域**：
  - ADR-0003 与本路线落盘；`AGENTS.md` 自我进化（M 制、50/50、完美标准、原子写文件纪律）。
  - `domain.rs`：`ContentKind`、`Locator`（`CharOffset` / `PageOffset`）、`BookRecord`、`ChapterRecord`、`ProgressRecord`、`BookmarkRecord` 及校验。
  - `storage.rs`：`rusqlite` bundled + WAL + 外键 + `user_version` 迁移；`library.db` 与 `cache.db` 双连接分离；CRUD + 事务导入 + `clear_cache` 只清缓存。
  - `local_comic.rs`：CBZ/ZIP 流式安全解压（Zip Slip/Zip Bomb 防线）、自然排序、临时目录原子发布；图片文件夹只读引用导入；封面与页清单。
  - `command.rs` + `CoreEngine`：typed Rust API（供 Windows）+ `v:1` JSON 信封动词路由（供 JNI）；JNI 增 `NativeCore.invoke(String)`；`MainActivity` 在 IO 协程预热 `core.init`（不阻塞主线程）。
- 实测结果：三项退出门全部通过（45 项 Rust 测试全绿、双 ABI `.so` 重编进 APK、MuMu 新 JNI 双轨进度往返正确且独立 sqlite3 校验通过），完整证据记录见 [roadmap.md](../roadmap.md) M2.0 节。
- **M2.0 退出门（二元，已全过）**：
  1. `cargo test -p stackview-core` 全绿（原 26 项不回归 + 新增 domain/storage/comic 测试，含「关闭 DB 重开进度还在」「清缓存不动用户库与导入页文件」「Zip Slip 与超限拒绝」「自然排序边界」「Text 书拒绝写 PageOffset」）。
  2. `arm64-v8a` 与 `x86_64` 的 `libstackview_core.so` 重新交叉编译并装入 APK。
  3. MuMu 实测：新 JNI `invoke` 真机跑通 `core.init` / 写入测试书与两种 Locator 进度 / 读回一致，设备私有目录实际生成 `library.db` 与 `cache.db`，无崩溃。

#### M2.1 · Android 目标架构分包 + 双阅读器接真内核（小说 50% / 漫画 50%）——✅ 已完成（2026-12-25 实测过 Gate）

> 状态：三项退出标准全部在正式主入口（`MainActivity → StackViewApp`）实测通过，证据见 [roadmap.md](../roadmap.md) M2.1 节。`MainActivity` 与 `feature.*` 已提前做到对 `ui.prototype` 零 import（M2.3 的脚手架主路径解耦已提前达成；`PrototypeApp.kt` 文件退役移出主源码路径与「书架 / 源 / 我的」全局三 tab 仍在 M2.3）。当前小说样式为全局持久化，按书覆盖留 M2.3。
- **小说 50%**：书架/进度/书签/设置切到 Repository + `NativeCore.invoke` + `StateFlow`（`Dispatchers.IO`）；把 `PtqMode0Reader`（含章界虚拟页表）、`PageContent`、菜单/色盘/五卡翻页/羊皮纸/书边迁入 `feature.reader.*`；进度从「百分比反推页码」改为真 `char_offset` 锚点恢复；清理 mode0 不可达死分支（旧独立 renderer 文件按纪律留档不删）。
- **漫画 50%**：新建 `feature/reader/comic` 真实阅读器——页漫模式（翻页动画 + 章界邻页预置连续过渡）与条漫模式（连续纵向滚动 + 章缝连续拼接 + `BitmapRegionDecoder` 分块防纹理超限）；双指缩放（页漫）或适合宽度；章末/章首连续、中心菜单、页进度 `PageOffset` 恢复；内存 LRU ≤64 MiB。
- **共同壳层**：`feature/library` 书架由 DB 驱动、空书架无 `first()` 崩溃、支持 TXT 与 CBZ/图片目录 SAF 导入（后台执行不卡 UI）、双内容类型筛选（自行设计原创样式）、继续读直达对应阅读器对应锚点。
- **M2.1 退出门（二元）**：
  1. Android 杀进程重开：小说回到同一 `char_offset`（改字号后仍在同一句）；漫画回到同一 `(chapter, page_index, ratio)`。
  2. 小说 PTQ 章内与跨章动画中帧回归通过；漫画页漫跨章与条漫滚动章界无生硬跳变。
  3. 1MB+ TXT 与 ≥200 页 CBZ 在 IO 线程导入不冻结主线程；长条图（高 ≥12000px）实测不触发纹理异常/OOM，给出 PSS 峰值记录。

#### M2.2 · Windows 原生双阅读器与 Gate 0 清账（小说 50% / 漫画 50%）
- **小说 50%**：Windows 同进程直链 `CoreEngine`；本地 TXT 导入（原生文件对话框 + 拖放）；DirectWrite 阅读器（文楷内嵌、1.8 行距/0.4em 段距/2 字缩进基线）按 `char_offset` 恢复；阅读进度写 `library.db`。
- **漫画 50%**：Windows 原生漫画阅读器（WIC → D2D `ID2D1Bitmap`），页漫（键盘方向键/PageUpDown/空格/滚轮/Ctrl+0 适合宽度）与条漫（连续纵向滚动）；页进度写同一 schema。
- **Gate 0 清账（ADR-0001 §5 原欠账）**：
  - 原生 Win32 EDIT/RichEdit 输入框 + 中文/日文 IME 候选窗与光标/退格 + 纯键盘路径 + UIA 属性（Narrator 或 NVDA 实测记录）。
  - 139 页长话 + 5 张长条图解码/滚动/内存压测数据落盘。
  - Windows 115.6MB 内存基线拆解（空窗 / D2D / DirectWrite / 字体 / 缓存逐项开关测量），压至 ≤80MB Working Set 或凭完整数据与用户重新确认预算。
- **M2.2 退出门（二元）**：Windows 小说与漫画都能杀进程回到原位；Gate 0 三项有实测报告且通过；Windows Release 构建通过。

#### M2.3 · 壳层 P0 成型与原型脚手架彻底退役（各 50%）
- **小说/漫画双轨体验补完**：书内导航（小说目录+书签，不放空「笔记」tab——不做假功能；漫画章节目录 + 页缩略图网格 + 页书签，自行设计漫画目录构形）；阅读设置持久化（全局默认 + 按书覆盖）；漫画专属菜单（页漫/条漫切换、背景底、亮度、间距）与小说设置各自成立又同源风格。
- **应用壳 P0**：底栏三入口改为 `书架 / 源 / 我的`（「源」为 Text/Image 双轨分段管理页与能力报告，联网执行明确标 M3；「我的」替换构建日志）；书架封面信息层级、空态原创设计（A 破格语言）与可撤销移除；空书架/无结果/导入失败/离线态全部有正式文案与出口。
- **脚手架退役**：`MainActivity` 与导航根不再引用 `ui.prototype.PrototypeApp`；`PrototypeApp.kt` 的有效资产全部迁入 `feature.*` 后退出主源码路径（无重复实现，历史渲染器/许可留档文件保留）。
- **M2 总出口（Gate M2，不过不进 M3）**：Android 小说、Android 漫画、Windows 小说、Windows 漫画 **四个组合**全部本地闭环通过验收；无任何已知必现崩溃；代码主路径零 `remember` 内存进度真源、零 `ui.prototype` 依赖。

### 4.2 M3 · 双轨在线源闭环与生态（各 50%）
- **M3.0 共享 `runtime` 与 `source-api` 边界**：`reqwest + rustls` 唯一出网层（超时/重试预算/全局最小请求间隔 280ms/429 与 5xx 指数退避带抖动/熔断/缓存策略区分/按 `job_id` 取消）；Cookie 与 Referer 按源隔离；日志脱敏；适配器禁止依赖 `reqwest`/`rusqlite` 由依赖边界检查强制。
- **M3.1 声明式规则执行与双轨在线闭环**：URL 模板 → CSS/XPath/JSONPath → 正则后处理与统一错误分类；Text 先跑 4 条声明式候选、Image 从 413 条声明式候选中经授权挑选少量公开候选做 `live_tested`；源管理支持 JSON 导入与方言硬校验（异次元图源导入 Text 轨拒绝并引导去 Image 轨）；Text 搜索只查启用 Text 源、Image 搜索只查启用 Image 源，绝不同名混并。阅读器内直接读在线正文/页清单并持久化进度。
- **M3.2 在线缓存、预读与离线下载**：预读窗口 4/8/12 可取消；图片磁盘 LRU 500 MiB；原子写入与校验；用户主动缓存章节/批量离线任务（暂停/继续/取消/单章重试，绝不默认全本自动下载）。
- **M3.3 JS 沙箱（安全门控制的可选项）与格式扩展**：不破「无 WebView」红线。如支持 `@js:` / `java.*`，只能用嵌入式非 WebView 沙箱引擎（选型另立安全 ADR：超时、内存配额、纯白名单网络桥、禁止文件/反射/进程访问）；**安全门不过，含脚本源永久停留在「能力报告：不支持脚本」状态，不伪装可读**。EPUB/DOCX 本地只读导入（文字型进 Text，固定版漫画型 EPUB 进 Image；DRM 明确失败提示）。
- **M3 出口**：Text 与 Image 各至少一条公开/授权源完成 搜索→详情→目录→正文/页清单→阅读→杀进程恢复进度 的真实在线闭环；模拟断网/超时/部分源失败/429 限流时书架与进度无损。

### 4.3 M4 · 极致打磨、压测与发布
- **性能**：全部按 Release（R8 / strip / LTO）实测：对照 ADR-0001 §5 表（冷启动 p50、空闲与峰值内存、包体、滚动帧率、1 万条本地搜索 p95 ≤20ms），漫画与小说分别给压测报告。
- **极限与无障碍**：10 万字单章、万章目录、巨型长条合集、200% 字体缩放、高对比度、TalkBack / Narrator / NVDA、减少动态效果 0ms。
- **视觉与细节终审**：对照 AGENTS §1 逐屏检查——无模板味、无占位文案、无构建日志感、无边界割裂；动效与手感双端各自成立又统一。
- **发布与法务**：Android AAB/APK（arm64-v8a 主）签名、Windows 安装器与干净卸载；随包附霞鹜文楷 OFL 全文与 PTQFlipper MIT 声明（应用内开源许可页）；正式商标近似检索（尤其 `StackView` 通用词风险）与版权/隐私政策。

## 5. 与旧编号/轮次的映射（历史不丢、链接不断）

| 旧标识 | 去向 |
|---|---|
| ADR-0001 **M0** 技术验证骨架 | **M0**（已完成） |
| ADR-0001 **M1** 体验与品牌设计 + 第 2–12 轮 UI/品牌/翻页探索 | **M1**（探索收口归档；视觉交互资产保留迁移；代码定性为脚手架；Gate 0 欠账转 M2.2） |
| ADR-0001 旧 **M2**「内核与首个完整闭环」+ 旧 roadmap **N1**（本地小说闭环） | 拆分并入新 **M2**（顺序反转：本地双轨闭环先于联网闭环；小说-only 升级为 50/50 双内容） |
| 旧 roadmap **N2**（声明式书源在线闭环）、旧 ADR-0001 **M3** 中的源与搜索部分 | **M3.0–M3.2**（升级为 Text 与 Image 双轨并行 50/50） |
| 旧 roadmap **N3**（JS 沙箱、EPUB/DOCX、生态扩展） | **M3.3**（加安全硬门） |
| ADR-0001 **M4** + 旧 roadmap **N4**（压测、无障碍、发布） | **M4**（加入 50/50 细节终审） |
| 第 1–12 轮所有 Git 提交、文档轮次补记与截图 | 原样保留为历史证据，不删不改写历史 commit |
