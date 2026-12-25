# 路线 C：WinUI 3 + C#（.NET 8／10，可选 Native AOT）— 建设者独立报告

> 日期：2026-12-25（Asia/Shanghai）｜角色：Builder｜仓库 E:\\MangaStack 仅只读查证，未修改任何文件。
> 标记约定：[实测]=项目本机已跑过；[官方文档]=厂商一手；[社区报告]=GitHub/SO/博客/媒体；[推断]=工程判断。

## 0. 一句话结论与自评总分

WinUI 3 + C# 是官方钦定、文档最全、UIA/无障碍与 CI 工具链最现成的原生 Windows 桌面路线，编译体验（本机 dotnet build 23.5s、0 warning、0 error［实测］）与 NativeAOT 启动（空窗口进程内到窗口 0.09–0.18s，社区实测）都对齐 StackView 的 flash 目标；但它把“自绘自由”换成了“框架黑盒”，代价正好压在本项目三条红线上：① XAML/Composition 基线内存 50MB+（第三方基准空窗口 private 69.0MB）叠加我们 63.78MiB 位图缓存后，80MB WorkingSet 红线极难守住；② PTQ 仿真翻页与长图切片必须下沉到 Composition/Win2D interop，而该层正是当前 open 缺陷密集区（16384px 绘制表面失效、GPU 内存不释放）；③ 非打包自包含分发 + 约每 6 个月一个 major 的 SDK 节奏（2.0 已出现升级后启动即 0xC000027B 的公开事故），会持续吃掉验证预算。

**自评加权总分：5.9 / 10**（八维明细见 §1）。

## 1. 八维评分表（0–10，保留 1 位）

| # | 维度 | 权重 | 分数 | 加权 | 一句话依据 |
|---|---|---|---|---|---|
| 1 | 产品目标匹配 | 20% | 7.0 | 1.400 | 真原生、无 WebView，Composition 硬件合成、高 DPI 与中文 IME/文本服务由框架内置（省掉我们 Win32 自写的 21 项 IME/字体验证）；但默认 Fluent 皮与“每个细节自己设计”存在对抗，且仿真翻页/纸页质感这类自绘诉求必须跳出 XAML |
| 2 | 实际性能与资源 | 15% | 4.5 | 0.675 | 帧率与文本渲染够用，但**基线内存不可控**：社区『简单 WinUI 应用 >50MB』、第三方基准空窗口 private 69.0MB；我们空闲 WS 目标 ≤80MB 且位图缓存峰值已 63.78MiB，headroom 为负 |
| 3 | AI 生成/编译/调试/验证稳定性 | 20% | 5.0 | 1.000 | 编译极稳（23.5s／0 warning［实测］），官方还出了 winui agent plugin 纠偏；但 XAML 编译器报错质量差（WMC9999 不指文件，issue 2025 开至今）、运行时崩溃 0xC000027B 无托管栈、UWP/WinUI 命名空间是官方点名的 AI 经典错，且有 AI agent 一小时无法解决 1.6→2.0 升级的公开复盘 |
| 4 | 生态与文档 | 8% | 8.0 | 0.640 | Learn 文档、WinUI Gallery、Community Toolkit、Syncfusion/Telerik/DevExpress 三家商业控件、Win2D、winapp CLI 齐备；商业控件矩阵明确到 WASDK 2.2 扩展 + .NET 8/9/10/11 |
| 5 | 部署依赖 | 7% | 5.0 | 0.350 | 非打包自包含可跑（本机 spike 148 文件［实测］），但官方明说 dotnet publish **无法**为 WinUI 3 产出单文件 EXE；2.0 起输出夹带 AI/OnnxRuntime 投影 DLL 引冲突；无包标识 → 无自动更新/无文件关联 |
| 6 | 可验证性（UIA/自动化/CI/截图） | 15% | 6.5 | 0.975 | 结构上优于 Win32 自绘：每个 FrameworkElement 自带 automation peer，winapp CLI 的 ui 子命令明确支持 WinUI 3 且推荐 CI 用 UIA pattern 而非注入；扣分在实测反例（我们 C#/C++ spike 外部 UIA 均 0 后代；PrintWindow 全黑，需 WGC/winapp 截图；UIA 深枚举曾致原生崩溃 #11028） |
| 7 | 长期维护风险 | 10% | 6.0 | 0.600 | 微软在 Windows 11 外壳上押注 WinUI 3 并公开性能路线图，长期不会死；但 major 迭代快、只有 Stable 通道受支持、.NET 8 已于 2026-11-10 EOS 必须上 .NET 10，迁移成本按年重复 |
| 8 | 已知缺陷严重性与修复状态 | 5% | 5.0 | 0.250 | 修复节奏尚可（NavigationView UIA 崩溃 2026-12-07 关闭；渐变画刷泄漏 #13344 从报到关 9 天），但与我们最相关的三条 GPU/绘制表面缺陷仍 open，恰是长图与翻页动画必经之路 |
| — | **合计** | 100% | — | **5.890** | — |

