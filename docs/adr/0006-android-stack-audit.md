# ADR-0006 · Android 技术栈审计与最终决策

- 状态：Accepted（2026-12-25）
- 决策人：维护 AI（用户授权「安卓端最终架构决策权」，要求证据驱动、允许推翻重开）
- 影响范围：apps/android；共享内核 crates/stackview-core 与 Windows 壳（见 ADR-0005）不变
- 相关既有决策：ADR-0001（原生双端 + Rust 内核）、ADR-0003（M 路线）、ADR-0005（Windows 栈审计）
- 证据目录：E:/tools/scratch/stack-audit/（子代理报告、官方文档代理抓取副本、构建日志、冒烟结果）；截图与冒烟 JSON 在 E:/tools/scratch/android-smoke/

## 0. 一句话结论

**继续 Kotlin + Jetpack Compose（单 Activity + Rust JNI），不引入 KMP/CMP，不改 Flutter/RN，不重开。** 依据：Compose Multiplatform 在 Android 上与 Jetpack Compose 共享同一编译器与运行时（官方原文），对 Android 侧**零增益**；项目无 iOS 目标，逻辑已由 Rust JNI 共享；重负载（PTQ 三页 Bitmap 翻页、BitmapRegionDecoder 长图切片、Canvas 文本分页）全部落在 Compose 的 androidMain 专属 API 上，CMP 只能共享外壳。

真正的问题不是栈，是**工程纪律**——审计开始时 Android 侧无 CI、无 Baseline Profile、38 处 `_state.value =` 竞态、章节/书签列表无 key、lint 5 个 error、predictive back 未声明。这些已在本次审计中修到「可验证基座」（Android CI job + 运行时冒烟脚本全绿）。置信度 **0.82**。

## 1. 项目现状审计与关键证据

### 1.1 产品目标与硬指标

- 栈View：Android + Windows 双端原生阅读器，小说 50% / 漫画 50%（AGENTS §1.2）。
- 气质目标：flash、lite、低占用、启动快、好看、原生感、细节自研（AGENTS §1.3）；红线：原生、无 WebView 正文、拒绝跨平台模拟 UI（AGENTS §3.1）。
- 硬指标：阅读器位图缓存 ≤64 MiB、超纹理长图必须切片（AGENTS §2.6）；进度/书架/书签/设置真源在 Rust SQLite（AGENTS §2.2）。
- 目标 Android：minSdk 24、compileSdk/targetSdk 36、JVM 17；用户真机不可碰。**主验证环境 = Android Studio Emulator（AVD `stackview_api36`，API 36 / pixel_6 / WHPX）**；第三方模拟器 MuMu（1080x1920 / Android 15 / API 35 / 4096 页）**仅作 auxiliary**，不得作为唯一验证环境或最终判断。策略见 [process/android-emulator-policy.md](../process/android-emulator-policy.md)。

### 1.2 现有 Android 壳事实

| 项 | 事实 |
|---|---|
| 语言与版本 | Kotlin 2.3.20、Compose BOM 2026.03.01、AGP 9.0.1、Gradle 9.1.0、JDK 17 |
| 导航 | **无 Navigation 2、无 Nav3**：自写状态机（StackViewApp 的 open 状态）+ BackHandler + FeatureHostActivity |
| 依赖面 | core-ktx / lifecycle 2.10 / activity-compose 1.13 / compose ui·foundation·material3；**无** Room、Hilt/Koin、支付/推送/地图/相机/统计 SDK |
| 数据层 | core.bridge.CoreBridge → Rust stackview-core（SQLite library.db），无 Room |
| 规模 | 40 个 .kt、约 10,975 行；ui/prototype/PrototypeApp.kt 170KB（M1 脚手架，已冻结待退役）；PTQFlipper 5 文件整库移植（PTQBookPageViewInner.kt 77KB） |
| 重负载 | PTQ 仿真翻页三页 Bitmap 合成、条漫 BitmapRegionDecoder 切片、Canvas 文本分页 |
| 测试 | 仅 2 个单元测试文件（ComicPageIndexTest、TextAnchorTest）；无 instrumentation、无截图基线、无 Macrobenchmark |
| 构建特性 | AGP 9 内建 Kotlin（未再 apply org.jetbrains.kotlin.android），已 enableEdgeToEdge() |

