# StackView 安卓技术栈审计 · 反方报告（crossplatform 路线）

> 角色：独立反方（专找已知缺陷、失败案例、社区批评、迁移陷阱、生产事故、维护问题）
> 事实基线：E:/tools/scratch/stack-audit/android-facts.md（只读；未修改 E:/MangaStack 任何文件）
> 检索日期：2026-12-25（Asia/Shanghai）
> 检索量：web_search 共 14 次查询；web_fetch 尝试 3 次**全部连接超时**（Google / GitHub 直连 10s 超时）。
> 因此下述「关键事实」来自搜索返回的标题与摘要片段，**正文未逐条打开核对**；日期凡标「摘要未含」即未获确认，不编造。

---

## 0. 一句话结论

**Compose 单 Activity + Rust JNI + 自绘翻页的路线没有被技术证伪，但「当前工程状态」不满足 M2 之后继续盖楼的条件**：无 Android CI、无 Baseline Profile / Macrobenchmark、无真机实测、targetSdk 36 三项行为变更未闭环、Rust .so 的 16 KB page size 合规未验证。加权总分 **5.47 / 10**，判定为「方向可留，状态不合格」。

---

## 1. 九维度自评分（反方口径，满分 10）

| # | 维度 | 权重 | 自评分 | 加权 | 反方扣分理由（要点） |
|---|------|------|--------|------|----------------------|
| 1 | 产品目标匹配 | 20% | 6.0 | 1.200 | Compose 能做自绘翻页与长图切片，但「flash / lite / 低占用」与 Compose 冷启动、内存水位、Canvas 三页 Bitmap 缓存成本天然冲突；强制 edge-to-edge 下 insets 未闭环会破坏「全幅纸页」质感 |
| 2 | 实际性能 | 15% | 4.5 | 0.675 | 无 Baseline Profile、无 Macrobenchmark、无 Release 实测；PTQ 三页 Bitmap + Canvas 合成、条漫长图切片、Canvas 文本分页三项重负载零性能证据；MuMu 1080x1920 不代表低端真机 |
| 3 | AI 生成/调试稳定性 | 20% | 5.0 | 1.000 | 原 38 处 `_state.value =` 竞态、TextReader 章节/书签列表无 key、lint 初始 5 errors；导航为自写状态机（open + BackHandler）且无导航测试；AGP 9 + Kotlin 2.3 已有已知回归（E8/E9） |
| 4 | 生态与文档 | 8% | 8.0 | 0.640 | 官方文档与 Release Notes 覆盖完整（唯一明显优势）；扣分在 AGP 9 内建 Kotlin、16 KB page size 属新规，社区样本少，踩坑难搜 |
| 5 | 部署依赖 | 7% | 5.0 | 0.350 | .so 需 16 KB 对齐（Play 硬门槛）、cargo-ndk 版本敏感、libc++_shared 打包与 JNI panic 跨边界风险；仅 arm64-v8a + x86_64 两 ABI；**Android 侧完全无 CI** |
| 6 | 可验证性 | 15% | 4.0 | 0.600 | facts 只记录 assembleDebug + lintDebug 成功；无 instrumentation / Robolectric / 截图测试，无 macrobenchmark，AGENTS §5 要求的翻页中帧证据无法在 CI 复现 |
| 7 | 长期维护 | 10% | 5.5 | 0.550 | PrototypeApp.kt 170 KB 单体仍是最大文件且被冻结；PTQBookPageViewInner.kt 77 KB 第三方整库移植=无法上游；加分项是依赖极少（无 Hilt/Room/统计 SDK） |
| 8 | 已知缺陷 | 5% | 5.0 | 0.250 | 缺陷清单具体可修（_state.value、缺 key/contentType、lint errors、无 enableOnBackInvokedCallback），不是黑箱；扣分在靠人工纪律而非 CI 拦截 |
| 9 | Play 政策合规 | 5% | 4.0 | 0.200 | 图源/书源聚合 + 第三方站点解析是 IP 投诉高发形态（E27/E28）；红线已写不绕登录/付费/DRM，但审核侧仍可能判侵权 |
| — | **加权总分** | 100% | — | **5.47** | 方向可留，状态不合格；进 M2.3+ 前须先补 §5 四项硬措施 |