## 2. 一手证据清单

### A. 官方定位与路线正当性

**E1** [官方文档] WinUI 3 概览｜页面更新 2026-12-14｜https://learn.microsoft.com/en-us/windows/apps/winui/winui3/
- 事实：『WinUI 3 is the recommended native UI framework for building new Windows desktop applications』，随 Windows App SDK 交付，支持 Windows 10 1809（17763）及以上；宣称 Fluent Design、高 DPI 视觉、平滑动画与触摸/笔/键鼠优化。

**E2** [官方文档] Windows App SDK 发布通道｜2026-12-25 抓取｜Stable 2.7.2（2026-12-08）｜https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/release-channels
- 事实：只有 Stable 通道被标注为 Supported；major 版本『no more than every six months』，另有 Preview/Experimental 不受支持。

**E3** [官方文档] Windows App SDK 与受支持 Windows 版本｜1.8（2025-09-09）、2（2026-04-29）｜https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/support
- 事实：支持矩阵中 1.8 与 2.x 均列到 Windows 10 1809 与 Server 2019（列对齐方式为页面表格，置信度中）；因此“Win10 双端覆盖”不是 WinUI 3 的阻塞项。

### B. Native AOT / trimming 支持状态（关键）

**E4** [官方文档] Windows App SDK 1.6 发布说明｜2024-09-04｜1.6.240829007｜https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/release-notes/windows-app-sdk-1-6
- 事实：**1.6 起官方支持 `PublishAot`**；需 Microsoft.Windows.CsWinRT ≥2.1.1；『the developer is responsible for ensuring that all types are properly rooted to avoid trimming (such as with reflection-based {Binding} targets)』——即 AOT 可用但责任在应用侧；同页 Known issues 记『Apps compiled with Native AOT might sometimes experience a hanging issue after page navigation due to a race condition in the .NET runtime's GC thread』（.NET issue #104582），并记 WebView2 投影当时不兼容 AOT。

**E5** [官方文档] Windows App SDK 1.6 发布说明（实验分支段落）｜同上 URL
- 事实：1.6-experimental1 中『the XAML compiler was generating XamlTypeInfo.g.cs with code that wasn't safe for AOT/Trimming』（GitHub issue #9675，未完全修复）；1.6-experimental2 才修正。说明 AOT 就绪是逐版本补齐的，而非一次性达成。

**E6** [官方文档/仓库] CsWinRT AOT/trimming 文档｜分支 master｜https://github.com/microsoft/CsWinRT/blob/master/docs/aot-trimming.md
- 事实：摘要写明『As of CsWinRT 2.x』提供 .NET trimming 与 AOT 支持；需把参与 AOT 的类标 partial 以便源分析器静态标注（本次正文抓取被 ECONNRESET 截断，仅得标题与摘要级事实，置信度中）。

**E7** [社区报告] GitHub Discussion #3856 NativeAOT Support｜开帖 2023-09-14｜https://github.com/microsoft/WindowsAppSDK/discussions/3856
- 事实：长期存在“WinUI 3 何时支持 NativeAOT”的官方讨论串，佐证该能力是 1.6 之后才补齐的（正文受 GitHub HTML 结构影响未取到，仅取标题/日期，置信度低）。

**E8** [社区报告] WindowsAppSDK issue #5128 WinUI3 AOT publishing package generated error｜2025-02-09 开，2025-06-07 关｜label area-AOT｜https://github.com/microsoft/WindowsAppSDK/issues/5128
- 事实：AOT 发布在原作者机器上失败、在干净虚拟机上成功；维护者要求复现工程后无定论即关闭。说明 AOT 发布链存在**环境相关性**故障，排障成本不可预估。

**E9** [官方文档] .NET 8／9 生命周期公告｜2026-06-29｜https://devblogs.microsoft.com/dotnet/dotnet-8-9-end-of-support/
- 事实：.NET 8（LTS）与 .NET 9 均于 **2026-11-10 结束支持**，之后无安全更新；官方建议升级到 .NET 10（LTS，支持到 2028-11）。→ 本机 spike 用的 net8.0 目标在今日已是 EOS 状态，若走该路线必须直接上 .NET 10；而本机只装了 .NET 10 **运行时**、无 .NET 10 SDK（主代理已核实）。

### C. 自包含／非打包部署的真实限制

