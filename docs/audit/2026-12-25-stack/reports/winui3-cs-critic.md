# 路线 C 反方报告：WinUI 3 + C#（.NET 8；Native AOT 可选）

> 角色：反方（Critic / Red Team）｜调研日：2026-12-25（Asia/Shanghai）｜署名：winui3-cs-critic-r2
> 取证纪律：只读查证 E:\MangaStack（未修改任何文件）；临时产物仅落在 E:\tools\scratch。
> 标记约定：[实测]=本机验证；[官方文档]=厂商一手；[社区报告]=GitHub/SO/媒体；[推断]=工程判断。

---

## 0) 一句话结论与自评总分

**结论**：WinUI 3 + C# 在「本机自包含非打包」形态下**已被我方实测证伪了“可稳定运行”这一前提**——空白 C# 应用启动 3s 后 WorkingSet 312.6MB（红线 80MB 的 3.9 倍），第 6 秒在 Microsoft.UI.Xaml.dll 3.1.8.0 以 0xc000027b（偏移 0x3a7515、WER P7=0x80004005）崩溃，且**与 C++/WinRT spike 的崩溃偏移与 P7 完全一致**；叠加 .NET 8 已于 2026-11-10 EOL、非打包 WinUI 3 的 CJK IME 候选窗缺陷（#12554，open）、跨进程 UIA 客户端可致进程 fail-fast（#11139，open）三条独立硬伤，**本路线在当前项目约束下不具备可交付性**，除非先解决崩溃根因并把部署形态改为 MSIX（与“自包含绿色分发”目标冲突）。

**自评总分（按主代理权重加权，满分 10）：3.4 / 10**

---

## 1) 8 维度自评（反方视角，0–10）

| # | 维度 | 权重 | 自评分 | 一句话理由 |
|---|---|---|---|---|
| 1 | 产品目标匹配 | 20 | 5.0 | 满足“原生/无 WebView”红线，但 Fluent 模板引力强、“每个细节自己设计”需重写模板；性能与稳定目标不达标 |
| 2 | 实际性能与资源 | 15 | 2.0 | [实测] 空白壳 WS 312.6MB vs 目标 ≤80MB；首次启动大量时间花在托管代码之前（#6963） |
| 3 | AI 生成/编译/调试/验证稳定性 | 20 | 3.5 | 编译 23.5s/0 warning 属实，但运行 6s 崩溃、根因未定；XAML 编译器曾静默吞错（#9813，1.8.8 才修）；崩溃需 WER dump + WinRT 线程模型知识 |
| 4 | 生态与文档 | 8 | 5.0 | 官方文档齐全，但 SO `winui-3` 仅 1,873 题（WPF 169,785）；WASDK 已到 2.7.2，1.8 落后两个大版本 |
| 5 | 部署依赖 | 7 | 3.0 | [实测] 自包含产物 323 文件 / 137.6MB（exe 0.27MB）；非打包无包标识；.NET 8 已 EOL |
| 6 | 可验证性（UIA/自动化/CI/截图） | 15 | 2.5 | [实测] UIA 未验证且进程已崩；公开证据表明跨进程 UIA 查询可直接 fail-fast 进程（#11139，2.0.1 未修）；仓内 CI 无任何 C#/WinUI 作业 |
| 7 | 长期维护风险 | 10 | 3.0 | 微软自家工程师称 WinUI “a lot of bugs / many paper cuts”；内存在泄漏 issue 自 2023-08 开放至今 |
| 8 | 已知缺陷严重性与修复状态 | 5 | 2.5 | 3 条阻断级缺陷（崩溃、IME、UIA-fail-fast）全部 open；内存泄漏修复 merged 未 shipped |

**加权**：(20×5.0 + 15×2.0 + 20×3.5 + 8×5.0 + 7×3.0 + 15×2.5 + 10×3.0 + 5×2.5) / 100 = 341/100 = **3.41**

---

## 2) 一手证据清单

### 2.1 [实测] 本机复现（最高权重，直接推翻乐观前提）