加权计算：1.200+0.675+1.000+0.640+0.350+0.600+0.550+0.250+0.200 = **5.465 ≈ 5.47**。

---

## 2. 证据清单（来源类型 / 标题 / 日期 / 版本 / URL / 关键事实 / 严重性 / 修复状态）

### A. targetSdk 36 行为变更（严重性：高）

**E1｜官方文档｜Behavior changes: Apps targeting Android 16 or higher**
- 日期：摘要未含（页面随 Android 16 维护）｜版本：Android 16 / API 36
- URL: https://developer.android.com/about/versions/16/behavior-changes-16
- 关键事实：面向 API 36 的应用，edge-to-edge 强制执行、预测返回默认启用、大屏忽略方向/尺寸限制等变更集中生效。
- 严重性：高｜修复状态：**未核实**（项目 targetSdk=36 已生效，但未主动逐条设防）

**E2｜官方文档｜App orientation, aspect ratio, and resizability（Adaptive Apps）**
- 日期：摘要未含｜版本：Android 16+
- URL: https://developer.android.google.cn/develop/adaptive-apps/guides/app-orientation-aspect-ratio-resizability
- 关键事实：大屏（>=600dp）上系统忽略应用的方向/可调整尺寸限制，要求以自适应布局为前提。
- 严重性：中高｜修复状态：未核实。含义：阅读器若依赖竖屏单栏固定布局，平板/折叠屏展开态会被强制拉伸。

**E3｜官方博客｜The future is adaptive: Changes to orientation and resizability APIs in Android 16**
- 日期：2025-01-23（标题可读）｜版本：Android 16
- URL: https://android-developers.googleblog.com/2025/01/orientation-and-resizability-changes-in-android-16.html
- 关键事实：官方明确旧的方向锁/固定比例做法在大屏不再被尊重。
- 严重性：中高｜修复状态：政策级变更，只能适配

**E4｜Stack Overflow｜ScreenOrientation=portrait is not being ignored even when targeting sdk 36**
- 日期：摘要未含｜版本：targetSdk 36
- URL: https://stackoverflow.com/questions/79741258/screenorientation-portrait-is-not-being-ignored-even-when-targeting-sdk-36
- 关键事实：社区实测存在「文档说已忽略、实际设备仍锁定」的不一致（兼容模式/厂商 ROM）。
- 严重性：中｜修复状态：社区未闭环。含义：不能只读文档就断定行为，须在 MuMu + 平板形态设备复测。

**E5｜官方文档｜Add support for the predictive back gesture**
- 日期：摘要未含｜版本：Android 13+，targetSdk 36 默认
- URL: https://developer.android.google.cn/guide/navigation/custom-back/predictive-back-gesture
- 关键事实：预测返回启用后，旧 onBackPressed() / KEYCODE_BACK 路径不再被调用，须迁移到 OnBackPressedCallback / PredictiveBackHandler。
- 严重性：高｜修复状态：**项目未闭环**——facts 记录使用 androidx.activity.compose.BackHandler，且 manifest **未声明 enableOnBackInvokedCallback**，拿不到返回进度回调，翻页/退出无法跟随手势。

### B. 构建工具链（AGP 9 / Kotlin 2.3 / Gradle 9）（严重性：中高）

**E6｜官方 Release Notes｜Android Gradle plugin 9.0.1 (January 2026)**
- 日期：2026-01（标题写明）｜版本：AGP 9.0.1
- URL: https://developer.android.google.cn/build/releases/agp-9-0-0-release-notes
- 关键事实：AGP 9 为大版本，含 DSL 与内建 Kotlin 的破坏性变更；项目已用 AGP 9.0.1 + Gradle 9.1.0。
- 严重性：中高｜修复状态：debug 可过；**release（R8 + Compose mapping）路径在 facts 中无验证记录**。