**E10** [官方文档] Windows App SDK 自包含部署｜https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/self-contained-deploy/deploy-self-contained-apps
- 事实（原文要点）：① 『dotnet publish bundles managed assemblies but **cannot produce a single-file EXE for WinUI 3 apps** — the native Windows App SDK runtime dependencies must remain as separate files』；② 非打包自包含会启用 UndockedRegFreeWinRT（`WindowsAppSdkUndockedRegFreeWinRTInitialize` 默认在 SelfContained+PackageType=None+Exe 时 true）；③ 部分能力仍需额外 MSIX（推送通知 Singleton），但 AppNotification 与 App Lifecycle 支持自包含。

**E11** [官方文档] 分发非打包 WinUI 3 应用｜https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/unpackage-winui-app
- 事实（原文要点）：① 仅“非打包 + 自包含”支持 `PublishSingleFile`（WASDK 1.5+），且依赖在**首次启动解压到临时目录**；② framework-dependent 与 packaged 都不支持单文件；③ 『self-contained deployment (which **significantly increases output size**)』；④ 无包标识 → 无 App Installer 自动更新、无后台任务注册、无通过清单声明的文件类型关联与开始菜单磁贴；⑤ 不能作为 MSIX 提交商店。

**E12** [社区报告] WindowsAppSDK issue #6015 Huge native DLLs not trimmed in self-contained mode｜2025-11-18 开，2025-11-20 关｜https://github.com/microsoft/WindowsAppSDK/issues/6015
- 事实：自包含模式下大体量原生 DLL 不会被裁剪，构成包体与内存双重负担（关闭，但成因即“自包含=全量框架二进制”。）

**E13** [社区报告] WindowsAppSDK issue #6464 Unexpected AI related dlls are bundled into my app｜2026-05-08 开，2026-06-22 关｜https://github.com/microsoft/WindowsAppSDK/issues/6464 ／ 同类 #5969（2025-11-01→关）https://github.com/microsoft/WindowsAppSDK/issues/5969
- 事实：WASDK 2.x 元包会把 ML/OnnxRuntime/AI 投影 DLL 带进普通应用输出，社区需要手动排除；与本机 spike『输出 148 个文件』［实测］相互印证。

**E14** [社区报告] Zenn 实战复盘《Lost an Hour with WinUI 3 and Wanted to Go Back to WPF》｜2026-05-30｜Claude Opus 4.7 + Kiro｜https://zenn.dev/como/articles/winui3-not-ready-yet?locale=en
- 事实（作者自述）：① NuGet 包版本与 Windows App Runtime 版本不是一回事，出现『装了 2.0.1 却被要求 2.1.3』；② 降级到 2.0.1 后本机启动即崩：`Faulting module name: Microsoft.UI.Xaml.dll ... Exception code: 0xc000027b (STATUS_FAIL_FAST_EXCEPTION)`，异常发生在框架内、未进应用代码；③ 非打包输出约 30 个投影 DLL（含 Microsoft.ML.OnnxRuntime.dll、多个 Microsoft.Windows.AI.*.Projection.dll），全打包进 ZIP 会与系统 WindowsAppRuntime 冲突崩溃，精简过度则 `WinRT.Runtime` / `Microsoft.Windows.SDK.NET` FileNotFound；④ 『dotnet publish doesn't work properly with WinUI 3 ... XAML-compiled resources (.xbf) are not output』；⑤ 作者与 AI agent 折腾一小时未解决，AI 最终建议改用 WPF。

### D. 性能／内存／启动的量化数据

**E15** [社区报告／基准] libwinui Performance 页｜数据日期 2026-10-21｜Win11 Pro build 26300、Ryzen 5 9600X、RTX 3060 Ti、MSVC 19.51｜https://libwinui.com/background/performance/
- 事实（第三方 C++ 重实现，**不是**微软 WinUI 3，仅作量级参照）：minimal 窗口首帧 174ms、首次 idle private memory **69.0 MB**；同机纯 Win32 + `ID2D1HwndRenderTarget` 一帧清屏首帧 162ms、private **52.9 MB**，加一段 DirectWrite 文本布局 54.1 MB。结论句：『Most of the memory is what Direct2D and the GPU driver commit for that target, about 51 MB』。→ 旁证：任何 D2D/合成型 UI 在同类机器上光渲染目标就吃 50MB 量级。