**E1｜[实测] C# WinUI 3 自包含非打包空白应用：312.6MB WS + 6 秒崩溃，与 C++/WinRT 同偏移**
- 工程：`E:\tools\scratch\winui3-spike`，net8.0-windows10.0.19041.0、UseWinUI、WindowsPackageType=None、WindowsAppSDKSelfContained=true、Microsoft.WindowsAppSDK 1.8.260921001，Content 仅 TextBlock + TextBox + 3 Button。
- 存活期采样（Release，本机 Win11 26300 x64 / DPI 144）：1s WS=177.3MB → 2s 280.9MB → 3–5s 稳成 312.6MB；Private=137.7MB；Handles=1130；Threads=45。
- 第 6 秒退出，ExitCode=-1073741189（=0xC000027B STATUS_FAIL_FAST_EXCEPTION）。
- 事件日志（Application Error, 1000）：出错模块 `Microsoft.UI.Xaml.dll 3.1.8.0`，异常代码 `0xc000027b`，错误偏移 `0x00000000003a7515`；WER 1001：P7=`80004005`（E_FAIL），StackHash12_beb。
- 关键对照：主代理给出的 C++/WinRT spike 崩溃为“P7=0x80004005、偏移 0x3a7515”——**同偏移同 P7**，说明不是 C# 托管层问题，而是本机“自包含 + 非打包 + WASDK 1.8”初始化路径的共性故障。
- 产物：323 个文件 / 137.6MB（exe 0.27MB）。
- [推断] builder 主张的“启动后进程保持运行”只观测到短窗口；我方 2/2 次复现均在 6s 内 fail-fast。

**E2｜[实测] 仓库 CI 现状与主代理事实陈述不一致**
- `E:\MangaStack\.github\workflows\ci.yml` 存在（72 行），作业 fmt / core-linux / windows / gate(ci-gate)，全部是 Rust（cargo fmt/clippy/test）。
- 对路线的影响（[推断]）：现有合并门禁**不含任何 C#/WinUI/XAML 构建或运行作业**，走 WinUI 3 等于在门禁之外新增一整层不可被 CI 拦截的表面，与 AGENTS.md §5「先有可验证基座，再谈选型」直接冲突。

### 2.2 [官方文档] 平台生命周期与部署约束

**E3｜[官方文档] .NET 8 与 .NET 9 已于 2026-11-10 结束支持**
- 来源：.NET Blog《.NET 8 and .NET 9 will reach End of Support on November 10, 2026》，2026-06-29，Rahul Bhandari (MSFT)。
- URL：https://devblogs.microsoft.com/dotnet/dotnet-8-9-end-of-support/
- 事实：.NET 8（LTS，2023-11-14 发布）支持窗口 36 个月，**2026-11-10 关闭**；此后无安全更新、无技术支持；推荐迁 .NET 10（LTS 至 2028-11）。
- 对项目：今天是 2026-12-25，**Route C 明写“.NET 8”= 一开始就选中一个已过期 45 天的运行时**。

**E4｜[官方文档] 非打包 WinUI 3 的硬性功能缺失 + 单文件必须“非打包且自包含”**
- 来源：Microsoft Learn《Distribute an unpackaged WinUI 3 app》，ms.date 2026-09-18 / Last updated 2026-11-20。
- URL：https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/unpackage-winui-app
- 关键事实：① 非打包应用**无包标识**——无 App Installer/Store 自动更新、无 manifest 后台任务、无文件关联/协议处理器、无开始菜单磁贴定制；② 自包含“output folder is significantly larger（含完整 runtime），每次更新携带完整 runtime 载荷”；③ PublishSingleFile **仅**支持“非打包 + 自包含”，且 `IncludeAllContentForSelfExtract=true` 意味着首次启动仍要解包到临时目录（非零解包）；④ 官方在“若不能接受解包”一节明写：“**Use a different framework — WPF and WinForms apps support PublishSingleFile with a broader set of configurations**”。
- 对项目：StackView 要“flash、lite、低占用、快速启动”，官方这段等于自认 WinUI 3 在“绿色/单文件/低占用”赛道上不如 WPF/WinForms。

**E5｜[官方文档] Windows App SDK 版本与支持矩阵**
- 来源：Microsoft Learn《Windows App SDK and supported Windows releases》。
- URL：https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/support
- 事实：1.8 发布日期 **2025-09-09**；2.0 **2026-04-29**。1.8 仍支持 Win10 1809+，但相对当前主线已落后两个大版本。

