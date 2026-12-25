# StackView 安卓技术栈审计 · 路线 A：Jetpack Compose（建设者视角）

- 审计对象：StackView Android 端（单 Activity + Compose + Rust JNI 内核）
- 角色：建设者（找优势/官方推荐/性能数据，但必须如实列硬伤）
- 事实基线：E:\tools\scratch\stack-audit\android-facts.md（只读；未修改 E:\MangaStack 任何文件）
- 检索时间：2026-12-25（Asia/Shanghai）；约 28 次 web_search + 8 次 web_fetch + 5 次代理 curl（G1 的 issuetracker 直连 schannel 握手失败，仍只有搜索摘要）

---

## 0. 结论速览

**加权总分：8.09 / 10**（9 维加权，见 §2）

一句话：Compose 是官方 Compose-first 路线下的默认正解，与 StackView「原生、无 WebView、单 Activity、自绘重负载」的形态高度契合。真正会咬人的地方不在「能不能做」，而在**本项目恰好缺掉的三块基建（Baseline Profile / Macrobenchmark / Android CI）**，以及 **targetSdk 36 的两条强制变更**。

---

## 1. 项目现状与 Compose 路线的匹配度

| 现状事实（来自 facts） | 与 Compose 路线的关系 |
|---|---|
| Kotlin 2.3.20 + Compose BOM 2026.03.01 + AGP 9.0.1 + Gradle 9.1.0 + JDK 17 | 与 AGP 9.0 官方兼容表完全对齐（Gradle 9.1.0、JDK 17、Build Tools 36.0.0 均为官方最低且默认值）；KGP 2.3.20 高于官方默认 2.2.10，落在 JetBrains 推荐的 2.3.0+ 区间 |
| 单 Activity + FeatureHostActivity/ScreenHost，自写状态机 + BackHandler，无 Navigation 2/Nav3 | 规避了 Navigation 代际错误与 Nav3 alpha pin 风险；但自写返回栈在 targetSdk 36 预测返回下需单独验证 |
| 依赖极少（core-ktx/lifecycle/activity-compose/compose ui·foundation·material3），无支付/推送/地图/相机/统计 SDK | 依赖闭包干净，无第三方 SDK 兼容矩阵问题；Play 政策面几乎无风险 |
| 数据层走 Rust JNI（CoreBridge → library.db SQLite），无 Room/Hilt/Koin | Compose 只做 UI，不侵入数据层；状态由 StateFlow 驱动，符合单向数据流 |
| PTQFlipper 5 文件整库移植（Canvas 三页 Bitmap 合成）、条漫 BitmapRegionDecoder 切片、Canvas 文本分页 | Compose 的 Canvas/绘制 API 足以承载，但**性能与内存风险全集中在这三块自绘负载** |
| 无 Baseline Profile、无 Macrobenchmark 模块、无 Android CI（ci.yml 只有 Rust） | ⚠️ 本次审计最重缺口，直接击穿「flash / lite / 启动快 / 低占用」的验收 |
| targetSdk 36、已 enableEdgeToEdge()、manifest 无 windowOptOutEdgeToEdgeEnforcement、无 enableOnBackInvokedCallback | edge-to-edge 已按新规改造；预测返回的显式声明缺失，属待确认项 |
| TextReaderScreen 章节/书签 items(count) 无 key | 直接违反官方 lazy 布局规范（证据 E11） |

---

## 2. 九维自评分（满分 10，权重沿用事实文件口径）