**E16** [社区报告] GitHub Discussion #11096 WinUI 3 Performance: A Leap Forward｜2026-05 前后（微软工程师 Beth Pan 发帖）｜转述 https://joho-todai.com/en/winui-3-performance-boost-windows-11-responsiveness/ ，原帖 https://github.com/microsoft/microsoft-ui-xaml/discussions/11096
- 事实：文件资源管理器 WinUI 启动路径内部工作量下降——内存分配 −41%、临时分配 −63%、函数调用 −45%、WinUI 内部耗时 −25%；但作者未给用户可感知启动时间缩减。讨论区反例：『even simple WinUI applications can use more than 50MB of memory, leak memory during page navigation, and exhibit effectively broken window resizing』，并以 XamlBenchmark 指出 WinUI 3 仍落后 WPF/UWP。

**E17** [社区报告] WinUI 3 + NativeAOT 启动实测｜2025-05-23｜.NET 8 / .NET Framework 4.8.1 / WASDK 自包含｜https://zenn.dev/suusanex/articles/f642d91df412c9
- 事实：空窗口“进程启动→窗口显示”进程内计时：Native C++ ≈0s、**WinUI 3 + NativeAOT（self-contained）0.09s／0.18s**、.NET Framework 0.31–0.32s、.NET 8 0.50–0.68s。作者结论：WinUI 3 + NativeAOT 比 WPF/.NET 8 快约 0.5s，但受测试机（2 vCPU/8GB VM）与空窗口限制。

**E18** [社区报告／媒体] Windows Latest：微软承认 WinUI 多项缺陷，缩放时内存上涨｜2026-12-23｜https://www.windowslatest.com/2026/12/23/microsoft-confirms-winui-bugs-as-windows-11s-native-apps-can-eat-more-ram-when-you-resize-them-and-its-now-fixing-them/
- 事实：媒体转述微软确认“调整窗口尺寸时内存增长”等一批 WinUI 缺陷正在修复（正文抓取被页面脚本限制，仅得标题级事实，置信度中）；配套 PR 见 E20e。

**E19** [官方文档] WinUI 应用启动性能最佳实践｜https://learn.microsoft.com/en-us/windows/apps/develop/performance/app-startup-performance
- 事实：官方要求以“Release 构建 + 代表性硬件 + 首次可交互帧”为口径测启动，主张延迟非关键工作、减少程序集加载。→ 与项目“只认 Release 实测”的纪律一致，可复用为核心验收口径。

### E20 组：与我们最相关的 open 缺陷（GPU／绘制表面／长图）

**E20a** [社区报告] microsoft-ui-xaml issue #12573『GPU memory for XAML images only grows during a session: a few long-lived images keep the compositor's atlas pages allocated』｜状态 open（2026-12 检索）｜https://github.com/microsoft/microsoft-ui-xaml/issues/12573
- 事实：XAML 图像长期驻留会让合成器 atlas 页只增不减——直接命中“阅读器长期持有若干长图/封面”的场景。

**E20b** [社区报告] issue #12574『XAML releases its WriteableBitmap staging textures but never calls IDXGIDevice3::Trim in a desktop app, so their memory stays committed』｜open｜https://github.com/microsoft/microsoft-ui-xaml/issues/12574
- 事实：桌面应用中 XAML 不主动 Trim，WriteableBitmap 释放后内存仍 committed。→ 若我们用 WriteableBitmap 做切片解码缓存，很可能“缓存已释放、WS 不降”。

**E20c** [社区报告] issue #13029『Microsoft.UI.Composition never frees the GPU memory of released CompositionDrawingSurfaces: surfaces of changing sizes grow memory without bound』｜open｜https://github.com/microsoft/microsoft-ui-xaml/issues/13029
- 事实：变尺寸的绘制表面释放后 GPU 内存不回收、无上限增长——条漫滚动时按窗口/缩放重建表面正是该模式。

**E20d** [社区报告] issue #13059『Microsoft.UI.Composition: after a drawing surface 16384 px tall, a later drawing surface is never shown』｜https://github.com/microsoft/microsoft-ui-xaml/issues/13059
- 事实：出现 ≥16384px 高的绘制表面后，后续表面不再显示（表面句柄 0 被释放后重复发放）。→ 与我们 12000–20000px 长图直接同域。

**E20e** [社区报告] issue #13344 Absolute LinearGradientBrush leaks memory on resize｜2026-12-15 开，2026-12-24 关｜修复 PR #13468 于 2026-12-20 merged｜https://github.com/microsoft/microsoft-ui-xaml/issues/13344 ／ https://github.com/microsoft/microsoft-ui-xaml/pull/13468
- 事实：缩放导致渐变画刷泄漏，9 天内定位并合入修复（媒体转述内存增量 138.7MB→11.3MB，属媒体口径，未经微软原文核对）。→ 正面：常见控件级泄漏修得快。

