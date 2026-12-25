# StackView 安卓技术栈审计 · 反方报告（路线：Compose）

- 角色：独立子代理「android-compose-critic」，反方立场（专找缺陷、失败案例、社区批评、迁移陷阱、生产事故、维护风险）
- 日期：2026-12-25
- 事实基线：E:\tools\scratch\stack-audit\android-facts.md（只读，未改动 E:\MangaStack 任何文件）
- 检索量：6 次 web_search（累计 16 条查询）+ 13 次 web_fetch；部分 Google 官方页正文抓取失败，已在 §6 如实登记

## 0. 结论速览

**加权总分 7.07 / 10（反方口径）**。判定：Compose 作为 Android UI 栈本身没有否决级硬伤；真正的风险不在「选 Compose」，而在**当前工程状态**——无 Android CI、无 Baseline Profile、无真机验证、170KB 原型脚手架未退役、返回栈自写且未声明预测返回。

一句话反方结论：**这不是「Compose 不行」，是「用当前这套 Compose 工程纪律，M2 的 Gate 无法被证明通过」。**

## 1. 九维度自评分与加权总分

| # | 维度 | 权重 | 得分 | 反方评分理由（要证据） |
|---|------|------|------|------------------------|
| 1 | 产品目标匹配 | 20% | 7.5 | 自绘能力够（Canvas/PointerInput 可承载 PTQ 仿真翻页与条漫长图），但**文本分页没有一等公民 API**：Compose 未公开 TextLayoutResult 的分页/断行结果，实测社区只有手工方案（E15），我们自研「Canvas 文本分页」等于自带一个长期维护的排版引擎 |
| 2 | 实际性能 | 15% | 6.5 | 无 Baseline Profile、无 Macrobenchmark（事实 L14），性能无回归闸门；LazyColumn 复杂 item 的 jank 是有 issue 佐证的常态（E1/E2/E8），封面/长图加载型的 jank 在 2M 用户级生产复盘里被明确记录（E14） |
| 3 | AI 生成/调试稳定性 | 20% | 6.0 | 已有硬证据：38 处 _state.value= 竞态待改、lint 初始 5 errors、批量弃用 API 清单（事实 L17/L25）；AI 在 Compose 上最常犯的是导航代际错误与状态提升错误，而本项目导航是**自写状态机**，等于绕开了官方模式、也绕开了官方纠错样本 |
| 4 | 生态与文档 | 8% | 8.5 | 官方文档、BOM、AndroidX release notes、issuetracker 检索链路完整，是全维度最强项 |
| 5 | 部署依赖 | 7% | 8.0 | 依赖极少、无第三方 SDK 引入面；但 AGP 9 built-in Kotlin（E10/E11）与 Rust .so 的 16KB page size（E9）是两个外部时间炸弹 |
| 6 | 可验证性 | 15% | 5.5 | **最弱项**。CI 只有 Rust（事实 L15），Android 侧仅 assembleDebug+lintDebug 本地绿；无截图基线、无 UI 回归、无性能基线；红线禁止真机 → 一切结论只能来自 MuMu 模拟器（事实 L21） |
| 7 | 长期维护 | 10% | 6.5 | PrototypeApp 170KB 未退役 + PTQ 5 文件本地 fork（上游小社区、无上游修复回流）+ 每月 BOM 升级 + 自写导航/自写分页三线并行维护 |
| 8 | 已知缺陷 | 5% | 6.0 | 检索到 7 条与阅读器直接相关的 open/历史 issue（见 §2），其中 BackHandler 两条（E4/E5）与文本重排一条（E7）命中我们的核心路径 |
| 9 | Play 政策合规 | 5% | 7.5 | 无广告/IAP/统计 SDK，政策面小；但 target API 逐年强制（E16）、16KB（E9）、edge-to-edge 不可 opt-out、>=600dp 禁锁方向（E13）四件事都在 12 个月内到期；另有非技术风险：图源兜底功能与 Play 版权/IP 政策天然冲突，若上架需重新评估 |

加权计算：7.5×0.20 + 6.5×0.15 + 6.0×0.20 + 8.5×0.08 + 8.0×0.07 + 5.5×0.15 + 6.5×0.10 + 6.0×0.05 + 7.5×0.05
= 1.500 + 0.975 + 1.200 + 0.680 + 0.560 + 0.825 + 0.650 + 0.300 + 0.375 = **7.065 ≈ 7.07**

