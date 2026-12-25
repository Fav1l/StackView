# Android 技术栈审计 · 路线：Kotlin Multiplatform + Compose Multiplatform

> 审计对象：栈View / StackView Android 端（现有 Kotlin + Jetpack Compose 单端实现）
> 事实基线：E:/tools/scratch/stack-audit/android-facts.md（主代理实测，2026-12-25）
> 本报告角色：**建设者**——找优势、官方推荐、性能数据、适用场景与迁移路径，同时如实列出硬伤
> 检索时间：2026-12-25（Asia/Shanghai）；全部外网请求经 http://127.0.0.1:10808 代理
> 检索轮次：9 轮 / 约 25 个一手页面（GitHub Release + CHANGELOG 原文、JetBrains 官方文档与官方博客、JetBrains YouTrack REST API、Stack Overflow API、Android Developers 官方文档）

---

## 0. 一句话结论

**CMP 在 Android 上是「稳定且零额外运行时」的，但它的全部增量价值来自「多一个 UI 消费端」。栈View 无 iOS 目标、Windows 走 Win32/Direct2D（非 JVM/Skia），逻辑已由 Rust JNI 共享——commonMain UI 只有一个消费者，而这个消费者在 API 与运行时上等价于现在的 Jetpack Compose。因此 CMP 对本项目的净收益 ≈ 0，净成本是更紧的工具链耦合与一层新的资源/打包风险。裁定：不迁移；仅当 iOS 或 JVM 桌面成为真实目标时才重启评估。**

---

## 1. 九维度自评分（总分 6.3 / 10）

| 维度 | 权重 | 得分 | 加权 | 判据（一句话） |
|---|---|---|---|---|
| 产品目标匹配 | 20% | 5.5 | 11.00 | 作为 Android UI 与现状等价；但「共享 UI」在本项目无第二消费端，核心卖点结构性失效 |
| 实际性能 | 15% | 7.0 | 10.50 | 与 Jetpack Compose 共享同一编译器/运行时，Android 侧无额外抽象层；但项目无 Baseline Profile / Macrobenchmark，性能不可证 |
| AI 生成/调试稳定性 | 20% | 5.5 | 11.00 | Android-only API 墙（LocalContext / BitmapFactory / asAndroidBitmap）会诱导 AI 往 commonMain 写 Android 代码；Res 与 R 资源体系二选一；Nav2/Nav3 双轨易混 |
| 生态与文档 | 7% | 8.5 | 5.95 | JetBrains 官方 Stable 声明 + 5 年投入 + 统一 @Preview / Nav3 / Hot Reload；文档体系完整 |
| 部署依赖 | 6% | 4.5 | 2.70 | 需 CMP Gradle 插件并强制抬升工具链：1.13.0 要 compileSdk 37.1 + Kotlin 2.4.20；1.14.0-alpha01 要 AGP 9.4 + Gradle 9.6；字体资源有 APK 内重复史 |
| 可验证性 | 15% | 6.5 | 9.75 | 无 iOS 目标 → CMP 大部分能力不可验证；CMP 专属故障多在构建期爆发，而项目当前无 Android CI |
| 长期维护 | 9% | 7.0 | 6.30 | 版本节奏稳定（1.10 → 1.14 一年内），但每个 minor 都带 breaking change 与工具链跃迁 |
| 已知缺陷 | 4% | 6.5 | 2.60 | Android 专属缺陷集中在自由窗口布局、启动期平台服务、stringResource ANR，且 CMP 无 Android Lint 支持 |
| Play 政策合规 | 4% | 9.0 | 3.60 | 不引入广告/追踪/账号体系，无政策风险；16 KB 页对齐属原生 .so 问题，与本 UI 路线无关 |
| **合计** | **100%** | — | **63.40** | **6.3 / 10** |

> 对比口径提示：维持 Jetpack Compose（现状）时，「产品 / 性能 / AI / 部署 / 可验证」五项均高于上表（无插件层、无版本耦合、AI 训练数据更充分）。CMP 唯一明显加分项是「生态与文档」与「未来多端扩展性」。

---

## 2. 优势（建设者视角，均可查证）