### 1.3 本次审计实测（修复前 → 修复后）

| 检查项 | 修复前 | 修复后 | 证据 |
|---|---|---|---|
| :app:assembleDebug | 通过 | 通过 | android-build.log / android-build4.log |
| :app:lintDebug | **BUILD FAILED：5 errors / 47 warnings / 13 hints** | **BUILD SUCCESSFUL，0 error** | lint-results-debug.txt |
| lint 失败项 | List#removeFirst（minSdk 24 不可用）、windowLightNavigationBar（API 27）、ComponentActivity.dispatchKeyEvent（RestrictedApi ×3） | removeAt(0)；样式拆 values-v27；改 onKeyDown/onKeyUp | 同上 |
| :app:testDebugUnitTest | 未跑 | 通过 | android-unit.log |
| `_state.value =` 读改写 | **38 处**，0 处 `_state.update` | 36 处转 update {}；仅剩 2 处为加载完成时的整状态构造 | grep 结果 |
| 章节/书签列表 | items(count) 无 key、无 contentType | key = chapters[idx].index / key = bookmarks[idx].id + contentType | TextReaderScreen |
| Predictive back | manifest 未声明 enableOnBackInvokedCallback | 已声明 true | AndroidManifest.xml |
| 返回栈（模拟器实测） | 未验 | 阅读器 → 书架（第 1 次返回）→ 桌面（第 2 次返回）；logcat 有 IOnBackInvokedCallback 注册 | back-test-1/2 + logcat |
| 冷启动（MuMu 辅助环境，3 次） | 未测 | 1123ms / 908ms / 644ms（首次含 dexopt 抖动；auxiliary） | am start -W TotalTime |
| 帧表现（gfxinfo，滚动 3 次后） | 无数据 | 124 帧、janky 0（0%）、p50/p90/p95 5ms、p99 10ms、Missed Vsync 0 | dumpsys gfxinfo |
| 内存（meminfo） | 无数据 | TOTAL PSS 104,795KB（≈102MB）/ RSS 190,716KB | dumpsys meminfo |
| 运行时冒烟 | 无脚本 | tools/verify_android_smoke.py **14/14 全 true（AVD `stackview_api36`，primary）**：环境分类/安装/启动/书架/自播种/阅读器/无 FATAL/返回栈/16KB 对齐 | smoke-summary.json |
| 16 KB 页大小 | 未验 | arm64-v8a 与 x86_64 的 libstackview_core.so 全部 LOAD 段对齐 **0x4000**（llvm-readelf -lW） | smoke-summary.json / so_align |

### 1.4 CI 基座（先于选型结论，用户硬约束）

- .github/workflows/ci.yml 新增 android job（ubuntu-latest：JDK 17 + Android SDK → :app:assembleDebug :app:lintDebug :app:testDebugUnitTest，失败时上传 lint 报告），并并入 ci-gate 的 needs 与断言。
- app/build.gradle.kts 新增 lint 块：abortOnError = true，error += setOf(Deprecation, NewApi, RestrictedApi)——**弃用与 API 级别误用按错误处理**（这正是 AI 在 Compose 上最常见的静默失败形态），不做全量 warningsAsErrors 掩盖噪音。
- tools/verify_android_smoke.py 把本次手工实测固化为可重复门禁：拒绝非模拟器序列号（用户真机红线）、force-stop 掌阅、安装、冷启动计时、书架/阅读器截图体积断言、ComicReader: restored 日志断言、两次返回键落点断言、FATAL EXCEPTION 断言、.so 16KB 对齐断言；输出 smoke-summary.json。
- 本地等价验证：assembleDebug + lintDebug + testDebugUnitTest 全绿；冒烟脚本 12/12 通过（ok: true）。GitHub Actions 实际执行仍需仓库有远端后首次确认（当前无 remote，与 ADR-0005 同一缺口）。

## 2. 子代理调研摘要（建设者 / 反方分开）与交叉验证

按用户要求每条路线拆建设者与反方两个独立子代理，互不可见。报告全文在 E:/tools/scratch/stack-audit/。

