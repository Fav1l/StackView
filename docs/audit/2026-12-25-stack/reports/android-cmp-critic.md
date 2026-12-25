# StackView 安卓技术栈审计 · 反方报告（Android 视角）

**审计对象**：Kotlin Multiplatform（KMP）+ Compose Multiplatform（CMP）路线
**审计角色**：独立子代理 · 反方（专找已知缺陷、失败案例、迁移陷阱、跨层归因差异）
**日期**：2026-12-25  **事实基线**：E:/tools/scratch/stack-audit/android-facts.md（主代理核实）
**检索纪律**：全部外网访问经 http://127.0.0.1:10808 代理（curl -x 实测 200 后开始）；共 14 次一手检索（GitHub API/Releases、Android Developers、JetBrains Help、kotlinlang.org、Stack Exchange API）。

---

## 一、结论先行（反方立场）

1. **CMP 对 StackView 的 Android 端收益接近 0，对风险面的扩大接近全部。** 本仓 Android 端已经是纯 Jetpack Compose（AGP `com.android.application` 单模块），CMP 只是把同一套 Compose API 换一个发布方（JetBrains），在 Android 上落到 `androidx.compose.*`。采用 CMP 不会让 Android 更快、更小、更好写；它唯一的收益是「未来 iOS 复用 UI」，而事实文件明确写着**当前无 iOS 目标**。
2. **Windows 端与 CMP 正面冲突。** AGENTS 红线是 Win32/Direct2D/DirectWrite 原生自绘、拒绝「跨平台模拟 UI」。CMP 的 desktop 目标是 JVM + Skiko 自绘，与本仓 `apps/windows` 的 D2D 渲染栈是两套东西。若为「三端共享 UI」引入 CMP desktop，等于踩红线；若只共享非 UI 层，Rust `stackview-core` 已经把那层吃了。**KMP 的边际价值只剩「未来 iOS 的 UI 复用」，而 iOS 目前不存在。**
3. **反方最该盯的那类失败，在本仓当前形态下不是「iOS 构建失败」，而是「跨平台幻觉债」。** AI 在纯 Android 工程里会提前生成「看起来像共享层」的代码——把 `Context` 塞进 ViewModel、Repository 直接吃 `Context`、自造半成品 expect/actual 抽象、`R.string` 硬编码进 UI 层。这类代码 Android 全绿，将来真做 KMP 时要整层重写。
4. **真正的可验证性缺口是 CI。** `.github/workflows/ci.yml` 只有 Rust 的 fmt/clippy/test，没有 Gradle job；没有 Baseline Profile / Macrobenchmark。AGENTS §5 的「CI 门禁」纪律在 Android 侧目前**未被落实**——所以任何「Android 侧已稳定」的宣称都缺一条自动化证据。
5. **CMP 的 iOS「Stable」是 API 稳定性承诺，不是成熟度等价。** 官方把 iOS 列为 Stable（2025-09-10 页面），但同一份生态资料里，Apple 平台资源读取的空值缺陷到 2026-10 仍然 open（#5748），iOS 渲染后端到 2026-11 还在加「可切换后端」能力（#5803）。对「低占用、帧稳定、长图切片」这种硬指标产品，Stable 标签的说服力有限。

---

## 二、9 维度自评分（反方口径，满分 10 折算权重）

