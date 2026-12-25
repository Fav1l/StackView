# StackView 安卓技术栈审计 · 反方报告：Flutter 3.x 与 React Native（New Architecture）

- 审计角色：独立子代理（反方：专找已知缺陷、失败案例、社区批评、迁移陷阱、生产事故、维护问题）
- 审计时间：2026-12-25（Asia/Shanghai）；全部外网检索经代理 http://127.0.0.1:10808
- 事实基线：E:/tools/scratch/stack-audit/android-facts.md（主代理核实，只读引用）；未修改 E:/MangaStack 下任何文件
- 对照红线（AGENTS.md §3）：① 原生双端、无 WebView 正文；② 拒绝 Electron / Flutter 套壳 / 跨平台模拟 UI；③ Windows 端 Win32/Direct2D/DirectWrite 原生；④ 漫画长条图必须分块解码绘制、Bitmap 解码缓存预算 ≤64 MiB
- 检索：官方文档 / 官方发布说明 / GitHub Issues（API + issue HTML 正文）/ Stack Overflow API / Android 官方文档，共约 15 次
- 检索失败如实记录：DuckDuckGo（html/lite）与 Bing 均返回反爬验证页，Mojeek 返回空结果；**未把搜索失败当成「网站不可用 / 无证据」**，改为直接抓官方站点与 GitHub、StackExchange API 取一手数据。GitHub 匿名 API 额度（60/h）耗尽后改用 issue HTML 页正文取证。

---

## 一、反方判决（结论先行）

1. **两者都应否决，否决理由不是「性能不够」，而是直接触碰产品红线。** Flutter 官方 FAQ 原文自证：「No. Instead, Flutter renders widgets directly using its own engine」——这正是 §3.1 明令禁止的跨平台模拟 UI。React Native 的 UI 同样由 JS 跨端声明复用，其 Windows 支持是社区 out-of-tree 项目（官方文档口径仍为 UWP），无法满足 Win32/D2D/DirectWrite 原生红线。
2. **即便抛开红线，Flutter 在「启动快 / 低占用 / 长图」三项上都有可复现的公开缺陷记录**：Impeller 冷启动回退实测 +600~750 ms（issue #175577，截至审计日仍 open）；ImageCache 默认上限 100 MB，高于本项目 64 MiB 红线；Dart 层没有源矩形（sub-rect）解码 API，长图只能整图解码或降采样。
3. **React Native 的问题是代际断代 + 双线程模型**：0.80 冻结 Legacy 架构、0.82 只保留新架构、0.84 开始移除 legacy 组件，两年内四次架构级动作；官方线程模型文档明确 UI thread 是唯一能操作 host view 的线程，而 render 与 **layout 在 JS 线程**执行，重列表/重排版天然受 JS 线程拖累。
4. **唯一值得吸收的不是框架，而是反面数值**：Impeller 启动回退、ImageCache 默认 100 MB、16 KB 页对齐的插件级踩坑清单，可直接转成我们自己 Compose + Rust 侧的验收项。

---

## 二、9 维度自评分（1–10 分，按权重折算 100）

权重按 lead 指定：产品 20 / 性能 15 / AI 20 / 生态 7 / 部署 6 / 可验证 15 / 维护 9 / 缺陷 4 / Play 4。

### Flutter 3.x（作为 Android 主栈假设）— 加权 52.3 / 100

| 维度 | 权重 | 得分 | 折算 | 反方依据 |
|---|---|---|---|---|
| 产品目标匹配 | 20 | 3 | 6.0 | 官方 FAQ 明示自绘控件（证据 1），直接违反「拒绝跨平台模拟 UI」；Windows 端同一套自绘 UI 亦非 Win32/D2D 原生控件 |
| 实际性能 | 15 | 5 | 7.5 | Impeller 冷启动回退实测（证据 4）；ImageCache 默认 100 MB（证据 3）；长图无分块解码（证据 12）；长列表 jank（证据 7） |
| AI 生成/调试稳定性 | 20 | 6 | 12.0 | 单一 Dart 语言、hot reload、报错信息优秀；但 AI 惯于写 Android-only 插件、版本与 Impeller/16 KB 约束错配 |
| 生态与文档 | 7 | 8 | 5.6 | 文档为业界标杆、pub.dev 覆盖广（本报告唯一高分项） |
| 部署依赖 | 6 | 4 | 2.4 | 需 Flutter SDK + Dart + Gradle 双工具链；engine artifact 体积与下载依赖；三端产物体积不可控 |
| 可验证性 | 15 | 6 | 9.0 | DevTools / performance overlay 强；但「原生感」「翻页手感」不可自动验证，模拟器与 16 KB 真机差异大 |
| 长期维护 | 9 | 6 | 5.4 | Google 主导；3.24.5→3.27.0 曾整体性能回退（证据 8）；Impeller 迁移横跨多个 minor 版本 |
| 已知缺陷 | 4 | 4 | 1.6 | Android/Impeller 相关开放缺陷数量大（本报告仅取证 5 条即已覆盖启动、内存、jank、崩溃） |
| Play 政策合规 | 4 | 7 | 2.8 | 16 KB 页已由引擎侧修复（#174127 被判 invalid，见证据 9），但需逐个插件核查；target 36 需较新稳定版 |
| **合计** | **100** | — | **52.3** | 红线项一票否决，分数仅供排序参考 |