1. **Android 目标是官方 Stable，且不是「另一个框架」。** JetBrains 官方稳定性表把 Compose Multiplatform UI 框架的 Android / iOS / Desktop(JVM) 标为 Stable，Web(Wasm) 为 Beta；KMP 核心技术侧 Android / iOS / Desktop / Server 也是 Stable。官方文档同时写明 CMP 是「extends Google Jetpack Compose toolkit for Android by supporting additional target platforms」，并**与 Jetpack Compose 共享同一个 Compose 编译器与运行时、同一套 API**。→ 迁移不改变 Compose 编程模型：@Composable / remember / Modifier / LazyColumn 语义不变，学习成本≈0。
2. **统一 @Preview**（CMP 1.10.0，2026-01-13）：三个分散的 @Preview 注解收敛为 androidx.compose.ui.tooling.preview.Preview，可在 commonMain 写预览，旧注解进入弃用并给 IDE quick-fix。对「每个细节自己设计」的栈View 是实打实的效率项。
3. **Navigation 3 与 Compose Hot Reload**（CMP 1.10.0）：Nav3 在非 Android 目标可用；Hot Reload 转为稳定并内置。栈View 现在用自写状态机导航（StackViewApp.kt 的 open 状态 + BackHandler），若未来要多端，Nav3 提供一个官方对齐方案。
4. **资源系统跨平台化**：Res.string / Res.font / Res.getUri() 让资源引用脱离 R 类，这是「共享 UI」能真正编译通过的前提；官方文档把 Resources、Navigation、ViewModel、Paging、ConstraintLayout 列为「签名含 android.*/androidx.* 但可跨端」的那一类。
5. **JetBrains 五年持续投入**：2026-12-14 官方博客原句「Today, Compose Multiplatform is stable on Android, iOS, and desktop」，并同步发布 1.13.0。不是玩具项目。
6. **发版节奏规律、可预期**：CHANGELOG 显示 1.12.0（2026-08）、1.12.1/1.12.2（2026-09/10）、1.13.0（2026-12）、1.14.0-alpha01（2026-12-17）——约每季一个 minor，alpha/beta/rc 齐备，可以按固定窗口规划升级。
7. **风险隔离友好**：逻辑已由 Rust JNI（CoreBridge → stackview-core SQLite library.db）共享，CMP 只在 UI 层叠加，**不会动到 library.db / imported / cache 三区分离与线程纪律**，也不会动 §2.6 的 BitmapRegionDecoder 长图硬规则（它必须留在 androidMain）。

### 适用场景（CMP 真正划算的形态）
- 存在**第二个 UI 消费端**，且该端是 iOS / JVM 桌面 / Web(Wasm)；
- UI 以通用组件与排版为主，平台特化集中在少数几个屏；
- 团队接受跟随 JetBrains 版本节奏（每个 minor 都有 breaking change + 工具链抬升）；
- 没有大规模 android.graphics 自绘。

栈View 四条全部不满足。

---

## 3. 硬伤（3 条，逐条给证据）

### 硬伤 1：共享 UI 在本项目「零消费端」，收益结构性归零
- 事实：栈View **无 iOS 目标**；Windows 端按 AGENTS §3 红线定为 Win32/Direct2D/DirectWrite（ADR-0003），而 CMP 的桌面目标在官方稳定性表里明确写作 **Desktop (JVM)**（JVM + Skia）——两者技术栈不通用，**CMP 服务不到 Windows 端**（此条为「E2 官方表 + AGENTS 红线」的推断链，已在 §6 标注）。
- 结论：commonMain 的 UI 只被 Android 消费，而 CMP 的 Android 目标在 API 与运行时上等同于 Jetpack Compose。迁移换来的是「多一层插件 + 多一套资源 API」，不是「多一个平台」。
- 这属于**架构性无收益**，不是配置问题，无法通过努力弥补。