### 2.1 A. Kotlin + Jetpack Compose（现状）

**建设者（android-compose-builder.md，加权 8.09/10）**

- 官方定位：Compose 是 Android 推荐现代工具包（Compose-first 博客 2026-05），项目版本组合全踩官方默认（AGP 9 要求 Gradle 9.1.0 / JDK 17 / BuildTools 36.0.0；KGP 2.3.20 落在推荐区）。
- Baseline Profile 官方给约 30% 代码执行提速；Google android/skills 官方护栏要求 lazy 必带 key + contentType（key 必须 Bundle-saveable）、自绘用 drawWithCache 缓存 Path/Brush。
- 硬伤如实列出：① flash/lite 与 Compose 固定成本存在结构性张力且项目零实测；② Lazy 是公开 jank 高发区，本项目 items(count) 直接违规；③ AGP 9 把 Gradle 9.1 / JDK 17 / BuildTools 36 变硬下限。

**反方（android-compose-critic.md，加权 7.07/10）**

- 判定：Compose 本身**无否决级硬伤**；真正的风险是当前工程纪律不足以证明 M2 Gate 通过（无 Android CI、无 Baseline Profile、170KB 脚手架未退役、返回栈自写且未声明预测返回）。
- 反推：仅补「Android CI + Baseline Profile + 截图基线」可把总分从 7.07 提到 **7.44**；再清 38 处 value= 与退役脚手架到 **7.37**——**两项都不依赖换栈**。
- 命中核心路径的缺陷：文本重测无增量失效（分页场景同构）、BackHandler 与 NavigationEvent 优先级（issuetracker 422730945）、Activity resume 后 BackHandler 失效（279118447）、animateScrollToItem 到 stickyHeader 的 jank（355607630）。
- 文本分页**没有官方 API**（StaticLayoutFactory 标 @InternalPlatformTextApi 不可依赖）→ 小说 50% 的排版引擎必须自养，这是 Compose 路线的真实长期成本。

**交叉验证**：两份报告在「栈本身可留、缺口在基建」上完全一致；分歧在 Nav3 状态——反方称「Nav3 仍 alpha」，但本次用代理抓取的官方 release 页原文为 **Stable 1.2.2 / RC 无 / Alpha 1.3.0-alpha07（2026-12-16）**，即 Nav3 已 stable。本项目**不使用任何导航库**，故不命中；若未来引入，应 pin 1.2.x 而非 alpha。

### 2.2 B. KMP + Compose Multiplatform

**建设者（android-cmp-builder.md，加权 6.3/10）**

- 三条硬伤：① **共享 UI 没有第二个使用方**——项目无 iOS 目标，CMP 桌面目标官方写作 Desktop (JVM)，服务不到 Win32/Direct2D 的 Windows 壳；逻辑已由 Rust JNI 共享。
- ② 与工具链强耦合：CMP 1.13.0（2026-12-01）要求 compileSdk 37.1 + Kotlin 2.4.20；1.14.0-alpha01 要求 AGP 9.4 + Gradle 9.6——现状是刚转绿的 AGP 9.0.1 / Gradle 9.1.0 / compileSdk 36。
- ③ Android-only API 会覆盖重负载：官方《Android-only components》列明 LocalContext / BitmapFactory / Bitmap / asAndroidBitmap / LocalView / pointerInteropFilter 只能留在 androidMain——PTQ 三页 Bitmap、切片、Canvas 分页全在其列。
- 一手证据：CMP 与 Jetpack Compose「共享同一 Compose 编译器与运行时、同一套 API」；CMP-9547（AGP 9.0.0 下资源未打进 APK，9 票，已解决）；CMP-4266（字体在 apk/font 与 assets/font 重复，直接命中内置霞鹜文楷）；CMP-7463（CMP 无 Android Lint 支持，未解决）。
- 建议：先补 Android CI 与 Baseline Profile（零耦合、权重最高），迁移只在 iOS/JVM 桌面成为立项目标时启动。

**反方（android-cmp-critic.md，15 条一手证据，加权 5.2/10）**