| 维度 | 权重 | 反方得分 | 加权 | 扣分理由（反方证据） |
| --- | --- | --- | --- | --- |
| 产品目标匹配 | 20 | 5.5 | 11.0 | Android 端零收益（已是 Compose）；Windows 端与 D2D 红线冲突；PTQFlipper（Canvas/Bitmap 重度）不可进 commonMain，共享 UI 叙事在阅读器核心页破产 |
| 实际性能 | 15 | 5.3 | 8.0 | Android 侧不劣化；但无 Baseline Profile/Macrobenchmark（官方称典型 30% 收益），iOS 侧有公开的内存/CPU 失控与卡顿史（#4912/#2283） |
| AI 生成/调试稳定性 | 20 | 4.5 | 9.0 | 训练数据以 Android-only 为主：`LocalContext`/`R.string`/`Room.databaseBuilder(context)`/`androidx.navigation` 是 commonMain 头号杀手；AGP 9/10 的 DSL 变更是 2026 新知识，模型必然滞后 |
| 生态与文档 | 7 | 4.5 | 4.5 | 文档齐全（JetBrains Help 有资源/平台稳定性专页），但 Room3 仍 3.1.0-rc01、CMP 最新为 1.14.0-alpha01、Apple 资源缺陷未收口 |
| 部署依赖 | 6 | 3.7 | 4.0 | Android 部署无变化（APK + jniLibs .so）；KMP 化需 Xcode/macOS 才能验证 iOS，本机是 Windows，**部署链路无法闭环** |
| 可验证性 | 15 | 3.3 | 5.0 | 无 Android CI job、无 iOS runner、无性能基线；lint `abortOnError` + Deprecation/NewApi 提级是唯一亮点但只覆盖 Android |
| 长期维护 | 9 | 3.9 | 5.0 | CMP 1.13 强制 Kotlin 2.4.20（#3426）、Skottie 移出 core（#3234）、删 renderNodeLayers flag（#3213）；AGP 10（2026 下半年）移除 KMP 用的旧 library API |
| 已知缺陷 | 4 | 2.0 | 2.0 | 应用侧：TextReader 列表 `items(count)` 无 key、`_state.value=` 竞态批量整改中；框架侧：iOS 历史崩溃/卡顿 issue 虽 closed 但说明成熟度 |
| Play 政策合规 | 4 | 3.0 | 3.0 | targetSdk 36 已达标（2026-08-31 起强制 36）、edge-to-edge 已启用、预测返回已声明；需持续跟随 API 37 |
| **合计** | **100** | — | **51.5 / 100** | 结论：**有条件可用、但当前不该走**（无 iOS 目标时纯属负担） |

> 反方声明：上述分数是「把这条路线当唯一方案」的打分，不是「CMP 很烂」。CMP 对 Android-only 应用是纯负担，对真要上 iOS 的团队才是投资。

---

## 三、关键证据（15 条一手）

### E1｜官方文档（JetBrains Help）
- 标题：Compose Multiplatform 支持平台与稳定性等级（Supported platforms / Stability levels）
- 日期/版本：页面标注 2025-09-10，对应 CMP 1.8–1.13 时期
- URL：https://www.jetbrains.com/help/kotlin-multiplatform-dev/supported-platforms.html
- 关键事实：CMP UI 框架稳定性为 **Android Stable / iOS Stable / Desktop(JVM) Stable / Web(Wasm) Beta**；KMP 核心 Android/iOS/Desktop/Server Stable，watchOS/tvOS Beta。官方定义 Stable = 「可在最保守场景使用」，破坏性变更只能在该版本弃用公告后 2 个版本实施。
- 反方解读：iOS 的 Stable 是「API 不随便炸」，不等于「与 Android 同等成熟」。官方 Stability 表本身就是最好的反向证据——同一份文档里 Web 仍是 Beta，而 CMP 的 iOS 渲染后端到 2026-11 还在演进（见 E12）。

### E2｜发布说明（GitHub Releases）
- 标题：Compose Multiplatform 1.13.0
- 日期/版本：2026-12-01 · 1.13.0（当前最新 stable）
- URL：https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0
- 关键事实（Migration Notes 原文）：Kotlin 升级到 **2.4.20**，k/native 最低 **2.4.0**，k/js 与 k/wasm 最低 2.4.20（#3426）；**Skottie 不再打进 Skiko core**，需要另加 `org.jetbrains.skiko:skiko-skottie`（#3234）；删除 `ComposeUiFlags.useLegacyRenderNodeLayers`（#3213）；Gradle 插件删除 `compose.web.targets(...)`（#5685）。
- 反方解读：CMP 版本与 Kotlin 版本**强耦合且链式**。一次 CMP 升级会拖出 Kotlin 升级、Skiko 依赖重排、编译期 flag 删除三件事——这正是 AI 最不擅长处理的「跨层连锁迁移」。

### E3｜发布说明（GitHub Releases）
- 标题：1.14.0-alpha01
- 日期/版本：2026-12-17 · 1.14.0-alpha01
- URL：https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.14.0-alpha01
- 关键事实：CMP 在 2026-12-17 的最新发布是 **alpha**，说明 1.x 线仍在活跃重构；稳定版本仍为 1.13.0（16 天前）。
- 反方解读：把产品地基押在一个「每 2 周一次 minor、破坏性变更随 minor 走」的框架上，与 AGENTS「不赶进程、要达到完美、地基不能带缺陷」是同一件事的两面：要么锁版本，要么持续付迁移税。