| # | 维度 | 权重 | 自评 | 评分依据（建设者视角，但不过度加分） |
|---|---|---:|---:|---|
| 1 | 产品目标匹配 | 20% | **8.0** | 原生、无 WebView、单 Activity、细粒度重组、自绘自由度高，契合「原生感 / 细节自研 / 不做通用组件拼盘」。扣分：Compose runtime 与首次组合成本同「flash、lite、占用低」存在结构性张力，且本项目无实测兜底 |
| 2 | 实际性能 | 15% | **6.5** | 自绘（Canvas/drawWithCache）+ BitmapRegionDecoder 是正确解法；但性能证据为零：无 Baseline Profile、无 Macrobenchmark、无 Release 实测。公开 issue 显示 Lazy 布局与长文本是高频性能区（E13–E16），而项目 TextReaderScreen 恰好缺 key |
| 3 | AI 生成/调试稳定性 | 20% | **7.5** | Compose 是训练语料最厚的 Android UI 生态之一，且 Google 官方维护 agent skills 仓库，内含 lazy-layouts.md / graphics-performance.md 可直接当护栏（E11/E12）。扣分：API 演进快（Nav3、adaptive、PausableComposition），_state.value= 竞态与 GlobalScope 泄漏是 AI 高发错误，项目已踩到 38 处 |
| 4 | 生态与文档 | 8% | **9.0** | 官方文档、BOM 版本对齐、Codelab、Lint 规则（含 GestureBackNavigation，E22）、Screenshot Testing（E19）、官方 skills 仓库，几无短板 |
| 5 | 部署依赖 | 7% | **8.5** | 依赖闭包极小；AGP 9.0.1 / Gradle 9.1.0 / JDK 17 / Build Tools 36.0.0 全在官方支持区间（E3/E4）。扣分：AGP 9 是 major release，DSL 接口收窄、KGP 运行时依赖成硬约束 |
| 6 | 可验证性 | 15% | **7.0** | 工具链本身很强（Lint / Layout Inspector / 重组计数 / Screenshot Testing / Macrobenchmark），理论分可达 9。现状是无 Android CI、无 baseline profile、无 benchmark 模块，「完成」无法被自动证伪，按现状给 7.0 |
| 7 | 长期维护 | 10% | **9.0** | Google 2026-05 明确 Compose-first（E1），库走稳定 BOM，strong skipping 自 Kotlin 2.0.20 起默认（E18），不存在被弃用风险 |
| 8 | 已知缺陷 | 5% | **6.5** | 公开缺陷真实存在且未全清：LazyColumn 特定 item 类型性能问题（E13）、stickyHeader 滚动 jank（E14）、长文本在 LazyColumn 内崩溃（E16）、超纹理上限 Bitmap 上传失败（E20）。均有规避路径，但都属「踩到才痛」 |
| 9 | Play 政策合规 | 5% | **8.5** | targetSdk 36 已满足 2026-08-31 起的 Play 强制要求（E8）；edge-to-edge 已改造完成；预测返回走 BackHandler（内部经 OnBackPressedDispatcher）方向正确。扣分：manifest 未显式声明 enableOnBackInvokedCallback，自写返回栈需实测 |

### 加权计算

```
8.0*0.20 = 1.600
6.5*0.15 = 0.975
7.5*0.20 = 1.500
9.0*0.08 = 0.720
8.5*0.07 = 0.595
7.0*0.15 = 1.050
9.0*0.10 = 0.900
6.5*0.05 = 0.325
8.5*0.05 = 0.425
--------------------------
合计       = 8.090 → 8.09 / 10
```

**分段解读**：生态/维护/合规接近满分（官方保底强）；性能与可验证性拖后腿——这不是 Compose 的锅，是本项目基建的锅。补齐 Baseline Profile + Macrobenchmark + Android CI 后可升到约 8.5，是唯一「投入可控、收益确定」的提分点。

---

## 3. 建设者证据清单（优势侧）

> 每条含：来源类型 / 标题 / 日期 / 版本 / 完整 URL / 关键事实。日期与版本以抓到的页面或搜索索引为准；没抓到的一律写「未检索到」，不做推断填充。

### E1｜官方博客｜Android UI Development is Compose First
- 来源类型：Google 官方工程博客（android-developers.googleblog.com）
- 日期：2026-05-19（搜索索引给出；正文直连超时，未逐字核对全文）
- 版本：不适用
- URL：https://android-developers.googleblog.com/2026/05/android-ui-development-is-compose-first.html
- 关键事实：Google 明确把 Android UI 开发定位为 Compose 优先。含义：新 UI 投资在 Compose 上是顺风向，不存在「学了要还债」的路线风险。

