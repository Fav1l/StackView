# 漫栈 MangaStack 框架选型对比（Windows + Android）

> 状态：复核 v2 · 2026-12-24 · 负责人：framework-scout（共享任务 task-1）
> 范围：Windows + Android，**无 iOS**。本稿纳入用户新增权重「简约好看、原生感、高性能、低占用、启动快」及「喜欢硬核、愿意为性能用 Win32、不怕开发周期慢/复杂、有耐心」，因此**推翻默认 Flutter 的初稿倾向**。

**证据标记**：`实测` = 本机 2026-12-24 只读探测；`官方` = 官方文档/源码；`基准 A/B/C` = 第三方单机 benchmark（样本小，且 A/B 对 Flutter 的结论互相冲突，只能当假设）；`估算` = 工程判断，必须在 P0 实测验证。

---

## 0. 结论（先看这里）

### 0.1 明确推荐

**当前权重下首选：双原生 + Rust 共享内核。**

> **Rust 共享内核**（来源/网络/SQLite/缓存/下载/图像解码）**＋** **Windows：C++20 Win32 + Direct2D/DirectWrite**（文本输入、菜单、文件对话框用原生 Win32 控件）**＋** **Android：Kotlin + Jetpack Compose**。Rust ↔ C++ 用 C ABI，Rust ↔ Kotlin 用 JNI/UniFFI。

- **Flutter 3.50.4 是第二选择，也是唯一合理的成本回退**；不再作为首选。
- **只做「不带共享内核的纯双端分立」不推荐**（0–20% 复用、两套数据层）；推荐的是「双原生 UI + Rust 共享核心」。
- **若 Win32 的文本/IME/无障碍 P0 门失败**：先退到 **Rust 内核 + WinUI 3 + Compose**（仍是原生双端），再考虑 Flutter。不要因为 Win32 自绘文本难就直接回到跨端自绘。
- **不推荐**：Compose Multiplatform Desktop（JVM 桌面 399MB / 1.34s 基准）、RN Windows（包体 206.8MB、版本落后）、Tauri/Electron/Capacitor（WebView 与“原生感/低占用/无 WebView”相悖）。

### 0.2 当前权重下的排序

| 顺位 | 方案 | 一句话理由 |
|---|---|---|
| **1** | **Rust 核心 + Win32/Direct2D + Android Compose** | 最贴合“原生感/低占用/启动快/硬核”；包体与内存上限最高；代价是 2 套 UI 与 2–3 门语言 |
| 2 | Flutter 3.50.4 | 单代码库、好看、交付最快；Windows 自绘引擎的启动/内存 3.47+ 数据可信度存疑；原生感只能模拟 |
| 3 | Rust 核心 + WinUI 3 + Android Compose | 原生感与 IME/无障碍最稳；Windows 内存约 97MB、包约 30MB（基准 A），比 Win32 重，但比 Flutter 更“真原生” |
| 4 | Kotlin + Compose Multiplatform 1.13.0 | 一套 Kotlin UI 覆盖双端；但 Windows 是 JVM：399MB / 1.34s / 45MB（基准 A）；本机 JDK17 用不上 1.13 的 AppCDS/AOT（需 JDK19/21/25） |
| 5 | Tauri 2（WebView2 + Android WebView） | 安装包小（1.3MB NSIS / 4.1MB 目录）；但 WebView 内存 189–407MB、启动 0.44–1.16s，且违背“无 WebView/原生感” |
| 6 | RN Windows 0.85.4 + React Native 0.89.1 | 基准 B 启动/内存在 Windows 意外不错（502ms / 143MB）；但包体 206.8MB、Hermes 无 JIT 计算约慢 6×、RNW 落后 RN 4 个小版本 |
| 7 | Electron 45 + Capacitor（Android WebView） | 开发成熟；357.1MB 磁盘 / 115.7MB 安装包、348MB idle WS、725ms cold；不适合当前权重 |

### 0.3 为什么推翻“默认 Flutter”

1. **权重变了**：原生感、低占用、启动快和“愿为性能用 Win32”成为核心，开发速度从“第一”降到“可接受代价”。双原生的工程代价（估 1.8–2.5× 首版工作量、2–3 门语言）用户明确接受。
2. **Flutter 在 Windows 上的关键数据有不可忽视的冲突**：基准 A 的 Flutter 3.38.5 是 0.26s / 124MB / 27MB；基准 B 的 Flutter 3.47（Windows 自 3.47 起默认 Impeller）是 cold 3.07s / warm 2.34s / idle WS 197MB / 26.5MB。两者都非官方、单机、版本不同，不能直接比较，但足以拒绝“凭旧数据假定 Flutter 启动快”。[S8][S12][S13]
3. **Android 同口径数据**：Flutter 3.50.1 arm64 APK 15.93MB、前台 PSS 133.5MB、cold TTID 208ms；KMP+Compose 1.26MB、53.6MB、114ms。原生 Compose 基线更轻更快。[S14]
4. **Win32 自绘 ≠ 自动原生感**：Direct2D 和 Flutter 一样要自己画；原生感来自真控件（EDIT/RichEdit）、系统对话框、IME/TSF、UIA、DWM Mica、Segoe UI Variable 等。采用原生壳才有这两项上限；Flutter 只能“像”。这也是必须先过 §7 P0 门的原因。
5. **Flutter 的优点仍然成立**：基准 A 的 0.26s/27MB 说明它并非“不能做”；若优先交付速度或团队只有 1 人，Flutter 仍是正确选择。这是真实取舍，不是技术淘汰。

### 0.4 三条硬约束（不满足就改选）

1. **不自绘可编辑文本**：所有输入框用 Win32 EDIT/RichEdit（或 WinUI 3 TextBox）；Direct2D 只画书架/阅读区/非编辑 UI。
2. **发布物不含 WebView / Electron / JVM**：依赖仅系统 DLL + 静态链接的 Rust/C++（Flutter 回退则仅 Flutter 引擎）。
3. **先过 P0 A/B 门槛再正式开发**（§7）；没有目标机 Release 实测，不用基准数据做承诺。

---

## 1. 权重与本机事实

### 1.1 重排后的决策权重

| 维度 | 权重 | 依据 |
|---|---:|---|
| 简约好看 | 20% | 用户原话；两栈都可做到，不作区分 |
| 原生感 | 20% | 用户原话；真控件/系统 IME/对话框/材质 vs 模拟 |
| 高性能 | 20% | 用户原话；图像长列表、滚动、缩放 |
| 低占用 | 15% | 用户原话；idle 与浏览峰值 |
| 启动快 | 15% | 用户原话；冷/温启动到首帧 |
| 工程成本/可维护性 | 10% | **因用户说“不怕慢/复杂”而下调**（原应更高）；仍计入，不能无视双 UI 维护 |

把“硬核/愿用 Win32/有耐心”视为偏好与约束条件，不单列为“好看”式指标；它直接解释了为什么工程成本只给 10%。加权评分见 §5。

### 1.2 本机事实（2026-12-24 实测，只读，未安装任何东西）