- 判定与建设者同向但更尖锐：「**当前没有对应问题的问题解**」——Android 端已是纯 Compose，用 CMP 零收益；Windows 用 D2D，CMP 的 desktop 是 JVM + Skiko，采用即违反 AGENTS §3；共享逻辑已由 Rust JNI 承担，唯一受益方（iOS）不存在。
- 机制性证据：CMP 1.13.0（2026-12-01）强制 Kotlin 2.4.20，同时把 Skottie 移出 Skiko core、删除 useLegacyRenderNodeLayers 与 compose.web.targets() → 一次升级拖出 Kotlin + Skiko + 编译 flag 三件连锁迁移。
- AGP 9 release notes：kotlin.multiplatform 与 com.android.application 不能同 subproject；AGP 文档另注明 com.android.library 用于 KMP 是**已弃用 API、AGP 10（2026 下半年）移除**，新插件只认 src/androidMain，src/main 会「存在但不编译」。
- Room KMP：Android 侧 databaseBuilder 收 Context、iOS 侧收 NSFileManager 路径——**签名不同**，这是「Android 绿 / iOS 红」最典型的机制。
- CMP-5748（2026-10-07，open）Apple 平台资源读取为空；#4912 iOS 内存/CPU 失控史；#5803（2026-11）iOS 渲染后端仍在演进 → 官方「iOS Stable」只是 API 稳定性承诺，不等于成熟度。
- Kotlin/Native 调试：DWARF2 下被识别为 C89、需 .dSYM，Windows 开发机无法闭环；ndk-stack 需未 strip 的 .so。
- 反方纠正事实基线两处：manifest 已正确声明 enableOnBackInvokedCallback="true"（不可改回 false）；全仓 grep commonMain|expect|iosArm64 **0 命中**，无 iOS 目标成立；BackHandler 实为 7 处调用点。
- 已采纳进 §9 的纪律：业务层禁止持有 Context/Resources，UI 文案禁用 R.*；Rust JNI 边界必须 catch_unwind 防跨 FFI abort。

### 2.3 C. Compose Multiplatform / Flutter / React Native 跨端共享路线

**反方（android-crossplatform-critic.md，加权 5.47/10）**：判定「方向可留，状态不合格」，并给出三项阻断风险：

- **16 KB page size 上架阻断**：NDK 30 大概率已对齐，但当时未实测，且 ci.yml 只有 Rust job、无 .so 对齐断言 → 一次 cargo-ndk/build.rs 改动即静默回退。**本次已实测为 0x4000 并通过冒烟断言**，此项降级为已闭环（仅剩「真实 16 KB 设备未测」）。
- **targetSdk 36 三连击**：强制 edge-to-edge（无 opt-out）、预测返回启用后 onBackPressed/KEYCODE_BACK 不再分发、≥600dp 忽略方向与 resize 限制；MuMu 单机测不出。本次已用官方文档原文核实并把 predictive back 声明补上、返回栈实测通过。
- **性能幻觉**：无 Baseline Profile / Macrobenchmark / 真机基线，PTQ 三页 Bitmap + 长图切片 + Canvas 分页叠加，低端机 OOM 与冷启动不达标无证据。→ 转为 Gate A0-1/A0-2。

**Flutter 与 React Native（建设者 + 反方双份，均已完成）**