### E2｜官方文档｜Jetpack Compose is Android's recommended modern toolkit
- 来源类型：Android Developers 官方文档（llms.txt 索引页，正文抓取成功）
- 日期：抓取于 2026-12-25
- 版本：不适用
- URL：https://developer.android.com/develop/ui/llms.txt
- 关键事实：原文「Jetpack Compose is Android's recommended modern toolkit for building native UI」，官方钦定的原生 UI 方案。

### E3｜官方 Release Notes｜Android Gradle plugin 9.0.1
- 来源类型：Android Developers 官方 release notes（正文镜像抓取成功）
- 日期：2026-01（标题自带 January 2026）
- 版本：AGP 9.0.1
- URL：https://developer.android.google.cn/build/releases/agp-9-0-0-release-notes
- 镜像正文：https://raw.githubusercontent.com/android/skills/main/build-system/agp/agp-9-upgrade/references/android/build/releases/agp-9-0-0-release-notes.md
- 关键事实：AGP 9.0 最高支持 API level 36.1；Gradle 最低/默认 9.1.0；SDK Build Tools 36.0.0；JDK 17；KGP 最低/默认 2.2.10；NDK 默认 28.2.13676358。→ 项目 AGP 9.0.1 + Gradle 9.1.0 + JDK 17 + compileSdk 36 全踩在官方默认值上，属最省心组合。

### E4｜官方兼容矩阵｜Version Compatibility Matrix for KMP AGP 9.0 Migration
- 来源类型：JetBrains 官方 skills 仓库（kotlin-agent-skills）
- 日期：抓取于 2026-12-25
- 版本：AGP 9.0.0+ / Gradle 9.1.0+ / JDK 17+ / KGP 2.3.0+
- URL：https://raw.githubusercontent.com/kotlin/kotlin-agent-skills/main/skills/kotlin-tooling-agp9-migration/references/VERSION-MATRIX.md
- 关键事实：AGP 推荐 9.0.1+、Gradle 最低 9.1.0、JDK 最低 17、KGP 推荐 2.3.0+（2.0.0 为最低）。→ 项目 Kotlin 2.3.20 落在「推荐」而非「勉强可用」区间。

### E5｜官方行为变更｜Behavior changes: Apps targeting Android 16 or higher
- 来源类型：Android Developers 官方文档
- 日期：官方英文正文 2026-12-25 经代理抓取成功（curl -x 127.0.0.1:10808 → HTTP 200 / 319,101 bytes）
- 版本：Android 16 / API 36
- URL：https://developer.android.google.cn/about/versions/16/behavior-changes-16
- 关键事实（官方原文逐字引用）：
  1) edge-to-edge："For apps targeting Android 16 (API level 36), R.attr#windowOptOutEdgeToEdgeEnforcement is deprecated and disabled, and your app can't opt-out of going edge-to-edge." 补充原文：targeting 36 且运行在 Android 15 设备时该属性仍生效。
  2) 预测返回："For apps targeting Android 16 (API level 36) or higher and running on an Android 16 or higher device, the predictive back system animations (back-to-home, cross-task, and cross-activity) are enabled by default. Additionally, onBackPressed is not called and KeyEvent.KEYCODE_BACK is not dispatched anymore." 官方临时兜底：android:enableOnBackInvokedCallback="false"。
  3) 大屏限制："For apps targeting Android 16 (API level 36), orientation, resizability, and aspect ratio restrictions no longer apply on displays with smallest width >= 600dp."

### E6｜工程博客｜Edge to Edge Android 16: Why the Opt-Out No Longer Works
- 来源类型：工程博客（BYTE//ORBIT）
- 日期：2026-11-30
- 版本：API 36
- URL：https://byteorbit.tech/blog/edge-to-edge-android-16
- 关键事实（页面 meta description 抓取成功）：windowOptOutEdgeToEdgeEnforcement 在 API 36 被禁用；应改用 enableEdgeToEdge() 并处理 insets。