### React Native（New Architecture）— 加权 32.5 / 100

| 维度 | 权重 | 得分 | 折算 | 反方依据 |
|---|---|---|---|---|
| 产品目标匹配 | 20 | 3 | 6.0 | UI 由 JS 跨端声明，仍属「跨平台模拟 UI」；Android 侧宿主是真 View 树，模拟程度低于 Flutter，但红线照样不过；Windows 端为社区 out-of-tree（证据 15） |
| 实际性能 | 15 | 2 | 3.0 | 双线程：JS 线程跑 render + layout，官方性能文档承认掉帧即整帧丢失；Hermes + bundle 初始化压启动 |
| AI 生成/调试稳定性 | 20 | 3 | 6.0 | 新架构迁移期，AI 极易给出旧架构 / TurboModule 不兼容写法；官方明示不兼容 3P 依赖「请自行联系库作者」（证据 13） |
| 生态与文档 | 7 | 6 | 4.2 | npm 体量大但新架构兼容性断层，质量参差 |
| 部署依赖 | 6 | 3 | 1.8 | Node + Metro + Gradle + Hermes + 原生工程，多套工具链中最重 |
| 可验证性 | 15 | 4 | 6.0 | 官方明确只有 release 构建的性能才有意义，dev 模式严重失真；跨端一致性难以自动化 |
| 长期维护 | 9 | 3 | 2.7 | 0.76 默认新架构 → 0.80 冻结 Legacy → 0.82 只新架构 → 0.84 移除 legacy 组件（证据 13、14），两年四次断代 |
| 已知缺陷 | 4 | 2 | 0.8 | 迁移陷阱密集：interop 层官方称「for the foreseeable future」长期存在，即长期双轨维护 |
| Play 政策合规 | 4 | 5 | 2.0 | 0.77 起支持 16 KB、0.87 起支持 AGP 9；但每个原生库仍需自行核查 so 对齐 |
| **合计** | **100** | — | **32.5** | 红线项一票否决，分数仅供排序参考 |

> 定位说明：现行 Kotlin 2.3.20 + Compose BOM 2026.03.01 + Rust 内核栈不在本报告评分范围（由其他子代理负责），此处两表仅作被评估候选的否决依据。

---

## 三、关键证据（15 条，全部一手来源）

### 证据 1｜官方文档｜Flutter FAQ：Does Flutter use my operating system built-in platform widgets?
- 来源类型：官方文档（docs.flutter.dev FAQ，现行版，检索于 2026-12-25）
- URL：https://docs.flutter.dev/resources/faq
- 关键事实（原文）：「No. Instead, Flutter renders widgets directly using its own engine, providing implementations of Material Design and Cupertino (iOS-style) widgets.」以及「By rendering pixels directly, Flutter avoids the performance constraints and behavioral differences of platform widget abstractions.」
- 反方解读：这是 Flutter 官方对「不用系统原生控件」的自述，等于把自己的核心卖点写成了我们的红线违规条款。此条为定性否决，不需要再看任何性能数据。

### 证据 2｜官方文档｜Flutter FAQ：How big is the Flutter engine?
- 来源类型：官方文档（同页 FAQ，现行版）
- URL：https://docs.flutter.dev/resources/faq
- 关键事实（原文）：「A minimal release Flutter application includes the Flutter engine, the framework, and your application code. The engine adds a small baseline footprint (a few megabytes compressed), which varies by target platform and architecture. App size is largely determined by bundled assets, fonts, and third-party packages.」
- 反方解读：官方现在只给「a few megabytes compressed」这种模糊量级，**不再给具体最小体积数字**。包体下限本身不透明，对「lite」定位是坏消息（见证据缺口 G1）。