**E7｜厂商博客｜Update your Kotlin projects for Android Gradle Plugin 9.0（JetBrains）**
- 日期：2026-01（URL 路径 /2026/01/）｜版本：AGP 9.0 + Kotlin
- URL: https://blog.jetbrains.com/kotlin/2026/01/update-your-projects-for-agp9/
- 关键事实：AGP 9 内建 Kotlin 支持，需移除/迁移 kotlin-android 插件与旧 DSL；迁移不当时编译或 task 图报错。
- 严重性：中高｜修复状态：迁移指南存在（可修），但属新规，AI 极易按 AGP 8 旧范式生成。

**E8｜Issue Tracker（Google）｜Compose ClassCastException inside inline function on Kotlin 2.3.0**
- 编号：479646393｜日期：摘要未含｜版本：Kotlin 2.3.0 + Compose
- URL: https://issuetracker.google.com/issues/479646393
- 关键事实：Kotlin 2.3.0 与 Compose 组合存在编译器/内联相关 ClassCastException 回归。
- 严重性：高（命中则编译失败）｜修复状态：**未核实**（web_fetch 超时，无法确认是否已修/影响哪个 Compose 版本）。项目 Kotlin 2.3.20 + Compose BOM 2026.03.01 是否含修复未知。

**E9｜Issue Tracker（JetBrains YouTrack）｜Unsupported class file major version 69 for produceReleaseComposeMapping with Kotlin 2.3**
- 编号：KT-83266｜日期：摘要未含｜版本：Kotlin 2.3.x
- URL: https://youtrack.jetbrains.com/issue/KT-83266
- 关键事实：Kotlin 2.3 下 release 的 produceReleaseComposeMapping 任务在高版本 JDK class file 上失败。
- 严重性：中（项目 JDK 17 = major 61，不直接命中）｜修复状态：未核实。真实含义：**facts 只验证 debug，release 是空白区**。

**E10｜GitHub Issue｜Kotlin 2.3.0 Compatibility - NoSuchMethodError with composeInstrumentation AUTO mode（DataDog dd-sdk-android-gradle-plugin #474）**
- 日期：创建 2025-12-18｜版本：Kotlin 2.3.0｜状态：closed
- URL: https://github.com/DataDog/dd-sdk-android-gradle-plugin/issues/474
- 关键事实：Kotlin 2.3.0 与基于 Compose 字节码插桩的 Gradle 插件出现 NoSuchMethodError，说明该兼容面在 2025-12 仍在抖动。
- 严重性：中｜修复状态：第三方已修。含义：当前不引入字节码插桩插件是正确选择（依赖极少的加分项）。

### C. 16 KB page size / Rust .so 打包（严重性：高）

**E11｜官方文档｜Support 16 KB page sizes**
- 日期：摘要未含｜版本：Android 15+ 设备 / Play 上架要求
- URL: https://developer.android.com/guide/practices/page-sizes
- 关键事实：原生库必须按 16 KB 对齐，否则在 16 KB page size 设备上加载失败或崩溃；Play 对新提交/更新有强制要求。
- 严重性：高｜修复状态：**项目未验证**。NDK 30.0.16248370 较新，但 bundled SQLite（C 编译）+ cargo-ndk → jniLibs 链路全程无对齐检查记录。

**E12｜官方博客｜Prepare your apps for Google Play 16 KB page size compatibility**
- 日期：2025-05（标题日期）｜版本：Play 政策
- URL: https://android-developers.googleblog.com/2025/05/prepare-play-apps-for-devices-with-16kb-page-size.html
- 关键事实：Play 把 16 KB 兼容作为上架/更新门槛，需在打包链路显式处理。
- 严重性：高｜修复状态：政策级；**具体生效日原文未核实**（web_fetch 超时）。