| 项 | 实测结果 | 对选型含义 |
|---|---|---|
| 系统 | Windows 11 专业版 10.0.26300 x64；RAM 15.7GB；E: 剩余 120.4GB | 足够做本机 P0 与基准；GPU 未探测 |
| JDK | Eclipse Temurin **17.0.20.1+1**，`JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot\`；目录 0.30GB | Compose Desktop 的 jpackage 最低 JDK17 可打包；但 1.13 的 AppCDS/AOT 模式需 JDK19/21/25，本机用不了 [S15] |
| VS2022 Build Tools | 17.14.46（17.14.37930.15），安装于 `E:\tools\VS2022BuildTools`，3.35GB；MSVC **14.44.35207**；Windows SDK **10.0.26100.0**；CMake、Ninja 均在 | Flutter Windows 的 C++ 工具链基本齐；Rust MSVC target 也可复用 cl/link。**但 vswhere 未注册 `Microsoft.VisualStudio.Workload.NativeDesktop` workload**；官方要求该 workload，装 Flutter 后需 `flutter doctor` 验证/必要时用 VS Installer 补装 [S6] |
| 其他工具链 | .NET SDK 8.0.426–428；Node.js 存在；Python 存在；**探测时（约 14:50）没有 rustc/cargo/rustup；没有 flutter/dart；没有 adb/sdkmanager/gradle；没有 Android SDK**（`%USERPROFILE%\.android` 只有 adb key） | 两条路都要装 Android SDK；Flutter 还要装 Flutter SDK；双原生还要装 Rust + NDK。Rust 探测时未装（随后 lead 已就绪 1.100.1） |
| 网络 | HTTP 200：Flutter release 存储、docs.flutter.dev、dl.google.com、services.gradle.org、pub.dev、Maven Central、npm、NuGet、static.rust-lang.org、api.github.com；本次 curl `github.com`/`raw.githubusercontent.com` 超时；crates.io 返回 403（反爬） | 官方依赖源可达，满足 Flutter/google 要求；GitHub git 依赖与 cargo 需 P0 验证（403 不代表 cargo 不可用） |
| iOS 需求 | 无 | Flutter 的“多平台复用”只兑现 Windows+Android 两端；不构成对 Flutter 的加分 |

> **状态更新（lead，本轮）**：探测之后，lead 已同步 **Rust 1.100.1 + Android SDK/NDK/Compose 模板就绪** 并开始双端最小构建；探测时的“无 Rust/Android SDK”缺口已开始消除。下文工具链体积仍按安装成本量级计算，发布物对比与风险不变。

**关键区别**：**工具链体积 ≠ 发布体积**。本机已有 3.35GB VS Build Tools；Flutter SDK 压缩包 1.87GB（1,874,685,287 bytes，实测 HEAD）[S2]，Android SDK 官方压缩包至少 269MB（cmdline-tools 142 + platform-tools 8 + build-tools 36.0.0 56 + platform android-36 63）[S18]，另加 Gradle 缓存；双原生则要多装 Rust 与 Android NDK（r27d Windows 745MB zip）[S18]。**双原生工具链可能更大，但发布包更小**——用户要的“低占用”指应用，不是开发机。

---

## 2. 候选方案与版本口径（2026-12-24）

| 代号 | 方案 | 版本/口径 |
|---|---|---|
| A | **双原生 + Rust 核心** | Rust 1.100.1（lead 已就绪）+ C++20 Win32/Direct2D/DirectWrite + Kotlin 2.5.0 + Jetpack Compose（Android） |
| A′ | 双原生 + WinUI 3 | 同上，但 Windows UI 换 WinUI 3（.NET 8 SDK 已有 / C++）；作为 A 的 IME/无障碍回退形态 |
| B | Flutter | **Flutter 3.50.4 stable / Dart 3.14.4**（2026-12-21 发布）[S1] |
| C | Kotlin + Compose Multiplatform | **Compose Multiplatform 1.13.0**（2026-12-01 release）[S16] + Kotlin 2.5.0；Windows = JVM desktop |
| D | Tauri 2 / Electron + Capacitor | Tauri CLI **2.13.1**、Electron **45.8.2**；Windows WebView2 + Android System WebView [S17][S19] |
| E | React Native / RN Windows | react-native **0.89.1**、react-native-windows **0.85.4**（Fabric + Hermes）[S17] |
| F | 原生双端分立（无共享核心） | Win32/D2D + Kotlin/Compose，无 Rust core；仅作基线对照 |

不把 Web（浏览器）列为主目标；无 iOS，故不评 SwiftUI/KMP iOS 侧。

---

## 3. 量化 / 可验证对比

### 3.1 共享代码率与双 UI 维护量（规划估算）

| 方案 | 非 UI 逻辑复用 | 整体代码复用（含 UI） | UI 维护面 |
|---|---:|---:|---|
| B Flutter | — | **90–95%**（Dart；platform runner/插件/平台通道 5–10%） | 1 套 UI；平台差异用插件/条件分支 |
| C Compose MP | — | **85–95%**（Kotlin UI + 逻辑） | 1 套 UI + expect/actual |
| D Tauri 2 | 70–85%（Web 前端 + Rust 命令共享） | **70–85%** | 1 套 Web UI + 平台桥 |
| D′ Electron + Capacitor | 70–85%（Web UI 共享） | **70–85%** | 两套壳/插件 API（Electron Node 与 Capacitor Android） |
| E RN Windows | 70–85%（JS/TS） | **70–85%** | 1 套 RN UI；Windows 原生模块另写 C++ |
| A **双原生 + Rust** | **70–90%**（Rust core：域/DB/网络/缓存/下载/图像处理） | **40–55%**（按 UI 占 50–60% 的规划估算） | **2 套 UI**；设计 token 可共享，控件/测试/发布矩阵 ×2 |
| F 纯原生分立 | 0–20% | **0–20%** | 2 套 UI + 2 套数据层 |

口径：按源码 LOC 估算、不含图片等资产；“共享 core”不含平台 glue。P0 后应用 `cloc` 统计校准。历史工程基准（基准 A）参考：Flutter 2390 LOC / 17 依赖 / 构建 54s；Compose 1857 / 11 / 98s；Tauri 2266 / 25 / 146s；Electron 2424 / 12 / 26s（同功能 Todo，非漫画）。[S12]

**双 UI 维护量的真实成本**：一本漫画的界面约 8–12 屏（书架、搜索/发现、详情、阅读器、下载、设置等），每屏 Windows 与 Android 各写一遍；bug 修复、快捷键、空态、字体回退、窗口缩放、测试均 ×2。可共享的是：设计 token（一份 JSON → 生成两端常量）、OpenAPI/业务说明、截图/验收清单、Rust 核心测试。**估算首版工作量约为 Flutter 的 1.8–2.5×，长期维护 1.5–2×**（工程估算，非实测）。

### 3.2 工具链体积 vs 发布体积

| 方案 | 需新增/已有的工具链（实测或官方数字） | Windows 发布物 | Android 发布物 | 备注 |
|---|---|---|---|---|
| B Flutter | Flutter SDK zip **1.87GB**；Android SDK 压缩包 ≈269MB + Gradle/缓存；VS 3.35GB 已有；JDK17 已有 | **26.5–27MB** 目录（A/B） | **arm64 15.93MB**；universal 45.19MB（C） | 开发机工具链不小；应用比原生重但远轻于 Electron |
| C Compose MP | JDK17 0.30GB 已有；Gradle/缓存 + Android SDK；VS 可选 | **45MB MSI**（A） | **1.26MB** 最小 benchmark（C） | 应用内存/启动差主要来自 Windows JVM，不是 APK |
| D Tauri 2 | Rust（探测时未装；lead 已就绪 1.100.1）+ MSVC 已有；Android 需 SDK+NDK | **4.1MB 目录 / 1.3MB NSIS**（B）；A 报 11MB exe | 未测；需 Android WebView + SDK/NDK | 不含 WebView2 运行时（Win11 自带） |
| D′ Electron+Capacitor | Node 已有（Electron 自包含） | **357.1MB 目录 / 115.7MB NSIS**（B）；A 报 293MB | WebView 壳，未测 | Electron 4 进程、Chromium 全量 |
| E RN Windows | VS Build Tools + SDK + Node + Android SDK/JDK | **206.8MB 目录 / 72.1MB zip**（B） | arm64 16.21MB（C，RN Bare） | 自包含 .NET/Windows App SDK |
| A **双原生 + Rust** | VS 3.35GB 已有 + JDK 0.30GB 已有；新增 rustup-init 12.9MB + Rust 工具链/Android targets + Android SDK ≈269MB + **NDK r27d 745MB**（若用 Rust Android；探测时未装，lead 随后已就绪） | **估 3–8MB** + 资产（P0 实测） | **估 5–10MB/ABI** + 资产（含 Rust `.so`；P0 实测） | 工具链可能最大，但运行时不带 VM/JVM/Chromium |
| A′ WinUI 3 | 同上 + Windows App SDK；.NET 8 已有 | 基准 A 的 WinUI3 同功能 **30MB**（trimmed） | 同 A | A 内存 97MB，比裸 Win32 重但低于 Flutter |

说明：基准 A 的 bundle 为“可运行分发目录或单文件/MSI”；基准 B 的“on disk”为构建产物目录，二者口径不同，别直接等比。1.87GB 是 Flutter SDK **zip** 的 Content-Length；未在本机解压。Android SDK 269MB 只是官方压缩包（cmdline-tools 142 + platform-tools 8 + build-tools 56 + platform 63）[S18]，Gradle 发行版/依赖缓存/模拟器镜像另计。

### 3.3 Windows 启动 / 内存 / 体积：两套第三方基准（互相冲突，必须实测）

**基准 A**（YUKIKEDA/DesktopAppComparison，2026-08-08；Win11 build 26200；i5-13400F / 48GB；Flutter **3.38.5**（早于 Windows 默认 Impeller 的 3.47）、同功能 Todo 应用；PrivateMemorySize64；启动 = 进程创建→空 UI 首帧；见 [S12]）

| 方案 | bundle MB | 峰值 private 内存 MB | 启动 s | 备注 |
|---|---:|---:|---:|---|
| Flutter 3.38.5 | 27 | 124 | **0.26** | 进程创建→空首帧；无图 Todo |
| Compose Multiplatform | 45 | **399** | 1.34 | JVM desktop |
| Tauri 2 | 11 | 189 | 0.44 | 含 WebView2 进程树 |
| Electron 41 | 293 | 252 | 0.48 | 4 进程 |
| WinUI 3 | 30 | 97 | 0.60 | Appx 注册启动 |
| wxWidgets（原生参照） | 100 | **23** | **0.22** | Python/Nuitka；仅作原生下界参照 |
| Avalonia | 37 | 118 | 1.21 | .NET |
| WPF | 155 | 114 | 0.93 | .NET |

**基准 B**（adarSonmez/desktop-framework-benchmark，2026-11-07；Win11 build 26300；Ryzen 7 7840HS / 15GB；10k 行虚拟列表；1 cold + 10 warm，warm 中位数；Flutter **3.47 Impeller**、RNW 0.85、Electron 45、Tauri 2；见 [S13]）

| 方案 | cold ms | warm ms | idle WS MB | idle private MB | peak WS MB | 磁盘 MB | 安装包 MB |
|---|---:|---:|---:|---:|---:|---:|---:|
| Flutter 3.47（Impeller） | **3067** | **2336** | 197 | 207 | 219 | 26.5 | — |
| RN Windows 0.85（Hermes） | 502 | 458 | 143 | 133 | 208 | 206.8 | — |
| Electron 45 | 725 | 546 | 348 | 220 | 450 | 357.1 | 115.7 |
| Tauri 2 | 1162 | 614 | 407 | 212 | 515 | 4.1 | 1.3 |

**怎么读这两张表**：
- **不能把 A 的 Flutter 0.26s 当作当前 Flutter 3.50 的承诺**。B 的 Flutter 3.47 启用 Windows Impeller 后（3.47 起默认 [S8]）出现 3.07s cold / 2.34s warm / 197MB idle WS；A 的 3.38.5 是 0.26s / 124MB。可能是版本/GPU/测量口径/负载差异（A 测空 UI 首帧，B 测 10k 列表首绘；A 用 runner 注入 `GetProcessTimes`，B 用进程启动→首屏）。**结论不是“Flutter 一定慢”，而是“Flutter 在 Windows 的启动/内存必须目标机复测，不能当已知优势”**。
- **Tauri 也不稳定**：A 189MB / 0.44s vs B 407MB / 1.16s（WebView2 进程数 7）；说明 WebView 内存受运行时/页面影响大。
- **原生参照**：wx 23MB / 0.22s、WinUI3 97MB / 0.60s、WPF 114MB / 0.93s；Win32+Direct2D 没有同口径公开样本，**预期位于 wx 与 WinUI 之间（估 30–70MB、<0.3s）**，需 P0 用同一负载实测，不能把估算写成事实。
- 两者均为**独立、单机、样本小、非官方**的 benchmark；A 与 B 的硬件、负载、内存指标（Private vs Working Set）不同。只用于定假设和设门槛。

### 3.4 Android 启动 / 内存 / 包体（基准 C，物理 Pixel 6）

**基准 C**（dunca/mobile-stack-benchmark，2026-12-18；Pixel 6 / Android 17 API 37 / Mali-G78；Release；Flutter **3.50.1**、Compose MP **1.13.0**、RN 0.88.1；10 cold / 5 warm；`dumpsys meminfo`；见 [S14]）

| 方案 | arm64 APK MB | universal MB | 前台 PSS MB | cold TTID / Ready ms | warm ms | 启动 CPU ms |
|---|---:|---:|---:|---:|---:|---:|
| KMP + Compose MP 1.13 | **1.26** | 1.26 | **53.6** | **114 / 107** | **44** | **75** |
| RN Bare 0.88 | 16.21 | 52.70 | 84.8 | 120 / 282 | 44 | 380 |
| RN Expo | 21.51 | 67.43 | 89.8 | 120 / 173 | 45 | 450 |
| **Flutter 3.50.1** | **15.93** | 45.19 | **133.5** | **208 / 208** | 118 | 690 |

- 该基准是轻量工具 App（4 个子系统，**无图片**）：Flutter 的 `Graphics` PSS 72.0MB vs Compose 34.0MB；前台 private dirty 107.3MB vs 44.5MB；背景 PSS 66.0MB vs 22.6MB。[S14]
- 它是 KMP+Compose（Kotlin 共享逻辑 + Compose Android UI 的 CP 侧），**可作为本方案 Android 端基线近似**（我们额外有 Rust `.so` 与图片缓存，数值会升）。纯 Android Kotlin+Compose 可能略轻。
- 这组是 3 个 benchmark 中与当前 Flutter 版本最接近（3.50.1 vs 3.50.4）且物理设备的数据：**在 Android 上，Flutter 的基线内存/启动/包体都明显高于 Compose 原生**。漫画图片会放大绝对值，但方向性有参考价值。

### 3.5 编译/运行时：AOT、JIT、WebView 与渲染栈

| 方案 | 发布态 | 调试态 | 渲染/运行时要点 | 对启动/内存的含义 |
|---|---|---|---|---|
| A 双原生 | Rust/C++ **AOT** 原生码；Android Kotlin → ART（AOT/profile） | 原生调试器 | Win32 消息循环 + Direct2D/DirectWrite；Android 用平台 HWUI/Compose + Skia | 无 VM/JS 引擎/浏览器；预期最低基线（需实测） |
| B Flutter | 移动/桌面 **Dart AOT 原生码**；debug 才 JIT；Impeller（Windows 自 3.47、Android API29+ 默认）[S3][S4][S8] | JIT + hot reload | 自带引擎（C++）+ Skia/Impeller；**不渲染系统原生控件** [S5][S11] | AOT 不等于低内存：引擎 + GPU 纹理/渲染目标仍占内存；Android Graphics PSS 72MB；Windows Impeller 数据冲突 |
| C Compose MP（Windows） | **JVM 字节码 + JIT**（默认）；1.13 可 AppCDS/AOT 但需 JDK19/21/25，本机 JDK17 不可用 [S15] | JVM 调试 | Skiko/Skia + Compose；Android 侧 ART | JVM 基线大：399MB / 1.34s（A）；升级 JDK25 做 AOT 会增加包体与复杂度 |
| D Tauri 2 | Rust **AOT** + 前端 JS 在 WebView2（V8 JIT） | Web 开发工具 | Windows WebView2 / Android WebView；系统提供浏览器 | 包小，但 Chromium 基线内存；不同机器/运行时差异大 |
| D′ Electron 45 | Node/Chromium 自带 | 同上 | Chromium（V8 JIT）+ Node 运行时 | 4 进程，348MB idle WS；包 357MB |
| E RN Windows | Hermes 预编译字节码 **无 JIT**；Fabric | Metro/JS 调试 | JS 引擎 + 原生 XAML 控件；RNW 0.85 自包含 .NET/WinUI | 启动快（502ms）但纯 JS 计算慢（基准 B：cpuPrimes 约为 V8/.NET 的 6×）；包 206.8MB |
| A′ WinUI 3 | C++/C#（.NET）原生；可用 ReadyToRun 等 | 原生调试 | XAML/WinUI 3，Windows App SDK | 97MB / 0.60s / 30MB（A）；“真原生控件”最稳 |

**AOT 的边界**：Flutter release 确实是 AOT，但启动还要初始化引擎/GPU 与加载字体/纹理；B 的 Flutter 3.47 在 Dart `main()` 前约 2.2s 花在引擎/GPU 初始化。Compose Multiplatform 的 Windows 还是 JIT；AppCDS/AOT 缓存只是可选项且需更高 JDK。RN Windows 虽 Hermes 无 JIT，仍受 JS/原生桥与 207MB 包体拖累。**JIT 不是原罪，WebView/Chromium 才是最大的固定内存来源，VM 其次。** [S13][S15]

### 3.6 图像长列表 / 大图内存（漫画的核心变量）

**像素决定内存**：一张解码后的 RGBA 位图 ≈ 宽 × 高 × 4 字节。

| 原图 | 解码 RGBA | 按屏宽 1080 采样（约 1080×1620） |
|---|---:|---:|
| 1600×2400（常见单页） | **15.36 MB** | 7.0 MB |
| 2560×3840（4K 页） | **39.3 MB** | 7.0 MB |
| 800×20000（长条） | **64.0 MB** | 需分块：800×4096 ≈ 13.1MB/块 |

- **Flutter**：`ImageCache` 默认 **1000 张 / 100MiB**（源码常量）[S9]；若用原图尺寸加载，约 7 张 1600×2400 就把 100MiB 塞满，加上 GPU 纹理/渲染缓存与 Impeller 的额外显存，漫画场景很容易到 300MB+。必须用 `cacheWidth`/`ResizeImage` 按物理屏宽解码；默认缓存只约束“图片缓存”，不约束 GPU 侧的纹理/中间 surface。Windows Impeller 的 GPU 显存回归（#196198，已关闭）说明该后端仍年轻。[S8][S22]
- **Compose**：`LazyVerticalGrid` + Coil 3（KMP）或自写 `ImageDecoder` 采样；内存上限由 JVM heap/Android bitmap 决定。桌面 JVM 以 399MB 为基线（A），比 Flutter 更高；Android Compose 53.6MB 基线（C）更低。
- **原生双端**：Windows 用 WIC 采样解码 + `ID2D1Bitmap`/D3D 纹理；Android 用 `ImageDecoder` 目标尺寸 / `BitmapRegionDecoder` 分块。可完全控制采样、线程、LRU、GPU 驻留；长条图必须分块（D3D11 FL11 纹理上限常见 16384px；20000px 长条直接超）。**这是相对 Flutter 最大的可控优势。**
- **WebView/Electron**：图片由浏览器解码，内存不可直接控；浏览器的内存下限已 189–348MB（A/B），漫画峰值会更高。

**设计硬指标（两栈通用，P0 验证）**：
1. 按显示尺寸解码：`targetWidth = 屏宽 px × devicePixelRatio × 1.0–1.25`；不保留原图（除非 4× 缩放时按需重新解码）；4K 屏可上限 2160–2560px 宽。
2. **长条图分块**：每块高度 ≤4096px；先渲染首块，滚动时拼；解码放后台线程；同一时刻最多 2 块在解码。
3. **内存缓存上限**：桌面/Android 各 64MB（或可用内存 1/8 的较小者）；`ImageCache` 若回退 Flutter：`PaintingBinding.instance.imageCache.maximumSizeBytes = 64 << 20; maximumSize = 200;`。GPU 预算单独计，不混入。
4. **预取窗口 ≤ 2 页**（当前页 + 下一页）；快速滑动时取消不在视口的解码；`PageView.builder` / `LazyVerticalGrid` 必须虚拟化，禁止一次性构建全列表。
5. **异常与上限**：单图最大像素数（如 50MP）白名单；解码失败降级占位；`onTrimMemory`/系统内存压力时清空缓存；页面关闭即释放 `ui.Image`/bitmap/HWND surface。
6. **测量**：Windows 用 `GetProcessMemoryInfo` + GPU 显存计数器（或 WPR/GPUView），Android 用 `dumpsys meminfo` 的 PSS/Graphics；同一组 30 页 + 5 长条，测冷加载、连翻 200 页、4× 缩放、10 分钟后的峰值。

---

## 4. 工程与平台能力矩阵（必须覆盖的其余维度）

### 4.1 SQLite、文件缓存、下载与后台

| 方案 | SQLite / 文件缓存 | 后台/下载 |
|---|---|---|
| A 双原生 + Rust | `rusqlite`/`sqlx` + bundled SQLite；WAL；schema/migration/缓存淘汰全部在 Rust 一份实现；Windows 与 Android 路径由平台注入（`%LOCALAPPDATA%` / `filesDir`、cacheDir）。可控性最高，测试一处。 | Rust `tokio`/`reqwest` 下载队列：Range 断点续传、校验、临时文件原子重命名、并发/限速。Windows 托盘/后台线程；Android **WorkManager + 前台服务（FGS type=dataSync）+ 通知**。下载逻辑共享 80%+。 |
| B Flutter | `sqflite`（Android/iOS）/`sqflite_common_ffi`（Windows）或 `drift` + `sqlite3_flutter_libs`；`path_provider`；文件缓存自己写；Dart isolate 可做重活。成熟但 Windows 需选适配包。 | Dart isolate 只保前台；Android 后台需 WorkManager/FGS 插件或平台通道；Windows 关窗后需托盘/原生 helper。插件质量不一致。 |
| C Compose MP | Android：Room/SQLDelight/SQLite；KMP `SQLDelight`；Windows JVM 用 JDBC SQLite；okio 文件；Coil3。 | Android WorkManager 原生；Windows JVM 需自己写托盘/服务；跨端调度自己拼。 |
| D Tauri 2 | Rust `rusqlite`/`sqlx`；官方 fs/fs scope 插件；SQLite 强。Electron：better-sqlite3 + Node fs。 | Rust/Node 后台强；Android 需插件/自定义桥；Tauri 的 Android 下载后台不如原生 WorkManager 直接。Capacitor 需社区后台插件。 |
| E RN Windows | `react-native-sqlite-storage` 等；Windows 原生模块支持是长尾；可能需要自写 C++ 模块；RN 版本升级易断。 | Headless JS + WorkManager 插件；Windows 后台能力依赖原生模块，摩擦最大。 |
| F 纯原生分立 | 两套 DB/缓存代码；schema 漂移；跨端 bug 难对齐。 | 两端各写：最灵活也最贵。 |

Android 14+ 的前台服务类型、`POST_NOTIFICATIONS`、后台启动限制需在设计阶段处理；不要依赖“关屏后无限后台”。Windows 若要做“关闭窗口继续下载”，建议最小化到托盘并提供真实进度。

### 4.2 Windows 安装包 / Android 打包

| 方案 | Windows | Android |
|---|---|---|
| A 双原生 | 单 exe（Rust static + C++ Win32），3–8MB 估；NSIS/Inno Setup 或 MSIX 打包；代码签名；自动更新可选 Squirrel/WinSparkle/自研。x64；无需运行时。 | Gradle + AGP；R8 + `shrinkResources`；AAB/`--split-per-abi`；Rust `.so` 经 `cargo-ndk` 放 `jniLibs/<abi>`；可选 Baseline Profile；估 5–10MB/ABI。 |
| B Flutter | `flutter build windows --release` → 26.5–27MB exe+data 目录；MSIX（Store）或 Inno/NSIS 打包；签名；自动更新要自己接。[S7] | `flutter build appbundle` 或 `apk --split-per-abi`；arm64 15.93MB / universal 45.19MB（C）；R8/shrink 由模板；Gradle 模板成熟。 |
| C Compose MP | Gradle `packageReleaseDistributionForCurrentOS` → jpackage 的 MSI/exe（45MB，A）；**JDK≥17**；JDK17 无 AppCDS/AOT；JDK25 可 AOT（包更大）。[S15] | 与 Android Compose 相同，KMP 模板成熟。 |
| D Tauri | NSIS 1.3MB / 目录 4.1MB（B）；依赖 WebView2（Win11 自带，Win10 需 bootstrap）；代码签名。 | Tauri Android 需 Android SDK/NDK/Rust；WebView 壳；可出 AAB。 |
| D′ Electron+Capacitor | electron-builder NSIS 115.7MB；357.1MB 目录（B）。 | Capacitor Android 模板；WebView；SDK 必需。 |
| E RN Windows | 自包含 206.8MB / zip 72.1MB（B）；MSIX 打包；Windows App SDK。 | RN Bare arm64 16.21MB / universal 52.7MB（C）。 |
| A′ WinUI 3 | WinUI 3 + Windows App SDK；基准 A 同功能 30MB trimmed；MSIX 商店/侧载签名较繁琐；WinUI3 是原生控件，但 exe 直启在 A 的打包示例需 Appx 注册。 | 同 A。 |

### 4.3 系统集成与“原生感”

- **A 双原生**：Win32 直接调 `IFileOpenDialog`、Shell 文件关联/跳转列表、`ITaskbarList3` 进度、托盘、Toast、拖放、全局快捷键（`RegisterHotKey`）、多显示器/DPI、深色模式、Mica、系统通知；Android 直接 Intent/SAF/通知/分享/WorkManager/返回手势/动态取色。**覆盖上限最高**，但每条都要自己实现与测试。
- **B Flutter**：`file_selector`、`path_provider`、`url_launcher`、`window_manager`、`bitsdojo_window`、`tray_manager`、`windows_taskbar`、`win32` FFI 等都能做；但 Windows 深度集成靠插件/FFI（质量与维护者参差）；窗口内容是 Flutter 自绘，**不是系统控件**；`fluent_ui` 只是 Fluent 风格实现，不是 WinUI 控件。官方确认 Flutter 直接用自己的引擎渲染，不使用平台原生控件。[S5][S7]
- **C Compose MP**：Android 侧系统集成与 Compose 无障碍/IME 默认好；Windows 侧靠 Compose API/JNA/自己调 Win32，缺原生控件与系统感。
- **D Tauri/Electron/Capacitor**：系统集成靠插件/Node/Rust，能覆盖；但仍是 WebView 内的 Web 控件，原生感需 CSS 模拟；Electron 的 Node 侧能力最强。
- **E RN Windows**：用原生 XAML 控件与原生模块，自然感可能好；但 Windows 原生模块生态小、版本滞后。
- **A′ WinUI 3**：原生控件、Fluent、Mica、无障碍/IME 最省心；包体与依赖比裸 Win32 重（30MB / 97MB）。

### 4.4 团队上手、构建复杂度、生态成熟度

| 方案 | 团队/构建 | 生态成熟度（2026-12-24） |
|---|---|---|
| A 双原生 + Rust | **2–3 门语言**：Rust + C++20 (Win32/COM) + Kotlin/Compose；CMake + Cargo + Gradle + NDK；调试跨 FFI；CI 需 Windows + Android 两条。最难；但用户接受。需避开自绘文本。 | Win32/Direct2D/DirectWrite 20+ 年成熟；`windows-rs` 0.62.x 活跃（2026-11 月报），但 Rust 侧 UI 仍偏底层；Android Compose 主流。Rust UI 生态薄弱，故建议 Win32 壳用 C++。[S21] |
| B Flutter | **1 门语言** Dart + 少量平台代码；VS + Flutter SDK + Android SDK；热重载；构建 54s（A）。最快上手。 | 生态最大、文档/插件/测试最好；Windows 官方支持；但 Windows Impeller 自 3.47 才默认、UIA 仍有 open bug（#196183、#197194）；截至抓取时 Desktop Windowing API 仍标 main/实验 flag（需以 3.50.4 release notes 复核）[S8][S10][S22] |
| C Compose MP | Kotlin 一门语言；Gradle/KMP；Windows JVM + Android；98s（A）。 | JetBrains 1.13.0；Android 生态成熟；Desktop 侧可用库/调试经验少于 Android；本机 JDK17 限制 1.13 新启动优化。 |
| D Tauri 2 | TS/前端 + Rust；Rust 编译慢（A：146s 全量）；Android 需 NDK；插件生态成长中。 | Tauri 2.13.1 活跃；WebView2 依赖；Android 支持较新。 |
| D′ Electron+Capacitor | TS/JS；开发最快（26s）；但 Chromium/Node 体积与安全面大。 | 最成熟的 Web 桌面；但当前权重不合。 |
| E RN Windows | TS/React + C++ 原生模块；VS + Windows App SDK；RNW 0.85.4 落后 RN 0.89.1；Windows 模块长尾。 | Facebook/Microsoft 维护；Windows 社区与模块远小于 Flutter；另一 2026-08 基准因“资料不足”直接排除 RN。[S12] |
| A′ WinUI 3 | C#/C++ + Rust core；.NET 8 已有；XAML；VS 已有；但 Windows App SDK + MSIX 打包/签名摩擦。 | WinUI 3 官方；原生控件；`WinUI 3` 在 A 中因 Appx 分发被列为 DX 最差之一。 |

---

## 5. 权重裁决：双原生 vs Flutter

### 5.1 加权评分（主观 1–5；权重见 §1.1；仅用于展示取舍）

| 维度（权重） | A 双原生 + Rust | B Flutter 3.50.4 | 依据 |
|---|---:|---:|---|
| 简约好看（20%） | 5 | 5 | 两栈都全控视觉；原生侧系统字体/材质更好，但都要设计 |
| 原生感（20%） | 5 | 3 | 真控件/IME/TSF/UIA/系统对话框/材质 vs 自绘模拟 [S5] |
| 高性能（20%） | 5 | 4 | 无 VM/JS；Flutter AOT 足够强，但引擎/纹理有基线 |
| 低占用（15%） | 5 | 3 | 原生参照 23–97MB vs Flutter 124–207MB；Android 53.6 vs 133.5MB [S12][S13][S14] |
| 启动快（15%） | 5 | 3 | 原生参照 0.22–0.60s；Flutter 0.26s vs 3.07s 冲突，待实测 [S12][S13] |
| 工程成本（10%） | 2 | 5 | 2 套 UI；2–3 语言；首版估 1.8–2.5×；但用户接受 |
| **加权总分** | **4.70** | **3.80** | 5 分制：A 4.70 / B 3.80 |

**敏感度**：按本模型，工程成本权重升到约 **32%** 以上时 Flutter 会反超。如果你撤回“硬核/愿用 Win32”，或只剩 1 人、要在 1–2 个月内出双端，这个权重会现实地上升 → 那时选 Flutter 是对的。

### 5.2 明确结论

- **当前权重（原生感 20、性能 20、启动 15、低占用 15、愿意慢/复杂）下：双原生 + Rust 共享内核第一，Flutter 第二。** 这不是“两边都行”：若只能二选一且权重不变，选 **双原生**。
- **Flutter 的位置**：唯一合理的预算/进度回退；以及“若 P0 证明 Flutter 3.50.4 在本机把启动/内存差距压到 <20% 且原生门失败”时的备选。
- **A 的内部优先级**：先 Win32+D2D（性能上限），若 P0 的 IME/UIA 门失败 → **A′ WinUI 3**；A′ 也失败/超预算 → Flutter。
- **C 不推荐**：Compose MP 的 Windows JVM 基线比 Flutter 更重（399MB / 1.34s / 45MB）。
- **D 不推荐**：Tauri 内存 189–407MB、包小但 WebView 内存/启动差；Electron 更重；且用户要“无 WebView/原生感”。如果“安装包最小”压过一切，Tauri 才是候选。
- **E 不推荐**：RN Windows 0.85 在 B 的启动 502ms / 143MB 不错，但磁盘 206.8MB；Hermes 无 JIT 导致纯 JS 计算约慢 6×；RNW 落后 RN；Windows 原生模块长尾。
- **F 不推荐**：纯双端分立没有共享核心，数据层双写；推荐的是 A。

---

## 6. 首选方案（双原生）的架构、设计约束与风险

### 6.1 架构与 Rust 跨端复用

```
rust-core/  (cargo workspace, no UI deps; shared 100%)
  domain / source adapters / db (rusqlite, WAL) / download (tokio, reqwest)
  cache / image decode * / config / error / logging
        │ C ABI (extern "C", cxx 可选)          │ JNI / UniFFI