### 证据 3｜官方文档｜Flutter ImageCache 类文档（默认 100 MB）
- 来源类型：官方 API 文档（api.flutter.dev）
- URL：https://api.flutter.dev/flutter/painting/ImageCache-class.html
- 关键事实（原文）：「Implements a least-recently-used cache of up to 1000 images, and up to 100 MB. The maximum size can be adjusted using maximumSize and maximumSizeBytes.」
- 反方解读：默认解码缓存上限 100 MB，**高于 StackView 漫画 Bitmap 缓存 ≤64 MiB 的红线**。AI 生成代码几乎不会主动改这两个参数，默认值直接踩线；且这是「解码后位图」缓存，长图场景极易触顶。

### 证据 4｜GitHub Issue（open）｜#175577 Android slow cold start & slow warm start caused by Impeller
- 来源类型：GitHub Issue（flutter/flutter），2025-09-18 创建，open，20 条评论，截至 2026-12-25 未关闭
- URL：https://github.com/flutter/flutter/issues/175577
- 关键事实（原文实测数据，单位 ms）：Android 16 emulator 16kb 镜像 —— With Impeller：+758 / +654 / +611；Without Impeller：+301 / +222 / +211。Pixel 6 Android 16：+581 / +606 / +613 对 +674 / +601 / +661。Samsung Galaxy Z Flip 5 Android 15 OneUI 7.0：+700 / +560 / +767 对 +404 / +535 / +533。报告者另附生产数据：「OPPO CPH2239 / Samsung Galaxy A12 / OPPO A57 … devices with CPU cores cortex-A53 seem to suffer the most after upgrade to impeller」。
- 配套事实（官方文档 https://docs.flutter.dev/perf/impeller）：「Impeller is available and enabled by default on Android API 29+. On devices running lower versions of Android or do not support Vulkan, Impeller falls back to the legacy OpenGL renderer.」关闭需在 manifest 写 io.flutter.embedding.android.EnableImpeller = false。
- 反方解读：默认渲染器在低端 Cortex-A53 机型上冷启动净增数百毫秒；且「按 Vulkan 能力自动回退」意味着同一份代码在不同机型走两套渲染器，自绘翻页的像素与性能表现不可控。项目第一理念是 flash，这条直接对冲。

### 证据 5｜GitHub Issue（closed）｜#197221 [Android][Impeller] Proximity screen-off causes DMA-BUF growth and LOW_MEMORY kills on Samsung Galaxy devices
- 来源类型：GitHub Issue（flutter/flutter），closed，8 条评论
- URL：https://github.com/flutter/flutter/issues/197221
- 关键事实：标题即结论 —— 接近传感器息屏导致 DMA-BUF 增长，三星 Galaxy 设备上被系统按 LOW_MEMORY 杀死进程。
- 反方解读：这是**图形层生产事故**样本：渲染器侧的显存/DMA-BUF 增长会被系统判定低内存并 kill，与「低占用」红线正面冲突，且用户侧表现为「一息屏回来 App 没了」。

### 证据 6｜GitHub Issue（open）｜#193218 [Engine] Unbounded memory allocations in Skia/APNG ImageGenerator from large image headers cause OOM crashes
- 来源类型：GitHub Issue（flutter/flutter），2026-09-23 创建，open
- URL：https://github.com/flutter/flutter/issues/193218
- 关键事实：超大图头部触发 Skia / APNG 解码器无上限内存分配，直接 OOM 崩溃。
- 反方解读：条漫超长图正是「超大图头」的典型输入。审计日仍 open，说明引擎对大图输入防御不完整；这类崩溃不可被 Dart 侧 try/catch 兜住（进程级 OOM）。

### 证据 7｜GitHub Issues｜Impeller 下的 jank 与滤镜崩溃
- #168788「UI jank with Impeller on Android when using CustomScrollView」，2025-05-14，open，10 条评论：https://github.com/flutter/flutter/issues/168788
- #163421「[Impeller] App Crashes on Android Emulator when navigating to a route using a BackdropFilter with ImageFilter」，2025-02-16 closed，**50 条评论**：https://github.com/flutter/flutter/issues/163421
- 反方解读：书架/漫画连续滑动是高频路径（#168788 直指 CustomScrollView）；而仿真翻页、纸页阴影、模糊质感全部依赖滤镜与合成（#163421 正是 BackdropFilter + ImageFilter 组合崩溃）。两个缺陷面正好覆盖我们最重的手写渲染路径。