### 硬伤 2：强绑更新工具链，把风险从「UI 代码」扩散到「整条构建链」
- CMP **1.13.0**（2026-12-01）迁移说明逐字：The minimum supported SDK is raised to 24 / **compileSdk 37.1 is required** / Kotlin version has been upgraded to **2.4.20**（k/native 最低 2.4.0，k/js 与 k/wasm 最低 2.4.20）。
- CMP **1.14.0-alpha01**（2026-12-17）破坏性变更逐字：Projects with Android target **require AGP 9.4, Gradle 9.6** and the latest IntelliJ IDEA 2026.3.1 (or Android Studio Quail 4 | 2026.1.4 Patch 1)（PR #3649）。
- 栈View 现状：Kotlin 2.3.20 / AGP 9.0.1 / Gradle 9.1.0 / compileSdk 36，且 assembleDebug + lintDebug 刚刚转绿。
- 后果：采用 CMP 1.13 就要 Kotlin 2.4.20 + compileSdk 37.1；跟到 1.14 还要 AGP 9.4 + Gradle 9.6。**当前全绿的构建链要整体重验**，而项目**没有 Android CI job**（.github/workflows/ci.yml 只有 Rust fmt / clippy / test），回归只能本地手跑——这与 AGENTS §5「先有可验证基座，再谈选型或迁移」正面冲突。

### 硬伤 3：Android-only API 墙会击穿栈View 的全部重负载代码
- JetBrains 官方《Android-only components》逐条列出只能放 androidMain 的 API：android.content.Context、LocalContext、LocalConfiguration、android.graphics.BitmapFactory 与 android.graphics.Bitmap、ImageBitmap.asAndroidBitmap()、android.app.Activity 与 setContent()、ComposeView、LocalView、Modifier.pointerInteropFilter()、Hilt。
- 栈View 最重的三块恰好全在里面：**PTQFlipper 仿真翻页**（三页 Bitmap 缓存 + Canvas 合成，PTQBookPageViewInner.kt 77KB）、**条漫长图切片**（BitmapRegionDecoder，AGENTS §2.6 强制硬规则）、**Canvas 文本分页**。
- 因此「CMP 共享 UI」在本项目只能共享外壳（书架列表、设置、空态），压不动真正决定手感与帧率的那 20%。而 AI 在这种结构里最典型的失败正是：把 LocalContext / BitmapFactory / asAndroidBitmap() 写进 commonMain → Android 变体编过，common 或未来 iOS 变体炸。
- 同类实测证据：**CMP-9547**（YouTrack，2026-01-17 建、2026-01-19 解决、9 票）——AGP 9.0.0 + com.android.kotlin.multiplatform.library 插件下，CMP 资源未打进 APK，运行时抛 MissingResourceException，附最小复现仓库。说明「CMP + 新 AGP + KMP 库插件」这一组合本身仍脆。

---

## 4. 关键证据（15 条）

### E1 · 官方文档
- 标题：Relationship between Compose Multiplatform and Jetpack Compose
- 日期：页面未标注更新日期（抓取于 2026-12-25）｜版本：CMP 1.13/1.14 时期文档
- URL：https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-multiplatform-and-jetpack-compose.html
- 关键事实：CMP「extends Google Jetpack Compose toolkit for Android by supporting additional target platforms」；「shares the Compose compiler and runtime with Jetpack Compose and uses the same APIs」；平台范围 Android / iOS / desktop / web；Jetpack Compose 由 Google 支持、CMP 由 JetBrains 支持；资源系统对比：CMP 用 Res 类，Android 用 R 类；Maps Compose 在 CMP 不可用。

### E2 · 官方文档
- 标题：Stability of supported platforms
- 日期：2025-09-10｜版本：KMP/CMP 稳定级别页
- URL：https://www.jetbrains.com/help/kotlin-multiplatform-dev/supported-platforms.html
- 关键事实：CMP UI 框架——Android Stable、iOS Stable、**Desktop (JVM) Stable**、Web(Wasm) Beta；KMP 核心技术——Android/iOS/Desktop(JVM)/Server Stable，Web(Wasm) Beta，watchOS/tvOS Beta。