- **建设者（android-flutterrn-builder.md，12 批检索全走代理）**：Flutter **5.9/10**、RN **4.6/10**，其自身结论即「都不建议替换现行 Compose + Rust 主线」。
- Flutter 最强论据：单语言 + 自绘引擎 + 可验证性最好（DevTools / performance overlay），是两者中唯一值得做一次性 Canvas 重负载实验原型的；但不得进主线、不承担 Windows 端。
- Flutter 一手硬伤：flutter#28417「BitmapRegionDecoder equivalent」**2019-02-24 至今 open**——Dart 层没有源矩形分块解码，直接违反 AGENTS §2.6；Impeller 在 API 29 以下回退 OpenGL，minSdk 24 有大片设备落在回退区；3.50.0 仍在修 PlatformView（HCPP）旋转 ANR；#193545（2026-09-30，open）libflutter.so 的 GNU_RELRO 16 KB 页对齐异常，应用侧不可修。
- RN 一手硬伤：RNW 文档版本选择器最高 0.85，落后 core 0.89 四个 minor；RNW#15316（2025-11-06，open）新架构下自定义 .ttf fontFamily 不支持——直接挡住内置霞鹜文楷。
- **反方（android-flutterrn-critic.md，15 条一手证据）**：Flutter **5.23/10**、RN **3.25/10**，判定「**选即违规**，不是较差但可选」。
- 红线一票否决来自官方自证：Flutter FAQ 原文「No. Instead, Flutter renders widgets directly using its own engine」——正是 §3.1 禁止的跨平台模拟 UI；RN Windows 官方口径仍是 out-of-tree 合作方项目（UWP 系），与 Win32/D2D 不同层，**「一套代码双端」在红线下本不存在**。
- 抛开红线仍有硬缺陷：flutter#175577（open，2025-09-18）实测 Impeller 冷启动 **+600~760ms**，Cortex-A53 低端机最重；ImageCache 默认上限 **100MB**（官方 API 文档），高于我们 64MiB 红线；长图只能整图解码或降采样。RN 两年四次架构断代（0.80 冻结 Legacy → 0.82 只跑新架构 → 0.84 移除 legacy 组件），官方线程模型明示 **layout 在 JS 线程**。
- 反方可直接转成验收项的 3 个数字：冷启动基线必须含低端/降频档（禁止只用 MuMu 宣称 flash 达标）；解码缓存显式封顶 64MiB 并 debug 打点；.so 16 KB 对齐必须显式断言（已进 verify_android_smoke.py）。
- **交叉验证**：建设者与反方在分数上分歧（Flutter 5.9 vs 5.23），但**结论完全一致**——不进主线；反方另给出建设者未覆盖的定性否决（官方 FAQ 自证自绘控件）。

### 2.4 交叉验证结论（冲突点处理）

1. 「Nav3 仍 alpha」vs 官方 release 页「Stable 1.2.2」：**以官方页为准**（2026-12-16 快照，代理 http=200 / 424,056 bytes）。项目不使用导航库，不构成影响。
2. 「16 KB 未对齐风险」vs 本次实测 0x4000：**实测优先**；但模拟器页大小为 4096，真实 16 KB 设备行为仍是缺口。
3. 「预测返回会断行为」vs 补齐声明后实测两次返回落点正确：**以实测为准**，同时保留「多级返回 / 手势中途取消」未覆盖的缺口。
4. 「Compose 有硬伤」vs「缺口在基建」：两份 Compose 报告一致——**不换栈，补门禁**。

## 3. 已知缺陷与 AI 失败模式清单（证据 / 严重性 / 修复状态 / 检测手段）

| 失败模式 | 项目内证据 | 严重性 | 状态 | 检测手段（已落地） |
|---|---|---|---|---|
| Navigation 代际错误（继续生成 Navigation 2 代码） | 项目**不用任何导航库**（自写状态机）；Nav3 已 stable 1.2.2 | 高（若引入） | 不命中现状 | PR 模板 + 评审；若引入必须 pin 1.2.x |
| 弃用 API 静默通过 | 初始 lint 47 warnings；BOM 每月滚动 | 高 | 已设门禁 | lint error += Deprecation/NewApi/RestrictedApi + abortOnError |
| `_state.value = _state.value.copy(...)` 竞态 | 修复前 38 处、update 0 处 | 高 | **已修 36 处** | grep 断言 + 代码评审 |
| LazyColumn 缺稳定 key/contentType | 章节/书签 items(count) 无 key | 高（滚动状态损坏、重组风暴） | **已修** | 冒烟 + Google android/skills 护栏对照 |
| 裸用 GlobalScope | 全仓 0 处 | — | 合规 | grep |
| Android 16 三连（edge-to-edge / 预测返回 / ≥600dp） | 官方原文已抓取；predictive back 原先未声明 | 高 | **已声明并实测**；≥600dp 方向忽略**未测** | 冒烟脚本 + 后续平板形态用例 |
| 把「Compose 自带 Baseline Profile」当已优化 | 项目无 Baseline Profile 模块 | 高 | **未做** → Gate A0-1 | Macrobenchmark 启动回归 |
| 16 KB 页大小不兼容 | 本次实测 0x4000 全对齐 | 阻断（Play） | 静态已过；真实 16 KB 设备未测 | 冒烟脚本 so_16kb_aligned |
| 模拟器通过当真实通过 | 历史上只有第三方 MuMu（4096 页、API 35、1080x1920，auxiliary）；2026-12-25 起已有 AVD 主环境 | 中高 | 结构性缺口仍在（模拟器 ≠ 真机） | 明确标注环境；真机红线不可破 |
| CMP 场景生成 Android-only 代码导致另一端构建失败 | 不采用 CMP，故不命中 | 高（若引入） | 已排除路线 | — |
| 文本分页无官方 API | StaticLayoutFactory 为 @InternalPlatformTextApi | 中高（长期自养） | 既有设计选择 | 现有 Canvas 分页 + 单测 |