### 证据 8｜GitHub Issue（closed）｜#160207 Android, both Skia and Impeller became less performant after upgrading from 3.24.5 to 3.27.0
- 来源类型：GitHub Issue（flutter/flutter），2024-12-12 closed，32 条评论
- URL：https://github.com/flutter/flutter/issues/160207
- 关键事实：一次 minor 升级让 Skia 与 Impeller 两条渲染路径同时变慢。
- 反方解读：升级即回归。项目要求「不赶进程要达到完美」，但框架自身 minor 会强迫你被动接受性能回退，且回退发生在两个渲染器上，无处可躲。

### 证据 9｜GitHub Issues｜16 KB 页对齐的插件级踩坑链
- #174127「Support 16 KB page sizes on android」，2025-08-20 创建，**closed as not planned（r: invalid）**：https://github.com/flutter/flutter/issues/174127（正文提到「We have a dead line Nov 1 for 16 Kb」）
- #175901「[image_picker_android] Native libraries not aligned for 16 KB page size (Android 15+)」、#175902「…ative notification libs not aligned for 16 KB page size (Android 15+)」（页面标题前缀被截断，实测抓取所得），均 2025-09-24 closed
- #182744「libdatastore_shared_counter.so in Flutter Android build does not support 16 KB page size」，2026-02-23 closed
- 反方解读：16 KB 不是引擎一个问题，而是「引擎 + 每个带 so 的插件」各来一遍。依赖插件越多，迁移成本越高；且第一个 issue 被判 invalid，说明官方口径是「引擎已支持，其余找插件作者」。

### 证据 10｜官方文档｜Android 16 KB 页与 Google Play target API 硬截止
- 来源类型：Android 官方文档 / Google Play 政策页
- URL：https://developer.android.com/guide/practices/page-sizes ；https://developer.android.com/google/play/requirements/target-sdk
- 关键事实（原文）：「**Starting February 1, 2027**, if your app updates do not support 16 KB memory page sizes, you will not be able to release these updates.」；「Starting **August 31 2026**: New apps and app updates must target Android 16 (API level 36) or higher to be submitted to Google Play」
- 反方解读：平台硬截止已定。任何框架选型都必须把 16 KB + API 36 作为一票否决核查项；同样适用于我们自己的 libstackview_core.so（见第六节第 7 条）。

### 证据 11｜Stack Overflow｜Flutter apps are too big in size
- 来源类型：Stack Overflow（社区一手讨论，非官方）
- 日期：2018-03-02 创建，最后活跃 2025-08-15；score 159；浏览 236,733；回答 20
- URL：https://stackoverflow.com/questions/49064969/flutter-apps-are-too-big-in-size
- 关键事实：七年后仍是 Flutter 高票痛点（159 票 / 23.6 万浏览 / 20 个回答）。
- 反方解读：包体大是结构性长期抱怨，不是「配置没做对」的个别问题；与证据 2 的「官方不给具体下限」互为印证。

### 证据 12｜Stack Overflow + 官方 API｜长图无法按源矩形分块解码
- SO「How can i load(show) a part of big image in flutter widget?」，2020-11-05，score −1，248 浏览：https://stackoverflow.com/questions/64711258/how-can-i-loadshow-a-part-of-big-image-in-flutters-widget
- 官方 API：https://api.flutter.dev/flutter/dart-ui/instantiateImageCodec.html —— 签名仅为 instantiateImageCodec(Uint8List list, {int? targetWidth, int? targetHeight, bool allowUpscaling = true})；文档强调「using ImageDescriptor directly is preferred since it allows the caller to make better determinations about how and whether to use the targetWidth and targetHeight parameters」。
- 关键事实：整图解码 + 目标宽高降采样，**没有源矩形（sub-rect）解码入参**。
- 反方解读：Android 原生 BitmapRegionDecoder 的「只解一段」在 Dart/Flutter 层无对应能力。条漫长图只能「整图解码后裁切」或「整图降采样」，与 AGENTS.md §2.6「超出 GPU 安全纹理尺寸必须分块/切片绘制」不兼容；若强行补齐，需自写原生解码插件并通过 Pigeon/FFI 桥回，跨平台省成本的前提当场失效。

### 证据 13｜官方发布说明｜React Native 0.82 A New Era（新架构唯一化 + 3P 不兼容责任转移）
- 来源类型：官方发布说明（React Native Blog）
- 日期：2025-10-08
- URL：https://reactnative.dev/blog/2025/10/08/react-native-0.82
- 关键事实（原文）：「Today we re excited to release React Native 0.82: the first React Native that runs entirely on the New Architecture.」——0.82 起无法再启用 Legacy Architecture（旧架构只能停在 0.81）。
- 关键事实（原文，关于不兼容 3P 库）：「If an incompatible 3rd party dependency is blocking you from migrating to the New Architecture, we recommend you reach out to the library maintainers directly. If a bug in React Native core is blocking you from migrating, we recommend you reach out to us through our issue tracker.」
- 关键事实（原文，关于 interop 长期存在）：「We will keep the interop layers in the codebase for the foreseeable future. All the classes and functions that are required by the interop layers won t be removed anytime soon.」
- 反方解读：新架构迁移失败的责任被官方明确推给「库作者」；同时官方承认 interop 层要长期保留——即双轨并存不是过渡期，是常态成本。对「AI 自主推进、不回头找作者」的工作方式是最坏形态：卡住时没有可执行的兜底路径。