**E20f** [官方文档／方案] Win2D `CanvasVirtualBitmap`｜WinUI3 版标注 Work in progress｜https://microsoft.github.io/Win2D/WinUI3/html/T_Microsoft_Graphics_Canvas_CanvasVirtualBitmap.htm
- 事实：『Loads a bitmap that may be larger than the maximum size of a CanvasBitmap』，可用 `CanvasVirtualBitmapOptions` 流式加载、按区域绘制，`CanvasDevice.MaximumBitmapSizeInPixels` 给出设备上限。→ 这是 WinUI 3 路线下“长图不入整图显存”的官方级逃生口。

**E20g** [官方文档] BitmapImage.DecodePixelWidth｜WASDK 1.8/2.0 API｜https://learn.microsoft.com/en-us/windows/windows-app-sdk/api/winrt/microsoft.ui.xaml.media.imaging.bitmapimage.decodepixelwidth?view=windows-app-sdk-1.8
- 事实：XAML 图像支持按显示宽度设置解码尺寸（对应我们“按显示宽度采样解码”的纪律），但只解决“采样”，不解决“长图切片”。

### E21 组：可验证性（UIA／自动化／CI／截图）

**E21a** [官方文档] Windows 无障碍测试｜https://learn.microsoft.com/en-us/windows/apps/design/accessibility/accessibility-testing
- 事实：官方口径是『automation that runs in CI + 人工 AT 抽测』组合；主推 Accessibility Insights for Windows（Live Inspect / FastPass），并明确鼓励在开发期持续做 UIA 校验。

**E21b** [官方文档] 自定义 automation peer｜https://learn.microsoft.com/en-us/windows/apps/design/accessibility/custom-automation-peers
- 事实：WinUI 3 每个控件有 `FrameworkElementAutomationPeer`，自定义控件通过继承 peer 暴露 ControlType/Pattern；即**默认就有 UIA 树**，与 Win32 自绘需要自写 `IRawElementProviderSimple` 形成结构性差异。

**E21c** [官方文档] winapp CLI · UI Automation｜https://learn.microsoft.com/en-us/windows/apps/dev-tools/winapp-cli/ui-automation
- 事实：『Uses Windows UI Automation (UIA). Works with any Windows app — WPF, WinForms, Win32, Electron, and WinUI 3』；inspect/search/get-property/get-value/wait-for/set-value/invoke/scroll 走 UIA pattern，可在无交互桌面/锁定会话与 CI 里跑；只有 click/drag/send-keys 等需要真实注入。→ 若该 CLI 可用，我们的自动化验收不必再手写 UIA 客户端。

**E21d** [社区报告] microsoft-ui-xaml issue #11028『Native crash (0xc0000005) in Microsoft.UI.Xaml.dll when UIA clients enumerate NavigationView with programmatic items』｜2026-03-15 开，2026-12-07 关｜labels: accessibility / area-Accessibility / FIT-Bug｜https://github.com/microsoft/microsoft-ui-xaml/issues/11028
- 事实（原文关键）：外部 UIA 客户端（FlaUInspect / FlaUI 递归 FindAllChildren / Accessibility Insights）深度遍历含 20+ 代码添加项的 NavigationView 时，应用在数秒内崩溃；两处崩溃点 `0xc0000005` @ Microsoft.UI.Xaml.dll+0x35f9d、`0xc000027b`（stowed exception）@ +0x39dec5，崩溃线程无托管帧。→ 双向证据：既证明 WinUI 3 确有 UIA 树（否则不会崩），也证明 **UIA 遍历本身可能打死应用**，与主代理实测“外部 UIA 拿到空树”构成冲突对，必须复测定因。

**E21e** [社区报告] WinUI 3 / DirectComposition 窗口 GDI 抓屏为空白｜第三方工具与补丁｜https://github.com/bandersong/glasscap ／ https://github.com/microsoft/winappCli/pull/522
- 事实：存在专门用于“截图 WinUI 3 / DirectComposition 窗口（GDI 抓到空白）”的一帧截图工具；winappCli 的 ui screenshot 已从 PrintWindow 改为 Windows.Graphics.Capture。→ 解释我们对 C++/WinRT spike『PrintWindow 截图全黑』［实测］并非应用 bug，而是合成渲染的固有属性；验收管线必须改用 WGC。

### E22 组：AI 生成／编译／调试体验

**E22a** [官方文档] WinUI agent plugin for AI coding agents｜https://learn.microsoft.com/en-us/windows/apps/develop/ai-assisted/winui-agent-plugin
- 事实（官方自陈）：『Without the plugin, AI coding agents may suggest outdated patterns ... AI training data contains far more historical Windows samples than current WinUI 3 content, so agents can default to deprecated APIs』；插件含 7 个 skills 与 winui-dev agent，覆盖 scaffold/build/run/test/package/migrate，且推荐同时装 winappcli 插件。→ 这是该路线对“AI 维护者”的最强正面证据：微软把 AI 上手当一等公民在修。