**E6｜[官方文档] 1.8.12 是 1.8 线当前补丁（2026-09-24），且自身暴露多个缺陷**
- 来源：Microsoft Learn《Windows App SDK 1.8 release notes》，ms.date 2026-09-24。
- URL：https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/release-notes/windows-app-sdk-1-8
- 关键事实（均为官方“已修复”项，反证缺陷密度）：
  - 1.8.11（2026-08-13）：StoragePicker 关闭后窗口**丢失键盘焦点**（#6505）；`MICROSOFT_WINDOWSAPPRUNTIME_BASE_DIRECTORY` 被**子进程继承**导致 MRT Core / catalog 查找错乱（#5987）。
  - 1.8.10（2026-07-14）：ThemeSettings 在**后台线程/GC 线程析构**时崩溃。
  - 1.8.9（2026-06-09）：ItemsRepeater 因 RecyclePool 引用环导致**回收元素永不 GC + InvalidateChildrenMeasure 崩溃**。
  - 1.8.8（2026-05-12）：**XAML 编译器错误被静默吞掉**，`dotnet build` 只显示 `MSB3073: exited with code 1`（#9813）；RenderTargetBitmap.RenderAsync 元素离开可视树时 ACCESS_VIOLATION；跨 apartment COM 释放重入导致 `UIAffinityReleaseQueue::DoCleanup` **fail-fast 崩溃**。

**E7｜[官方文档] Windows App SDK 2.x 仍在持续修同类崩溃与输入缺陷（且特性被迫回滚）**
- 来源：Microsoft Learn《Windows App SDK 2.0 release notes》，最近版本 2.7.2（2026-12-08）。
- URL：https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/release-notes/windows-app-sdk-2-0
- 相关修复：2.7.0 修 DPI-aware 应用在 `CompositionEngineType.System` 下的**输入偏移**、空 TextBox 获焦时文本光标指示器不显示、**后台线程读 Window.DispatcherQueue 崩溃**；2.6.5 修多显卡/多显示器**渲染损坏**、Win10 上窗口背景与 GDI 控件**变透明**、以及**回退了 2.6.4 的 system backdrop 改动**（新特性引入后被迫回滚）。
- [推断] 说明 WinUI 3 的“渲染/输入/DPI/线程”四条基础面在 2026 年底仍在高频返工，不宜作为“地基”押注。

**E8｜[官方文档] Native AOT：支持，但受 trimming 约束、反射绑定需手工 root、依赖包可能运行时炸**
- 来源：Microsoft Learn《Windows App SDK 1.6 release notes》“Native AOT support”节；及 Windows Developer Blog《What's new in Windows App SDK 1.6》，2024-09-04。
- URL：https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/release-notes/windows-app-sdk-1-6 ｜ https://blogs.windows.com/windowsdeveloper/2024/09/04/whats-new-in-windows-app-sdk-1-6/
- 关键事实（原文要点）：
  - `PublishAot` 自 1.6 起受支持；官方博客称 Contoso Camera 样例“启动时间 -50%、自包含包体约 -2x”。
  - 但：“**AOT builds on Trimming support**”；“**In this release, the developer is responsible for ensuring that all types are properly rooted to avoid trimming（such as with reflection-based {Binding} targets）**”。
  - “**Dependency packages that have not yet adopted AOT support may exhibit runtime issues.**”
  - 1.6 时 WebView2 投影 AOT 不兼容；C#/WinRT 类需标 `partial`；需注意 `unsafe`（CsWinRT #1721）。
- 官方 .NET AOT 限制（https://learn.microsoft.com/en-us/dotnet/core/deploying/native-aot/）：无动态加载、无 Reflection.Emit、**Windows 无 built-in COM**、必须 trimming、单文件、`System.Linq.Expressions` 只能解释执行（更慢）。
- 对项目：[推断] “Windows 无 built-in COM”+“必须 trimming”意味着任何走 COM interop / 反射绑定 / 动态加载的 WinRT 路径都要人工兜底；对“AI 独立开发调试”是持续性税。
- 冲突证据并排：builder 可能引用“AOT 官方已支持”与“-50% 启动”；我方不否认支持存在，但强调**支持 ≠ 零成本可用**，且本项目并未在本机跑通 AOT（我方仅验证了非 AOT 的 CoreCLR 自包含，且它崩了）。

### 2.3 [社区报告 / GitHub] 与本项目强相关的开放缺陷

**E9｜[社区报告·GitHub] 非打包 WinUI 3 + 自包含 + 中文 IME：候选窗完全不显示（open）**
- 来源：microsoft/microsoft-ui-xaml Issue #12554《IME candidate window is not shown in unpackaged WinUI 3 apps (Windows 11 build 26300)》
- 创建 2026-11-04，最后更新 2026-12-14，**state=open**，3 条评论。
- URL：https://github.com/microsoft/microsoft-ui-xaml/issues/12554
- 事实（原文）：`WindowsPackageType=None` + `WindowsAppSDKSelfContained=true` + WASDK **2.6.4**，在 **Windows 11 build 26300.9818、100% scaling、zh-CN** 下，用微软拼音或微信输入法：**内联组合串可见，候选窗永不出现**，只能用提交键上字；“**The same binary registered as an MSIX package shows candidates normally**”；Win32 经典应用与 Win10 上的非打包 WinUI 3 不受影响。
- 对项目（致命匹配）：StackView 本机就是 **build 26300 / DPI 144**，而路线明确要“非打包自包含”；中文/日文 IME 是刚需（Win32 侧 21 项 self-test 中 6 项专测 IME）。换 WinUI 3 后即使一切正常，也大概率**没有候选窗**。