对照：若把「可验证性」从 5.5 提到 8.0（补 Android CI + Baseline Profile + 截图基线），总分升到 7.44；若「AI 稳定性」从 6.0 提到 7.5（清 38 处 value= 与退役脚手架），升到 7.37。**两项都不依赖换栈，只依赖工程纪律。**

## 2. 缺陷与失败案例清单（逐条标注严重性 / 版本 / 修复状态）

### 与阅读器核心路径直接相关（严重性：高）

**D1 · Text 重测导致编辑/排版抖动（镜像到分页场景）**
- 严重性：高（小说 50% 轨道的排版地基）
- 来源类型：GitHub Issue（第三方库 ComposeTextEditor）｜标题：updateBookKeeping re-measures every paragraph on every edit｜状态：open｜创建 2026-07-21｜版本：未标注
- URL：https://github.com/Darkrock-Studios/ComposeTextEditor/issues/36
- 关键事实：Compose 文本测量在每次变更时对每个段落重测，没有增量失效；这正是我们用 Canvas 自研分页时会踩的同一类坑（每次改字号/改行距 → 全章重排）。

**D2 · 预测返回下 BackHandler 与 NavigationEventHandler 的优先级冲突**
- 严重性：高（我们未用 Navigation 库，全靠 BackHandler 自写）
- 来源类型：Google Issue Tracker｜标题：Parent's BackHandler takes precedence over child's NavigationEventHandler｜编号 422730945｜修复状态：摘要未显示 Fixed 标记，按未修复处理｜版本：未标注
- URL：https://issuetracker.google.com/issues/422730945
- 关键事实：父子嵌套返回处理的优先级不由调用方直觉决定；我们「MainActivity + FeatureHostActivity + 自写 open 状态机 + BackHandler」三层叠加，属该 issue 的典型形态。

**D3 · Activity 恢复后 BackHandler 失效**
- 严重性：高（FeatureHostActivity 与主 Activity 切换后返回键失灵 = 用户被困）
- 来源类型：Google Issue Tracker｜标题：BackHandler not working correctly after activity resumes after being paused｜编号 279118447｜修复状态：未检索到明确状态｜版本：未标注
- URL：https://issuetracker.google.com/issues/279118447

**D4 · LazyListState.animateScrollToItem 到 stickyHeader 的 jank**
- 严重性：中高（章节列表/书源列表跳转定位）
- 来源类型：Google Issue Tracker｜编号 355607630｜标题：LazyListState.animateScrollToItem has jank when scrolling to a stickyHeader item｜修复状态：未检索到｜版本：未标注
- URL：https://issuetracker.google.com/issues/355607630

### 迁移与构建链路风险（严重性：高）

**D5 · AGP 9 built-in Kotlin 变更（与 kapt 互斥，MULTIPLATFORM 插件不可与 application 同用）**
- 严重性：高（现行 AGP 9.0.1 + Kotlin 2.3.20，正在这条变更的正中间）
- 来源类型：Google 官方文档仓库（android/skills，AGP 9 upgrade 指南，raw 全文抓取成功 17147 字符）｜标题：migrate-to-built-in-kotlin.md｜状态：现行｜版本：AGP 9.0+
- URL：https://github.com/android/skills/blob/main/build-system/agp/agp-9-upgrade/references/android/build/migrate-to-built-in-kotlin.md
- 关键事实（逐字要点）：AGP 9.0 起 built-in Kotlin 默认开启，不再需要 org.jetbrains.kotlin.android；kotlin-kapt 与 built-in Kotlin 不兼容，必须迁 KSP 或改用 com.android.legacy-kapt；built-in Kotlin 开启后 org.jetbrains.kotlin.multiplatform 不得与 com.android.application/com.android.library 同用；KGP 版本由 plugins 块中 >=2.2.10 的其他 Kotlin 插件自动对齐。
- 对栈View的含义：现在无 Room/kapt，所以侥幸没炸；但一旦引入注解处理（哪怕是 AI 顺手加的 Hilt），构建会当场红。