## 4. 评分（权重与理由）

权重：产品目标匹配 20、实际性能 15、AI 生成/调试稳定性 20、生态与文档 7、部署依赖 6、可验证性 15、长期维护 9、已知缺陷 4、Play 政策合规 4。

| 路线 | 产品 | 性能 | AI | 生态 | 部署 | 可验证 | 维护 | 缺陷 | 合规 | 加权 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| **A Kotlin + Compose（现行，修复后）** | 9.0 | 7.5 | 7.5 | 9.0 | 8.5 | 7.0 | 9.0 | 8.0 | 8.5 | **8.3** |
| A（审计前状态） | 7.5 | 6.5 | 6.0 | 8.5 | 8.0 | 5.5 | 6.5 | 6.0 | 7.5 | 7.07 |
| B KMP + CMP（建设者 / 反方） | 5.5 | 7.0 | 5.5 | 8.5 | 4.5 | 6.5 | 7.0 | 6.5 | 9.0 | 6.3 / **5.2** |
| C Flutter（建设者 / 反方） | 2.0 | 7.0 | 7.0 | 8.0 | 6.0 | 8.0 | 6.0 | 4.0 | 5.0 | 5.9 / **5.23** |
| C React Native（建设者 / 反方） | 1.0 | 5.0 | 5.0 | 9.0 | 5.0 | 6.0 | 5.0 | 3.0 | 6.0 | 4.6 / **3.25** |

说明：B/C 的「/」两侧分别是建设者与反方独立给出的加权分，互不可见、不做平均；C 两行「产品目标匹配」按反方口径记（红线否决，建设者口径更高但结论同样是不进主线）。A 的「修复后」评分以本次已落地的门禁与修复为依据（CI job、lint 门禁、冒烟脚本、36 处原子更新、列表 key、predictive back、16KB 对齐）；性能分仍给 7.5 而非更高，是因为**低端真机与 Baseline Profile 仍未验证**。

## 5. 最终决策

- **技术栈：Kotlin + Jetpack Compose（Android 单 Activity + feature 分包）**，不重开。
- **语言：Kotlin**（UI/业务编排）+ **Rust**（共享内核 crates/stackview-core，经 JNI）。
- **UI 框架：Jetpack Compose（BOM 2026.03.01）+ 自绘 Canvas**；PTQFlipper 整库移植与长图切片保留在 Compose 绘制层内。
- **是否共享逻辑：已共享（Rust 内核）**；**不引入 KMP/CMP**——无 iOS 目标、无第二个 UI 使用方、重负载全在 androidMain。
- **部署：单 APK（arm64-v8a + x86_64），targetSdk 36，Play 上架需 16 KB 页支持（静态已过）。**
- **是否重开：否。**
- **置信度：0.85**。高置信：CMP 在 Android 零增益（建设者与反方独立同向）、Flutter/RN 红线否决（官方 FAQ 自证）、缺口在基建而非栈。中置信：低端真机性能（未测）。低置信：真实 16 KB 页设备行为、Baseline Profile 收益量级（均无本机实测）。8 份 Android 子代理报告（Compose 2 + CMP 2 + Flutter/RN 4）全部交付，无报告缺失。

## 6. 被淘汰路线为什么不合适（具体缺陷）