**E10｜[社区报告·GitHub] 跨进程 UIA 客户端查询可让任意 WinUI 3 应用 fail-fast 崩溃（open，2.0.1 未修）**
- 来源：microsoft/microsoft-ui-xaml Issue #11139《CXamlIslandRoot::GetScreenOffset called from wrong thread on cross-process UIA query causes fatal crash (0xc000027b / RPC_E_WRONG_THREAD)》，创建 2026-06-02，更新 2026-12-15，**open**。
- URL：https://github.com/microsoft/microsoft-ui-xaml/issues/11139
- 事实（原文）：UIA I/O 线程调用 `GetScreenOffset` → `RPC_E_WRONG_THREAD`（0x8001010e）→ `RaiseFailFastException` 终止进程；“**confirmed through crash dump analysis that this commit is present and unfixed in Microsoft.WindowsAppSDK 2.0.1**”，FAILURE_ID_HASH 一致；触发条件是任意外部 UIA 客户端读取 `BoundingRectangle` / `ElementFromPoint`（含 Accessibility Insights Live Inspect、屏幕阅读器、EDR/终端代理）；“**There is no way to defend against it from application code.**”
- 修复 PR：#13243《UIA: fail UIA calls that arrive off the UI thread instead of fail-fasting in GetScreenOffset》，创建 2026-12-12，更新 2026-12-21，**open（未合并）**。URL：https://github.com/microsoft/microsoft-ui-xaml/pull/13243
- 对项目（致命匹配）：可验证性维度权重 15，项目需要“UIA/自动化/CI/截图”。WinUI 3 下**跑一次外部 UIA 审计就可能杀掉被测进程**，且修复仍在 PR 阶段。

**E11｜[社区报告·GitHub] 渐变/resize 内存泄漏：单次 resize 涨 >500MB；修复已合并但未发布**
- 来源：Issue #13344《Absolute LinearGradientBrush leaks memory on resize》（创建 2026-12-15，closed），修复 PR #13468《Release LinearGradientBrush composition brushes of old element sizes》（创建 2026-12-20，2026-12-22 更新）。
- URL：https://github.com/microsoft/microsoft-ui-xaml/issues/13344 ｜ https://github.com/microsoft/microsoft-ui-xaml/pull/13468
- 事实（原文）：“**One window resize added over 500 MB in my app**”；根因是 `LinearGradientBrushMap` 按尺寸缓存 composition brush，**只在设备丢失/切回相对映射/brush 销毁时才清**；媒体转述为 138.7MB→11.3MB（Windows Latest, 2026-12-23）。
- 状态：PR 已合并（2026-12-20）但截至 2026-12-24 **尚未随版本发布**，1.8 / 2.7.2 均不含。
- 对项目：StackView 的纸感/纹理/渐变是“产品脸面”（AGENTS §1.4/§1.5 明确四边纸页质感、自研纸纹），恰好踩在这类 brush 缓存路径上；窗口 resize 是桌面阅读器高频动作。

**E12｜[社区报告·GitHub] 非打包 WinUI 3 内存占用：2023-08 开放至今未闭**
- 来源：microsoft/microsoft-ui-xaml Issue #8736《WinUI3 unpackaged application memory consumption.》，创建 2023-08-09，更新 2026-09-15，**open**，仅 2 条评论。
- URL：https://github.com/microsoft/microsoft-ui-xaml/issues/8736
- 事实：模板级空白应用（无样式资源）即占用显著内存；作者问“Is it possible to optimize? Does Microsoft plan to minimize?”——三年多无实质答复。
- 旁证：#934《Navigation Memory Leak》**2019-06-23 开放至今 open**（25 条评论，页导航后非托管内存不回收）。URL：https://github.com/microsoft/microsoft-ui-xaml/issues/934
- 与本项目实测（E1：312.6MB）互相印证：不是写法问题，是基线问题。