**D6 · AGP 9 移除了 enableLegacyVariantApi，改用 android.newDsl**
- 严重性：中
- 来源类型：第三方 AGP 插件兼容矩阵（AGP Plugin Status，非官方但维护活跃）｜页面 AGP 9.0.0（Current Release 9.1.0）｜状态：已移除
- URL：https://agp-status.frybits.com/agp-9.0.0/
- 关键事实：AGP 9.0.0-beta01 起设置 android.enableLegacyVariantApi=true 直接抛 EvalIssueException，提示该属性在 9.0 被移除、应改用 android.newDsl。

**D7 · 16KB page size 强制要求（直接命中我们的 Rust .so）**
- 严重性：高（唯一一个会让「已经能跑」的包在上架/新设备上崩掉的外部强制项）
- 来源类型：Android Developers Blog｜标题：Prepare your apps for Google Play's 16 KB page size compatibility requirement｜发布 2025-05-08｜版本：Android 15+ 设备 / Play 提交要求
- URL：https://android-developers.googleblog.com/2025/05/prepare-play-apps-for-devices-with-16kb-page-size.html
- 关键事实：仅确认标题与存在性（正文抓取两次超时）；二手来源（censuus / slackroid，2026 年更新）称新提交与更新需 16KB 对齐，最终期限 2027-02-01——**该日期未在官方正文核实，按未验证处理**。
- 对栈View的含义：cargo ndk -P 24 产出的 libstackview_core.so 是否 16KB 对齐、是否有 verify 步骤，事实文件里**没有任何证据**。这是我最担心的「已经做完但没验过」的项。

### 生态与版本可用性（严重性：中）

**D8 · Navigation 3 仍在 alpha，且 API 在做破坏性重命名**
- 严重性：中（不构成当前缺陷，但否决「以后换 Nav3 就稳了」这个自我安慰）
- 来源类型：AndroidX release notes 聚合站｜navigation3 1.3.0-alpha07｜日期 2026-12-16
- URL：https://simonmarquis.github.io/androidx-release-notes/groups/navigation3.html
- 关键事实：新增 predictivePopTransformSpec，旧 NavDisplay 重载被 DeprecationLevel.HIDDEN 隐藏，位置传参调用方必须迁移。注：事实文件写「Nav3 stable」，检索到的发布线仍是 1.3.0-alpha07，**该「stable」说法我未能证实**。

**D9 · Compose 1.12 与 AGP 9 的互锁（二手但具体）**
- 严重性：中｜来源类型：工程博客（单人博客，弱证据）｜标题：Compose 1.12 forces AGP 9, and AGP 9 breaks kotlin-android — remove the plugin, don't upgrade it｜日期 2026-08-27
- URL：https://thelogbook.kohod.fr/2026/08/27/compose-2026-agp9-remove-kotlin-android-plugin/
- 关键事实：新版 Compose 要求 AGP 9，AGP 9 又要求移除 kotlin-android 插件，形成「不能只升一个」的联动；同一论点有 JetBrains 官方博客标题佐证（Update your Kotlin projects for Android Gradle Plugin 9.0，2026-01，正文抓取仅得导航骨架）。
- URL（JetBrains）：https://blog.jetbrains.com/kotlin/2026/01/update-your-projects-for-agp9/

**D10 · Compose BOM 2026.03.01 版本存在性只有弱证据**
- 严重性：低｜来源类型：Maven 索引页标题｜URL：https://mvnrepository.com/artifact/androidx.compose/compose-bom/2026.03.01
- 关键事实：Maven Central 该坐标 404（Compose BOM 只发 Google Maven），dl.google.com 直取返回 application/octet-stream 无法解析；官方 release notes 正文未取得。**BOM 与各库映射关系未核**。

### 历史/低相关（严重性：低，仅作模式参考）

- **D11** LazyColumn 复杂 item（ConstraintLayout）性能问题｜issuetracker 245258071｜https://issuetracker.google.com/issues/245258071 —— 我们不用 ConstraintLayout，但印证「item 越复杂，Lazy 越吃布局成本」。
- **D12** AndroidView 作为 pager 子项时创建卡顿｜issuetracker 241959701｜https://issuetracker.google.com/issues/241959701 —— 一旦为复用 PTQ 而走 AndroidView 封装，翻页首帧会掉。
- **D13** Compose 1.1 LazyColumn 巨大性能回归｜issuetracker 204328131｜https://issuetracker.google.com/issues/204328131 —— 历史事件，说明 Lazy 容器曾是回归高发区，且**我们没有性能回归闸门去发现下一次**。