### E4｜官方文档（Android Developers · AGP 9.0 发布说明）
- 标题：Android Gradle plugin 9.0 release notes
- 日期/版本：AGP 9.0（本仓当前使用 9.0.1）
- URL：https://developer.android.com/build/releases/past-releases/agp-9-0-0-release-notes
- 关键事实（原文摘录）：「`org.jetbrains.kotlin.android` 插件与内置 Kotlin 的新 DSL 不兼容」；「在同一个 Gradle subproject 里同时使用 `org.jetbrains.kotlin.multiplatform` 与 `com.android.library` / `com.android.application` 与新 DSL 不兼容」；「新的 KMP 集成**不支持** KMP 与 Android Application 插件同 subproject，迁移方式是把 Android app 抽到独立 subproject」。
- 反方解读：**AI 最爱的标准写法在 AGP 9 直接不成立**。本仓现在是单模块 `:app` + `com.android.application`（已核实 `settings.gradle.kts` 只有 `include(":app")`），一旦 KMP 化就必须拆模块 + 改 DSL，而这正是模型最可能凭旧记忆写错的地方。

### E5｜官方文档（Android Developers · KMP 库插件）
- 标题：Set up the Android Gradle library plugin for KMP
- 日期/版本：AGP 8.12.0+ / 9.x，提及 AGP 10.0（2026 下半年）移除旧 API
- URL：https://developer.android.com/kotlin/multiplatform/plugin
- 关键事实：`com.android.kotlin.multiplatform.library` 是官方唯一支持给 KMP library 加 Android target 的插件；继续用 `com.android.library` 走 KMP 依赖的是**已弃用 AGP API**，AGP 9.0 起需 opt-in，**预计 AGP 10.0（2026 下半年）移除**；`androidLibrary{}` 自 **AGP 9.1.0-alpha09** 弃用，8.12.0 起改用 `android{}`；新插件只认 `src/androidMain`、`src/androidHostTest`、`src/androidDeviceTest`，不再认 `src/main`。
- 反方解读：迁移不是「加个插件」，而是**目录全挪 + DSL 全换 + 插件换名**三件套。AI 生成代码时若沿用 `src/main`，会得到「文件存在但没被编译」的静默失败——比报错更贵。

### E6｜官方文档（Android Developers · Android 16 行为变更）
- 标题：Behavior changes: apps targeting Android 16 (API level 36)
- 日期/版本：Android 16 / API 36（本仓 targetSdk = 36）
- URL：https://developer.android.com/about/versions/16/behavior-changes-16
- 关键事实：targetSdk 36 后 `windowOptOutEdgeToEdgeEnforcement` **弃用且失效**（无法退出 edge-to-edge）；**smallest width >= 600dp 的屏幕上，方向、可调整大小、宽高比限制全部不再生效**；**预测返回默认开启：`onBackPressed` 不再被调用，`KeyEvent.KEYCODE_BACK` 不再分发**，只能改用受支持的返回 API，或临时设 `android:enableOnBackInvokedCallback="false"` 退出。
- 反方解读：这三条都已被本仓踩到边界——`enableEdgeToEdge()` 已启用（正确）；manifest 已 `enableOnBackInvokedCallback="true"`（正确，见 §九纠错）；但 `MainActivity` 仍重写 `onKeyDown/onKeyUp` 拦音量键，一旦将来有人顺手加 `KEYCODE_BACK` 分支，在 Android 16 上会**永远不触发**。

### E7｜官方政策（Google Play）
- 标题：Target API level requirements for Google Play apps
- 日期/版本：政策页，2026-08-31 生效条款
- URL：https://support.google.com/googleplay/android-developer/answer/11926878
- 关键事实：「Starting August 31, 2026: New apps and app updates must target Android 16 (API level 36) or higher」。
- 反方解读：本仓 targetSdk 36 已达标（合规项拿分），但这是**每年一次的硬性追赶**，叠加 E6 的行为变更，意味着「升级 targetSdk」= 一次真实的适配合约，AI 很难在无设备验证下判断 edge-to-edge / 预测返回是否已经真适配。

### E8｜官方文档（Android Developers · Room KMP）
- 标题：Use Room in a Kotlin Multiplatform project
- 日期/版本：androidx.room3 **3.1.0-rc01** / androidx.sqlite 2.7.1
- URL：https://developer.android.com/kotlin/multiplatform/room
- 关键事实：Room KMP 需要 **KSP 按 target 分别注册**（`kspAndroid` / 各 Apple target）；Android 侧 `Room.databaseBuilder` 必须用 `context.applicationContext` + `getDatabasePath` 拼绝对路径，**iOS 侧必须用 `NSFileManager` 拼 `NSDocumentDirectory` 路径**并 `@OptIn(ExperimentalForeignApi)`；推荐 `androidx.sqlite:sqlite-bundled` 避免各平台 SQLite 实现不一致；`sqlite-wrapper` 仅 androidMain 可选。
- 反方解读：这条是「AI 生成 Android-only Room 代码」的**机制性证据**：同一个 `databaseBuilder` 在 Android 吃 `Context`、在 iOS 吃路径字符串，**签名不同**。AI 写出的 Android 版在 `androidMain` 编译通过、在 `commonMain` 编译失败、在 iOS 侧运行崩溃——三种失败模式，Android 只有第一种会被看见。