**E13｜[社区报告·GitHub] “发布后的非打包自包含应用立即崩溃 0xc000027b” 是反复出现的公开模式**
- Issue #6673《WinUI 3 published unpackaged self-contained app crashes immediately (Microsoft.UI.Xaml.dll 0xc000027b)》，创建 2026-08-06，closed 2026-08-07，环境 VS 2025 18.8.2 / .NET SDK 10.0.302 / **WASDK 2.2.0（2.3.1 亦复现）**；Debug/Release 正常，**只有 publish 后崩**。URL：https://github.com/microsoft/WindowsAppSDK/issues/6673
- Issue #6724《Fail-fast 0xC000027B on machines with accumulated WindowsAppRuntime 1.8 revisions》，创建 2026-08-27，更新 2026-11-07，closed：**1.8 运行时多修订累积**导致“Package not found”，在部分客户机**确定性崩溃**。URL：https://github.com/microsoft/WindowsAppSDK/issues/6724
- #3037 / #3339（2022-10 / 2023-01）：Lively、Decorator 等真实产品在**部分用户机器上起不来**，同为 Microsoft.UI.Xaml.dll 0xc000027b。
- [推断] 共同点：非打包自包含的**运行时激活/依赖解析路径脆弱且与环境状态相关**。E1 本机 100% 复现，说明“这台机器上它就不工作”，而非理论风险。

**E14｜[社区报告·GitHub] 首次安装后启动 2.1–2.9s 花在托管代码之前（open）**
- 来源：microsoft/WindowsAppSDK Issue #6963《WinUI 3 / Windows App SDK MSIX app: 2.1–2.9 s spent before any managed code runs on the first launch after install or reinstall》，创建 2026-11-09，**open**，0 评论。
- URL：https://github.com/microsoft/WindowsAppSDK/issues/6963
- 事实：.NET 8 x64 MSIX；首次安装 4.15s、同包重部署 3.13s 才见主窗；同包后续启动 ~0.21s；“**~70% 花在托管入口之前**”；重新部署同包即重置慢路径。
- 对项目：北极星是“像本地应用一样快”，首次启动 3–4s 与“flash”正相反；且重部署即复现，对“AI 反复构建验证”的日常循环是直接摩擦。

**E15｜[社区报告·媒体] 微软自家工程师承认 WinUI “a lot of bugs / many paper cuts”**
- 来源：Windows Latest，2026-11-27 与 2026-12-23 两篇。
- URL1：https://www.windowslatest.com/2026/11/27/theres-a-lot-of-bugs-microsofts-own-engineers-say-winui-the-framework-behind-windows-11s-new-run-box-has-many-paper-cuts-as-one-missing-feature-took-four-years-to-arrive/
- URL2：https://www.windowslatest.com/2026/12/23/microsoft-confirms-winui-bugs-as-windows-11s-native-apps-can-eat-more-ram-when-you-resize-them-and-its-now-fixing-them/
- 事实：微软工程师自述 WinUI 有“many paper cuts”，某缺失特性用了四年才到；12 月承认 resize 内存泄漏并开始修。
- 证据等级说明：媒体转述，非一手 issue；但与 E6/E11/E12 的官方 release notes 与 GitHub 记录方向一致，可作情绪面/节奏面佐证，不作定量依据。

### 2.4 [官方/生态] AOT 与第三方控件

**E16｜[社区报告·GitHub] WinUI 3 的 Native AOT 长期是“问而无解”的议题**
- Discussion #8082《When will WinUI 3 support .NET 7's Native AOT Compiler?》、#8015《C# Desktop does it finally support NativeAOT?》。URL：https://github.com/microsoft/microsoft-ui-xaml/discussions/8082 ｜ https://github.com/microsoft/microsoft-ui-xaml/discussions/8015
- WindowsAppSDK Issue #4971《Regarding the AOT compilation issue of Winui3》，创建 2024-12-16，closed 2024-12-22（标签 area-AOT + needs-author-feedback，3 条评论）。URL：https://github.com/microsoft/WindowsAppSDK/issues/4971
- dotnet/sdk Issue #46128《[Aot publish error]: dot net 9 WinUI 3 publish failed》，创建 2025-01-20，更新 2025-02-09，**open**。URL：https://github.com/dotnet/sdk/issues/46128
- [推断] 官方“支持”与工程上“能稳定 publish 出可运行产物”存在明显落差；本项目要走的是**非打包 + 自包含 + AOT** 三条件叠加，正是历史上报错最集中的组合。