**E13｜官方博客｜Get your apps ready for 16 KB page size devices**
- 日期：2024-12（标题日期）｜版本：Android 15
- URL: https://android-developers.googleblog.com/2024/12/get-your-apps-ready-for-16-kb-page-size-devices.html
- 关键事实：更早的预警文，给出 llvm-readelf / zipalign 类检查手段。
- 严重性：高｜修复状态：验证手段公开，项目未执行

**E14｜GitHub commit（bbqsrc/cargo-ndk）｜Add 16kb page size for NDKs older than 28**
- 提交：1973b95d7e02346855262850351a6a01649edbd1｜日期：摘要未含｜版本：cargo-ndk
- URL: https://github.com/bbqsrc/cargo-ndk/commit/1973b95d7e02346855262850351a6a01649edbd1
- 关键事实：cargo-ndk 对 NDK < 28 需额外 16 KB 对齐参数，暗示 NDK >= 28 可默认处理；项目 NDK 30 大概率不踩坑，但**大概率不等于实测**。
- 严重性：中｜修复状态：上游已处理；项目侧需一次 llvm-readelf -l 确认 jniLibs 两个 .so 的 LOAD 段对齐 >= 2**14。

**E15｜GitHub Issue（mozilla/rust-android-gradle）｜Automatically bundle libc++_shared in apk?**
- 编号：106｜日期：创建 2022-06-19，更新 2025-02-12｜状态：**open**
- URL: https://github.com/mozilla/rust-android-gradle/issues/106
- 关键事实：Rust Android 产物对 libc++_shared.so 的依赖与打包长期是坑，issue 三年多未关闭。
- 严重性：中高｜修复状态：上游 open。cargo-ndk 手动产出 jniLibs 时须自查 NEEDED 不含未打进的 libc++_shared → 只在特定设备/ABI 触发的 UnsatisfiedLinkError（最难查的一类）。

**E16｜GitHub Issue（jni-rs）｜How to handle rust panics correctly?**
- 编号：485｜日期：创建 2023-08-24｜状态：**open**
- URL: https://github.com/jni-rs/jni-rs/issues/485
- 关键事实：Rust panic 越过 JNI 边界是未定义行为（实际表现为 abort / 进程直接死），须 catch_unwind 兜住并转成 Java 异常。
- 严重性：高｜修复状态：上游 open，属设计约束。项目 CoreBridge → stackview-core 是否有统一 catch_unwind 未在 facts 中体现。

**E17｜GitHub Issue（android/ndk）｜[Bug] Crash when unwinding exception on armeabi-v7a**
- 编号：1769｜日期：摘要未含｜状态：摘要未含
- URL: https://github.com/android/ndk/issues/1769
- 关键事实：armeabi-v7a 上的异常展开崩溃是已知 NDK 缺陷。
- 严重性：低（**项目只出 arm64-v8a / x86_64，不命中**）｜修复状态：不适用。反向价值：限定两 ABI 是有效规避，但 32 位设备覆盖为零。

### D. 性能 / 启动 / 可验证性（严重性：中高，反方最重的「无证据」项）

**E18｜官方文档｜Stability in Compose**
- 日期：摘要未含｜版本：Compose
- URL: https://developer.android.com/develop/ui/compose/performance/stability
- 关键事实：不稳定类型导致重组无法跳过；阅读器这类高频重组场景（翻页进度、页码、菜单开合）会放大成本。
- 严重性：中｜修复状态：文档级；项目无 Compose compiler metrics/reports 配置证据。

**E19｜官方文档｜Fix stability issues**
- URL: https://developer.android.com/develop/ui/compose/performance/stability/fix
- 关键事实：官方给出 @Immutable/@Stable、kotlinx.collections.immutable、strong skipping 三类修复路径。
- 严重性：中｜修复状态：可修，项目未做