## 3. 社区批评与生产事故复盘

**C1 · 2M+ 用户银行 App 的 Compose 生产复盘（最强的一手经验类证据）**
- 来源类型：工程博客（作者自述 Senior Android Dev，VietinBank）｜标题：Compose in Production - What Google docs won't tell you｜日期 2024-01-15
- URL：https://khoivan.dev/blog/jetpack-compose-best-practices/
- 关键事实（原文抓取成功）：章节标题直指六类事故——The State Management Trap、The Recomposition Hell That Melted Phones、The Animation That Crashed Samsung Phones、The TextField That Lost User Input、The Image Loading Disaster（AsyncImage 每次重组重取 + crossfade 触发重组）、The Navigation Memory Leak；作者自述图片类 jank 降低 91%（自述数据，无第三方验证）。
- 对我们的映射：漫画封面/长图 = Image Loading Disaster 同类；PTQ 动画 = Animation Crashed Samsung Phones 同类（Canvas 合成 + 大 Bitmap，OEM 机型差异大）；自写导航 = Navigation Memory Leak 同类但无官方诊断工具。

**C2 · 迁出 Compose 的单例叙事（弱证据，仅记录存在）**
- 来源类型：Medium 个人博客｜标题：Why I Migrated My App from Jetpack Compose to Flutter｜日期未取得｜URL：https://medium.com/@AnkitSuda/why-i-migrated-my-app-from-jetpack-compose-to-flutter-77126507b325
- 态度：不作为论据。只说明「迁出」叙事在社区存在，但单例、无数据、且方向是 Flutter（违反我们红线），不构成选型反证。

**C3 · Compose 文本分页没有官方答案（稀缺性证据）**
- 来源类型：Stack Overflow｜标题：Text pagination in Jetpack Compose｜提问 2024-04-05｜score 0｜view 298｜1 个答案
- URL：https://stackoverflow.com/questions/78281839/text-pagination-in-jetpack-compose
- 关键事实（StackExchange API 抓取成功）：提问者用「预估值 pageCount + 反复测量」的土办法解决分页；整个社区没有高票标准答案（高票=不存在，本身就是结论）。Compose 侧唯一相关内部件是 StaticLayoutFactory，但其注解为 @InternalPlatformTextApi（官方 API 页标题确认），不可依赖。

**C4 · 快速滑动渲染跟不上（跨生态交叉验证）**
- 来源类型：GitHub Issue（腾讯 KuiklyUI，Compose DSL 渲染层）｜标题：Compose DSL LazyColumn 渲染不及时问题｜创建 2025-12-02｜状态 open
- URL：https://github.com/Tencent-TDS/KuiklyUI/issues/752
- 关键事实：复杂 item + 快速滑动时整列表渲染跟不上。与 E1/E2 同向，说明这不是单一库问题而是 Lazy 布局模型的固有代价。

## 4. 最可能失败场景（3 个）

**S1 · 小说分页在高字号/长章节下崩掉翻页动画的时序（概率最高）**
触发链：改 200% 字号或切字体 → 全章重排（D1 同型问题）→ 分页在 UI 线程外的测量结果晚到 → PTQ 三页 Bitmap 已按旧页表预合成 → 中间帧出现半行/错行/闪白。证据：事实 L13（PTQ 三页 Bitmap + Canvas 合成）、L18（60 处 Items 无 key 的章节/书签列表）、D1、C3、事实 L25（AnchoredDraggableState.confirmValueChange 弃用等 API 漂移）。为什么难发现：无截图基线、无真机、无 Macrobenchmark。

**S2 · 返回栈在预测返回 + 双 Activity 下错乱，用户退出即丢阅读位置**
触发链：Android 16 设备（targetSdk 36）→ 预测返回手势 → manifest 未声明 enableOnBackInvokedCallback → 仍走旧路径 → MainActivity 与 FeatureHostActivity 两层 + 自写 open 状态机 + BackHandler 叠加 → 父级抢先消费（D2）或 resume 后失效（D3）→ 退到桌面而非书架。为什么致命：违反 §1.6「一次点击回到上次那一句」的北极星，且属「看起来正常、偶发才复现」类，最容易被判为玄学。