### E7｜工程博客｜Predictive Back Android 16: Why onBackPressed Stops
- 来源类型：工程博客（BYTE//ORBIT），正文抓取成功
- 日期：2026-12-01（article:published_time 2026-12-01T04:31:06+00:00）
- 版本：API 36
- URL：https://byteorbit.tech/blog/predictive-back-android-16
- 关键事实：API 36 起 onBackPressed 不调用、KEYCODE_BACK 不派发；迁移到 OnBackPressedCallback / OnBackInvokedCallback / Compose BackHandler / PredictiveBackHandler；临时 opt-out 用 android:enableOnBackInvokedCallback=false；KEYCODE_BACK 常量本身未 deprecated，但用其拦截返回已不支持。作者自述无 Android SDK、未实机编译验证（证据强度：中）。

### E8｜Play 政策｜Google Play 应用在目标 API 级别方面需满足的要求
- 来源类型：Google Play 官方支持文档
- 日期：检索于 2026-12-25（页面生效日期 2026-08-31）
- 版本：API 36+
- URL：https://support.google.com/googleplay/android-developer/answer/11926878
- 关键事实：自 2026-08-31 起，新应用与应用更新须以 Android 16（API 36）或更高为目标才能提交（Wear OS / Automotive 除外）。项目 targetSdk 36 已达标。

### E9｜官方文档｜Use a baseline profile（Jetpack Compose）
- 来源类型：Android Developers 官方文档
- 日期：未检索到
- 版本：Compose 文档体系
- URL：https://developer.android.google.cn/develop/ui/compose/performance/baseline-profiles
- 关键事实（搜索摘要原文）：Baseline Profiles 可将代码执行速度提升约 30%。这是「启动快」最廉价的一张牌，而项目当前没打。

### E10｜官方文档｜Baseline Profiles overview
- 来源类型：Android Developers 官方文档
- 日期：抓取于 2026-12-25（正文被导航壳截断，仅取到页头）
- 版本：不适用
- URL：https://developer.android.google.cn/topic/performance/baselineprofiles/overview
- 关键事实：Baseline Profile 通过预编译热点代码路径减少 JIT 开销。⚠️ 归属说明：这正是「Compose 库自带 profile 只覆盖库内部、应用代码需用 Macrobenchmark 自行生成」的来源，属本报告综合推断，未取到官方逐字原句（见缺口 G5）。

### E11｜官方规范仓库｜jetpack-compose-performance / lazy-layouts.md
- 来源类型：Google 官方 android/skills 仓库（正文抓取成功，12,839 字符）
- 日期：抓取于 2026-12-25
- 版本：main 分支
- URL：https://raw.githubusercontent.com/android/skills/main/jetpack-compose/jetpack-compose-performance/references/lazy-layouts.md
- 关键事实（原文要点）：① 所有 lazy item 必须提供稳定 key 与 contentType；② key 必须可存入 Bundle（LazyList 内部用 rememberSaveable 保存滚动与 item 状态），优先 Int/Long，禁止用 index 或 hashCode 作 key；③ 禁止在 item 内 indexOf/find（把线性布局变成 O(N²)），改用 itemsIndexed；④ 明确 scope 只针对 LazyColumn/LazyRow/Grid/Pager，不针对普通 Column 循环。
- 对项目的直接命中：TextReaderScreen 章节/书签用 items(count) 无 key，违反第一条。

### E12｜官方规范仓库｜jetpack-compose-performance / graphics-performance.md
- 来源类型：Google 官方 android/skills 仓库（正文抓取成功，9,643 字符）
- 日期：抓取于 2026-12-25
- 版本：main 分支
- URL：https://raw.githubusercontent.com/android/skills/main/jetpack-compose/jetpack-compose-performance/references/graphics-performance.md
- 关键事实：自定义绘制不要为装饰再嵌套 Canvas 节点，改用 Modifier.drawBehind / drawWithCache；Path/Brush/Shader/Paint 等与尺寸相关的分配必须缓存，禁止每帧新建；RuntimeShader 用 remember 缓存、每帧只更新 uniform。→ 与 PTQFlipper 的 6 shadow path + mesh 状态机直接相关：移植代码若不改造成缓存式分配，每帧建 Path 就是掉帧源。

### E13｜Google Issue Tracker（仅搜索摘要）｜LazyColumn performance issues when items are ConstraintLayout [245258071]
- 来源类型：Google Issue Tracker
- 日期：未检索到（页面直连超时，仅见搜索摘要）
- 版本：未检索到
- URL：https://issuetracker.google.com/issues/245258071
- 关键事实：ConstraintLayout 作 item 时 LazyColumn 出现性能问题。作为「Lazy 布局是性能高频区」的证据。

