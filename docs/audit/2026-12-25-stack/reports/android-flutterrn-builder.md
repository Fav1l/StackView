# StackView 安卓技术栈审计 · Flutter 3.x 与 React Native（New Architecture）

> 角色：**建设者（builder）**。目标是替这两条路线找出最强论据（官方推荐、性能/启动数据、适用场景），同时如实列出 2–4 个硬伤，并对照 StackView 红线：原生双端、无 WebView 正文、拒绝跨平台模拟 UI（AGENTS.md §3.1）。
>
> 审计日期：2026-12-25 · 执行者：android-flutterrn-builder（独立子代理）· 网络：全部经 `http://127.0.0.1:10808`（先探测 `docs.flutter.dev` 返回 HTTP 200，再开始抓取；未出现"超时即判定网站不可用"的误判）。
>
> 只读约束：未修改 `E:/MangaStack` 任何文件。项目事实基线取自 `E:/tools/scratch/stack-audit/android-facts.md`（Kotlin 2.3.20 + Compose、AGP 9.0.1、compileSdk/targetSdk 36、minSdk 24、40 个 .kt / 约 10,975 行、PTQFlipper 5 文件整库移植、Rust SQLite 经 JNI）。

## 0. 方法与检索量

- **12 个检索批次**，全部 `curl -x http://127.0.0.1:10808` 经代理抓取；每次并发 5–10 个 URL，失败逐条重取，未把代理故障记成站点不可用。
- 一手来源：`docs.flutter.dev`（架构总览、Impeller、App size、FAQ、3.50.0 发布说明）、`reactnative.dev`（0.82/0.89 发布博客、Performance、Architecture、Versions）、`developer.android.com`（target API 政策、16 KB page size）、`api.github.com`（`flutter/flutter`、`microsoft/react-native-windows` 的 issue 正文与检索）、`api.stackexchange.com`。
- 所有 issue 编号、日期、状态均取自 GitHub API 返回的 JSON；**未检索到正文的条目标注"未检索到"，不臆造编号与链接**。

## 1. 结论先行

| 路线 | 加权总分 | 一句话判断 |
| --- | --- | --- |
| **Flutter 3.x** | **5.9 / 10** | 单语言 + 自绘引擎 + 可验证性最强，是两条路线里唯一值得做"Canvas 重负载原型"的；但长图能力有 6 年未修的一手 issue，且明文违反 §3.1 与 Windows 的 Win32/D2D 要求。 |
| **React Native + New Architecture** | **4.6 / 10** | 生态最大、新架构已是唯一路径；但 JS 线程模型是动画性能天花板，Windows 端 RNW 落后 core 4 个 minor，自定义字体在新架构下仍未支持。 |

**建设者结论**：两条路线都不建议替换现行 Kotlin/Compose + Rust 内核主线。若未来**只**为验证"自绘翻页/长图切片"做一个 Android 端一次性实验原型，Flutter 3.50 + Impeller 是二者中唯一值得试的；但不得进主线、不得承担 Windows 端、不得作为"省工程量"的退路（AGENTS §1.3：工程成本只占 10%）。

## 2. Flutter 3.x：建设者能拿到的最强论据

### 2.1 官方定位与渲染路径（对 StackView 有利的一面）