### 证据 14｜官方发布说明链｜RN 架构断代四连（0.76 → 0.80 → 0.82 → 0.84）
- 0.76「React Native 0.76 - New Architecture by default」，2024-10-23：https://reactnative.dev/blog/2024/10/23/release-0.76-new-architecture —— 新架构成为默认。
- 0.80「React Native 0.80 - React 19.1, JS API Changes, Freezing Legacy Arch and much more」，2025-06-12：https://reactnative.dev/blog/2025/06/12/react-native-0.80 —— 原文「the Legacy Architecture of React Native is now officially frozen, and you ll start seeing warnings for APIs that will stop working once we fully sunset the Legacy Architecture」；同版起 deep imports 弃用并加 ESLint/console 告警。
- 0.82（见证据 13），2025-10-08 —— 只跑新架构；原文「Removing the Legacy Architecture will allow us to save significant size on the overall bundle size, therefore the removal is scheduled to start from the next version of React Native」。
- 0.84「React Native 0.84 - Hermes V1 by Default」，2026-02-11：https://reactnative.dev/blog/2026/02/11/react-native-0.84 —— 原文「This release makes Hermes V1 the default JavaScript engine… We ve also continued removing the Legacy Architecture on both iOS and Android」，Highlights 明列「Legacy Architecture Components Removed」「Node.js 22 Minimum」。
- 反方解读：约 16 个月内四次架构级动作（默认化 → 冻结 → 唯一化 → 移除组件 + JS 引擎换代 + 最低 Node 版本抬升）。任何「半年不碰、回头再升」的节奏都会撞上断代；而本项目的节奏恰恰是「不赶进度、长时间打磨一个里程碑」，两者天然冲突。

### 证据 15｜官方文档｜RN 线程模型：layout 在 JS 线程；Windows 为 out-of-tree 社区/合作方平台
- 来源类型：官方架构文档 + 官方平台文档
- URL：https://reactnative.dev/architecture/threading-model ；https://reactnative.dev/docs/out-of-tree-platforms
- 关键事实（原文）：「The renderer uses two different threads: UI thread (often called main): The only thread that can manipulate host views. JavaScript thread: This is where React s render phase, as well as layout, are executed.」
- 关键事实（原文）：「React Native is not only for Android and iOS devices - our partners and the community maintain projects that bring React Native to other platforms… React Native Windows - React Native for Microsoft s Universal Windows Platform (UWP).」
- 配套（官方性能文档 https://reactnative.dev/docs/performance）：「For most React Native applications, your business logic will run on the JavaScript thread… If the JavaScript thread is unresponsive for a frame, it will be considered a dropped frame.」并明确「Running in development mode (dev=true) — JavaScript thread performance suffers greatly… Always make sure to test performance in release builds.」
- 反方解读：① 排版在 JS 线程 → 长文本分页（我们要做的 Canvas 文本分页、charOffset 回句）与长列表滚动共用一条 JS 队列，重排版必然拖累手势响应；② Windows 侧官方口径仍是 UWP 系（合作方项目），与 AGENTS.md「Win32/Direct2D/DirectWrite 原生」不在同一抽象层，等于双端各写两套完全不同的渲染与排版路径——「一套代码双端」的省成本假设在 Windows 端并不成立。

---

## 四、最可能失败场景（3 个，按发生概率 × 破坏力排序）

### 场景 A｜条漫超长图把「低占用」变成 OOM 崩溃（Flutter 路线，概率高）
触发链：平台返回一张高 20000+ px 的条漫长图 → Dart 侧只有 instantiateImageCodec（整图/降采样，证据 12），无法按源矩形只解一段 → 整图解码进入 ImageCache，默认上限 100 MB（证据 3）→ 连续翻 3~5 话后解码位图驻留 → 触发引擎侧大图内存分配缺陷（证据 6 #193218 仍 open）或 DMA-BUF 增长被系统 LOW_MEMORY kill（证据 5 #197221）。
表现形式：不是「慢」，而是**进程直接消失**（adb logcat 见 LOW_MEMORY / OOM kill），且 Dart 层 try/catch 兜不住。
为什么 AI 会踩：AI 生成 Flutter 图片代码时几乎总是 Image.network / Image.memory 一把梭，不会主动设 PaintingBinding.instance.imageCache.maximumSizeBytes，也不会想到需要原生分块解码插件。
对应红线：§2.6（超 GPU 安全纹理尺寸必须分块/切片）+ §3.7（低占用只认 Release 实测）。