### E3 · 官方发布说明（CHANGELOG 原文 + GitHub Release 页）
- 标题：Compose Multiplatform 1.13.0「Changes since 1.12.2」
- 日期：2026-12-01（release 页显示 released 01 Dec 15:12）｜版本：1.13.0
- URL：https://github.com/JetBrains/compose-multiplatform/blob/master/CHANGELOG.md ；https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0
- 关键事实：迁移说明——The minimum supported SDK is raised to 24；**compileSdk 37.1 is required**（附 build.gradle 片段）；Kotlin 升级到 **2.4.20**（k/native 最低 2.4.0，k/js 与 k/wasm 最低 2.4.20）。破坏性变更——删除 compose.web.targets(...)；Skottie 不再随核心二进制打包，需要单独加 skiko-skottie。亮点（Desktop）——支持 AppCDS 与 AOT，可显著加快启动。

### E4 · 官方发布说明（GitHub Release，Atom 时间戳）
- 标题：1.14.0-alpha01
- 日期：2026-12-17T12:31:33Z｜版本：1.14.0-alpha01
- URL：https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.14.0-alpha01
- 关键事实：破坏性变更（Android）——Projects with Android target **require AGP 9.4, Gradle 9.6** and the latest IntelliJ IDEA 2026.3.1 (or Android Studio Quail 4 | 2026.1.4 Patch 1)（PR #3649）；iOS 最低部署目标从 14 抬到 15（#3506）；atomicfu 0.28.0 → 0.33.0。

### E5 · 官方博客
- 标题：Compose Multiplatform 1.10.0: Unified @Preview, Navigation 3, and Stable Compose Hot Reload
- 日期：2026-01-13｜版本：1.10.0
- URL：https://blog.jetbrains.com/kotlin/2026/01/compose-multiplatform-1-10-0/
- 关键事实：三个分散的 @Preview 收敛为 androidx.compose.ui.tooling.preview.Preview，可在 commonMain 使用，旧注解弃用；Navigation 3 在非 Android 目标可用；Compose Hot Reload 稳定且内置。

### E6 · 官方博客
- 标题：Compose Multiplatform 1.11.0 Is Now Available
- 日期：2026-05-15｜版本：1.11.0
- URL：https://blog.jetbrains.com/kotlin/2026/05/compose-multiplatform-1-11-0/
- 关键事实：iOS 实验性原生文本输入（基于 UIView，含系统上下文菜单/Autofill）；iOS 并发渲染（1.8.0 opt-in）此时**默认开启**；非 Android 目标支持 ComposeUiTest v2，默认调度器改为 StandardTestDispatcher。

### E7 · 官方博客
- 标题：Compose Multiplatform Turns 5: Stories From the Team and the Community
- 日期：2026-12-14｜版本：CMP 1.13.0 同期
- URL：https://blog.jetbrains.com/kotlin/2026/12/compose-multiplatform-turns-5-stories-from-the-team-and-the-community/
- 关键事实：原文「Today, Compose Multiplatform is stable on Android, iOS, and desktop, and we have just released Compose Multiplatform 1.13.0」；以团队与社区案例背书五年投入。

### E8 · 官方文档
- 标题：Android-only components
- 日期：页面未标注（抓取于 2026-12-25）｜版本：CMP 1.13/1.14 时期
- URL：https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-android-only-components.html
- 关键事实：**只能留在 androidMain** 的 API 清单——android.content.Context、LocalContext、LocalConfiguration、android.graphics.BitmapFactory 与 android.graphics.Bitmap、ImageBitmap.asAndroidBitmap()、android.app.Activity 与 Activity.setContent()、ComposeView、LocalView、Modifier.pointerInteropFilter()、Hilt；签名含 android.*/androidx.* 但可跨端的——stringResource / Font / R 类、Navigation、ViewModel、Paging、ConstraintLayout、Maps、Preview。

### E9 · Issue Tracker（JetBrains YouTrack）
- 标题：CMP-9547 Compose Multiplatform resources are not packaged into the Android APK when using AGP 9.0.0 with the com.android.kotlin.multiplatform.library plugin
- 日期：创建 2026-01-17 / 解决 2026-01-19｜版本：CMP 1.10.0 + Kotlin 2.3.0 + AGP 9.0.0 + Gradle 9.2.1｜票数 9
- URL：https://youtrack.jetbrains.com/issue/CMP-9547
- 关键事实：生成的 .cvr 资源从未被拷进 APK，运行时抛 MissingResourceException；报告者附最小复现仓库。