**E17｜[官方/厂商] 第三方控件库已把最低 SDK 抬到 2.2.0，1.8 被生态抛离**
- 来源：Telerik UI for WinUI《System Requirements》（页面标注 Updated over 1 year ago）。
- URL：https://www.telerik.com/winui/documentation/installation-and-deployment/systemrequirements
- 事实：“Telerik is developed for Windows 10 SDK (10.0.22621.0) and **Windows App SDK version 2.2.0**”；最低 Win10 1809。
- [推断] 本项目不需 Telerik/Syncfusion/DevExpress（自有视觉语言），此项对“用不用第三方控件”影响小；但它反映一个事实：**若选 1.8，等于选一个生态厂商已不再对齐的版本线**。
- 反方自我修正：第三方控件兼容矩阵对本项目**不是决定性论据**，因为 AGENTS §1.4 明确拒绝“通用组件拼盘”。此条降权使用。

**E18｜[社区报告·数据] 生态问答体量对比（可复核量化指标）**
- 来源：Stack Exchange API（2026-12-25 实测拉取）。
- URL：https://api.stackexchange.com/2.3/tags/winui-3;wpf;winui;uwp/info?site=stackoverflow
- 原始返回：`wpf`=169785、`uwp`=22511、`winui-3`=1873、`winui`=729。
- 对项目：[推断] AI 独立开发者遇到 WinUI 3 疑难时，可检索的高质量问答池约为 WPF 的 **1.1%**；叠加 XAML 编译器静默吞错、UIA fail-fast 这类“报错信息本身无信息量”的缺陷，排障成本被放大。

---

## 3) 最可能失败的场景与不可接受缺陷

### 场景 A（阻断级｜已在本机发生）：非打包自包含产物在本机/部分用户机 fail-fast
- 证据：E1（本机 2/2 复现，6s 内，Microsoft.UI.Xaml.dll 0xc000027b / 0x3a7515 / P7=0x80004005）+ E13（#6673 on 2.2.0/2.3.1、#6724 on 1.8 多修订累积、#3037/#3339 真实产品）。
- 严重性：**阻断**。修复状态：**无已知 workaround**（我方未定根因；公开 issue 或 1 天关闭无根因说明）。修复节奏：不可依赖（#8736 三年未闭）。
- 结论：在“自包含 + 非打包”这一现行分发形态下，本路线**当前不成立**。

### 场景 B（阻断级｜高概率）：中文/日文输入法候选窗不显示
- 证据：E9（#12554，open，2026-11-04，WASDK 2.6.4，**同 build 26300**，100% 缩放 zh-CN；同一二进制改 MSIX 注册即正常）。
- 严重性：**阻断**（图书搜索、书架命名、书源规则、笔记输入全部依赖 CJK 输入）。修复状态：**open，无 workaround**（唯一绕法是改用 MSIX 打包，与“自包含绿色分发”目标冲突）。
- 备注：Win32 侧本项目 21 项 self-test 中 IME 占 6 项，说明团队把它当一级能力；WinUI 3 把它降级为“框架黑盒 + 开放缺陷”。

### 场景 C（高｜直接杀掉可验证性）：外部 UIA/屏幕阅读器/自动化查询导致进程 fail-fast
- 证据：E10（#11139，open，2.0.1 未修，无应用层防御手段；修复 PR #13243 仍 open）。
- 严重性：**高**（对 15 分权重的“可验证性”维度是结构性打击）。修复状态：PR open，未随版本发布。
- 叠加：主代理给出的 Win32 侧事实是“外部 UIA 返回空树、需自写 IRawElementProviderSimple”；两条路线都要付 UIA 成本，但 WinUI 3 的失败模式是“崩溃”而非“空树”，后者可修、前者不可防。

### 场景 D（高｜持续成本）：≤80MB 内存红线结构性不可达
- 证据：E1（空白壳 312.6MB WS / 137.7MB Private）+ E12（#8736 三年 open）+ E11（resize 泄漏，修复未发布）+ E6（ItemsRepeater 泄漏到 1.8.9 才修）。
- 严重性：**高**（直接违反 Gate 0 / AGENTS §3.7）。修复状态：无承诺、无 roadmap 证据（roadmap.md 抓取 ECONNRESET，未取得一手内容 → 证据缺口）。
- 反方判断：即便 AOT 能削减（官方称启动 -50%，未给内存数字），从 312.6MB 到 ≤80MB 需 **-74%**；我方**未检索到任何一手证据支持 WinUI 3 空白应用可达 80MB 级 WS**。