**E20｜工程师博客（Android Developers / Medium）｜Jetpack Compose: Strong Skipping Mode Explained（Ben Trengrove）**
- 日期：2024-02-27（摘要含）｜版本：Compose compiler 1.5.4+ / Kotlin 2.0.20 起默认
- URL: https://medium.com/androiddevelopers/jetpack-compose-strong-skipping-mode-explained-cbdb2aa4b900
- 关键事实：strong skipping 默认开启后 unstable 参数也能跳过，但新实例仍会触发比较，不能替代真正的稳定数据模型。
- 严重性：中｜修复状态：默认已生效。反方明确否定「有 strong skipping 就没事」的自我安慰。

**E21｜Stack Overflow｜Performance issues in Jetpack Compose (Feels jarring and slower than usual)**
- 日期：摘要未含｜版本：Compose
- URL: https://stackoverflow.com/questions/76720791/performance-issues-in-jetpack-compose-feels-jarring-and-slower-than-usual
- 关键事实：社区高频反馈 Compose 手感发涩，常见根因是重组范围失控与主线程工作。
- 严重性：中｜修复状态：社区经验型；票数未确认。

**E22｜Stack Overflow｜How to load tiles from a large bitmap in Android?**
- 日期：摘要未含｜票数：score 8 / 28,844 views（摘要含）｜版本：Android 通用
- URL: https://stackoverflow.com/questions/4753013/how-to-load-tiles-from-a-large-bitmap-in-android
- 关键事实：超大图必须切片（BitmapRegionDecoder / tile），是社区共识方案。
- 严重性：中｜修复状态：方案成熟；项目已用 BitmapRegionDecoder（做法正确）。

**E23｜GitHub Issue（bumptech/glide）｜Glide can not display very long (tall) image**
- 编号：700｜日期：摘要未含
- URL: https://github.com/bumptech/glide/issues/700
- 关键事实：主流图片库对超长图（超 GPU 纹理上限）同样失效，证明是平台级限制。
- 严重性：中｜修复状态：库侧未解（用切片绕开）；项目自研切片方向正确，但**无 30000px+ 超长条漫滚动实测证据**。

**E24｜Stack Overflow｜Android Baseline Profiles - No difference in App Startup Time (StartupTimingMetric)**
- 日期：摘要未含｜版本：Baseline Profile / Macrobenchmark
- URL: https://stackoverflow.com/questions/76606933/android-baseline-profiles-no-difference-in-app-startup-time-startuptimingmetr
- 关键事实：加了 Baseline Profile 但启动无改善是常见结果，根因常是 profile 未覆盖应用代码/未生效。
- 严重性：中高｜修复状态：社区未闭环。项目**尚无 Baseline Profile 与 Macrobenchmark 模块**。

**E25｜工程博客（dev.to）｜Your Baseline Profile Is Committed, CI Runs It, and It Is Still Doing Nothing**
- 日期：摘要未含（页面标注 Oct 19）｜版本：Baseline Profile
- URL: https://dev.to/yadnyesh_rana/your-baseline-profile-is-committed-ci-runs-it-and-its-still-doing-nothing-5gk3
- 关键事实：复盘「profile 提交了、CI 跑了、指标没动」的典型失效链（未覆盖自身代码路径 / ProfileInstaller 未生效 / 只在 debug 生效）。
- 严重性：中高｜修复状态：可修，须以 Macrobenchmark 真机基线校验。

**E26｜官方文档｜Create Baseline Profiles**
- URL: https://developer.android.com/topic/performance/baselineprofiles/create-baselineprofile
- 关键事实：须用 Macrobenchmark 生成覆盖**应用代码**的 profile；Compose 库自带 profile 只覆盖库内部。
- 严重性：中高｜修复状态：项目覆盖率 0（facts 明写无 Baseline Profile、无 Macrobenchmark 模块）。

### E. Play 政策合规（严重性：中高）