**S3 · 「本地绿、合并红」的基座断裂**
触发链：AGP 9 built-in Kotlin + Kotlin 2.3.20 + compose plugin 三者版本对齐规则（D5/D9）→ 某次顺手加注解处理器或升 Compose → kapt/MULTIPLATFORM 互斥报错 → 本地 gradle 缓存还能过、干净环境失败 → 因为根本没有 Android CI（事实 L15），只有 Rust 的 ci-gate 是绿的 → 判定「CI 绿=可合并」。叠加 D7（16KB 未验证）→ 第一个真实 AAB 在 Android 15+ 设备上 dlopen 失败。

## 5. 证据清单（E1–E17）

| 编号 | 来源类型 | 标题 | 日期 | 版本 | URL | 关键事实 |
|---|---|---|---|---|---|---|
| E1 | Google Issue Tracker | LazyListState.animateScrollToItem has jank when scrolling to a stickyHeader item (355607630) | 未取得 | 未标注 | https://issuetracker.google.com/issues/355607630 | stickyHeader 目标位滚动有 jank |
| E2 | Google Issue Tracker | LazyColumn performance issues when items are ConstraintLayout (245258071) | 未取得 | 未标注 | https://issuetracker.google.com/issues/245258071 | 复杂 item 布局拖累 Lazy |
| E3 | Google Issue Tracker | Compose 1.1 huge performance regression in LazyColumn (204328131) | 未取得 | Compose 1.1 | https://issuetracker.google.com/issues/204328131 | 历史重大回归 |
| E4 | Google Issue Tracker | Parent's BackHandler takes precedence over child's NavigationEventHandler (422730945) | 未取得 | 未标注 | https://issuetracker.google.com/issues/422730945 | 返回优先级不受调用方控制 |
| E5 | Google Issue Tracker | BackHandler not working correctly after activity resumes after being paused (279118447) | 未取得 | 未标注 | https://issuetracker.google.com/issues/279118447 | resume 后返回失效 |
| E6 | Google Issue Tracker | Creation of AndroidView as child of pager column is laggy (241959701) | 未取得 | 未标注 | https://issuetracker.google.com/issues/241959701 | View 互操作在翻页里首帧卡 |
| E7 | GitHub Issue | updateBookKeeping re-measures every paragraph on every edit (ComposeTextEditor #36) | 2026-07-21 | 未标注 | https://github.com/Darkrock-Studios/ComposeTextEditor/issues/36 | 全段重测、非增量 |
| E8 | GitHub Issue | Compose DSL LazyColumn 渲染不及时问题 (KuiklyUI #752) | 2025-12-02 | 未标注 | https://github.com/Tencent-TDS/KuiklyUI/issues/752 | 快滑复杂 item 掉渲染 |
| E9 | 官方博客 | Prepare your apps for Google Play's 16 KB page size compatibility requirement | 2025-05-08 | Android 15+/Play | https://android-developers.googleblog.com/2025/05/prepare-play-apps-for-devices-with-16kb-page-size.html | 16KB 对齐为提交强制项（正文未取到，日期 2027-02-01 未官方核实） |
| E10 | Google 官方文档仓库 | migrate-to-built-in-kotlin.md（AGP 9 upgrade） | 现行 | AGP 9.0+ | https://github.com/android/skills/blob/main/build-system/agp/agp-9-upgrade/references/android/build/migrate-to-built-in-kotlin.md | built-in Kotlin 默认开、kapt 不兼容、MULTIPLATFORM 不可与 application 同用、KGP 自动对齐 |
| E11 | 第三方兼容矩阵 | AGP Plugin Status · AGP 9.0.0 | 现行（Current 9.1.0） | AGP 9.0.0 | https://agp-status.frybits.com/agp-9.0.0/ | enableLegacyVariantApi 已移除，改用 android.newDsl |
| E12 | AndroidX 发布说明聚合 | navigation3 1.3.0-alpha07 | 2026-12-16 | 1.3.0-alpha07 | https://simonmarquis.github.io/androidx-release-notes/groups/navigation3.html | predictivePopTransformSpec、旧重载 HIDDEN、仍 alpha |
| E13 | 官方博客 | The future is adaptive: Changes to orientation and resizability APIs in Android 16 | 2025-01-23 | Android 16 | https://android-developers.googleblog.com/2025/01/orientation-and-resizability-changes-in-android-16.html | 方向/可调整性限制在 API 36 被弱化（正文超时，标题+日期确认） |
| E14 | 工程博客（生产复盘） | Compose in Production - What Google docs won't tell you | 2024-01-15 | Compose 1.x | https://khoivan.dev/blog/jetpack-compose-best-practices/ | 六类生产事故：状态陷阱/重组地狱/动画 OEM 崩溃/TextField 丢输入/图片 jank/导航泄漏 |
| E15 | Stack Overflow | Text pagination in Jetpack Compose | 2024-04-05 | 未标注 | https://stackoverflow.com/questions/78281839/text-pagination-in-jetpack-compose | 无官方分页 API，只有手工 pageCount 方案，score 0（无高票答案） |
| E16 | Play Console 帮助 | Target API level requirements for Google Play apps | 未取得 | 现行 | https://support.google.com/googleplay/android-developer/answer/11926878 | 目标 API 逐年强制（仅标题级证据） |
| E17 | 官方文档（弱） | Support 16 KB page sizes | 未取得 | 现行 | https://developer.android.com/guide/practices/page-sizes | 存在性确认；正文多次抓取超时 |

补充（标题级、未取正文）：JetBrains 2026-01「Update your Kotlin projects for Android Gradle Plugin 9.0」；thelogbook 2026-08-27「Compose 1.12 forces AGP 9…」；medium「Why I Migrated My App from Jetpack Compose to Flutter」。

## 6. 证据缺口（必须承认的未检索到）

1. **Google 官方页正文系统性抓取失败**：developer.android.com 与 android-developers.blogspot.com 直连超时；developer.android.google.cn 镜像只返回导航骨架（清洗后正文仅约 1.5K 字符，无实质条款）。因此 16KB 精确期限、API 36 逐条行为变更、AGP 9 release notes 正文，**均未取得一手全文**，只到标题级或二手级。
2. **未检索到**：issuetracker 上述各条的具体修复状态与修复版本（snippet 不含 Fixed/Verified 标记）。一律按「未确证已修」计入。
3. **未检索到**：PTQFlipper 上游任何 issue/维护动态（社区过小，GitHub 检索无有效命中）——这意味着本地 fork 无外部修复来源。
4. **未核实**：Compose BOM 2026.03.01 的官方 release notes 与映射版本（Maven Central 404、Google Maven 返回 octet-stream）；Kotlin 2.3.20 的 GitHub release 元数据被 API 限流（403）。
5. **未验证（且无法验证）**：MuMu 模拟器外的任何性能结论；真机红线（Z81QAEZ6222KH）禁止，故 §1 中性能分 6.5 属于「按缺证据打折」，不是「实测差」。
6. **未检索**：Rust .so 的 16KB 对齐实测（需 check_elf_alignment.sh / llvm-readelf 本地跑，属证据链缺口而非检索缺口）。

## 7. 反方必修项（按性价比排序，不要求换栈）

1. **加 Android CI job**（assembleDebug + lintDebug + 一次 Macrobenchmark 冒烟），否则一切「绿」都只是本地缓存绿。
2. **Baseline Profile 用 Macrobenchmark 生成**（不是 Compose 自带 profile；后者只覆盖库内部，事实 L14/L28）。
3. **16KB 对齐立刻验一次**：cargo ndk 产物跑 ELF 段对齐检查，出证据；这是唯一会在真机上「装得上但打不开」的项。
4. **返回栈一次性定稿**：声明 enableOnBackInvokedCallback，把 MainActivity/FeatureHostActivity/自写 open 三层压成一层可观测状态，并回归「暂停-恢复-返回」用例（对 D2/D3）。
5. **文本分页做成可测模块**：给「改字号/切字体/超长章节/末页」四个 case 固化页表快照，先能测再谈快。
6. **退役 PrototypeApp**（170KB）与清掉 38 处 _state.value=，这两项直接抬「AI 稳定性」分。

—— 报告完。所有结论只基于 §5 列出的可点开来源；无来源处已写「未检索到」。