### 场景 E（中高｜长期）：版本节奏与 breaking/回滚风险
- 证据：E5（1.8 于 2025-09-09，现已到 2.7.2）+ E7（2.6.4 引入的 system backdrop 在 2.6.5 被**回退**）+ E3（.NET 8 EOL）。
- 严重性：中高。
- 反方判断：锁 1.8 求稳 → 运行时已被生态抛离（E17）且 .NET 8 无安全更新（E3）；跟 2.7 → 需重跑本已脆弱的自包含激活路径（E13）。**两条都差**。

### 场景 F（中｜产品气质）：Fluent 模板引力 vs “每个细节自己设计”
- 依据：E4（无包标识 ⇒ 无开始菜单磁贴定制、无文件关联，桌面阅读器“双击 CBZ 打开”这类原生便利拿不到）+ AGENTS §1.4/§1.5（拒绝默认拼盘、要自研纸感与构形）。
- 严重性：中（不是不可做，但要重写大量 ControlTemplate，等于把“省下的自绘成本”又还回去）。
- 证据缺口：未检索到“WinUI 3 深度重写模板后仍能保持低内存”的一手数据。

---

## 4) 与 StackView 项目事实的逐项匹配

| 项目事实 | 路线 C 表现 | 判定 |
|---|---|---|
| 原生双端、无 WebView 正文 | WinUI 3 为原生 XAML，满足红线 | 满足 |
| flash / lite / 低占用 | [实测] 空白 312.6MB；首启大量时间在托管层之前（#6963） | 结构性不达标 |
| 启动快 | 同上；且重部署即重置慢路径 | 不达标 |
| 好看、有原生感 | Fluent 原生观感好，但需重写模板才能“自己设计” | 需额外成本 |
| 细节自己设计 | 无包标识 ⇒ 无文件关联/磁贴（E4）；模板重写成本高 | 风险 |
| 150% DPI（DPI 144） | WinUI 3 自动 DPI；但 1.5 曾有 200% 缩放下 IME 候选窗远离光标（#9382，closed），2.7.0 仍在修 DPI 输入偏移（E7） | 风险，需实测 |
| 中文/日文 IME（21 项 self-test 中 6 项） | **#12554 open：非打包 + 自包含下候选窗完全不显示；同 build 26300** | 阻断 |
| 长图切片（5×12000–20000px，2048 窗口） | WinUI 3 的 Image 不能直接喂 D2D 位图；需 SoftwareBitmapSource（易翻倍内存）或 Win2D | 证据缺口（未检索到 Win2D 在 AOT/自包含下的官方兼容声明） |
| 位图缓存 ≤64MiB | 框架层已有 312.6MB 基线，叠加业务缓存后余量极薄 | 高危 |
| UIA 无障碍 / 自动化 | #11139：跨进程 UIA 查询可直接 fail-fast 进程，应用层无法防御 | 阻断可验证性 |
| 自包含部署（当前形态） | [实测] 323 文件 / 137.6MB；且本机自包含形态直接崩 | 不成立 |
| AI 独立开发/调试/验证 | 编译 23.5s 干净属实；但运行期崩、XAML 编译器曾静默吞错、需 WER dump + WinRT 线程模型；SO 池仅为 WPF 的 1.1% | 高风险 |
| 现有 CI 门禁 | 仓库已有 ci.yml（fmt/core-linux/windows/ci-gate），**全为 Rust**，无 C#/WinUI 作业 | 需新增整层门禁 |
| 长期维护（不赶工期、要完美地基） | 微软自家工程师称“a lot of bugs”；内存 issue 三年未闭；特性引入后被回退 | 地基不稳 |

---

## 5) 对另一角色/官方宣称的待交叉验证点（反方质询清单）

1. **“C# spike 稳定运行”** → 我方 2/2 次在 6s 内 fail-fast（同偏移 0x3a7515、同 P7=0x80004005，与 C++/WinRT spike 一致）。请 builder 提供**连续运行 ≥10 分钟 + 反复 resize + 开关子窗**的进程存活与 WS 曲线；单次“进程保持运行并打印 hwnd”不足以称稳定。
2. **“UIA 尚未二次验证”** → 需注意 WinUI 3 的 UIA 不是“能不能拿到树”的问题，而是**跨进程查询可能杀进程**（#11139）。请先复现该风险再谈自动化收益。
3. **“Native AOT 可选”** → 请给出**本项目形态**（非打包 + 自包含 + 1.8 或 2.7 + PublishAot）的实跑产物：publish 是否成功、trim 警告数、启动时间、WS、以及 `{Binding}`/WinRT 投影是否需手工 root。官方 1.6 明确“开发者负责 root”。
4. **“80MB 可达”** → 请给出**空白壳 + 一页小说 + 一页 2048px 长图切片**三档 WS 实测。我方已有空白壳 312.6MB 基线，反证门槛很高。
5. **“自包含分发 OK”** → 官方文档自认“若不能接受解包/要单二进制，请用 WPF/WinForms 或 MSIX”；请明确本项目是否接受 137MB/323 文件与“无文件关联、无自动更新”。
6. **“IME 没问题”** → 请在**本机 build 26300、DPI 144、非打包自包含**下实测微软拼音候选窗；#12554 描述的场景与本项目逐字对应。
7. **“.NET 8 够用”** → .NET 8 已于 2026-11-10 EOL（官方博客）。若坚持 .NET 8，请说明安全更新缺口策略；若改 .NET 10，请重跑全部 spike（1.8 的 targets 与 .NET 10 组合未验证）。
8. **“内存泄漏是别人的写法问题”** → #13344 的 repro 是模板级最小工程（Absolute LinearGradientBrush + resize），一次 resize >500MB；修复 PR 已合并但**未发布**。