**E27｜官方政策页｜Intellectual Property - Play Console Help**
- URL: https://support.google.com/googleplay/android-developer/answer/9888072
- 关键事实：Play 对 IP 侵权采取「投诉即下架 + 反复违规封号」的强执行机制。
- 严重性：中高｜修复状态：政策级

**E28｜Stack Overflow｜This app has been removed from Google Play for violating the Impersonation and Intellectual Property policy**
- URL: https://stackoverflow.com/questions/58106651/this-app-has-been-removed-from-google-play-for-violating-the-impersonation-and-i
- 关键事实：真实下架案例，申诉周期长、成功率低。
- 严重性：中高｜修复状态：不可修，只能靠产品形态规避（不做站内内容托管、不内置第三方源清单、不绕付费）。

---

## 3. 最可能失败场景（Top 3）

### 场景 1｜16 KB page size + Rust .so：上架被拒 / 新设备一开就崩，CI 抓不到
- 触发链：targetSdk 36 + Play 更新 → 审核要求 16 KB 兼容 → libstackview_core.so（含 bundled SQLite 的 C 代码）LOAD 段仍 4 KB 对齐 → 16 KB 设备 dlopen 失败 → 冷启动 UnsatisfiedLinkError → 书架空白/闪退。
- 为何高概率：NDK 30 大概率已处理，但「大概率」未实测；且 .github/workflows/ci.yml **只有 Rust fmt/clippy/test，无 Gradle job、无 .so 对齐检查**，一次 NDK/cargo-ndk 升级或 build.rs 改动即可静默回退，CI 全绿、线上必崩。
- 严重性：**高（阻断上架）**｜证据：E11/E12/E13/E14

### 场景 2｜targetSdk 36 三连击：强制 edge-to-edge + 预测返回 + 大屏忽略方向锁
- 触发链：(1) 全幅纸页贴边（showPageEdges 默认开）在强制 edge-to-edge 下若不逐窗口处理 insets → 正文被状态栏/手势条压住，或纸页四边质感被系统栏切掉，直接违反 AGENTS §1.5「边角瞬间跳变比没做更差」；(2) manifest 未声明 enableOnBackInvokedCallback → 返回无跟手动画，自写导航状态机（阅读器→书架→退出）易退错层/退两次；(3) 平板/折叠屏展开态忽略方向与 resize 限制 → 单栏阅读被拉伸成超宽行宽。
- 为何高概率：三项都是「不写代码就默认生效」的静默变更，且只在真机/大屏暴露，MuMu 1080x1920 单设备测不出。
- 严重性：**高（体验红线 + 第一眼印象）**｜证据：E1/E2/E3/E4/E5

### 场景 3｜「看起来能跑」的性能幻觉：无 Baseline Profile / 无 Macrobenchmark / 无真机 → 低端机 OOM + 冷启动不达标
- 触发链：PTQ 仿真翻页三页 Bitmap 常驻 + 条漫长图切片 + Canvas 文本分页同时在场 → 中低端机（4-6 GB）内存逼近上限 → 翻页掉帧 / 被 LMK 杀；冷启动无 profile 引导 → 首屏书架慢，与「flash、lite、打开即读」正面冲突。
- 为何高概率：facts 明写无 Baseline Profile、无 Macrobenchmark、无 Android CI；社区已有大量「加了 profile 也没用/以为加了其实没生效」反例（E24/E25），这条链极易自欺。
- 严重性：**中高（不阻断功能，阻断「完美」承诺）**｜证据：E18/E19/E21/E22/E24/E25/E26

---

## 4. 迁移陷阱清单（可执行检查项）