### E9｜官方文档（JetBrains Help · CMP 资源）
- 标题：Compose Multiplatform resources
- 日期/版本：CMP 1.13 文档
- URL：https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-multiplatform-resources.html
- 关键事实：资源缺失「**在所有平台上都是 error**」，仅 web 的 `painterResource()`/`stringResource()` 给空占位；**iOS 与 web 上 `Res.getUri()` 不校验资源是否存在**；大 raw 文件（长视频等）**流式读取尚不支持**。
- 反方解读：`R.string.*` / `R.drawable.*` 是 Android-only，CMP 必须换成生成式 `Res.string.*`。本仓 UI 里有大量中文字面量（暂未走资源），一旦 KMP 化又被 AI 改成 `R.string`，就是「Android 绿、iOS 红」的最短路径。另：**长图/大文件流式读取尚不支持**这条，对 StackView 的条漫长图切片路线是直接命中（好在长图解码在 Android 侧用 `BitmapRegionDecoder`，本来就是 Android-only）。

### E10｜Stack Overflow
- 标题：RoomDatabaseConstructor on KotlinMultiplatform has no corresponding expected declaration
- 日期/版本：2024-08-11 · 分数 14 · 5 个答案 · 已采纳
- URL：https://stackoverflow.com/questions/78858784/roomdatabaseconstructor-on-kotlinmultiplatform-has-no-corresponding-expected-dec
- 关键事实：Room KMP 的编译器生成器需要 `@ConstructedBy` + expect/actual 配对声明，缺失时编译期报「no corresponding expected declaration」；真实开发者在此卡住并需要 5 个答案才收敛。
- 反方解读：这是「AI 生成 Android-only Room 代码」的**第一手社区失败案例**。报错信息只说「缺 expected 声明」，不提「你在多平台工程里」，归因成本高。

### E11｜Stack Overflow
- 标题：How to use Context in a compose multiplatform project?
- 日期/版本：2023-05-10 · 分数 14 · 4 个答案
- URL：https://stackoverflow.com/questions/76214540/how-to-use-context-in-a-compose-multiplatform-projeect
- 关键事实：`LocalContext` 是 Android-only；CMP 需要 expect/actual 抽象或依赖注入把平台能力传进来。
- 反方解读：与本仓现状直接相关——`MainActivity` 里 `CoreBridge.init(applicationContext)` 是 Android 写法。若将来把这行搬进 commonMain，就会命中此坑。

### E12｜GitHub Issue（JetBrains/compose-multiplatform）
- 标题：Fix empty resource reads on Apple platforms（#5748）
- 日期/版本：2026-10-07 创建 · 状态 **open**（同题 PR #5790 于 2026-11-05 closed）
- URL：https://github.com/JetBrains/compose-multiplatform/issues/5748
- 关键事实：Apple 平台资源读取返回空值，2026-10 仍处于 open；修复 PR 一个月后才合入。
- 反方解读：在「iOS Stable」标签之下，Apple 平台资源栈到 2026 年底仍在收尾。资源是每个应用都用的基础件——这类缺陷说明 iOS 路径的实际成熟度低于标签。

### E13｜GitHub Issue（JetBrains/compose-multiplatform）
- 标题：Compose on iOS resulting huge memory and CPU consumption resulting in ios app crashing, phone warming and freezing（#4912）
- 日期/版本：2024-06-01 · closed
- URL：https://github.com/JetBrains/compose-multiplatform/issues/4912
- 关键事实：CMP 在 iOS 上曾出现内存与 CPU 占用失控，导致应用崩溃、设备发热卡死。
- 反方解读：对「flash / lite / 低占用」为主张的 StackView，iOS 侧的内存占用不是可选项而是产品主张。若未来上 iOS，这是必须自带压测（而不是相信框架）的维度。相关佐证：#2283「The stuttering of ComposeUI on iOS Device」（2022-08-31，closed）。