Windows: C++20 Win32 + Direct2D/DirectWrite   Android: Kotlin 2.5 + Jetpack Compose
         ui, input (native EDIT/RichEdit), IME/TSF, UIA, WIC, DWM      Material 3, Coil/ImageDecoder, TalkBack
```

- **Windows**：C++20 Win32 壳负责 HWND/消息循环/`CoInitializeEx`（TSF 需 STA）/D2D/DWrite/WIC/DWM；文本输入与文件对话框用原生控件；Rust `core` 以 `staticlib`/C ABI 链接（或 `cxx`）。若团队 Rust 很强，也可用 `windows` crate 0.62.x 全 Rust 壳；但 COM/TSF/UIA 的示例与排错资料以 C++ 为主，**推荐 C++ 壳 + Rust 核心**以减少风险。
- **Android**：Kotlin + Compose；Rust 编 `cdylib`（`cargo-ndk`）进 `jniLibs/arm64-v8a`（可选 x86_64 仅模拟器）；用 **JNI 手写薄层**（最小体积）或 **UniFFI**（生成 Kotlin 类型，开发快但多 JNA 依赖）；推荐先用 UniFFI 跑通，再评估 JNI 减包。
- **Rust ↔ 平台**：只暴露“动词命令 + 数据”；大块页图走 `Vec<u8>`/指针长度，避免逐像素跨 FFI；回调切回 UI 线程；Rust 内 `tokio` 多线程运行时 + 有界队列；SQLite 单写者（WAL），migration 归 Rust；所有路径由平台传入。FFI 边界要 `catch_unwind`/`panic=abort` 策略，禁止 panic 跨边界。
- **跨端复用**：来源解析、HTTP/重试/限流、图片解密、下载断点、DB、缓存 LRU、配置/迁移全部 Rust；平台层只留 UI、文件选择、通知、权限、生命周期。**非 UI 逻辑目标 70–90% 复用；整体 40–55%。**
- **工具链**：Rust MSVC target 复用本机 VS Build Tools 的 cl/link + Win SDK 10.0.26100；Android 需 NDK（r27d 745MB zip，或 lead 已装版本）+ Rust `aarch64-linux-android` target + cargo-ndk；JDK17 + Gradle。`rust-toolchain.toml`、`Cargo.lock`、Gradle wrapper、NDK 版本、VS 版本全部 pin。lead 已同步 **Rust 1.100.1 + Android SDK/NDK/Compose 模板就绪**，可直接进入最小构建验证。

### 6.2 Win32 自绘的 IME / 可访问性 / 文本编辑风险（最高风险）

**风险不是“写个输入框”，而是三层：**
1. **输入法（中文/日文）**：DirectWrite 只负责字形排版/绘制，**不管输入法组合**。Direct2D 自绘文本框须自己处理 `WM_IME_STARTCOMPOSITION`/`WM_IME_COMPOSITION`/`WM_IME_ENDCOMPOSITION`，用 IMM32 设置组合窗/候选窗位置；现代 TSF 需 `ITfThreadMgr`/`ITfDocumentMgr`/`ITfContext`/`ITextStoreACP` 全套 COM 编辑 sink，还要处理光标/选区/撤销/重做/剪贴板/拖放/右键菜单/候选窗 DPI。[S20]
2. **可访问性**：自绘按钮/书架 tile/阅读器控件在 UIA 树里默认“不存在”；必须处理 `WM_GETOBJECT`、实现 `IRawElementProviderSimple` 及 Invoke/Selection/Text 等 pattern、焦点/事件/名称。否则 Narrator/NVDA 无法读，键盘用户不能用。[S20]
3. **文本编辑细节**：指针定位、双击/三击选词、Ctrl+A/C/V/X/Z、IME 组合未提交时的光标、从右到左/代理对/emoji、触摸/触控笔、无障碍文本范围、剪贴板格式、输入法候选窗跟随滚动等。Chromium/Flutter 的 Windows 文本层是多人年工程。

**硬规则（P0 必须遵守）**：
- **所有可编辑文本用原生 Win32 `EDIT`/`RichEdit`（或 WinUI 3 `TextBox`）**；搜索、源地址、登录、笔记、标签、设置一律如此；不要用 DirectWrite 自绘编辑框。
- **菜单、文件选择、消息框、右键菜单用原生 Win32**；不做自绘文件选择器。
- **自绘控件必须补 UIA**：每个可交互自绘元素有 name/role/state/pattern；优先把导航/列表/按钮做成系统控件或用可访问的 Win32 公共控件。**每个 P0 屏幕都要用 Narrator + NVDA + Accessibility Insights 过一遍**；只用键盘完成搜索、打开、翻页、返回、设置。
- **键盘/系统约定**：Tab 顺序、方向键/PageUp/PageDown/空格、Esc、Enter、Ctrl+F、Ctrl+加/减/0、Ctrl+O；高 DPI（per-monitor v2）、多显示器、200% 缩放、高对比度、深色模式、IME 候选窗定位。
- **原生感细节**：DWM 圆角；Win11 `DWMWA_SYSTEMBACKDROP_TYPE=DWM_SBT_MICA`（旧系统回退纯色）；`DWMWA_USE_IMMERSIVE_DARK_MODE`；Segoe UI Variable；系统 accent；标准 caption（最小化/最大化/关闭），自绘标题栏需处理 Snap Layouts（`WM_NCHITTEST` 等）。
- **如果真的必须自绘编辑框**：先做 TSF/IMM32 + UIA 的 2 周 spike；写清支持的 IME 列表；否则不做。

**Android 侧**：Compose `BasicTextField` 走系统 IME，Compose semantics 接 TalkBack，风险远低于 Win32 自绘；注意 edge-to-edge、预测性返回、动态取色、`onTrimMemory`。

### 6.3 满足“简约好看 / 原生感 / 高性能 / 低占用 / 启动快”的设计约束

**A. 通用硬约束（无论 A 或 B）**
1. **只用 Release 构建测性能**：debug/JIT/profile 不用于验收；Flutter 的 debug 包大且 JIT；Compose JVM 永远 JIT（除非 JDK25 AOT）。Windows 开 LTCG/LTO，Android 开 R8/shrinkResources + Baseline Profile。
2. **无 WebView / Electron / JVM 进发布物**：桌面不打包 Chromium；Android 不包 WebView 壳；不引入内嵌浏览器做设置/登录。
3. **轻依赖**：只引入必要 crate/npm 包；Rust `opt-level='s'`/`z` + `lto='fat'` + `codegen-units=1` + `strip='symbols'` + `panic='abort'`（FFI 边界用 `catch_unwind` 或确保不 panic）；C++ `/O2 /GL /LTCG`；Android `minifyEnabled`；Flutter `--split-debug-info`、`--obfuscate`、`--split-per-abi`、`--tree-shake-icons`；不打包多余字体/图标/语言。
4. **图片解码/缓存上限**：见 §3.6——按屏宽采样、长条分块、LRU 64MB、预取 ≤2 页、虚拟化列表、退出释放；不在 UI 线程解码；测 GPU 显存/Graphics PSS。
5. **启动路径**：窗口先显示（原生）或 `runApp` 尽快；DB/网络/迁移/索引/扫描全异步；首屏不等待下载；不预载所有字体/大图；延迟初始化阅读器内核/更新检查；Windows 先画第一帧再 `ShowWindow`；Android 用 SplashScreen API + Baseline Profile。
6. **原生窗口/文件对话框**：用系统文件选择器（Win32 `IFileOpenDialog` / Android SAF）、系统标题栏与菜单；禁止自绘文件选择器。
7. **设置/数据可移植**：DB 与缓存分离；缓存可一键清理并有容量上限；配置文件导出/导入 JSON；DB 迁移只增不改；不把用户数据放在安装目录。
8. **下载**：Range 断点、校验、限制并发（2–3）、失败退避；Android FGS + 进度通知；Windows 托盘；退出时保存队列。

**B. 若选 A（双原生）——额外**：Win32 UI 自绘范围限定为书架封面/阅读器画布/装饰；输入/菜单/对话框/标题栏用系统。Measure with WPR/PresentMon、`GetProcessMemoryInfo`、GPU counters；UMD/驱动版本记录在案。

**C. 若回退 Flutter 3.50.4——必须同时满足**：
- 锁 3.50.4；P0 在目标机复测 `flutter build windows --release` 的启动/内存，**以 3.50.4 实测为准**，不引用 3.38.5 的 0.26s 做承诺。若 Windows Impeller 不达标，可在 `windows/runner/main.cpp` 设 `set_impeller_switch(Disabled)` 试 Skia（官方称未来会移除退出选项，只作临时缓解）。[S8]
- 设置 `imageCache.maximumSizeBytes = 64<<20; maximumSize = 200`；`Image` 用 `cacheWidth`/`ResizeImage` 按 DPR 采样；`ListView.builder`/`PageView.builder`；关 `addAutomaticKeepAlives`；预取 1–2 页；长条分块；压测 200 页。
- 轻依赖：不引入 WebView、大而全的 UI 套件；`fluent_ui` 仅样式而非原生控件；Windows 文件对话框用 `file_selector`/`win32`，窗口 chrome 用 `window_manager`/`bitsdojo_window`，托盘 `tray_manager`，任务栏 `windows_taskbar`；必须自己验证每个插件在 Windows 的行为。
- 原生感：接受“自绘控件 + Fluent 主题”而非真控件；关键控件（输入、文件、菜单）能用系统就用系统；上 Windows 无障碍测试（当前 UIA 有 open issue #196183/#197194）。多窗口需求出现前，据抓取时文档 Desktop Windowing API 仍是 main 实验 flag [S10]（以 3.50.4 实测为准）。
- 打包：MSIX/Inno/NSIS + 签名；Android `--split-per-abi` 或 AAB；R8/shrink。

### 6.4 风险、缓解与失败条件

| 风险 | 影响 | 缓解 | 何时判定失败 / 改选 |
|---|---|---|---|
| **Win32 IME/TSF 自绘文本** | 高：中文输入法坏 → 不可用 | 用原生 EDIT/RichEdit；不自绘编辑；P0 用 MS Pinyin/Sogou/日文 IME 测；必要时 WinUI3 | P0 10 个工作日无法在原生 EDIT 路径下通过 3 种 IME（文字+候选窗+光标）；或自绘编辑 2 周 spike 失败 → **转 WinUI 3，再不行转 Flutter** |
| **UIA/无障碍自绘控件** | 高：Narrator 不可用、键盘不可达 | 优先系统控件；自绘控件写 UIA provider；Accessibility Insights + Narrator/NVDA + 纯键盘验收 | 核心路径（搜索、打开、翻页、返回）不能纯键盘/读屏完成且 1 周内修不好 → A′ 或 Flutter |
| **双 UI 维护量** | 高：长期 1.5–2×；界面漂移 | 设计 token JSON 共享；同一 API/验收清单/截图；组件对齐；固定双端构建 CI；不追求像素级一致而是行为一致 | 发布后 2 个迭代内双端 bug 修复持续 >2× Flutter、或只剩 1 人维护 → 重估 Flutter |
| **Rust/FFI 构建复杂度** | 中高：新工具链、NDK、跨语言调试 | 先最小构建（lead 已在做）；C ABI 小接口；`uniffi`/JNI 二选一；pin 版本；CI 缓存；核心 90% 单测 | P0 2 周内 Android `.so` 加载/JNI 调用/Windows link 任一路不通 → 降级 C++ 核心或重估 |
| **Flutter Windows Impeller 新后端** | 中高：启动/显存/崩溃 | P0 复测 3.50.4；记录 GPU/驱动；必要时 `--no-enable-impeller`；pin patch 版本 | `Flutter` 在目标机 cold >800ms 或 idle >160MB 或 UIA 关键路径失败 → 不回退 Flutter，保持 A/A′ |
| **Flutter 不是原生控件/多窗口** | 中：观感/桌面体验 | Fluent 主题 + 原生插件；多窗口仅在需要时用 main 实验 API | 要求真系统控件、或稳定多窗口 → A/A′ |
| **大图 OOM/显存** | 高：长条/4K 漫画 | §3.6 全部规则；长条分块；预算与 trim；GPU 显存计数 | 30 页+5 长条 4× 缩放压测峰值 > 预算或 OOM，且 1 周内修不了 → 调整渲染方案/预算 |
| **Android 后台下载限制** | 中：下载被杀 | WorkManager + FGS dataSync + 通知 + 续传；Android 14+ 类型权限；不承诺无限后台 | 核心“后台下载”在目标 Android 版本上无法稳定完成 → 降级前台下载/重估 |
| **环境/工具链缺口** | 低中：VS workload 未注册、GitHub 超时、crates 403 | lead 已就绪 Rust 1.100.1/Android SDK/NDK/Compose 模板；`flutter doctor` 若报 NativeDesktop 用 VS Installer 补；cargo 实际验证 | 若 flutter doctor 无法通过且不能装 workload → Flutter 选项不可用 |
| **需求变化（新增 iOS/macOS/Web）** | 中：架构重估 | 当前无 iOS；若要新增 → Flutter/KMP 路线重新评估 | 新增 iOS 或 Web → 重开选型，不硬套双原生 |

**会推翻“双原生首选”的失败条件（汇总）**：① P0 的 IME/UIA/文本/键盘门失败且 WinUI3 也过不了；② P0 2 周内 Rust+Android 最小构建/FFI 跑不通；③ 用户改口要求 1–2 个月交付或只剩 1 人；④ 新增 iOS/Web；⑤ Win32+Direct2D 实测启动/内存并不优于 Flutter 3.50.4（差距 <20%）而 Flutter 又过了全部门。出现 ①–④ 改选 Flutter（或先 A′）；出现 ⑤ 用实测重算权重。

---

## 7. P0 验证：实测指标验证办法与 SLO 门槛

**目的**：把“双原生 vs Flutter”从纸面争论变成可复现的 A/B 数据。lead 已开始 Rust 1.100.1 + Android SDK/NDK/Compose 模板的最小构建；本节的 P0 在其基础上做（建议 5–10 个工作日，失败即止损）。

### 7.1 A/B 范围（两栈同功能、同数据、同机）

- 切片：**书架 5000 项（虚拟化）→ 搜索（中文输入）→ 详情 → 阅读器 30 页 + 5 张 800×20000 长条 → 离线下载 3 页 → 设置**。
- A：Rust core + Win32/D2D + Compose（Android）；B：Flutter 3.50.4 + 同一组数据/图片（如可行，B 也经 `dart:ffi` 调同一 Rust core；否则 Dart 等价实现并在报告注明）。
- 全部 **Release**：Windows x64，Android arm64；Android 用物理机（Pixel 6 或一台中端机）；关掉调试器；记录 GPU 驱动、系统 build、Flutter/NDK/Rust 版本。
- A 的生死门先测：**原生 EDIT/RichEdit 的中文 IME + UIA/键盘**（不等同于“自绘一个文本框”）。

### 7.2 测量方法（可复现）

| 指标 | 方法 |
|---|---|
| Windows 启动 | 应用埋点“进程启动→首帧可交互”+ PresentMon/ETW 的首个 `Present` 时间；冷 10 次（重启或清 standby），温 30 次（退出后重开）；报 p50/p95；同时记录 3 个最大的冷启动阶段（引擎/DB/window） |
| Windows 内存 | 每 100ms 采样；`GetProcessMemoryInfo` 的 Private/WorkingSet，含进程树；空闲 = 启动后 60s；浏览 = 30 页 + 200 次翻页 + 4× 缩放；GPU 显存用 `QueryVideoMemoryInfo`/GPU Engine 计数器另记（Flutter 的纹理可能只在 GPU 侧） |
| Android 启动 | Jetpack Macrobenchmark `StartupTimings`（首选）或 `adb shell am start -W`；`am force-stop` 后冷 10 次 / 温 5 次；`cmd package compile -m speed-profile -f` 后测；记录 TTID 与“到可交互”两值 |
| Android 内存 | `adb shell dumpsys meminfo <pkg>` 的 TOTAL PSS、Graphics、Native Heap；空闲 10s 后；同样 30 页+长条+缩放；记录 `onTrimMemory` 行为 |
| 体积 | Windows 安装包（签名后）与安装后目录（不含用户数据）；Android arm64 APK（`--split-per-abi`）与 universal/AAB 估算；两者都扣掉同一组测试图片 |
| 图像/滚动 | 60Hz 下 `FrameTiming`/`dumpsys gfxinfo`/ETW 的 95 分位帧时；1% 慢帧；连续滚动 60s 的 RSS/GPU 趋势；200 页后是否回落；OOM 注入；4× 缩放 |
| IME/无障碍 | **Microsoft Pinyin、Sogou Pinyin、Microsoft Japanese IME**：输入中文/日文、候选窗位置、退格/候选/切换、未提交组合时失焦；**Narrator、NVDA、Accessibility Insights**：读按钮/页数/搜索；**纯键盘**完成打开→搜索→阅读→返回；200% DPI、多显示器、高对比度 |
| 系统/后台 | 系统文件对话框、拖放、托盘、任务栏进度、通知、单实例、文件关联；Android WorkManager/FGS 下载（锁屏/切后台/杀进程后恢复）；断点续传 |
| FFI/数据层 | Rust↔Kotlin 1 万次小调用 p95；一页 2MB `ByteArray` 往返耗时；SQLite 1 万条搜索 p95；1000 次并发写事务；崩溃/panic 注入 |
| 构建/复现 | 全量构建时间、增量构建时间、CI 从干净 checkout 成功次数；新开发机按 README 到首跑时间 |

### 7.3 首轮 SLO 门槛（可调整，但只能在 P0 有实测依据后上调）

| 指标 | A 双原生目标 | B Flutter 回退目标 | 备注 |
|---|---:|---:|---|
| Windows 冷启动 p50 | ≤400ms | ≤800ms | 进程→首帧可交互；冷 10 次 |
| Windows 温启动 p50 | ≤200ms | ≤500ms | 温 30 次 |
| Windows 空闲 private/WS | ≤80MB | ≤160MB | 启动后 60s；GPU 另记 |
| Windows 浏览峰值 WS | ≤250MB | ≤400MB | 30 页+长条+4× 缩放 |
| Windows 安装包 | ≤15MB | ≤35MB | 不含用户数据 |
| Android 冷 TTID p50 | ≤150ms | ≤300ms | 物理机；Macrobenchmark |
| Android 空闲 PSS | ≤100MB | ≤170MB | 无图片时 |
| Android 浏览峰值 PSS | ≤300MB | ≤450MB | 30 页+长条 |
| Android arm64 APK | ≤12MB | ≤20MB | 不含图片资产 |
| 滚动 | ≥95% 帧 ≤16.7ms | 同左 | 60Hz；120Hz 另记 8.3ms 目标 |
| 数据层 | SQLite 10k 搜索 p95 ≤20ms；FFI p95 ≤2ms | 同左（或 Dart 等价） | 10k 条数据 |
| IME/A11y/键盘 | 3 种 IME + Narrator/NVDA + 纯键盘全过 | 同左 | **不过即失败；不可用平均分抵消** |

**说明**：A′（WinUI 3）可放宽到约 ≤120MB / ≤700ms / ≤35MB（参照基准 A 的 WinUI3 97MB/0.60s/30MB，另加 Rust core 与图片缓存，仍需实测）。若 A 的 Win32 结果不达标但 A′ 接近，先看差距再决定，不要直接把 A′ 当达标。

### 7.4 判定规则（go/no-go）

1. **先看否决项**：IME/UIA/键盘/无障碍、Android 下载后台、FFI/构建通路。任一核心项不过 → 不选该方案。
2. **A 通过 + B 不通过**（预期）→ 选 A；若 A 的 IME/UIA 不过但 B 通过 → 退回 Flutter（或先试 A′；A′ 若也过，优先 A′）。
3. **A 与 B 都通过**：按 §5 权重与差距决定；若 A 相对 B 的启动/内存优势 <20% 而 A 的工程成本 >2×，且用户仍看重交付，则改选 B；否则仍 A。
4. **只记录结论不看单项极值**：用 p50/p95 与录屏；记录反例（失败输入法、崩溃、OOM）与版本号，保证可复现。
5. **P0 结果回填**：在本文件新增“P0 实测记录”小节（同一文件，避免散落）；未完成 P0 前不把估算写为承诺。

### 7.5 哪些实测结果会让我改口

- Flutter 3.50.4 在这台机器上 **cold ≤800ms、空闲 ≤160MB、Android PSS ≤170MB、且 UIA/IME 关键路径通过**，同时 A 的 Win32 门槛（尤其 IME/UIA）失败 → 立刻选 Flutter。
- A 的 Rust+Android 最小构建/FFI 在 2 周内仍无法稳定跑通 → 先用 A′ 或 Flutter，别赌。
- 用户新增 iOS/Web，或将交付周期压到 1–2 个月 → Flutter/KMP 优先级重开。
- Win32+Direct2D 的实测启动/内存**并不比** Flutter 好（差距 <20%）→ 原生双端的收益不成立，改选 Flutter。

---

## 8. 来源与复现

### 8.1 来源（均于 2026-12-24 访问）

| 编号 | 来源 | 用于 |
|---|---|---|
| S1 | [Flutter release manifest (Windows)](https://storage.googleapis.com/flutter_infra_release/releases/releases_windows.json) | stable 3.50.4 / Dart 3.14.4 / 2026-12-21 |
| S2 | [flutter_windows_3.50.4-stable.zip](https://storage.googleapis.com/flutter_infra_release/releases/stable/windows/flutter_windows_3.50.4-stable.zip) | HEAD `Content-Length: 1,874,685,287`（1.87GB） |
| S3 | [Flutter build modes](https://docs.flutter.dev/testing/build-modes) | debug JIT / release AOT；profile 仅分析 |
| S4 | [Measuring your app's size](https://docs.flutter.dev/perf/app-size) | debug 包不代表发布包；split-per-abi / AAB |
| S5 | [Flutter FAQ](https://docs.flutter.dev/resources/faq) | 引擎大小“a few MB compressed”；Flutter 用自己的引擎而非平台原生控件 |
| S6 | [Set up Windows development](https://docs.flutter.dev/platform-integration/windows/setup) | 需 VS **Desktop development with C++** workload |
| S7 | [Building Windows apps with Flutter](https://docs.flutter.dev/platform-integration/windows/building) | Win32 runner；FFI；file_selector；fluent_ui 只是样式/控件库；MSIX 分发 |
| S8 | [Impeller](https://docs.flutter.dev/perf/impeller) | Windows 3.47+ 默认、Android API29+ 默认；可临时关闭 |
| S9 | [Flutter image_cache.dart](https://github.com/flutter/flutter/blob/main/packages/flutter/lib/src/painting/image_cache.dart) | `_kDefaultSize = 1000`；`_kDefaultSizeBytes = 100 << 20`（100MiB） |
| S10 | [Desktop Windowing API for Flutter](https://flutter.dev/blog/desktop-windowing-apis) | 多窗口 API 只在 main channel + experimental flag |
| S11 | [Flutter architectural overview](https://docs.flutter.dev/resources/architectural-overview) | release 编译机器码；引擎/嵌入层；渲染流程 |
| S12 | [YUKIKEDA/DesktopAppComparison](https://github.com/YUKIKEDA/DesktopAppComparison) | 基准 A：8 栈 Todo，2026-08-08，README 数据 |
| S13 | [adarSonmez/desktop-framework-benchmark](https://github.com/adarSonmez/desktop-framework-benchmark) | 基准 B：6 栈 10k 列表，2026-11-07，Flutter 3.47 Impeller、RNW 0.85、Electron 45、Tauri 2 |
| S14 | [dunca/mobile-stack-benchmark](https://github.com/dunca/mobile-stack-benchmark) | 基准 C：Pixel 6 Android 17，2026-12-18，Flutter 3.50.1 / CMP 1.13.0 / RN 0.88.1 |
| S15 | [Compose Multiplatform native distributions](https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-native-distribution.html) | jpackage：MSI/exe、JDK≥17；AppCDS/AOT 模式需 JDK 19/21/25 |
| S16 | [Compose Multiplatform v1.13.0](https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0) / [Maven metadata](https://repo1.maven.org/maven2/org/jetbrains/compose/compose-gradle-plugin/maven-metadata.xml) / [Kotlin metadata](https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml) | CMP 1.13.0（2026-12-01）；Kotlin 2.5.0 |
| S17 | npm registry latest：`react-native-windows` / `react-native` / `electron` / `@tauri-apps/cli`（`https://registry.npmjs.org/<pkg>/latest`） | RNW 0.85.4；RN 0.89.1；Electron 45.8.2；Tauri CLI 2.13.1 |
| S18 | [Android SDK repository XML](https://dl.google.com/android/repository/repository2-3.xml) | cmdline-tools 142MB、platform-tools 8MB、build-tools 36.0.0 56MB、platform android-36 63MB、NDK r27d Windows 745MB |
| S19 | [Tauri prerequisites](https://v2.tauri.app/start/prerequisites/) | Windows WebView2 / Rust / Android 构建前置 |
| S20 | Microsoft：[TSF](https://learn.microsoft.com/en-us/windows/win32/tsf/text-services-framework) / [UI Automation](https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-uiautomationoverview) / [DirectWrite](https://learn.microsoft.com/en-us/windows/win32/directwrite/direct-write-portal) | 自绘文本/IME/无障碍所需框架 |
| S21 | [windows-rs November 2026](https://github.com/microsoft/windows-rs/issues/5445) | `windows` 0.62.2；DirectWrite/Direct2D 绑定仍在开放；Rust 侧 UI 生态 |
| S22 | Flutter issues：[#196183 (UIA ITextProvider quadratic)](https://github.com/flutter/flutter/issues/196183)、[#197194 (UIA tooltip semantics)](https://github.com/flutter/flutter/issues/197194)、[#196198 (Impeller Windows gradient GPU memory, closed)](https://github.com/flutter/flutter/issues/196198) | Windows UIA 尚有 open bug；Impeller Windows 曾出 GPU 显存回归（已关闭） |

### 8.2 本机探测记录（2026-12-24，只读）

- `java -version` → Temurin 17.0.20.1+1；`JAVA_HOME` 指向 `C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot\`；目录 0.30GB。
- `vswhere -all -products * -format json` → VS Build Tools 17.14.46，`E:\tools\VS2022BuildTools`，3.35GB；`VC\Tools\MSVC` = 14.44.35207；Windows Kits Include = 10.0.26100.0；`cmake.exe`/`ninja.exe` 位于 VS 目录。`vswhere -requires Microsoft.VisualStudio.Workload.NativeDesktop` 无结果（仅注册了 VC.CMake.Project 与 Windows11SDK.26100 组件）。
- 命令探测：`flutter`/`dart`/`adb`/`sdkmanager`/`gradle`/`cargo`/`rustc`/`msbuild` 均 not found；`node`、`dotnet` 存在；`C:\Users\...\AppData\Local\Android\Sdk` 不存在；`.android` 仅日志/`adbkey`；无 `ANDROID_HOME`/`ANDROID_SDK_ROOT`。.NET SDK 8.0.426/427/428。
- 系统：Windows 11 专业版 10.0.26300；RAM 15.7GB；E: 剩余 120.4GB。
- HTTP 状态：flutter release JSON、docs.flutter.dev、dl.google.com、services.gradle.org、pub.dev、Maven Central、npm、NuGet、static.rust-lang.org、api.github.com = 200；`github.com`/`raw.githubusercontent.com` 本次 curl 超时；crates.io = 403。
- **状态更新**：探测之后，lead 于本轮同步 **Rust 1.100.1 + Android SDK/NDK/Compose 模板已就绪**，并正在验证双端最小构建；本文件工具链体积数字（1.87GB SDK、Android SDK 269MB、NDK 745MB、rustup 12.9MB）仍作为同类安装的成本量级参考，**未重测已装体积**。
- 未安装任何工具；未使用 cua；除本文件外未修改工作区其它文件。

### 8.3 口径与限制

- 本文件中的“MB”沿用来源原值（来源用 MB 而非 MiB）；不把 MB 与 MiB 混算。
- 基准 A/B/C 都是第三方、单机、样本小的 benchmark（非官方、社区项目）；A 与 B 对 Flutter/Tauri 的冲突已在 §3.3 明示。**它们只用于设定假设和 P0 门槛，不作为最终决策证据**。
- 共享代码率、双原生首版 1.8–2.5× 工作量、Win32 启动/内存在其“30–70MB / <0.3s”区间等均标注为“估算”，需 P0 实测。
- Flutter 的 3.50.4 版本、3.47 Impeller 改写、CMP 1.13 / Kotlin 2.5、RNW 0.85.4 / RN 0.89.1 等版本均截至 2026-12-24；后续升级可能改变结论。