### E14｜Google Issue Tracker（仅搜索摘要）｜LazyListState.animateScrollToItem has jank when scrolling to a stickyHeader item [355607630]
- 来源类型：Google Issue Tracker
- 日期：未检索到
- 版本：未检索到
- URL：https://issuetracker.google.com/issues/355607630
- 关键事实：stickyHeader 场景下 animateScrollToItem 出现卡顿。

### E15｜Google Issue Tracker（仅搜索摘要）｜Compose 1.1 huge performance regression in LazyColumn [204328131]
- 来源类型：Google Issue Tracker
- 日期：未检索到
- 版本：Compose 1.1
- URL：https://issuetracker.google.com/issues/204328131
- 关键事实：历史大回归（作为「Lazy 布局曾出现整数量级性能回归」的先例，说明该模块对版本敏感）。当前状态未检索到。

### E16｜Google Issue Tracker（仅搜索摘要）｜Text crashes on longer texts, when inside LazyColumn [312294386]
- 来源类型：Google Issue Tracker
- 日期：未检索到
- 版本：未检索到
- URL：https://issuetracker.google.com/issues/312294386
- 关键事实：长文本放进 LazyColumn 会崩溃。与小说阅读「整章长文本 + 列表」的组合直接相关。

### E17｜官方 API 参考｜PausableComposition
- 来源类型：Android Developers API reference
- 日期：未检索到
- 版本：Added in 1.8.0
- URL：https://developer.android.com/reference/kotlin/androidx/compose/runtime/PausableComposition
- 关键事实：可暂停组合（1.8.0 引入），支持把组合工作切分到多帧完成，已在 lazy 布局预取路径默认启用。对「首屏/翻章不掉帧」是可用的新杠杆。

### E18｜上游提交｜Enable strong skipping by default
- 来源类型：JetBrains/kotlin 源码提交
- 日期：未检索到（提交页只给 SHA）
- 版本：随 Kotlin 2.0.20 发布
- URL：https://github.com/JetBrains/kotlin/commit/192e5565f484b399b33ed9e959793922f0aeb3d0
- 关键事实：Compose 编译器 strong skipping 默认开启，减少不稳定参数导致的无效重组。项目 Kotlin 2.3.20 天然享受该收益。

### E19｜官方文档｜Compose 预览屏幕截图测试
- 来源类型：Android Developers / Android Studio 官方文档
- 日期：未检索到
- 版本：不适用
- URL：https://developer.android.com/studio/preview/compose-screenshot-testing
- 关键事实：官方提供 Compose Preview Screenshot Testing，可在 JVM 上对 Composable 做像素级回归。补「可验证性」欠账的最短路径（比 instrumentation 便宜得多）。

### E20｜Stack Overflow｜Android. W/OpenGLRenderer: Bitmap too large to be uploaded into a texture
- 来源类型：Stack Overflow 问答
- 日期：未检索到
- 版本：不适用
- URL：https://stackoverflow.com/questions/34976645/android-w-openglrenderer-bitmap-too-large-to-be-uploaded-into-a-texture
- 关键事实：超过 GPU 纹理上限的 Bitmap 无法上传，印证 AGENTS §2.6「长条图必须分块/切片绘制」不是保守而是被公开问题反复验证的红线。

### E21｜Stack Overflow｜How to reduce StaticLayout delay when using long text
- 来源类型：Stack Overflow 问答
- 日期：未检索到
- 版本：不适用
- URL：https://stackoverflow.com/questions/61508064/how-to-reduce-staticlayout-delay-when-using-long-text
- 关键事实：长文本 StaticLayout 构建耗时明显。该成本属平台级（Compose 文本底层同为 StaticLayout 系），小说「整章一次性分页」是该成本的最坏用法。