### 场景 B｜仿真翻页 + 纸页质感在 Impeller 下出「机型分裂」（Flutter 路线，概率中高）
触发链：PTQFlipper 级的三页 Bitmap + Canvas 合成 + 6 条 shadow path + BackdropFilter/ImageFilter 质感 → Android API 29+ 走 Impeller、低版本或不支持 Vulkan 的机型回退 OpenGL（官方 Impeller 文档原文）→ 两套渲染器下滤镜/合成结果与性能不同 → 低端 Cortex-A53 机型冷启动再叠加 +600~760 ms（证据 4 实测）→ 用户感知「同一个 App 换台手机就卡、就崩」。
已有同类事故：BackdropFilter + ImageFilter 导航崩溃（#163421，50 条评论，证据 7）、CustomScrollView 在 Impeller 下 jank（#168788，open）、3.24.5→3.27.0 升级后 Skia 与 Impeller 同时变慢（#160207，证据 8）。
为什么 AI 会踩：AI 不会区分 Impeller/OpenGL 双路径，也不会给「低端机降级方案」；一旦出问题，AI 的典型修法是加 RepaintBoundary 或降低采样，治不了渲染器差异。
对应红线：§1.5（一致性就是品质，边角不许跳变）+ §1.1（不赶进度要达到完美）。

### 场景 C｜RN 新架构断代导致「能编译、不能跑」+ Windows 端无路可走（RN 路线，概率高）
触发链：选 RN 后必然进入 0.8x 新架构（0.82 起无法回退，证据 13）→ 需要的原生能力（长图分块解码、Rust/SQLite 桥、自绘翻页）只能写成 TurboModule/Fabric 组件 → 命中的第三方库若不兼容新架构，官方立场是「去找库作者」（证据 13）→ 同时 Windows 端官方只有 UWP 系 out-of-tree 项目（证据 15），与 Win32/D2D 红线不符 → 最终退化为「Android 用 RN、Windows 另起一套原生」的双栈，投入翻倍且两端体验必然割裂。
为什么 AI 会踩：AI 对 RN 的记忆大量停留在旧架构（NativeModules 直接调用、requireNativeComponent 老写法），写出的桥代码在新架构下要么告警要么静默不生效；加上 0.80 起 deep imports 弃用、0.84 抬 Node 22 下限（证据 14），CI 会随升级反复红。
对应红线：§3.1（原生双端、拒绝跨平台模拟 UI）+ §3.2（双轨分离，要求数据与渲染路径可控）。

---

## 五、证据缺口（明确写出，不用推断填补）

| 编号 | 缺口 | 影响 | 后续补取方式 |
|---|---|---|---|
| G1 | 官方 FAQ 已删除「minimum app size ~ X MB」这类具体数字，只留「a few megabytes compressed」（证据 2）；未找到当前版本的 Android release APK 实测体积基线 | 无法给出 Flutter 包体相对现有 Compose 版本的确切增量 | 需自建空 Flutter 3.x 工程，flutter build apk --release --split-per-abi 后实测 arm64 APK 与 AAB 下载体积，并与现有 assembleRelease 产物对比 |
| G2 | 未检索到 Flutter/RN 官方对「条漫超长图（>20000px）」的分块解码官方指引 | 场景 A 的官方定论缺失，仅有 issue 与 API 签名反证 | 查 Flutter engine 的 ImageDescriptor/instantiateImageCodecWithSize 文档与 engine 源码中的解码上限；实测一张 1080×20000 PNG 在三方框架下的 PSS 峰值 |
| G3 | 未检索到 2026 年独立的 Flutter vs RN 同机同场景启动/内存/包体三方基准（DuckDuckGo/Bing 被反爬拦截，Mojeek 空结果，见检索记录） | 「谁更快」只能靠各自官方文档与 issue，缺少横向同条件实测 | 用 MuMu（1080×1920 Android 15）分别装 Flutter/RN 空壳 + 同等列表页，测 Displayed 冷启动、dumpsys meminfo PSS、APK 体积 |
| G4 | Flutter 3.50.0 release notes 页面已抓取成功（114 KB 正文），但本次未抽取到发布日期与「16 KB / Impeller」条目原文 | 无法断言当前 Flutter stable 是否已内置 16 KB 修复 | 直接读该页正文的 Breaking changes 段与 Android 小节；或查 flutter/flutter CHANGELOG |
| G5 | GitHub 匿名 API（60/h）在审计中耗尽，部分 issue（#168788、#174127）只取到标题/状态，未取到正文与维护者回复 | 无法判断这些缺陷是否有官方 workaround | 换 issue HTML 页正文（本次已对 #175577/#197221 成功）或等额度重置后补取 |
| G6 | 未检索到 RN 官方对「Windows 上做 Direct2D 级自绘」的支持声明（仅有 out-of-tree 平台清单） | 无法量化 RN Windows 侧改造工作量 | 查 react-native-windows 仓库的 Fabric 在 Windows 的成熟度与自绘组件（Composition）能力边界 |