### E14｜Stack Overflow
- 标题：MissingResourceException in iOS app with Kotlin Multiplatform library
- 日期/版本：2024-03-22 · 分数 20 · **0 个答案**
- URL：https://stackoverflow.com/questions/78205433/missingresourceexception-in-ios-app-with-kotlin-multiplatform-library
- 关键事实：高票但零答案，Apple 平台 KMP 资源加载故障缺少社区答案。
- 反方解读：「高票零答」是生态成熟度的典型负信号：遇到这类问题只能靠自己读框架源码。

### E15｜Stack Overflow
- 标题：BackHandler on Compose Multiplatform (Android and iOS)
- 日期/版本：2025-01-08 · 分数 13 · 3 个答案 · 已采纳
- URL：https://stackoverflow.com/questions/79340066/backhandler-on-compose-multiplatform-android-and-ios
- 关键事实：`androidx.activity.compose.BackHandler` 是 Android-only；跨平台返回需用 CMP 自 1.8 起提供的 multiplatform `BackHandler`/`PredictiveBackHandler`（CMP 1.8.0 release notes #1778）。
- 反方解读：本仓当前有 **7 处** `androidx.activity.compose.BackHandler` 调用点（已 grep：PrototypeApp ×4、TextReaderScreen ×2、StackViewApp ×1，含行号）。KMP 化时这些全部要迁到 CMP 版；迁移不会报编译错（Android 就是 androidx），只会在 iOS 上表现为「返回手势无效」——**运行时缺陷，编译期不可见**。

### 补充证据（次要，支撑判断）
- 官方文档 kotlinlang.org《Debugging Kotlin/Native》 https://kotlinlang.org/docs/native-debugging.html ：K/N 生成 DWARF2，LLDB/GDB 把 Kotlin **识别为 C89**（DWARF5 前无 Kotlin 类型标识）；Apple 平台 release 默认产出 `.dSYM`，**非 Apple 平台需 `-Xadd-light-debug`** 把调试信息塞进二进制。→ iOS 崩溃符号化依赖 Xcode 自动定位 .dSYM，**Windows 开发机无法闭环**。
- 官方文档 Android NDK《ndk-stack》 https://developer.android.com/ndk/guides/ndk-stack ：`ndk-stack -sym <未 strip 的 .so 目录>` 把地址还原为 `文件:行`；Google Play Console 用同一工具符号化 native 崩溃；粘贴 trace 必须保留 `*** *** ***` 首行。
- GitHub Issue #5803「Allow switching the rendering backend on iOS」2026-11-20 closed https://github.com/JetBrains/compose-multiplatform/issues/5803 ：iOS 渲染后端仍在新增可切换能力。
- Stack Overflow Q78594060「Unresolved reference: LocalContext in Composable function」2024-06-07 https://stackoverflow.com/questions/78594060/unresolved-reference-localcontext-in-composable-function ：同坑第二手复现，错误信息不含「多平台」线索。
- Stack Overflow Q70824362「nav_graph argument error due to ModelClass is not a Serializable or Parcelable in KotlinMultiplatform App」2022-01-23 https://stackoverflow.com/questions/70824362/nav-graph-argument-error-due-to-modelclass-is-not-a-serializable-or-parcelable-i ：Jetpack Navigation 的 nav_graph 参数机制在 KMP 下需要改型（序列化/KMP 版 Navigation）。

---

## 四、专项 A：CMP 场景下「AI 生成 Android-only 代码」的检测手段矩阵

事实前提：本仓**没有 commonMain，没有 expect/actual，没有 iosArm64/iosSimulatorArm64 target**（已 grep 全 `apps/android`，仅 `libs.versions.toml` 命中 `com.android.application`）。所以这类风险目前是**延迟的**：不是已消除，而是还没到暴露点。

| 层 | 手段 | 能抓什么 | 抓不到什么 | 现状 |
| --- | --- | --- | --- | --- |
| L0 文本/AST 扫描 | 对 `src/commonMain/**/*.kt` 做禁用符号白名单 grep：`LocalContext`、`R.string.`、`R.drawable.`、`android.content.Context`、`androidx.activity.compose.BackHandler`、`androidx.navigation`、`androidx.room`、`android.util.Log`、`System.loadLibrary`、`java.` | AI 最常写的 10 类 Android-only 符号，秒级反馈 | 别名导入、间接封装、字符串反射 | **未实现** |
| L1 依赖集断言 | 断言 `commonMain` 依赖只允许 kotlinx / compose-multiplatform / 自研 core；`androidx.*` 只允许出现在 `androidMain` | AI 在 commonMain 里 `implementation("androidx.room:room-runtime")`（链接期才炸） | 传递依赖 | **未实现** |
| L2 编译/链接门禁 | CI 跑 `:shared:compileKotlinIosArm64` 或 `linkDebugFrameworkIosArm64`（需 macOS runner） | 唯一有证明力的门禁：真编译失败 | 运行期缺陷（返回手势失效、资源空值） | **未实现**（ci.yml 只有 Rust） |
| L3 expect/actual 完整性 | 断言 `expect` 数量与各 target 的 `actual` 数量对齐；对 `-Xexpect-actual-classes` 告警提级 | 半成品抽象（AI 最常造） | 语义错误 | **不适用**（无 KMP 模块） |
| L4 运行期 smoke | iOS 模拟器跑一次：进入阅读器 → 返回手势 → 打开资源 → 切章节 | 编译期查不出的 CMP 特有缺陷（E9/E15） | 需真机/模拟器与 macOS | **无 macOS** |