### E22｜Lint 规则文档｜GestureBackNavigation
- 来源类型：Google 官方 lint 规则说明（googlesamples 站点）
- 日期：未检索到
- 版本：不适用
- URL：https://googlesamples.github.io/android-custom-lint-rules/checks/GestureBackNavigation.md.html
- 关键事实：检出 KeyEvent.KEYCODE_BACK 的使用并给出 warning。项目把 dispatchKeyEvent 改成 onKeyDown/onKeyUp 后仍需确认没有残留 KEYCODE_BACK 拦截逻辑。

---

## 4. 硬伤（必须如实列出）

### H1｜「flash / lite / 低占用」与 Compose 基线成本存在结构性张力，且项目零实测
Compose 的 runtime 与首次组合成本是真实存在的固定开销（低端机更明显），官方给出的解药就是 Baseline Profile（约 30% 代码执行提速，E9）。而项目现状是：无 Baseline Profile、无 Macrobenchmark 模块、无 Android CI。后果：①「启动快」无法被 Release 实测证伪或证实；②任何重组回归不会被流水线拦住；③按 AGENTS §5「所有性能结论只认 Release 实测」，这一维现在是未验证状态，不能算达标。

### H2｜性能问题定位链路比 View 系统更长，AI 与人都会写出「看起来对但掉帧」的代码
- Lazy 布局是公开 jank 高发区：ConstraintLayout 作 item（E13）、animateScrollToItem 遇 stickyHeader（E14）、历史大回归（E15）、长文本在 LazyColumn 内崩溃（E16）。
- 长文本排版底层仍是 StaticLayout 系成本（E21 早在 View 时代就存在），而 StackView 小说阅读是按章全量分页 + Canvas 绘制，属该成本的最坏用法。
- 漫画侧：超 GPU 纹理上限的 Bitmap 直接上传失败（E20），与 AGENTS §2.6 互为印证。

### H3｜工具链版本耦合紧，升级不是免费的
AGP 9.0 把 Gradle 9.1.0、JDK 17、SDK Build Tools 36.0.0、KGP 2.2.10 全部变成硬下限（E3），且 android DSL 类只实现新公共接口（major release 的 API 收窄）。项目当前全踩在默认值上是好事，但也意味着任何一环单独升级都会牵动其余四环；叠加 Nav3/adaptive 等仍在快速演进的 API，长期存在「升不动 → 卡在旧版 → 吃不到性能修复」的风险。

---

## 5. 最可能失败场景（3 个，按概率×代价排序）

### S1｜「低占用/启动快」在真机上被否，且无人能复现
- 触发：M2 阶段功能持续堆叠，feature 层加入重型首屏（封面图、榜单卡、图源解析列表）；无 Baseline Profile、无 Macrobenchmark、无 Android CI。
- 表现：冷启动首帧变慢、首屏重组抖动；问题只在低端真机出现，模拟器（MuMu 1080×1920 Android 15）看不出来。
- 后果：违反 AGENTS §3.7 与 §5（不虚报、只认 Release 实测），里程碑 Gate 无法收口。
- 兜底：先加 baselineprofile 模块 + Macrobenchmark 冷启动/滚动用例，CI 里跑 assembleRelease + 冒烟脚本，把「快」变成可回归指标。

### S2｜自绘三件套（PTQ 翻页 / 长条漫切片 / 文本分页）在边界输入下崩或爆内存
- 触发：① PTQ 移植代码沿用每帧新建 Path/Bitmap 的写法（反 E12）；② 超长条漫宽高超过 GPU 纹理上限（E20），BitmapRegionDecoder 分块策略在极端长宽比下切片数爆炸；③ 超长章节一次性 Canvas 分页，StaticLayout 构造成本叠加。
- 后果：Bitmap too large to be uploaded into a texture、OOM、翻页掉帧到不可用；违反 AGENTS §2.6 的 ≤64 MiB 预算。
- 兜底：翻页绘制路径全面走 drawWithCache 缓存；长条图强制按显示宽度 inSampleSize 采样 + 切片上限断言；分页改增量（可视窗口 + 预取 N 页）。