1. **AGP 9 内建 Kotlin**：按 AGP 8 范式生成 kotlin-android 插件 + kotlinOptions 会静默失效或 task 失败，须按 E7 迁移新 DSL。
2. **Kotlin 2.3.0 Compose 编译器回归（E8）**：升级 Compose BOM 前先在独立分支跑全量 debug + release，不要在主分支直接 bump。
3. **release 构建从未验证**：facts 只有 assembleDebug；R8 + Compose mapping + JNI keep 规则三者叠加，是「debug 正常、release 一开就崩」的经典来源（E6/E9）。
4. **_state.value= 批量改 update{}**：只消除竞态，**不解决**「过期响应覆盖新状态」，仍需请求序号/取消令牌（AGENTS §2.5）。
5. **LazyColumn 缺 key/contentType**：TextReader 章节/书签仍 items(count)，章节多时滚动位置错乱、书签勾选错行。
6. **Rust panic 跨 JNI**：须统一 catch_unwind → 抛 Java 异常，否则 core 任一断言 = 整个 App abort（E16）。
7. **不从 debug 包推断 release 内存/启动**：AGENTS §3.7 已写「只认 Release 实测」，Android 侧目前连 Release 实测都还没有。

---

## 5. 放行条件：进入下一里程碑前必须先补的四项

1. **Android CI job 并入 ci-gate**：assembleDebug + lintDebug + assembleRelease + .so 16 KB 对齐断言（llvm-readelf -l 检查 LOAD align >= 2**14）+ readelf -d 断言 NEEDED 无缺失 libc++_shared。
2. **16 KB 实测**：在 16 KB page size 模拟器镜像或真机完成一次冷启动 + 打开本地 CBZ + 长图滚动。
3. **Baseline Profile + Macrobenchmark 模块**：至少覆盖「冷启动 → 书架首帧」与「打开一本书到可翻页」两条路径，并在非 MuMu 真机记录基线数字。
4. **targetSdk 36 适配清单闭环**：insets 逐窗口验证、enableOnBackInvokedCallback 决策与实测、>=600dp 大屏布局实测；结论写进 roadmap.md 未过项，不得标「已适配」。

---

## 6. 证据缺口（诚实声明）

1. **web_fetch 全部超时（3/3）**：Google（142.251.x）与 GitHub 直连 10s 连接超时；本报告所有「关键事实」仅来自 web_search 的标题+摘要，**未打开正文逐字核对**，日期标「摘要未含」者均未确认。
2. **未能确认修复状态**：E8（Google Issue Tracker 479646393）、E9（KT-83266）、E17 的当前状态与影响版本未知，不排除已修，也不排除仍 open。
3. **未能确认 16 KB Play 硬要求的生效日期原文**（E12 正文未取到），只知 2025-05 起官方要求准备。
4. **未检索到**：PTQFlipper 的移植失败/兼容问题讨论（项目小众，社区无有效样本）；Compose 实现仿真翻页类阅读器的公开性能基准；同类开源漫画阅读器在 targetSdk 36 下的事故复盘。
5. **无第一手运行时证据**：本次未接触真机/大屏设备，所有「高概率失败」均为基于官方行为变更 + 项目 facts 的推断，**不是实测结论**（符合 AGENTS §5 不夸大要求）。
6. **票数/星数未确认**：Stack Overflow 除 E22（score 8 / 28,844 views）外均未拿到 score；GitHub issue 的 star/评论量未取到，故「高票」筛选标准本次未能严格成立。

---

## 7. 反方立场总结

- 我不反对 Compose，**我反对在没有 CI、没有 Release 实测、没有真机、没有 Baseline Profile 的状态下声称安卓侧可以继续推进**。
- 最高风险不是「Compose 性能不行」，而是**「三处静默变更（16 KB / targetSdk 36 / AGP 9）+ 零 Android CI」的组合**：任一处回退都不会被流水线发现，只会在用户手上爆炸。
- 加权 5.47/10 的判定是：**选型可保留（生态 8.0、缺陷可修 5.0 说明不是死路），工程证据链不合格（可验证性 4.0、实际性能 4.5、部署依赖 5.0）**。补齐 §5 四项后可合理上修至 7+。