---

## 6) 证据缺口与置信度

| 编号 | 缺口 | 影响 | 置信度 |
|---|---|---|---|
| G1 | 本机 0xc000027b **根因未定**（我方未做 dump 符号化；与 C++/WinRT 同偏移只证同路径失败，未证同一 bug） | 不能断言“WinUI 3 普遍崩”，只能断言“本机自包含非打包形态崩”；但足以否定“已验证稳定” | 高（现象）/ 低（根因） |
| G2 | WinUI 3 的 **AOT 实测数据**（本项目形态）完全缺失；官方仅给“启动 -50%、包体 -2x”，**无内存数字** | 无法量化 AOT 能否救 80MB；倾向不能 | 中 |
| G3 | **Win2D / SoftwareBitmapSource 在自包含 + AOT 下的长图切片方案**未检索到官方兼容声明与内存数据 | 长图切片这条核心能力在 WinUI 3 上的可行性未证 | 低 |
| G4 | Windows App SDK **roadmap.md** 抓取连续失败（ECONNRESET / jsdelivr 重定向），未取得“内存优化/AOT 完善”的一手路线承诺 | “未来会修”无法证实 | 低 |
| G5 | 未取得 **1.8 vs 2.7 在本项目形态下的对比实测** | 场景 E 严重性可能被高估或低估 | 中 |
| G6 | 微软官方 “known issues” 聚合页 404，无单一权威缺陷清单 | 缺陷清单靠 issue 逐条拼，可能漏项 | 中 |
| G7 | GitHub REST 匿名额度中途耗尽（core remaining=0），部分 issue 仅取正文摘要未取全部评论 | 修复节奏判断依据偏薄 | 中 |
| G8 | Windows Latest 为媒体转述（E15），未回溯到微软原文 | 仅作方向佐证，不作定量 | 中 |

**总体置信度**：对“本路线在**当前分发形态（非打包自包含）+ 当前项目约束（CJK IME、≤80MB、UIA 可验证）**下不可交付”这一结论：**高**。对“WinUI 3 作为技术栈长期一定失败”：**中低**（若改 MSIX + 放弃 80MB 红线 + .NET 10 + 等修复落地，仍有可行空间，但那已不是本项目）。

---

## 7) 最小翻盘条件（若主代理仍要保留 Route C）

按优先级，**必须全部满足**才建议进入下一步：
1. 解决或绕过本机 0xc000027b（先定位是否 1.8 自包含激活路径；用 2.7.2 / MSIX 两个变量分别对照）。
2. 部署形态改为 **MSIX（含 external location）**，以解 IME 候选窗（#12554 明确“同二进制 MSIX 正常”）并拿回文件关联/更新。
3. 运行时改 **.NET 10**（.NET 8 已 EOL）。
4. 给出空白壳 WS ≤80MB 的实测，否则需**正式修订 Gate 0 红线**（属改产品目标，须用户本人点头）。
5. 复现并接受 #11139 风险，或等 PR #13243 落地到 stable。

若以上任一不成立（尤其 1、4），Route C 应判**不可选**。

---

## 附：检索与取证记录（可复核）
- 检索/抓取：约 20 次（web_search 12 次、web_fetch 20+ 次、GitHub Search API 6 次、Stack Exchange API 1 次、本机 pwsh 实测 2 次）。
- 未修改 E:\MangaStack 任何文件（仅读取 ci.yml 头 40 行与尾段）。
- 本机新增 scratch 产物：`E:\tools\scratch\winui3-spike\bin\...\spike.log`（由既有 spike 程序自身写入）。