- 官方架构总览自述："Flutter is a **cross-platform UI toolkit** that is designed to allow code reuse across operating systems"，Android 上由引擎把 widget 树画进 Canvas，再交给系统层的 Skia 完成 GPU 绘制（[architectural-overview](https://docs.flutter.dev/resources/architectural-overview)）。这句话既是它的能力来源，也是它违反 §3.1 的自证。
- Impeller："As of the 3.27 release, Impeller is the default rendering engine for both iOS and Android API 29+"，在引擎构建期预编译 shader，消除运行时 shader 编译抖动；不支持 Vulkan 的机型自动回落 legacy OpenGL（[Impeller](https://docs.flutter.dev/perf/impeller)）。**minSdk 24 的 StackView 会有相当一部分设备走回落路径，这一点常被忽略。**
- 对 StackView 的实际意义：PTQFlipper 那种"纯 Canvas 合成 + 手势状态机"的翻页动画，在 Flutter 里对应 `CustomPainter` + `Canvas`，是 framework 最擅长、也最少被跨语言打断的形态；这比 RN 的 JS/Reanimated 路线更接近已有实现。

### 2.2 性能与启动：官方能给到的数据边界（不吹）

- 官方 FAQ 原话："Flutter is designed to deliver smooth **60fps and 120fps** animations. Flutter apps compile directly to native machine code"；Android 侧 Dart 代码 AOT 编译，经 NDK 打包进 APK/AAB（[FAQ](https://docs.flutter.dev/resources/faq)）。
- 官方 App size 页给定的度量口径：Android 的 download size 按 **arm64-v8a、约 640dpi 设备**计算，用 `flutter build apk --analyze-size` 或 Play Vitals 读取；页面示例只有 iOS 的 5.4 MB 压缩 / 13.7 MB 未压缩（[app-size](https://docs.flutter.dev/perf/app-size)）。
- **未检索到 Flutter 官方给出的 Android 冷启动（TTID/TTFD）基准数字**。因此"Flutter 启动比原生快/慢多少"在本报告中一律不作为结论；任何这类说法都需要我们自己打 Release 包在 MuMu 上实测（见 §6）。
- 可用的正向证据只有结构性推断（标注为推断）：AOT + Impeller 预编译 shader 消除了 JIT 预热与 shader 抖动两个传统抖动源，首帧稳定性理论上优于 RN 的 Hermes 初始化 + JS bundle 求值路径。

### 2.3 硬伤（对照红线，必须如实列出）

**硬伤 1：长图/大图是结构性弱项，正踩 StackView 漫画红线。**

- [`flutter/flutter#28417`](https://github.com/flutter/flutter/issues/28417) "BitmapRegionDecoder equivalent"，2019-02-24 开，**至今 open** —— Flutter 没有 Android `BitmapRegionDecoder` 的等价 API。而 AGENTS §2.6 是硬规则："超出 GPU 安全纹理尺寸的长条图必须用 BitmapRegionDecoder 分块/切片绘制，禁止整图塞 GPU"。
- [`#74172`](https://github.com/flutter/flutter/issues/74172) "Vertically long images rendered blurry on certain devices"，2021-01-18 开，**至今 open** —— 长图在部分设备直接发虚。对条漫是致命观感问题。
- [`#193218`](https://github.com/flutter/flutter/issues/193218)（2026-09-23，open）大图头部触发 Skia/APNG 无界内存分配导致 OOM；[`#193779`](https://github.com/flutter/flutter/issues/193779)（2026-10-04，open）`cacheWidth/cacheHeight` 的降采样走 bilinear 且无 mipmap，大比例缩小会走样。
- 结论：条漫最核心的"长图分块 + 按显示宽度采样 + 内存预算 ≤64 MiB"，在 Flutter 上要自己用 `dart:ui` 的 `instantiateImageCodec` + 手动切片 + 自定义 paint 重写一遍，**没有官方 API 保证**，且已知 issue 说明底层就弱。

**硬伤 2：明文违反 §3.1，且 Windows 端无法满足 Win32/D2D/DirectWrite。**

- 红线原文："不引入 Electron / **Flutter** / WebView 正文"；Windows 段要求 Win32/Direct2D/DirectWrite。
- Flutter 3.50.0 的 Windows 段条目证明桌面端是自家 GL 渲染栈，而非 D2D："Switches windows to opengles 3"（PR 191516）、"Uses offscreen MSAA when implicit msaa isn't available"（PR 190256）、"[Win32] Ignore mouse move events without capture when dragging"（PR 190029）（[3.50.0 release notes](https://docs.flutter.dev/release/release-notes/release-notes-3.50.0)）。标题栏/系统菜单/原生 EDIT 控件只能插件化或全自绘。
- 即便忽略红线，Windows 端等于再养第二条渲染栈，无法与 ADR-0003 的 Rust 内核 + Win32 壳共用壳层。

**硬伤 3：想用原生 View 补长图/翻页短板，性能反而更差。**

- [`#167547`](https://github.com/flutter/flutter/issues/167547) "[PlatformView] Hybrid composition can be slow on android"（2025-04-22，open）；[`#180831`](https://github.com/flutter/flutter/issues/180831) "Impeller has noticeably worse performance than Skia when using Platform View / Texture"（2026-01-12，open）。
- 3.50 仍在修 HCPP："Fix an ANR in HCPP rotation due to platform <-> raster thread deadlock"（PR 190638）、"[Android] Fix 1px edge clipping on Platform Views"（PR 190311）、新增 `--[no-]enable-hcpp` 构建开关（PR 189955）。
- 也就是说"Flutter 壳 + 原生 View 做漫画"这条折中路线，恰好落在官方自己承认最慢、最不稳定的路径上；而这正是 StackView 最不想妥协的地方。

**硬伤 4（合规）：16 KB 页面对齐问题不在应用侧可控。**

- [`#193545`](https://github.com/flutter/flutter/issues/193545) "[Android][16 KB] ARM64 release libflutter.so has a misaligned GNU_RELRO end (3.44.2 and 3.47.5)"，2026-09-30 开，**至今 open**。
- Android 官方 16 KB 页面要求：升级到 **AGP ≥ 8.5.1** 并使用 uncompressed shared libraries，再用 `bundletool dump config` 验证 `PAGE_ALIGNMENT_16K`（[page-sizes](https://developer.android.com/guide/practices/page-sizes)）。应用侧能对齐自己的 `.so`，但 `libflutter.so` 的对齐缺陷只能等引擎修复或换版本。

## 3. React Native + New Architecture：建设者能拿到的最强论据

### 3.1 官方立场：新架构已是唯一路径

- RN 0.82 博客标题即 **"A New Era"**（2025-10-08）："the **first React Native that runs entirely on the New Architecture**"，同时宣布 Legacy Architecture 已冻结（"In future versions we will be removing the remaining code from the Legacy Architecture"），`newArchEnabled=false` 不再被支持（[0.82](https://reactnative.dev/blog/2025/10/08/react-native-0.82)）。
- RN 0.89（2026-12-09）："continues **removing the Legacy Architecture** on iOS and Android"；新项目默认 SwiftPM、`structuredClone`/`DOMException`、Shared Animation Backend 默认开启（[0.89](https://reactnative.dev/blog/2026/12/09/react-native-0.89)）。0.84 起 Hermes V1 成为默认（官方博客索引 "React Native 0.84 - Hermes V1 by Default"）。
- 新架构能力：Fabric 渲染器、TurboModules、Codegen、**同步读取布局**（"we can avoid this issue entirely with synchronous access to layout information"），确实解决了旧桥批处理延迟与测量闪烁（[About the New Architecture](https://reactnative.dev/architecture/landing-page)）。

### 3.2 硬伤

**硬伤 1：JS 线程模型是天花板，官方文档自己承认。**

- 官方 Performance 页原话：目标是 "at least **60 frames per second**"；"**JavaScript thread is locked up** because the ScrollView lives on the main thread"；dev 模式"performance suffers greatly"，必须 Release 构建测（[performance](https://reactnative.dev/docs/performance)）。
- 对 StackView：PTQ 仿真翻页是"三页 Bitmap 缓存 + 每帧 Canvas 合成 + 手势与动画状态机紧耦合"。放进 JS/Reanimated 工作线程，每帧跨语言调度与 Bitmap 传递都会成为抖动源；Flutter 至少是同一线程模型内的 Dart → Skia。**这是两条路线里 RN 最硬的天花板。**

**硬伤 2：Windows 端（RNW）明显落后，新架构模块仍在补课。**

- RNW 文档站版本选择器最高只到 **0.85**（"0.85 0.85 0.84 0.83 0.82 and older"），而 RN core 已到 **0.89** —— 落后 4 个 minor（[RNW docs](https://microsoft.github.io/react-native-windows/docs/getting-started)）。
- `microsoft/react-native-windows` 上仍是 open 的补课 issue：[`#15316`](https://github.com/microsoft/react-native-windows/issues/15316) "New Architecture: support custom .ttf fontFamily"（2025-11-06）、[`#15429`](https://github.com/microsoft/react-native-windows/issues/15429)/[`#15430`](https://github.com/microsoft/react-native-windows/issues/15430)/[`#15431`](https://github.com/microsoft/react-native-windows/issues/15431) "Upgrade DateTimePicker / WebView / Video module to support new architecture"（2025-12-02）。
- StackView 的 Windows 端要求 Win32/D2D 原生 + **内置霞鹜文楷自定义字体** + 自绘菜单。RNW 连"新架构下自定义 ttf fontFamily"都还没支持——这条几乎是把 AGENTS §4"默认正文字体 = 内置霞鹜文楷"直接挡在门外。

**硬伤 3：版本节奏与 AI 生成代码的错配。**

- 一年内 0.82 → 0.89：0.87 上 "Strict TypeScript API"、0.89 移除大量 Legacy API（`RCTBridge` 系列初始化器、`RCTModuleData`、`RCTTimingModule`、`RCTProfile` systrace API 等）。AI 生成的旧模式代码会在升级时集中失效，而本项目已有 11k 行 Kotlin + Rust JNI 资产，迁移期会叠加双份不稳定。
- 这与 android-facts.md 记录的已知 AI 失败模式（导航代际错误、弃用 API、`_state.value=` 竞态）是同一类风险，只是 RN 的版本面更大。

**硬伤 4：体积/启动的隐性成本。** Hermes 运行时 + Fabric + Codegen + Metro 构建链会重新引入一份 JS 运行时与 bundle；StackView Windows M0 基线 115.6 MB 尚未达到 80 MB 目标（AGENTS §3.7），再叠一层 JS 运行时与跨端壳，与"flash、lite、占用低"的产品理念背道而驰。

## 4. 关键证据（15 条）

| # | 来源类型 | 标题 | 日期 / 版本 | URL | 关键事实 |
| --- | --- | --- | --- | --- | --- |
| E1 | 官方文档 | Impeller rendering engine | 文档随 Flutter 3.50（页脚更新 2026-11-23） | https://docs.flutter.dev/perf/impeller | 3.27 起 Impeller 为 iOS 与 Android API 29+ 默认；构建期预编译 shader；不支持 Vulkan 时回落 legacy OpenGL。 |
| E2 | 官方发布说明 | Flutter 3.50.0 release notes | 2026-11-11 | https://docs.flutter.dev/release/release-notes/release-notes-3.50.0 | Android 段：AGP 9 警告、修 HCPP 旋转 ANR（PR 190638）、PlatformView 1px 裁切修复（PR 190311）、新增 `--[no-]enable-hcpp`（PR 189955）、Android 17(API 37+) 不再用 ReLinker（PR 189146）；Windows 段："Switches windows to opengles 3"（PR 191516）。 |
| E3 | 官方 FAQ | Flutter FAQ | 随 3.50 文档 | https://docs.flutter.dev/resources/faq | 原话："designed to deliver smooth 60fps and 120fps animations"；Android 侧 Dart 代码 AOT 编译、经 NDK 打包。 |
| E4 | 官方文档 | Flutter architectural overview | 同上 | https://docs.flutter.dev/resources/architectural-overview | 自述为 cross-platform UI toolkit，Android 上把 widget 树画进 Canvas 后交给 Skia；即"自绘 UI"而非原生控件。 |
| E5 | GitHub issue | `flutter/flutter#28417` BitmapRegionDecoder equivalent | 2019-02-24，open | https://github.com/flutter/flutter/issues/28417 | 6 年多未提供 BitmapRegionDecoder 等价 API；与 AGENTS §2.6 长图分块硬规则直接冲突。 |
| E6 | GitHub issue | `flutter/flutter#74172` Vertically long images rendered blurry on certain devices | 2021-01-18，open | https://github.com/flutter/flutter/issues/74172 | 长图在部分设备渲染发虚；条漫观感风险。 |
| E7 | GitHub issue | `flutter/flutter#193218` Unbounded memory allocations in Skia/APNG ImageGenerator from large image headers cause OOM | 2026-09-23，open | https://github.com/flutter/flutter/issues/193218 | 大图头部可触发无界内存分配 → OOM；与 §2.6 的 ≤64 MiB 解码预算目标相冲突。 |
| E8 | GitHub issue | `flutter/flutter#193779` cacheWidth/cacheHeight decode-time resize aliases large downscales | 2026-10-04，open | https://github.com/flutter/flutter/issues/193779 | 降采样走 bilinear 无 mipmap，大比例缩小走样；"按显示宽度采样解码"这条我们的硬要求没有官方高质量实现。 |
| E9 | GitHub issue | `flutter/flutter#193545` [Android][16 KB] ARM64 release libflutter.so misaligned GNU_RELRO end | 2026-09-30，open | https://github.com/flutter/flutter/issues/193545 | 3.44.2 / 3.47.5 的 libflutter.so 在 16 KB 页面上对齐异常，应用侧不可修。 |
| E10 | GitHub issue ×2 | `flutter/flutter#167547` HCPP slow / `#180831` Impeller worse than Skia on PlatformView | 2025-04-22 / 2026-01-12，均 open | https://github.com/flutter/flutter/issues/167547 · https://github.com/flutter/flutter/issues/180831 | 混合合成慢；PlatformView/Texture 场景 Impeller 反而不如 Skia —— "Flutter 壳 + 原生 View"折中路线的最差区间。 |
| E11 | 官方博客 | React Native 0.82 - A New Era | 2025-10-08 | https://reactnative.dev/blog/2025/10/08/react-native-0.82 | "the first React Native that runs entirely on the New Architecture"；Legacy 架构冻结、`newArchEnabled=false` 不再支持。 |
| E12 | 官方博客 | React Native 0.89 | 2026-12-09 | https://reactnative.dev/blog/2026/12/09/react-native-0.89 | 继续在双端移除 Legacy 架构；SwiftPM 默认；`structuredClone`/`DOMException`；Shared Animation Backend 默认。 |
| E13 | 官方文档 | Performance Overview | 随 0.89 文档 | https://reactnative.dev/docs/performance | 目标 "at least 60 frames per second"；"JavaScript thread is locked up"；dev 模式性能严重劣化，必须 Release 测。 |
| E14 | 官方文档 | About the New Architecture | 随 0.89 文档 | https://reactnative.dev/architecture/landing-page | Fabric / TurboModules / Codegen / 同步布局读取；新架构确实解决了旧桥批处理与测量闪烁。 |
| E15 | GitHub issue ×4 + 官方站点 | RNW 新架构补课清单 + 版本落后 | 2025-11-06 / 2025-12-02 | https://github.com/microsoft/react-native-windows/issues/15316 · /15429 · /15430 · /15431 · https://microsoft.github.io/react-native-windows/docs/getting-started | 新架构下自定义 ttf fontFamily 未支持；WebView/DateTimePicker/Video 模块仍在升级；RNW 版本选择器最高 0.85，落后 core 0.89。 |
| E16 | 官方政策 | Google Play target API level requirement | 现行（2026-08-31 生效） | https://developer.android.com/google/play/requirements/target-sdk | 2026-08-31 起新应用与更新必须 target Android 16（API 36）或更高——StackView 已 targetSdk 36，两条路线均不构成障碍。 |
| E17 | 官方政策 | Support 16 KB page sizes | 现行 | https://developer.android.com/guide/practices/page-sizes | 要求 AGP ≥ 8.5.1 + uncompressed shared libraries，并用 bundletool 验证 `PAGE_ALIGNMENT_16K`。 |

## 5. 最可能失败场景（3 个）

**S1 · 条漫首屏直接崩：长图解码没有官方分块路径。**
触发路径：条漫单章 8000×24000 PNG → Flutter 侧最自然的写法 `Image.network`/`Image.memory` 整图解码 → 撞 GPU 纹理上限或触发 E7 的无界分配 OOM；改用 `cacheWidth` 降采样 → 撞 E8 的 bilinear 走样；改用 `instantiateImageCodec` 手动切片 → 等于在 Dart 侧重写一遍 `BitmapRegionDecoder`，且要自己管 ≤64 MiB 预算与解码取消。早期 demo 在 1080×1920 上"看着能跑"，一上真机长图就发虚（E6）或 OOM。
**S2 · Windows 端被迫二选一：另写一套原生，或违反红线。**
触发路径：Android 用 Flutter 快速出效果 → 到 Windows 发现 Flutter 是自家 GL 渲染栈（E2），拿不到 Win32 菜单/D2D 文本，内置霞鹜文楷的排版细节（字重、行高、纸页四边质感）要重新用 Flutter 文本引擎逼近；或转 RNW → 版本落后 4 个 minor（E15）、新架构下自定义 ttf 未支持（E15 #15316），字体方案直接卡死。最终只能"Android 一套 Flutter + Windows 一套原生"，双栈维护，彻底背离 ADR-0003 的共享 Rust 内核 + 双端原生壳。
**S3 · 迁移期 AI 生成代码的集中返工。**
触发路径：把 11k 行 Kotlin（含 PTQFlipper 77 KB 单文件、`PrototypeApp.kt` 170 KB 脚手架、Rust JNI `CoreBridge`）迁到 Dart 或 TS，AI 在两种生态里都会混入过时写法（Flutter 侧 PlatformView/HCPP 旧 API 与 AGP 9 迁移；RN 侧 Legacy `RCTBridge` 系列、旧导航、旧 `Animated`）。回归面覆盖"首章/末章、首页/末页、空书架、超长/超宽"全部边界，等于在 M2 中途把已收口的地基推倒重来——而 AGENTS §1.1 的 Gate 是二元的，不允许"先迁了以后再补"。

## 6. 证据缺口（如实列出）

1. **无实测数据**：本次为文档/issue 审计，未在 MuMu（1080×1920 / Android 15）上跑 Flutter 或 RN 的 Release 冷启动、内存、长图滚动帧率。所有"启动/帧率"结论均为结构性推断，已逐条标注。
2. **无官方跨框架性能对比**：Google 与 Meta 均未发布 Flutter vs RN 的一手基准；检索到的 Stack Overflow 最高票仅 [question 63605821](https://stackoverflow.com/questions/63605821/react-native-re-architecture-vs-flutter-performance-comparison)（2020-08-26，score 1），时效与质量均不足，**不作为证据使用**。
3. **Google Issue Tracker 未检索**：需登录且 Flutter 主用 GitHub；本报告未引用任何 issuetracker.google.com 条目。
4. **RNW 版本支持页 404**：`microsoft.github.io/react-native-windows/docs/version-support` 返回 Page Not Found；"最高 0.85"来自文档站顶部版本选择器文本，属间接证据。
5. **16 KB Play 强制时间点未逐字取到**：`page-sizes` 页面正文只确认了 AGP 8.5.1 + uncompressed shared libraries 的技术要求与 bundletool 校验方法，未取到明确的"某日期起强制"原句，故本报告不写具体日期。
6. **PTQFlipper → Flutter CustomPainter 的可行性无公开案例**：未检索到把掌阅式 mesh/阴影翻页完整移植到 Flutter 的工程博客或开源实现，移植工作量只能估算。
7. **Flutter Android 最小包体基线未取到一手数字**：App size 页示例为 iOS，未给 Android hello-world 的 arm64 基线。

## 7. 对 StackView 的针对性判断

1. **产品目标匹配（权重最高）两条路线都不及格**：§3.1 明文"不引入 Electron / Flutter / WebView 正文"，且 Windows 要求 Win32/D2D/DirectWrite。Flutter 是自绘跨平台 UI（E4 自证），RN 是 JS 驱动的跨平台 UI，两者都属于"跨平台模拟 UI"。这不是工程取舍，是红线。
2. **若把红线视为可讨论**（仅作假设，非建议）：Flutter 在"单一语言 + 自绘 Canvas + 可验证性"上明显优于 RN，尤其适合 PTQ 翻页这种纯 Canvas 动画；但它在**长图分块解码**（E5/E6/E7/E8）这一漫画核心能力上恰好是最弱的一环，与 AR 50/50 里漫画那一半正面冲突。RN 则在动画线程模型（E13）与 Windows 端（E15）双输。
3. **迁移经济学不成立**：现网 11k 行 Kotlin + 40 个 .kt + 5 文件 PTQFlipper 整库移植 + Rust `stackview-core`（`library.db` 真源、JNI 清单/路径传输、`BitmapRegionDecoder` 切片）。Flutter/RN 迁移＝UI 层全丢、桥接层重写（Dart FFI 或 TurboModule）、漫画解码重写，收益只有"跨平台"一项，而本项目根本不需要 iOS。
4. **唯一可考虑的用法（受限）**：若将来要验证某个自绘交互（例如新的翻页曲线或条漫切片算法）是否值得上 Android 主线，可做**一次性、不进仓库、不接 Rust 内核**的 Flutter 3.50 原型，用 Mock 数据验证手感后即弃。**不得**成为正式实现，**不得**碰 Windows，**不得**进 CI。
5. **对主代理的建议**：结论与 Roadmap 无关——继续 Kotlin/Compose + Rust，把"长图切片 + 解码预算 + 16 KB 对齐"作为 Android 侧的验收项；Flutter/RN 仅作为对照组写进 ADR 的"已评估并否决"段落，并引用 E5/E6/E15 三条硬证据说明否决理由不是偏好而是事实。

## 8. 9 维度自评分（10 分制，权重按主代理给定）

| 维度 | 权重 | Flutter 3.x | RN + New Arch | 评分依据（简） |
| --- | --- | --- | --- | --- |
| 产品目标匹配 | 20% | **2** | **1** | 均违反 §3.1；Flutter 至少自绘可逼近原生手感，RN 的 Windows 端连自定义字体都未支持。 |
| 实际性能 | 15% | **7** | **5** | Flutter：AOT + Impeller 预编译 shader，官方 60/120fps 表述；RN：JS 线程 + 60fps 目标自述。均无冷启动实测。 |
| AI 生成/调试稳定性 | 20% | **7** | **5** | Flutter 单语言、编译期报错、hot reload，AI 闭环最短；RN 版本面大（0.82→0.89 连续破坏性变更）、Codegen/TurboModule 配置易错。 |
| 生态与文档 | 7% | **8** | **9** | pub.dev 与 npm 均成熟；RN 生态更大，但质量方差也更大。 |
| 部署依赖 | 6% | **6** | **5** | Flutter 只需 SDK + Gradle（无需 Node/Metro/codegen）；RN 需 Metro + Hermes + Codegen + 原生构建，RNW 额外一层。 |
| 可验证性 | 15% | **8** | **6** | Flutter：widget/golden/integration_test + DevTools timeline + `--analyze-size`；RN：Jest/RNTL 好，但性能与像素级验证弱。 |
| 长期维护 | 9% | **6** | **5** | Flutter 3.x 稳定但 3.50 要求 AGP 9、Windows 嵌入层仍在改（OpenGL ES 3 切换）；RN 一年 4 个 minor 且持续删 Legacy API。 |
| 已知缺陷 | 4% | **4** | **3** | Flutter 长图/大图四项 open issue 正击漫画核心；RN 另有 RNW 新架构补课清单。 |
| Play 政策合规 | 4% | **5** | **6** | 两者 targetSdk 36 均无问题；Flutter 的 `libflutter.so` 16 KB 对齐缺陷未修（E9），RN 无同类一手缺陷记录但也未验证。 |
| **加权总分** | 100% | **5.9** | **4.6** | 计算：Flutter `2×.20+7×.15+7×.20+8×.07+6×.06+8×.15+6×.09+4×.04+5×.04 = 5.87`；RN `1×.20+5×.15+5×.20+9×.07+5×.06+6×.15+5×.09+3×.04+6×.04 = 4.59`。 |

> 评分口径说明："产品目标匹配"按"是否满足原生双端/无 WebView/拒绝跨平台模拟 UI"打分，两条路线因此都被压到 1–2 分；若主代理希望看"假设红线放开"的对照分，可在该维度改用"阅读器适配度"口径（Flutter 约 6、RN 约 5），但加权结论不变：Flutter 仍受长图能力拖累，RN 仍受 Windows 与 JS 线程拖累。

---

_本报告由 android-flutterrn-builder 子代理生成；检索经 `127.0.0.1:10808` 代理；未修改仓库文件。_