- **KMP + CMP**：① 无第二个使用方——项目无 iOS 目标，CMP 的桌面目标是 Desktop (JVM)，服务不到 Win32/Direct2D 的 Windows 壳，而逻辑共享已由 Rust JNI 完成，迁移后 Android 侧**零收益**；② 工具链强耦合——CMP 1.13.0 要 compileSdk 37.1 + Kotlin 2.4.20，1.14.0-alpha01 要 AGP 9.4 + Gradle 9.6，现状 AGP 9.0.1/Gradle 9.1.0 刚转绿；③ 重负载无法进 commonMain——Bitmap/BitmapFactory/asAndroidBitmap/LocalView/pointerInteropFilter 均为 Android-only，PTQ 翻页与切片只能 expect/actual 双份维护；④ 生态坑：CMP-9547（AGP 9 资源未打进 APK）、CMP-4266（字体重复打包，命中内置文楷）、CMP-7463（无 Android Lint 支持）。
- **Flutter**：自绘跨平台引擎 + 平台通道，属「跨平台模拟 UI」，与 AGENTS §3.1 红线直接冲突；且本项目无第二端收益（Windows 走 Win32/Direct2D）。
- **React Native**：JS 运行时 + 原生桥 + 大量原生依赖，包体与启动成本方向与 flash/lite 相反；本质仍是跨平台 UI 层，违反同一条红线。
- **重开为其他 Android 原生栈**：现有 10,975 行中 PTQ 整库移植、长图切片、Canvas 分页、Rust JNI 桥都是**已验证资产**，重写只会丢资产并重引入同类风险，不满足「更符合项目目标」标准。

## 7. 实施计划（Gate A0 与后续）

### 7.1 已完成（本次审计内）

1. 修 5 个 lint error（removeFirst→removeAt(0)、windowLightNavigationBar→values-v27、dispatchKeyEvent→onKeyDown/onKeyUp）。
2. lint 门禁：abortOnError + Deprecation/NewApi/RestrictedApi 升 error。
3. 36 处 `_state.value = ...copy()` → `_state.update {}`（含去除 update 块内读 _state.value 的嵌套读）。
4. 章节/书签 LazyColumn 补稳定 key（Int 索引 / String id，均可存 Bundle）与 contentType。
5. manifest 声明 android:enableOnBackInvokedCallback="true"，实测两次返回落点正确。
6. .github/workflows/ci.yml 增 android job 并并入 ci-gate。
7. tools/verify_android_smoke.py 冒烟门禁 12/12 通过（含 16 KB 对齐断言与真机序列号拒绝）。

### 7.2 未完成（进入 M2.3 / M2.4 阻断项）

- **A0-1 Baseline Profile + Macrobenchmark**：按关键旅程（冷启动 → 书架 → 打开小说 → 翻页；冷启动 → 打开条漫 → 滚动）生成 profile，并把启动回归纳入门禁。**不得**把「Compose 自带 profile」当已优化。
- **A0-2 低端等价验证**：在受限 ABI/内存配置的模拟器上跑冷启动与长图滚动，记录 PSS 峰值；真实 16 KB 页设备缺失时明确标注为缺口。
- **A0-3 ≥600dp 大屏形态**：验证 edge-to-edge、方向与 resize 行为，补平板/折叠用例。
- **A0-4 PrototypeApp.kt 退役**（M2.3）：资产迁入 feature.* 后移出主源码路径，避免 170KB 单体继续被误改。
- **A0-5 自动化测试补强**：当前仅 2 个单测、0 个 instrumentation；至少为「进度锚点、翻页索引、切片窗口」补可运行断言。

## 8. 性能优化重点、部署注意、CI 门禁、模拟器/真机策略