### E10 · Issue Tracker（JetBrains YouTrack）
- 标题：CMP-4266 [Res] Font files duplicates in Android apk
- 日期：创建 2024-02-08 / 解决 2024-02-14｜版本：CMP 1.6.0-beta02
- URL：https://youtrack.jetbrains.com/issue/CMP-4266
- 关键事实：composeResource 引入的字体同时出现在 apk/font 与 apk/assets/font，造成包体重复；报告者给出 build.gradle.kts 临时规避写法。对内置霞鹜文楷 Lite 的包体控制是直接风险类型。

### E11 · Issue Tracker（未解决簇，取自 project: CMP #Unresolved 查询）
- 标题与日期：CMP-10204 Lazy initiation of Platform services for better startup performance（2026-05-16，未解决）；CMP-10245 [Android] Layout breaks and becomes unresponsive in Samsung Pop-up View (freeform window) on Android 13（2026-05-28，未解决）；CMP-6615 Android ANR for stringResource（2024-09-05，未解决）
- 版本：截至 2026-12-25 仍为 Unresolved
- URL：https://youtrack.jetbrains.com/issue/CMP-10204 ；https://youtrack.jetbrains.com/issue/CMP-10245 ；https://youtrack.jetbrains.com/issue/CMP-6615
- 关键事实：启动期平台服务仍是待优化项（直接对应「启动快 / flash」理念）；Android 自由窗口下布局崩坏且无响应；stringResource 曾引发 ANR——三条都落在「低占用 + 快」这条最高产品理念上。

### E12 · Issue Tracker（JetBrains YouTrack）
- 标题：CMP-7463 Add support for Android Lint checks for CMP
- 日期：创建 2025-01-22｜状态：未解决｜版本：CMP 1.13/1.14 无此能力
- URL：https://youtrack.jetbrains.com/issue/CMP-7463
- 关键事实：CMP 自身没有 Android Lint 检查支持。而本项目刚靠 lintDebug 修掉 5 errors / 47 warnings，Lint 是它当前唯一的静态防线。

### E13 · 官方文档（Android Developers）
- 标题：Behavior changes: Apps targeting Android 16 or higher
- 日期：随 Android 16（API 36）发布｜版本：targetSdk 36
- URL：https://developer.android.com/about/versions/16/behavior-changes-16
- 关键事实：对 targetSdk 36，R.attr#windowOptOutEdgeToEdgeEnforcement 废弃且禁用，**不能 opt-out edge-to-edge**；**预测返回默认开启，onBackPressed 不再被调用、KeyEvent.KEYCODE_BACK 不再分发**；最小宽度 ≥600dp 的显示设备上，方向 / 可调整大小 / 宽高比限制全部失效（screenOrientation、setRequestedOrientation、resizeableActivity、min/maxAspectRatio 被忽略）。这三条与 CMP 无关，是任何 Android UI 路线都必须支付的合规成本——记在此处是为了防止把「平台强制项」误算成 CMP 的锅或 CMP 的功。

### E14 · 官方文档（Android Developers）
- 标题：Performance overview（Compose）
- 日期：页面未标注（抓取于 2026-12-25）｜版本：Jetpack Compose 现行
- URL：https://developer.android.com/develop/ui/compose/performance
- 关键事实：官方性能方法论三条——用 **Release + R8** 评估、配 **Baseline Profiles**（预编译关键代码，带来更快启动与更顺交互）、理解 **stability 与 strong skipping**。本项目**无 Baseline Profile、无 Macrobenchmark 模块**，因此「flash、lite、低占用」目前只有定性说法，没有 Release 实测数据支撑（AGENTS §3.7 已自认 Windows 侧 Gate 0 未清，Android 侧同样缺证）。

### E15 · 社区 Q&A（Stack Overflow API）
- 标题：How to use Context in a compose multiplatform project?（score 14）；BackHandler on Compose Multiplatform (Android and iOS)（score 13）
- 日期：创建日期本轮未提取（仅取标题/票数，见 §6）｜版本：CMP 1.x 通行问题
- URL：https://stackoverflow.com/questions/76214540/ ；https://stackoverflow.com/questions/79340066/
- 关键事实：社区最高票的 CMP 摩擦点正是 **Context 缺位**与 **BackHandler 缺位**——后者直接对应当前项目用 androidx.activity.compose.BackHandler 的现实（CMP commonMain 没有等价物，需 expect/actual 或平台封装）。仅作旁证，不作为结论依据。