**E22b** [官方文档] AI 辅助 WinUI 教程·验证环节｜https://learn.microsoft.com/en-us/windows/apps/tutorials/winui-ai-assisted/verify
- 事实：官方给出 AI 生成代码的**典型错误样本**——`using Windows.UI.Xaml.Controls;`（UWP 命名空间）而非 `Microsoft.UI.Xaml.Controls;`，且漏 `XamlRoot = this.XamlRoot`；并要求逐项核对 Framework/Namespace/Version/App model/Threading/UX/Accessibility/Evidence。→ 说明“AI 写 WinUI 3 会踩 UWP 旧命名空间”是官方承认的高频错，且必须靠流程兜。

**E22c** [社区报告] microsoft-ui-xaml issue #10510『WMC9999 errors do not tell you which XAML file is at fault』｜2025-04-15 开，2026-11-27 仍活动｜同题 PR #13222（2026-12-12 开）｜https://github.com/microsoft/microsoft-ui-xaml/issues/10510 ／ https://github.com/microsoft/microsoft-ui-xaml/pull/13222
- 事实：XAML 编译器 WMC9999 报错不带文件名，长期未修，直到 2026-12-12 才有 PR（仍未合并）。→ 对 AI 自动修错是明确负分项：错误信息缺少可定位锚点。

**E22d** [官方文档] Windows App SDK 2.x 发布说明（2.7.2 2026-12-08／2.7.0 2026-11-17／2.6.5 2026-11-02）｜https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/release-notes/windows-app-sdk-2-0?pivots=stable
- 事实：2.7.0 修复『输入偏移（DPI-aware 应用 + CompositionEngineType.System）』『空 TextBox 获焦时文本光标指示器不立即出现』『后台线程在 XAML 线程关闭后读 Window.DispatcherQueue 崩溃』；2.6.5 修复『多显卡/多显示器渲染损坏』『缺接口时启用 System Composition Engine 的 E_NOINTERFACE 崩溃（改为回退 lifted compositor）』；2.7.0 新增多项**需 opt-in XamlChangeId** 的样式/布局优化（DefaultStyleOptimizations、OptimizeApplyStyles 等）。→ 正面：缺陷在被清；负面：性能优化默认关闭、且 opt-in 会改控件模板行为。

### E23 组：生态／控件矩阵／迁移陷阱

**E23a** [官方文档] 从 WPF 迁移到 WinUI 3 的模式差异｜https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/migrate-to-windows-app-sdk/wpf-patterns-winui3
- 事实（官方明列缺口）：**无内置 DataGrid**；**不支持 DataTrigger/MultiTrigger**（需 Community Toolkit behaviors）；**无 MultiBinding/PriorityBinding**；**无 AdornerLayer**；**无 FlowDocument**（分页/编辑需另行设计）；Dispatcher → DispatcherQueue；.resx → .resw；`x:Static` → `x:Bind` 静态属性。→ 提醒：若未来要 RichText/分页排版，WinUI 3 也没有现成 WPF FlowDocument 等价物。

**E23b** [第三方文档] Syncfusion WinUI 系统要求｜页面未注日期，2026-12 抓取｜https://help.syncfusion.com/winui/system-requirements
- 事实：OS 要求 Win11 / Win10 1809+；开发环境 VS2022 / VS2026 + **Windows App SDK 2.2.0 扩展**；.NET 8/9/10/11。→ 商业控件已跟到 WASDK 2.x，矩阵可用。

**E23c** [第三方文档] Telerik UI for WinUI 4.4.0（2026 Q3，2026-08-12）release history；NuGet Telerik.WinUI.Controls 4.6.0 targets .NET 8.0｜https://www.telerik.com/support/whats-new/winui/release-history/telerik-ui-for-winui-4-4-0-%282026-q3%29 ／ https://www.nuget.org/packages/Telerik.WinUI.Controls
- 事实：Telerik 仍在维护 WinUI 套件并随 WASDK 版本更新（4.4.0 条目为『Updated the Windows App SDK version that the…』）。

**E23d** [第三方文档] DevExpress WinUI 3 控件（DataGrid/Reporting/Scheduler）与 demos 仓｜https://github.com/DevExpress/winui-demos
- 事实：DevExpress 有 WinUI 3 产品线；但社区（HN 评论）质疑商业厂商对 WinUI 投入相对 WPF 偏弱（属观点，置信度低）。

**E23e** [第三方文档] Windows Community Toolkit｜https://github.com/CommunityToolkit/Windows ／ https://learn.microsoft.com/en-us/dotnet/communitytoolkit/windows/getting-started
- 事实：官方社区工具包同时支持 WinUI 2 / WinUI 3 / Uno，提供 SettingsControls、DataTable、behaviors 等 WPF 迁移缺口填补件。