### S3｜targetSdk 36 双强制项 + 自写导航状态机，产生返回栈回归
- 触发：API 36 起 edge-to-edge 不可 opt-out（E6）、预测返回默认开启且 onBackPressed 不再被调用 / KEYCODE_BACK 不再派发（E5/E7）。项目导航是自写 open 状态 + BackHandler，manifest 未声明 enableOnBackInvokedCallback。
- 表现：某条返回路径在真机手势返回时静默失效（尤其 Reader 内「章末→上一章」「弹层→关闭」这类多级返回）；或 ≥600dp 设备上方向/resize 限制被系统忽略导致布局错乱。
- 后果：命中 AGENTS §1.5「边角瞬间跳变比没做更差」；这类问题用模拟器键盘返回键测不出来（KEYCODE_BACK 已成弃用路径）。
- 兜底：全部返回改走 BackHandler/PredictiveBackHandler，显式声明 android:enableOnBackInvokedCallback="true"，lint 开 GestureBackNavigation，用第二台测试机跑手势返回冒烟（绝不用用户真机）。

---

## 6. 证据缺口（未检索到 / 未验证，明确列出）

| # | 缺口 | 影响 | 建议补法 |
|---|---|---|---|
| G1 | Google Issue Tracker 全部直连超时（74.125.x / 142.251.x:443 timeout），E13–E16 仅取到搜索摘要，issue 创建/更新日期与当前状态均未检索到 | 无法判断这些问题是否已修、影响哪些 Compose 版本 | 换网络节点后重取，或用 issuetracker.google.com/issues/<id> 的 JSON 形态接口 |
| G2 | Compose BOM 2026.03.01 的精确库版本映射未取到（developer.android.com 与 mvnrepository 均超时） | 无法确认 ui/foundation/material3 具体版本号，也就无法核对已知缺陷是否落在该版本 | 从本地 Gradle 依赖报告 gradlew :app:dependencies 反查（离线可得，最可靠） |
| G3 | Navigation 3 的官方稳定版版本号与发布日期未取到（官方 release notes 正文未获取，命中页面均为二手站点） | 影响「是否该迁移 Nav3」的判断 | 本轮不依赖该结论：项目用自写状态机，暂无需 Nav3 |
| G4 | 无「Compose vs View 在文本分页 + 自定义翻页动画」的官方对比基准 | 无法给出量化性能差 | 自建 Macrobenchmark 用例是最实际补法，官方不会提供这类细分基准 |
| G5 | E10 关于「Compose 库自带 profile 只覆盖库内部」的表述为综合推断，未取到官方逐字原句 | 影响 Baseline Profile 收益预估的严谨性 | 补抓 baselineprofiles/overview 正文（当前被导航壳截断） |
| G6 | **已闭环**：2026-12-25 经代理 curl 取到官方英文正文 319,101 bytes，E5 三条结论已全部改为逐字引用（edge-to-edge / 预测返回 / 600dp） | — | 无 |
| G7 | 本轮为纯检索审计，未在本机跑任何 gradlew / lint / Macrobenchmark | 6.5 的性能分与 7.0 的可验证性分是「按现状推断」，不是实测 | 由主代理在合并结论前补一次 Release 冷启动实测 |

---

## 7. 给主代理的取舍建议（建设者口径）

1. **路线本身不用换**：Compose 是官方 Compose-first 下的默认正解（E1/E2），项目形态（单 Activity、无 WebView、自绘重负载、Rust 数据层）与 Compose 强项完全对得上；切回 View 系统唯一换来的是「更可预测的启动开销」，代价是放弃官方长期投入与全部现代工具链。
2. **真正的短板是基建不是框架**：Baseline Profile + Macrobenchmark + Android CI 三项补齐，加权分可从 8.09 提到约 8.5，且是唯一「确定能提分」的动作。
3. **三条立刻可执行的整改**（成本低、直接消掉已知硬伤）：① TextReaderScreen 章节/书签 items(count) 加 key + contentType（E11 直接命中）；② PTQ 翻页绘制路径审查 drawWithCache 覆盖率，禁止每帧新建 Path/Brush（E12）；③ manifest 显式声明 android:enableOnBackInvokedCallback="true"，清理残留 KEYCODE_BACK 拦截（E7/E22）。
4. **现在不建议做的事**：引入 Nav3（自写状态机已够用，且会引入 alpha pin 风险）；引入 Room/Hilt（数据层在 Rust，加了就是重复真源）。