**关键判断（反方）**：检测手段与「是否真做 KMP」是同一决策。**当前 0 条生效**，而「Android 编译通过」在多平台工程里**不具任何证明力**——E8（databaseBuilder 签名不同）、E15（BackHandler 为 Android-only）都证明了同一件事：Android 变体绿是必要条件，永远不是充分条件。若走 KMP，L2 必须在 `ci.yml` 里以 macOS runner 落地，否则「iOS 可编译」就是 AGENTS §5 明确禁止的**未经验证的宣称**。

---

## 五、专项 B：跨层 crash 归因与符号化差异（Android vs Rust JNI vs iOS）

本仓是三到四层栈：**Kotlin/Compose UI → JNI 边界（`NativeCore.kt` 的 `System.loadLibrary("stackview_core")`）→ Rust `stackview-core`（SQLite）→ Android 平台 API**。

1. **Android 侧（现状，链路最短）**
   - Kotlin 崩溃：R8 混淆后需 `mapping.txt` 才能还原（release 已 `isMinifyEnabled = true`）。
   - Native 崩溃：`libstackview_core.so` 的地址需用 `ndk-stack -sym <未 strip 目录>` 还原（E：ndk-stack 文档），Play 需上传 native debug symbols；**若 jniLibs 里的 .so 是 release strip 过的，本地 `ndk-stack` 也无解**——这是最容易踩的坑（构建产物与符号目录必须成对保留）。
   - Compose 异常：栈帧大量是框架内部（Recomposer/Composition），归因需要「非法状态在哪一层被写入」的额外日志，光看栈看不出。
2. **Rust JNI 边界（当前最大盲区，需核实）**：若 `extern "C"` 入口没有 `catch_unwind`，Rust panic 跨 FFI 是 **abort**（无 Rust backtrace，只剩 SIGABRT + 寄存器快照）——这类崩溃在「跨层归因」里几乎不可诊断。事实文件未体现该防护，**标记为待核项（反方重点）**：建议在 JNI 边界统一 catch_unwind + 结构化日志（错误码 + 上下文），把「不可诊断的 abort」转成「可诊断的 Java 异常」。
3. **iOS 侧（若引入 CMP/KMP）**：K/N 编进 framework，符号化依赖 `.dSYM`（Apple 平台 release 默认生成），Xcode 自动定位；LLDB 把 Kotlin 当 C89，帧名是 mangled/优化后的 K/N 符号（E：Debugging Kotlin/Native）。**与 Android 的 `ndk-stack` + `mapping.txt` 是两套完全不同的流水线**，同一 bug 两端定位成本不对称，且 Windows 开发机无法生成/使用 dSYM。
4. **结论**：当前「Android 单端」反而让符号化链路简单可闭环；引入 iOS 会把「一个崩溃三种符号化方式」变成常态。**若真要为 iOS 做准备，第一件事不是选 UI 框架，而是把符号保留与上传做成流水线**——这是可验证性的地基。

---

## 六、最可能失败场景（3 个，按概率×代价排序）

### 场景 1｜「Android 绿、iOS 红」的延迟爆炸（概率最高）
触发：KMP 化第一步，把现有 Repository/ViewModel 或新功能搬进 `commonMain`，AI 生成 `LocalContext.current`、`R.string.xxx`、`Room.databaseBuilder(context, ...)`、`NavHost` 四件套之一。
表现：Android 变体 `assembleDebug` 成功 → 有人（或没人）认为完成 → 某天接 macOS 跑 `linkDebugFrameworkIosArm64` 一次性冒出几十条 `Unresolved reference`。
为什么本仓更容易中招：**CI 没有 Gradle job**（连 Android 变体都无门禁），Windows 上无 iOS 目标，所以从「写错」到「发现」之间的窗口是**无限长**。
缓解：L0 grep + L1 依赖断言进 CI 先跑（零成本），iOS 链接等有 Mac 再说。