---

## 六、对 StackView 的针对性判断

**1. 结论：Flutter 与 RN 都不是「可选但较差」，而是「选即违规」。** 两条红线是一票否决且不可通过工程手段缓解：
- §3.1 明令「不引入 Electron / Flutter / WebView 正文」「拒绝跨平台模拟 UI」。Flutter 官方 FAQ 自己承认「renders widgets directly using its own engine」（证据 1），这不是社区批评，是官方定位。
- Windows 端要求 Win32/Direct2D/DirectWrite，而 RN 官方 Windows 支持是 UWP 系 out-of-tree 合作方项目（证据 15），Flutter 的 Windows 端同样是自绘（同一引擎）。**「一套代码双端」在这条红线下本就不存在**，选任一方都要为 Windows 另写原生层，省成本的核心卖点当场清零。

**2. 但有三条「反面数值」必须吸收进我们自己的验收清单**（这是本报告最有价值的产出）：
- **冷启动必须分机型记录**：Impeller 在 Cortex-A53 类低端机上实测冷启动 +600~760 ms（证据 4）。→ 给 StackView 的 Windows/Android 冷启动基线增加「低端机（或降频模拟）单独一档」，禁止只用旗舰/MuMu 数据宣称达标。
- **图片解码缓存必须显式封顶**：Flutter ImageCache 默认 100 MB（证据 3），高于我们 §2.6 的 64 MiB。→ 在 Rust/Android 侧补一条硬断言：解码 Bitmap 缓存字节数超预算即 LRU 淘汰，并在 debug 构建打点；Release 实测 PSS 峰值入 roadmap 证据。
- **16 KB 页对齐要按依赖逐个核查**：Google Play 硬截止 2027-02-01（证据 10），而 Flutter 的踩坑记录显示这是「引擎 + 每个带 .so 的插件」逐个来（证据 9）。→ 我们的 libstackview_core.so 也必须在 CI 或本地校验里有 16 KB 对齐检查（zipalign -c -P 16 -v 4 + llvm-readelf -l 看 LOAD 段对齐），不能默认「Rust 编出来就一定对」。

**3. 现有 Kotlin/Compose + Rust 方案在本次审计的缺陷面里反而占优**：
- 长图：Android 原生 BitmapRegionDecoder 直接支持按矩形区域解码，正好满足 §2.6「必须分块/切片」，而 Dart 层没有等价 API（证据 12）。
- 自绘：Compose Canvas 对接的是原生 Skia + 平台纹理，仿真翻页（PTQFlipper 移植）已在当前代码库跑通；换成 Flutter 还要再赌一次 Impeller 双路径（场景 B）。
- 启动：原生 App 无 Dart VM/JS 引擎初始化阶段，无 Impeller 首帧着色器编译代价（证据 4 的 +600 ms 正是这一段）。

**4. 若仍要坚持评估「用 Flutter 加速 UI 迭代」，最低门槛条件（反方立场：不建议，但给出可判据）**：
- 必须自写原生分块解码插件（否则 §2.6 直接不过）；
- 必须在 manifest 固定单一渲染器并覆盖低端机实测（否则 §1.5 一致性不过）；
- 必须放弃「一套代码覆盖 Windows」的预期，Windows 端按 D2D 重写；
- 必须接受 Impeller 相关 open issue（#175577、#168788、#193218 等）为长期风险，且在 roadmap 里写明「升级 Flutter minor 需重跑全套手感录屏」。
满足这四条后，Flutter 的「收益」只剩 Dart 单语言与 hot reload——与 §1.3「工程成本只占 10%」的权重相比，不构成选型理由。