## 3. 该路线最可能失败的场景与不可接受缺陷

### S1（最致命）内存红线击穿：XAML/合成基线 + 64MiB 位图缓存不可能同时成立
- 依据：E15（空窗口 private 69.0MB、纯 D2D 目标 52.9MB）、E16（社区：简单 WinUI 应用 >50MB 且页面切换泄漏）、E20a/b/c（图像 atlas 只增、WriteableBitmap 不 Trim、Composition 表面 GPU 内存不回收）。项目硬指标：空闲 WS ≤80MB（当前 63.3/47.1MB），位图缓存峰值 63.78 MiB。
- 严重性：**阻断级**。即便把缓存压到 20MB，也只是“用长图滚动手感换内存”。
- 修复状态：无官方修复承诺；E20a/b/c 均 open。[推断] 需以 Composition/Win2D + 自管纹理池绕开 XAML 图像管线，等于放弃 XAML 的图像栈——那 WinUI 3 剩下的价值就只是控件与文本服务。

### S2 部署与升级链不稳定：非打包自包含 + 半年一个 major
- 依据：E10/E11（不能单文件 EXE、显著增大体积、首启解压到 temp）、E13（2.x 夹带 AI/ML DLL）、E14（1.6→2.0 升级后启动即 0xC000027B；publish 不出 .xbf）、E8（AOT 发布环境相关失败）、E2/E9（半年一个 major + .NET 8 已 EOS → 被迫年年迁移）。
- 严重性：**高**（不是不能做，而是每次升级都要重跑一遍“能不能启动”的取证）。
- 修复状态：2.7.x 已修多项崩溃类问题（E22d），但“版本错配/夹带 DLL/发布链”属设计性负担，不属可修 bug。

### S3 核心读者渲染无法留在 XAML 层，必须进 Composition/Win2D 黑盒
- 依据：项目已定案“小说仿真翻页 = 全量移植 PTQFlipper（6 条 shadow path + mesh + 状态机 + 跨章虚拟页表）”，XAML 无等价物；长图 2048 源像素窗口切片也不是 Image 控件能表达的。可行路径只有 Composition 自绘表面 / Win2D `CanvasControl` + `CanvasVirtualBitmap`（E20f）。而这条路径正撞 E20c/E20d（变尺寸表面不回收、16384px 后表面失效），且失败时是 `0xC000027B` 类 stowed exception、无托管栈，调试难度高于当前自绘。
- 严重性：**高**。这是把“自绘难但可控”换成“框架黑盒不可控”。
- 修复状态：#13059/#13029 open；Win2D for WinUI3 官方页仍标 Work in progress。

### 次要但需记录的两条
- **UIA 判定未闭环**：E21d 证明 WinUI 3 有 UIA 树且可被遍历（甚至能被打崩），但我们 C# spike（未调 `Window.Activate()`）与 C++/WinRT spike（调了 Activate）外部 UIA 均 0 后代［实测］。二者矛盾，指向“空根/未加载 XAML 内容/进程不是前台”等噪声，**在复测前不能把‘UIA 可验证’计入优势分**。
- **XAML 编译错误可定位性差**：E22c（WMC9999 不指文件，PR 未合并）＋ E22b（UWP/WinUI 命名空间是官方点名的 AI 经典错）＝AI 自动修错的闭环在“报错→定位”这一环最容易断。

## 4. 与 StackView 项目事实的逐项匹配