---

## 5. 最可能失败场景（3 个）

### F1 · 工具链雪崩式重验（概率最高）
引入 CMP 1.13/1.14 必须同步抬 Kotlin 2.4.20 + compileSdk 37.1（再往上还要 AGP 9.4 + Gradle 9.6）。项目刚把 assembleDebug 与 lintDebug 跑绿，且**没有 Android CI job**（ci.yml 只有 Rust 三件套），所有回归只能本地手跑。一旦撞上 CMP-9547 那一类「资源没打进 APK」，症状是运行时 MissingResourceException（构建期绿），或撞上 CMP-4266 那一类字体重复（包体膨胀，与「lite」直接对立）。门禁拦不住，模拟器上才炸。→ 违反 AGENTS §5「先有可验证基座，再谈选型或迁移」。

### F2 · AI 在 commonMain 写 Android 代码，或被迫双份实现
把 UI 搬进 commonMain 后，AI 面对「条漫长图切片 / PTQ 三页 Bitmap 合成 / Canvas 文本分页」时最省力的写法就是把 BitmapFactory、asAndroidBitmap、BitmapRegionDecoder 直接写进 commonMain——Android 变体能编过，测不出来。等到真加 iOS 目标即全面崩（facts 里已列为 CMP 的已知 AI 失败模式）。更现实的次生失败：为了绕开这堵墙，AI 会写出 expect/actual 双份解码与翻页实现，等于把 77KB PTQ 移植与切片逻辑**维护两遍**，直接吃掉 50/50 双内容与「每个细节自研」的预算。

### F3 · 收益被外壳化，理念却多背一层耦合
CMP 在本项目能共享的只有书架列表 / 设置 / 空态这类外壳；决定手感与帧率的自绘 20% 必须留在 androidMain，CMP 无法优化它。同时 CMP 没有 Android Lint 检查支持（CMP-7463 未解决）、没有 Baseline Profile 的官方量化收益（官方只给定性表述），项目又无 Macrobenchmark——迁移后「flash、lite、低占用」**仍然不可证**，却多了插件层与版本耦合。这是「花了迁移成本，换来同一份不可验证状态」。

---

## 6. 证据缺口（如实列出）

1. **Google 对 KMP 的官方站位原文未取到**：developer.android.com/kotlin/multiplatform 抓到页面外壳，但与「官方推荐 KMP 共享逻辑」相关的正文段本轮未完整提取（页面为 JS 渲染的大导航壳）。→ 未检索到可引用官方原句。
2. **Baseline Profile 的量化收益数字未取到**：官方 Compose 性能页只有「预编译关键代码带来更快启动与更顺交互」的定性表述，未给「Compose 应用启动改善 X ms」的官方具体数据。→ 未检索到。
3. **16 KB 页对齐的 Play 截止时间原文未定位**：Support 16 KB page sizes 页面已抓取，但未在正文中命中强制时间点原句。→ 该截止日期本轮未检索到可引用原文；且该风险属 Rust .so / NDK 侧，不是 CMP 路线本身。
4. **CMP 在「重度自绘 / Canvas 密集」场景无官方或第三方基准**：官方 Hero benchmark 页面未覆盖 CMP Android 自绘路径。→ 未检索到。
5. **Stack Overflow 两条仅取到标题与票数**：未提取回答正文与创建日期（API 返回体本轮只解析了 score/title/link）。→ 仅作旁证。
6. **未检索到 CMP 官方对「只有 Android 单端时该不该用 CMP 而非 Jetpack Compose」的明确表态**——官方文档全部以「多平台」为前提展开，这个沉默本身即是判据。
7. **GitHub REST API 经代理触发限流**（返回 rate limit exceeded，出口 IP 段共享），故 Release 列表改用 Atom feed 与 CHANGELOG 原文获取，未使用 API 数据。不影响结论：版本号、日期、迁移说明均取自原文页面。
8. **「CMP Desktop 是 JVM+Skia、服务不到 Win32/Direct2D」属推断**：依据是 E2 官方表把桌面目标写作 Desktop (JVM) + AGENTS §3 红线（Windows 走 Win32/Direct2D/DirectWrite）。未检索到一句「CMP 不能用于 Win32 原生窗口」的原文（因为该问题本身不成立），此处明确标注为推断链。