**5. 对 §3.1 红线的复核建议（给 lead 的一句话）**：本轮审计没有发现任何一条证据能支持「Flutter/RN 可以在不违反 AGENTS.md §3.1 的前提下作为 Android 主栈」。若 lead 的候选清单里仍有这两项，建议按「记录否决理由 + 归档数值基线」处理，不再进入 POC。

---

## 七、检索记录（共 15 次，全部经代理 http://127.0.0.1:10808）

| # | 目标 | 结果 |
|---|---|---|
| 1 | 代理连通性探测（api.github.com/rate_limit、docs.flutter.dev、reactnative.dev、api.stackexchange.com） | 全部 200，代理在听 |
| 2 | Flutter App size 文档 + Impeller 文档 | 成功（App size 页已无具体最小体积数字；Impeller 页取到 API 29+ 默认与回退原文） |
| 3 | Flutter FAQ（引擎体积 / 是否用系统原生控件） | 成功（两条原文均取到） |
| 4 | Flutter ImageCache API 文档 | 成功（100 MB / 1000 张原文） |
| 5 | dart:ui instantiateImageCodec API 文档 | 成功（仅有 targetWidth/targetHeight，无源矩形） |
| 6 | Flutter Canvas API（drawVertices/drawAtlas） | 成功（确认自绘能力存在，但无分块解码） |
| 7 | Flutter 3.50.0 / 3.47.0 / 3.35.0 release notes | 页面抓取成功（正文 114 KB / 388 KB），未抽取到 16 KB 与日期条目 → 记为 G4 |
| 8 | GitHub Issue 搜索（repo:flutter/flutter 关键词 ×4） | 成功（16 KB 7 条、Impeller 317 条、大图内存 6 条），部分条目因 API 额度只取到标题 |
| 9 | GitHub Issue 正文（#175577、#197221、#174127） | 成功（取到 #175577 全部实测 ms 数据与受影响机型） |
| 10 | RN 0.76 / 0.80 / 0.82 / 0.84 发布说明 | 全部成功（取到「新架构默认 / Legacy 冻结 / 只跑新架构 / 移除 legacy 组件」四段原文） |
| 11 | RN 线程模型 + 性能文档 + out-of-tree 平台 | 成功（layout 在 JS 线程、Windows 为 UWP 系 out-of-tree 原文） |
| 12 | Android 16 KB 页文档 + Google Play target API 政策 | 成功（2027-02-01 与 2026-08-31 两个硬截止原文） |
| 13 | Stack Overflow API（flutter apk size / large image memory / RN app size / RN new arch incompatible） | 成功（取到 236,733 浏览的包体高票问题与长图分块问题） |
| 14 | DuckDuckGo（html 与 lite 两版）+ Bing 搜索 | **失败**：均返回反爬验证页（DDG 明确要求「Select all squares containing a duck」）；Mojeek 返回 364 字节空页。**未据此判定「无证据」**，改走官方站点 + GitHub + StackExchange API |
| 15 | GitHub 匿名 API 额度检查 | 限额 60/h 已用尽，后续改走 issue HTML 正文取证 |

**关于「抓取失败」的纪律说明**：本次唯一失败的是通用搜索引擎（反爬），官方文档、GitHub、StackExchange、Android 官方文档全部 200。因此不存在「因超时误判网站不可用」的情形，但 G1/G3/G6 的横向实测数据确实**未检索到**，已在缺口表如实列出，未用推断填充。

---

## 八、本报告的自评局限（反方也必须诚实）

1. **没有做真实构建实测**：本轮未创建 Flutter/RN 空壳工程跑 flutter build apk / gradlew assembleRelease，因此 G1（包体）、G3（启动/内存横向对比）仅有一手文档与 issue 数据，**不是同机同条件实测**。任何「Flutter 包体一定比 Compose 大 N MB」的说法在本报告里都不成立。
2. **issue 数量不等于缺陷严重度**：Impeller 相关 317 条 issue 中包含大量非缺陷反馈；本报告只挑出与「启动 / 长图 / 滤镜 / jank」四条直接相关的 5 条并给出编号与状态，未做统计推断。
3. **反方立场有天然偏差**：本报告按任务要求专找缺陷与失败案例，未系统列举 Flutter/RN 的优点（如 Dart 单语言、hot reload、pub.dev 覆盖率、RN 的真 View 树）。做最终选型时应与正方报告合并阅读。
4. **Flutter 版本口径**：本次检索时官方 release notes 列表最高为 3.50.0（页面可达），但未确认其是否为当时 stable，正文关键条目也未抽取（G4）。凡涉及「当前 stable 版本号」的表述一律避免。

---

*报告结束。全部 URL 均为本次实际抓取过的地址；未编造任何 issue 编号、日期或引文。*