| 项目事实／硬指标 | WinUI 3 + C# 的匹配判断 | 依据 |
|---|---|---|
| 原生双端、无 WebView 正文 | **满足**：WinUI 3 是原生 XAML + Composition，非网页套壳 | E1 |
| flash（启动快） | **可满足**：NativeAOT 空窗口 0.09–0.18s；本机普通 JIT 自包含也能稳定起窗口 | E17｜实测 |
| lite（空闲 WS ≤80MB） | **高风险不满足**：框架基线 50–70MB 量级 + 63.78MiB 缓存 | E15/E16/E20a-c｜推断 |
| 位图缓存 ≤64MiB / 长图切片 | **技术上可行但踩雷区**：需 Win2D `CanvasVirtualBitmap` 或 Composition 表面，且 16384px 表面缺陷与本项目长图同域 | E20c/d/f |
| 小说 642 页 p95 ≤16.7ms | **大概率可满足**：XAML 文本走硬件合成，但需自建虚拟化（642 页全渲染不可行） | E19｜推断 |
| PTQ 仿真翻页（6 shadow path + mesh + 跨章） | **不匹配**：XAML 无等价能力，必须落到 Composition/Win2D 自绘，届时与自绘 Win32 的工作量相近，却多一层框架黑盒 | E20c/d｜推断 |
| 150% DPI / 多显示器 | **优于当前**：框架原生 per-monitor DPI；2.7.0 才刚修 System 合成引擎下的输入偏移，说明该路径仍在补 | E22d |
| 中文 IME / 候选窗跟随 | **优于当前**：XAML TextBox 由系统文本服务处理，免掉我们 21 项 IME 自测中的大部分 | E1｜推断 |
| 内置文楷字体 + 自绘纸页质感 | **半匹配**：字体可随包嵌入并由 XAML 使用；纸页四边质感/纸纹需自绘控件，XAML 只能做外框与阴影 | 推断 |
| 自包含可分发、无 Store | **半匹配**：非打包自包含可 xcopy 部署，但**不能单 EXE**、体积显著增大、无自动更新与文件关联 | E10/E11 |
| CI 门禁（.github/workflows，需 ci-gate 绿） | **可行且更易**：GitHub Actions windows runner + `dotnet build/publish` 是成熟路径；但 UIA/截图验收须走 winapp CLI 或 WGC，PrintWindow 不可用 | E21c/E21e |
| 只读用户原文件 / SQLite 真源在 Rust | **无冲突**：C# UI 通过 P/Invoke 或 C ABI 调 `stackview-core`，与现有 Rust 内核解耦；但多一层封送与线程切换设计 | 推断 |

## 5. 对另一角色／官方宣称的待交叉验证点

1. **“XAML 基线 50MB+”是否足以判死 80MB 红线？** 我引用的是社区散点（>50MB）与第三方基准（69MB private，且不是微软 WinUI 3）。请质疑者给出可复现的 **WinUI 3 空窗口 WorkingSet/private 本机实测**；若真实基线 ≤35MB，S1 结论需重写。口径必须写清 WorkingSet vs private vs committed。
2. **两条 UIA 观测必须调和**：C++/WinRT spike 调了 `Window.Activate()`、恢复了前台，仍 `0xC000027B` 崩溃 + UIA 0 后代 + PrintWindow 全黑；C# spike 未调 Activate 但进程稳定。请交叉验证：崩溃是否由缺 PRI/资源（`0x80004005 E_FAIL`）而非 UIA 引起；C# 补 `Activate()` 后 UIA 是否立刻出现后代。**在这一点闭环前，‘可验证性 15 分’不应给到 7 分以上。**
3. **官方“推荐”的语义边界**：E1 只说“推荐用于新建 Windows 桌面应用”，不等于“在 80MB 内存预算下推荐”。请勿把“官方推荐”当作对本项目硬指标的背书。
4. **2.0 是否为强制迁移**：E12/E13/E14 显示 2.x 元包引入 AI/ML DLL 与启动崩溃案例；若锁定 1.8（仍在支持矩阵内）可规避一部分，但 1.x 也面临 .NET 8 EOS 与后续停服。建议把“锁 1.8 + .NET 10”与“2.7.x + .NET 10”作为两个独立子方案分别取证。

## 6. 证据缺口与置信度

| 缺口 | 影响 | 置信度 |
|---|---|---|
| 无 WinUI 3 空/满窗口 **本机 WorkingSet** 实测（本次只做检索，未新建 spike 跑测量） | S1 结论依赖二手数据，量化不硬 | 中 |
| 未验证 `Window.Activate()` 后 C# spike 的 UIA 树是否出现 | 可验证性维度可能被低估 1–2 分 | 低→中 |
| 未得到微软官方发布的 WinUI 3 启动/内存基准（只有文件资源管理器内部代码路径百分比） | 性能维度只能靠第三方与社区 | 中 |
| Win2D for WinUI 3 页面标注 Work in progress，未见其对 WASDK 2.x 的正式兼容声明 | S3 的“逃生口”是否长期可用存疑 | 低 |
| #11028 修复所对应的具体发布版本未取到（API 限流，仅知 2026-12-07 关闭） | 无法判断该崩溃是否已进 Stable | 中 |
| GitHub REST API 触发限流（112.3.201.234），部分 issue 的评论/关闭原因只能从搜索摘要获取 | 若干 issue “是否真修”只能标“已关闭”而非“已修复” | 中 |
| E3 支持矩阵为 HTML 表格解析，列对齐可能有偏 | Win10 1809 支持结论需人工复核一次 | 中 |

---

**检索量**：约 30 次 web_search／web_fetch（含 6 次重试与 1 次 GitHub API 限流）。所有 URL 均为本次实际抓取或搜索结果返回，未编造 issue 编号与日期；抓取失败处已标注。