### 场景 2｜AGP 9/10 + KMP DSL 迁移陷阱
触发：为 KMP 化给 `:app` 同时 apply `org.jetbrains.kotlin.multiplatform` 与 `com.android.application`（AI 的标准写法），或用 `com.android.library` 走 KMP、用 `androidLibrary{}`、把源码留在 `src/main`。
表现：AGP 9 报「new DSL 不兼容」类晦涩错误；AGP 10（2026 下半年）直接移除旧 API 后构建断裂；`src/main` 里的代码「存在但没被编译」的静默失败。
证据：E4（AGP 9 release notes 原文）、E5（KMP library plugin 文档）。
缓解：拆 `:shared`（`com.android.kotlin.multiplatform.library` + `android{}`）+ `:app`（纯 application），任何「同模块双插件」的方案直接否决。

### 场景 3｜跨层崩溃无法归因（Rust JNI 边界）
触发：Rust 侧 panic / SQLite 失败 / 图片解码越界 跨 FFI 传播；或 iOS 侧 K/N 崩溃缺 dSYM。
表现：Android 只有 `SIGABRT` + 裸地址（若 .so 已 strip 且无 `ndk-stack` 符号目录）；排查时无法区分「Kotlin 传了坏参数」「Rust 内部 panic」「JNI 签名不匹配」。
证据：ndk-stack 文档（符号化依赖未 strip .so）、Debugging Kotlin/Native（DWARF2 + .dSYM + `-Xadd-light-debug`）。
缓解：JNI 入口统一 catch_unwind → 转 Java 异常 + 错误码；release 构建保留符号目录；在 CI 里断言 `.so` 与符号成对产出。

---

## 七、证据缺口（诚实标注）

1. **未检索到量化统计**：GitHub Search API 在本环境多次返回 `403` 或 `total_count: 0`（限流 + lexical 搜索语法），无法统计「AI 生成 Android-only 代码导致 iOS link 失败」的 issue 数量。现有结论的证据类型是**机制性证据（官方文档的签名差异）+ 单点社区复现（E10/E11/E15）**，不是统计结论。**未检索到**任何「比例/百分比」类数据，本报告不编造。
2. **未检索到 Google Issue Tracker 条目**：issuetracker.google.com 需 JS/登录，经代理取不到可读正文；本报告未引用任何 Issue Tracker 编号（避免编造）。
3. **未取到工程博客正文**：Medium / ProAndroidDev 等经代理返回反爬页，**未检索到**可引用的第三方生产事故复盘（因此本报告的「生产事故」部分只有 GitHub issue 级证据，无企业级案例）。
4. **无 iOS 实测**：本机 Windows，无 macOS/Xcode，**无法实测** `linkDebugFrameworkIosArm64` 失败的真实报错原文；「iOS 构建失败」的具体错误文本属依据 E8/E10 的**推断**，不是本机实测。
5. **仓库侧待核**：JNI `extern "C"` 入口是否已有 `catch_unwind`（事实文件未体现）；release `.so` 是否 strip、符号目录是否保留；TextReader 列表 `items(count)` 无 key 的实际影响面。

---

## 八、对 StackView 的针对性判断