---

## 7. 对 StackView 的针对性判断

### 7.1 裁定：**不迁移到 CMP**，保持 Jetpack Compose。
四条决定性理由：
1. **无第二消费端**：无 iOS 目标；Windows 是 Win32/Direct2D，不是 JVM/Skia；CMP Desktop 服务不到它。
2. **「共享逻辑」卖点已被 Rust JNI 吃掉**：CoreBridge → stackview-core → library.db 已经是跨端共享内核，CMP 在此之上没有新增共享面。
3. **Android 上 CMP ≈ Jetpack Compose**：同一编译器、同一运行时、同一套 API（E1）；差异只有资源系统（Res vs R）与一层 Gradle 插件。零能力增益、零性能增益。
4. **重负载全在 Android-only 区**：PTQ 翻页、BitmapRegionDecoder 切片、Canvas 分页都在 E8 的「只能 androidMain」清单里，CMP 优化不到。

### 7.2 把 CMP 想解决的问题用更便宜的手段解决（建议按序）
1. **可验证性优先（对本题权重最高）**：补一个 Android CI job（assembleDebug + lintDebug + 单测），再补 Baseline Profile / Macrobenchmark 模块。这两件事对「flash、lite、启动快」的贡献远大于换 UI 工具链，且不引入任何版本耦合。
2. **架构卫生**：PrototypeApp.kt（170KB 脚手架）按 M2.3 退役进 feature.*；TextReaderScreen 的章节/书签列表补 key；_state.value= 批次改 update{}（已在做）。这些是「AI 稳定性」的真实抓手。
3. **吸收 CMP 的心智但不引依赖**：统一 @Preview 的写法、Nav3 的建模思路可以借鉴；导航仍用自写状态机（项目已无 Navigation 依赖，迁移代价大于收益）。

### 7.3 迁移路径（仅当触发条件成立时才启动）
**触发条件**：iOS 或 JVM 桌面成为已立项的真实目标，且有一名能长期跟 JetBrains 版本节奏的维护者。二者缺一，不启动。

**第一步（不引 CMP，先做结构准备）**：把 commonMain 的定位限定为「与 UI 无关的纯模型 + 纯外壳组件」；业务与 I/O 严格守在 Rust JNI / Repository 边界；把 PTQ 翻页、切片、分页抽成平台接口（expect/actual 或接口 + 注入），Android 实现原样保留不动。
**第二步（引入 CMP 插件，只搬外壳）**：把书架 / 设置 / 空态这类外壳 Compose 代码搬进 commonMain，接 CMP Gradle 插件；此时必须同步抬 Kotlin / AGP / Gradle / compileSdk 到当期 CMP 要求，**并在 CI 里加一条「APK 内 Res 资源存在性」断言**（防 CMP-9547 型回归）与「字体只出现一份」断言（防 CMP-4266 型回归）。
**第三步（新端从零写，不复用自绘）**：iOS 端的翻页与长图切片用 Skia 重写，不幻想复用 Android 的 Bitmap/Canvas 实现；外壳组件复用，手感层重做。

**回滚闸门**：第一步之后若无法给出「Android 侧零体积增量、零帧率回退」的 Release 实测，立即停在第一步，不引插件。

---

## 8. 方法学声明
- 所有外网请求均经 http://127.0.0.1:10808（curl -x），先探测端口在听（连接成功）再抓取；未出现超时，未把任何超时当作「网站不可用」。
- 全文事实均来自上述 15 条一手证据的原文抓取；推断仅在 §6 第 8 项与 §3 硬伤 1 中显式标注。
- 未修改 E:/MangaStack 任何文件；本报告为唯一落盘产物（E:/tools/scratch/stack-audit/android-cmp-builder.md），中间抓取原文存于同目录 raw-*.txt / raw2-*.txt … raw7-*.txt。