- **性能重点**：PTQ 每帧避免新建 Path/Brush（drawWithCache）；条漫切片数上限与 LRU（≤64 MiB 预算）；整章分页增量失效（字号/行距变更不全章重测）；封面缩略图独立 LRU；启动路径避免主线程 SQLite/解码。
- **部署注意**：targetSdk 36 不可 opt-out edge-to-edge；16 KB 页支持（静态已对齐）；仅 arm64-v8a + x86_64；release 走 R8 + isShrinkResources（当前 release 打包路径尚未纳入门禁 → 缺口）。
- **CI 门禁**：fmt/core-linux/windows/android 并行，ci-gate 汇总；Android job 跑 assembleDebug + lintDebug + testDebugUnitTest；运行时冒烟（安装/启动/返回/截图/无 FATAL/16KB）由 tools/verify_android_smoke.py 在本地或自托管 runner 上跑并把 smoke-summary.json 归档（GitHub 托管 runner 无交互桌面，不假装能跑）。
- **模拟器/真机策略（2026-12-25 用户指令，强制）**：**主验证环境 = Android Studio Emulator（AVD）**，主开发/调试/IDE 预览/Layout Inspector/Profiler/Macrobenchmark/标准设备验证一律以 AVD 为准；**第三方模拟器（MuMu 等）仅 auxiliary**（agent 自动化、补充设备矩阵、特定 x86_64 场景），不得作为唯一验证环境、不得承担真机能否运行的最终判断、不得因速度升格为主环境。用第三方前必须记录并排除四类风险：ADB 版本冲突（固定 SDK platform-tools，防旧 adb 抢占 5037）、ARM 翻译层脆弱（`UnsatisfiedLinkError` 指向 AARCH64 不得归因业务代码）、GMS 缺失（Firebase/Maps/推送不得在其上终验）、消费级运行时不得替代官方模拟器判断设备行为。**用户真机永远不碰**；相机/NFC/蓝牙/GPS/厂商 ROM 差异按需标注为未验证，不冒充已验证。分类与风险探测见 `tools/android_env.py`，冒烟门禁默认只认 AVD、第三方须 `--allow-thirdparty`。完整策略见 [process/android-emulator-policy.md](../process/android-emulator-policy.md)。

## 9. 禁止事项、风险兜底、复核触发条件、证据缺口

- **禁止**：不引入 KMP/CMP 直到出现 iOS 或 JVM 桌面真需求；不引入 Flutter/RN/WebView；不靠 lint baseline 掩盖新错误；不用 `_state.value = _state.value.copy()` 读改写；不给 Lazy 列表用 index 或随机值当 key；不在 commonMain 幻觉下写 Android-only 代码；业务层不持有 Context/Resources、UI 文案不依赖 R.*；Rust JNI 边界必须 catch_unwind，禁止让 panic 跨 FFI abort；不把模拟器通过当真实通过；不声称「启动快/低占用达标」——当前只有模拟器数据（PSS ≈102MB、冷启动 644–1123ms，MuMu 为 auxiliary），**没有低端真机数据**。
- **风险兜底**：PTQ 与切片若因 Compose 升级出现回归，优先固定 BOM 版本而不是改架构；AGP/Kotlin 升级必须同一提交内跑通 assembleDebug + lint + 单测 + 冒烟；16 KB 若在真实设备失败，回退方案是检查 cargo-ndk 与 NDK 版本并对齐 -Wl,-z,max-page-size=16384。
- **复核触发条件**：① iOS 或 JVM 桌面成为立项目标 → 重新评估 CMP；② Baseline Profile 落地后低端真机启动仍 >2s 或 PSS >150MB → 重新评估 UI 栈；③ Compose 出现不可绕过的 Lazy/文本分页缺陷；④ Play 政策要求 targetSdk 37+ 且引入破坏性变更；⑤ PTQFlipper 移植出现无法在本仓修复的崩溃。
- **证据缺口**：① 无真实 16 KB 页设备实测（AVD/模拟器为 4096 页，静态对齐已过、运行时未验）；② 无低端真机启动/内存数据（真机红线，MuMu 仅 auxiliary）；③ 无 Baseline Profile 与 Macrobenchmark 数据；④ ≥600dp 大屏行为未测；⑤ release（R8）打包路径未纳入门禁；⑥ GitHub Actions 未在真实远端运行验证（仓库无 remote）；⑦ Flutter/RN 无本机构建实测（反方已声明「Flutter 包体一定大 N MB」类断言在其报告中不成立）；⑧ CMP 反方无 macOS，未能实测 iOS link 报错，跨层符号化差异为文献证据。