1. **当前不该走 KMP+CMP，理由是「没有接收方」。** 共享逻辑已由 Rust JNI 承担（`CoreBridge` → `stackview-core` → `library.db`），UI 只需 Android 一端；引入 CMP 的唯一收益是「未来 iOS 复用 UI」，而 iOS 不存在、Windows 走 D2D 原生（红线）。**这笔投资的回报方是空的。**
2. **该防的其实是「Android-only 幻觉债」，而不是 iOS 构建失败。** 事实文件里那条「CMP 下 AI 生成 Android-only 代码导致 iOS 构建失败」，在本仓当前形态下**不会发生**（没有 iOS 目标）；但它会以更隐蔽的形式发生：AI 在 ViewModel/Repository 里塞 `Context`、在 UI 里写 `R.string`、自造半成品 `expect/actual` 抽象——等真要 KMP 时整层重写。**建议的反向纪律：业务层禁止持有 `Context`/`Resources`；UI 层文案禁止走 `R.*`（当前用中文字面量反而是对的）；任何「为将来跨平台预留」的抽象一律拒绝**（违反 AGENTS「不做占位假功能」）。
3. **若有一天要上 iOS，顺序必须是「符号化流水线 → CI 链接门禁 → 才谈共享 UI」。** 先让崩溃可诊断（dSYM/ndk-stack 成对可验证），再让 `linkDebugFrameworkIosArm64` 进 CI（macOS runner），最后才允许任何 ViewModel/Repository 进 `commonMain`。反过来（先共享 UI 再补工具链）就是场景 1。
4. **PTQFlipper 是这条路线的最强反证。** `PTQBookPageViewInner.kt`（77KB）依赖 Android `Canvas`/`Bitmap`/`dispatchDraw`，三页 Bitmap 缓存 + mesh 阴影；`BitmapRegionDecoder` 条漫长图切片同样 Android-only。「共享 UI」的美好叙事会在阅读器核心页面上直接破产——**能共享的只剩壳层列表与设置页**，投入产出比极低。
5. **反方也承认的强项（避免只挑刺）**：`lint { abortOnError = true; error += setOf("Deprecation","NewApi",...) }` 是**正确的反 AI 失败模式门禁**，把「静默发运已移除 API」变成构建失败；单 Activity + 自写状态机避免了 Navigation 2/Nav3 的代际陷阱（E：事实文件「未使用 androidx.navigation」）；Rust 内核共享比 KMP 共享更彻底、更可被 `cargo test` 验证。**这三条比 CMP 更值得保留。**
6. **一句话**：KMP+CMP 不是「错的架构」，而是**「当前没有对应问题的问题解」**。评分 51.5/100 不是因为框架烂，而是因为对本仓的收益为 0、风险与迁移税为正。真要买，先买 macOS 机器与 CI 门禁，再买框架。

---

## 九、与事实文件的偏差（纠错，供主代理合并）

1. **事实文件「manifest 未声明 enableOnBackInvokedCallback」不准确。** 实测 `apps/android/app/src/main/AndroidManifest.xml:10` 为 `android:enableOnBackInvokedCallback="true"`（grep 命中）。这在 targetSdk 36 下是**正确配置**（BackHandler 走 `OnBackPressedDispatcher`，预测返回可用）。若按事实文件「未声明」去补一条 `false`，反而会**主动退回旧的返回模型**并在 Android 16 上产生行为差异。
2. **「无 iOS 目标」经核实成立**：`apps/android` 全量 grep `commonMain|expect fun|expect class|iosArm64` **0 命中**；`settings.gradle.kts` 仅 `include(":app")`；`app/build.gradle.kts` 仅 apply `com.android.application` + `compose.compiler`。→ 本报告对「AI 生成 Android-only 代码」的判定按**潜伏风险**处理，不按「已发生故障」处理。
3. **返回栈实际是 7 处 `androidx.activity.compose.BackHandler` 调用点**（PrototypeApp.kt:374/855/856/863、TextReaderScreen.kt:82/85、StackViewApp.kt:45），KMP 化时需整体迁移到 CMP 版 BackHandler（E15）。

---

## 十、检索记录（可复核）

下拉（均经 `-x http://127.0.0.1:10808`，先以 `https://www.jetbrains.com/` 探活返回 200 再开始）：
- GitHub API `repos/JetBrains/compose-multiplatform/releases?per_page=6`（Releases：1.13.0 / 1.14.0-alpha01）
- GitHub API `repos/JetBrains/compose-multiplatform/issues?state=all&per_page=100`（资源/渲染后端 issue 抽样）
- GitHub API `search/issues?q=repo:...iOS crash`（159 条，取前 10 标题）
- `https://www.jetbrains.com/help/kotlin-multiplatform-dev/supported-platforms.html`
- `https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-multiplatform-resources.html`
- `https://developer.android.com/build/releases/past-releases/agp-9-0-0-release-notes`
- `https://developer.android.com/kotlin/multiplatform/plugin`
- `https://developer.android.com/kotlin/multiplatform/room`
- `https://developer.android.com/about/versions/16/behavior-changes-16`
- `https://developer.android.com/ndk/guides/ndk-stack`
- `https://developer.android.com/topic/performance/baselineprofiles/overview`
- `https://support.google.com/googleplay/android-developer/answer/11926878`
- `https://kotlinlang.org/docs/native-debugging.html`
- Stack Exchange API `search/advanced`（CMP+iOS、LocalContext、Room KMP、navigation KMP、tagged compose-multiplatform）

失败并已排除的路径：`developer.android.com/kotlin/multiplatform/navigation`（404）、`.../agp-9-0-release-notes`（404→改用 past-releases 路径）、`kotlinlang.org/docs/multiplatform-*.html`（301 到 `/docs/multiplatform/` 新路径）、GitHub Search API（403/0，见证据缺口 1）。
