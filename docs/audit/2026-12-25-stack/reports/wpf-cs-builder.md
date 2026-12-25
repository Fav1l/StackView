# WPF + C# + MVVM 路线独立审计报告（Builder 视角）

- 审计日期：2026-12-25（Asia/Shanghai）
- 审计角色：独立子代理 wpf-cs-builder-r2 / 建设者（Builder）
- 审计对象：路线 D「WPF + C# + MVVM + 可选 C++/Rust 热点 DLL（可选 Direct2D 互操作）」
- 约束：只读查证 E:\MangaStack，未修改仓库任何文件；本报告写入 E:\tools\scratch\stack-audit\wpf-cs-builder.md
- 说明：本报告独立取证，未参考另一角色报告；所有外部证据均为 2026-12-25 当日检索/抓取结果，Issue 状态会随时间变化。

## 0. 一句话结论与自评总分

**WPF 是 Windows 桌面生态最成熟、UIA/设计器/MVVM 工具链最完整的「功能保底」路线，但不是 StackView 的「性能保底」路线：其 .NET 10 空闲 Working set 约 106.7MB（小应用）到 185MB（中等复杂应用）、冷启动约 1.8s，已越过 80MB 红线并违背 flash/lite；Direct2D 只能经 D3D9 D3DImage/HwndHost 互操作且 airspace 问题自 2018 年未修；更致命的是 .NET 10 官方仅支持 Windows 10 LTSC/Enterprise，普通家庭版/专业版 22H2 不在支持矩阵内。**

**自评总分：6.5 / 10（加权 6.47，四舍五入 6.5）**

## 1. 八维度评分表（0–10，权重按主代理给定）

| 维度 | 权重 | 自评分 | 加权分 | 评分依据（详见证据编号） |
|---|---:|---:|---:|---|
| 产品目标匹配 | 20% | 6.5 | 1.30 | 原生 Windows、无 WebView、可深度自定义；但渲染为 D3D9 老管线，airspace/性能与 flash-lite 冲突（E3/E20/E21） |
| 实际性能与资源 | 15% | 4.0 | 0.60 | 小应用 Working set 106.7MB、LOB 空闲 185MB；冷启动 1.8s；空应用在部分 Intel 核显 165.2MB（E6/E7/E8） |
| AI 生成/编译/调试/验证稳定性 | 20% | 7.5 | 1.50 | C#/XAML 语料与官方模板最丰富、dotnet build 快、设计器可用；但绑定错误运行时静默、XAML 冗长（E7/E23） |
| 生态与文档 | 8% | 9.0 | 0.72 | 20 年积累；Telerik/DevExpress/Syncfusion 三家 WPF 全套成熟（E22/E23/E29） |
| 部署依赖 | 7% | 6.0 | 0.42 | framework-dependent 仅 0.10MB 但必须预装 .NET 10 Desktop Runtime；self-contained 安装包 42.69MB/落盘 139.55MB；Win10 消费版不受支持（E2/E6） |
| 可验证性（UIA/自动化/CI/截图） | 15% | 8.0 | 1.20 | WPF 内建 AutomationPeer 树 + FlaUI，远优于当前 Win32 空 UIA 树；但外部截图/CI 尚未落地（E20/E21/E22） |
| 长期维护风险 | 10% | 5.5 | 0.55 | .NET 10 LTS 到 2028-11-14；但 2026 年 WPF 仅修 bug、路线图停留在 .NET 9/2024，微软推荐新应用用 WinUI 3（E1/E4/E5/E7） |
| 已知缺陷严重性与修复状态 | 5% | 3.5 | 0.175 | airspace 自 2018 未修、Intel 核显内存问题自 2023 未修、trim/AOT 不支持、DPI 菜单 bug 自 2020 未修（E8/E12/E13/E15/E18） |
| **合计** | **100%** | — | **6.47 → 6.5** | — |

## 2. 一手证据清单

> 类型标注：[官方文档]=厂商一手；[社区报告]=GitHub issue/SO/博客/第三方实测；[实测-项目]=主代理提供的本机实测；[推断]=本报告工程判断。

| 编号 | 来源类型 | 标题/来源 | 日期 | 版本/适用 | URL | 关键事实（一句话） |
|---|---|---|---|---|---|---|
| E1 | [官方文档] | .NET release metadata releases-index.json | 2026-12-08（数据） | .NET 8/9/10/11 | https://dotnetcli.blob.core.windows.net/dotnet/release-metadata/releases-index.json | .NET 8 于 2026-11-10 EOL、.NET 9 于 2026-11-10 EOL；.NET 10 LTS 支持到 2028-11-14，.NET 11 同样到 2028-11-14。 |
| E2 | [官方文档] | Install .NET on Windows（支持矩阵） | 2026-12-25 访问 | .NET 10/11 | https://learn.microsoft.com/en-us/dotnet/core/install/windows | 官方明确：Windows 10 支持仅限 LTSC/Enterprise（21H2/1809/1607），普通 Windows 10 22H2 家庭版/专业版不在受支持矩阵；Win11 支持 26H1/25H2/24H2/23H2 Ent/Edu。 |
| E3 | [官方文档] | What is Windows Presentation Foundation - WPF | 当前版 | WPF .NET | https://learn.microsoft.com/en-us/dotnet/desktop/wpf/overview/ | WPF 是 resolution-independent、基于矢量渲染引擎的 Windows UI 框架，属于 .NET、仅运行于 Windows，提供 XAML/控件/数据绑定/布局/2D/3D/动画/文档/媒体/文本排版。 |
| E4 | [官方文档] | dotnet/wpf roadmap.md | 文件无日期（内容指向 .NET 9/2024） | WPF | https://raw.githubusercontent.com/dotnet/wpf/main/roadmap.md | 官方长期愿景包含 trimming、NativeAOT、DirectX upgrades，但短期清单写的是「2023-24 / .NET 9.0」；到 2026-12 这些长期项仍未交付（与 E15/E16 互证）。 |
| E5 | [官方文档] | What's new in WPF for .NET 10 | .NET 10 发布于 2025-11 | WPF .NET 10 | https://learn.microsoft.com/en-us/dotnet/desktop/wpf/whats-new/net100 | .NET 10 的 WPF 变化以性能优化、Fluent 样式补齐、剪贴板 API、bug fix 为主；Fluent 样式仍标注「in progress」，并新增 4000+ System.Xaml/WindowsBase 单测。 |
| E6 | [社区报告] | Dawloom: Desktop framework benchmark: Tauri, Electron, WPF, MAUI, Avalonia | 2026-12-10 实测 | WPF .NET 10.0.12 | https://dawloom.com/blog/tauri-vs-electron-vs-wpf-benchmark/ | 同一小应用：WPF framework-dependent 安装包 0.10MB/4 文件（需预装 .NET 10 Desktop Runtime），Private 61.5MB 但 **Working set 106.7MB**；self-contained 文件夹安装包 42.69MB/落盘 139.55MB/399 文件，Working set 106.3MB；单文件压缩包 55.55MB/落盘 61.82MB，Private 115.9MB、Working set 198.1MB。 |
| E7 | [社区报告] | CTCO: WinUI vs WPF in 2026: A Practical Comparison | 2026-12-16 更新（基准为 2026-04） | WPF .NET 9 vs WinUI 3/1.8 | https://www.ctco.blog/posts/winui-vs-wpf-2026-practical-comparison/ | 中等复杂 LOB 应用：WPF 冷启动约 1.8s、热启动约 0.9s；空闲 Working set 约 185MB、活跃 340MB、Private 210MB；10k 行 DataGrid 滚动 45–55fps、复杂布局 resize 30–45fps；明确写「WPF 不支持 Native AOT / trimming」，且 2026 年 WPF「fixes only」；微软推荐新 Windows 桌面应用用 WinUI 3，WPF 的例外是数据网格型业务应用。 |
| E8 | [社区报告] | dotnet/wpf issue #7704: High memory consumption or memory leak on Intel integrated graphics | 2023-04-11 创建，2026-06-19 更新，open | WPF（多版本） | https://github.com/dotnet/wpf/issues/7704 | 部分 Intel 核显上「纯空 WPF 应用启动即占 165.2MB」，关核显/软件渲染恢复正常；标签 Performance/Investigate，无 milestone、至今未修。 |
| E9 | [社区报告] | dotnet/wpf issue #94: Startup cost of XamlServices parsing is 27% slower on .NETCore than on .NET Framework | 2018-12-05 创建，open | WPF .NET Core+ | https://github.com/dotnet/wpf/issues/94 | XAML 解析启动成本比 .NET Framework 慢 27%，自 2018 年跟踪至今仍 open（milestone 7.0.0 未兑现）。 |
| E10 | [社区报告] | dotnet/wpf issue #5305: Rewrite DirectWriteForwarder in C# to improve rendering performance | 2021-09-13 创建，open，Future | WPF | https://github.com/dotnet/wpf/issues/5305 | WPF 文本渲染核心 DirectWriteForwarder 仍为 C++/CLI，官方把「用 C# 重写以提升渲染性能」放在 Future milestone，长期未做。 |
| E11 | [社区报告] | dotnet/wpf issue #2294: Laggy user experience when using VRR display | 2019-12-09 创建，open | WPF .NET Core 3.1+ | https://github.com/dotnet/wpf/issues/2294 | 在 G-Sync/FreeSync 可变刷新率显示器上 WPF 被驱动接管刷新，体验卡顿/不跟手，自 2019 年未修。 |
| E12 | [社区报告] | dotnet/wpf issue #4825: Add support for Windows 11 Snap Layout to the custom title bar (WindowChrome) | 2021-07-09 创建，2025-11-07 更新，open，66 评论 | WPF | https://github.com/dotnet/wpf/issues/4825 | 自绘标题栏无法获得 Win11 Snap Layout，4 年多仍 open；对「原生感」自定义壳层是直接缺陷。 |
| E13 | [社区报告] | dotnet/wpf issue #152: WPF and Win32 interop: 'Airspace' issue | 2018-12-11 创建，open | WPF + Win32/WinForms | https://github.com/dotnet/wpf/issues/152 | WPF 中宿主 WinForms/Win32 控件永远置顶、无法与 WPF 内容正确叠加的 airspace 问题，自 2018 年 open，仅标 Enhancement Requested。 |
| E14 | [官方文档] | Technology Regions Overview - WPF | 当前版 | WPF 互操作 | https://learn.microsoft.com/en-us/dotnet/desktop/wpf/advanced/technology-regions-overview | 官方定义：多个呈现技术共用顶层窗口时，每个 HWND 各占一块「airspace」；WPF 像素覆盖 Win32 区域或跨技术 alpha 混合被明确禁止，会产生不可预期结果。 |
| E15 | [社区报告] | dotnet/wpf issue #3811: WPF is not trim-compatible | 2020-11-13 创建，2025-11-05 更新，open | WPF（全部现代 .NET） | https://github.com/dotnet/wpf/issues/3811 | WPF 与 trim 不兼容，官方 issue 自 2020 年 open；这直接封死 Native AOT 与大幅裁剪包体的路径。 |
| E16 | [社区报告] | dotnet/wpf issue #11205: Make Wpf Native aot compatible | 2025-10-23 创建，2025-11-10 closed | WPF .NET 10 | https://github.com/dotnet/wpf/issues/11205 | 社区提出让 WPF 支持 Native AOT 的请求，2025-11-10 关闭但未实现；与 E7/E17 一致：WPF 至今无官方 AOT。 |
| E17 | [社区报告] | Stack Overflow: WPF and AOT: error NETSDK1168: WPF is not supported or recommended with trimming enabled | 日期未核（SO 问题） | .NET SDK 6/7+ | https://stackoverflow.com/questions/74392979/wpf-and-aot-error-netsdk1168-wpf-is-not-supported-or-recommended-with-trimming | 发布 WPF 时 SDK 直接报 NETSDK1168「WPF is not supported or recommended with trimming enabled」，说明这是工具链级硬限制而非文档遗漏。 |
| E18 | [社区报告] | dotnet/wpf issue #3874: ContextMenu/MenuItem, Dpi in PerMonitorV2 mode, scaling error in WPF with programmatic opening | 2020-12-01 创建，open | WPF PerMonitorV2 | https://github.com/dotnet/wpf/issues/3874 | 在 PerMonitorV2 下以代码方式打开 ContextMenu/MenuItem 会出现缩放错误，自 2020 年 open；150% DPI 多屏场景需实测规避。 |
| E19 | [社区报告] | dotnet/wpf discussion #9434: 100x memory increase when loading a 11mb JPEG into BitmapImage | 日期未显示（讨论串） | WPF BitmapImage | https://github.com/dotnet/wpf/discussions/9434 | 11MB JPEG 载入 BitmapImage 出现约 100 倍内存增长；WPF 默认按整图解码，长图/大图必须显式 DecodePixelWidth 或绕 WIC 分块。 |
| E20 | [官方文档] | Performance Considerations for Direct3D9 and WPF Interoperability | 当前版 | WPF D3DImage | https://learn.microsoft.com/en-us/dotnet/desktop/wpf/advanced/performance-considerations-for-direct3d9-and-wpf-interoperability | 官方明确：D3DImage 宿主的 Direct3D9 内容「does not render as fast as in a pure Direct3D application」，拷贝 surface 与 flush 命令缓冲代价高，应「use D3DImage sparingly」（尽量少用）。 |
| E21 | [官方文档] | UI Automation of a WPF Custom Control | 当前版 | WPF UIA | https://learn.microsoft.com/en-us/dotnet/desktop/wpf/controls/ui-automation-of-a-wpf-custom-control | WPF 通过 AutomationPeer 树内建支持 UI Automation，Button/TextBox/Label 等自带 peer；自定义控件需派生 FrameworkElementAutomationPeer 并实现 pattern。 |
| E22 | [社区报告] | FlaUI/FlaUI GitHub | 2026-12-25 检索 | .NET UI 自动化 | https://github.com/FlaUI/FlaUI | FlaUI 是 .NET UI 自动化库，MIT 许可，约 3249 stars/453 forks/254 open issues，支持 WPF/WinForms/Win32，是 WPF 自动化测试的主流开源选择。 |
| E23 | [社区报告] | Telerik UI for WPF 购买页 | 2026-12-25 访问 | WPF 第三方控件 | https://www.telerik.com/purchase/individual/wpf.aspx | Telerik UI for WPF 个人授权标价 $749/$849；CTCO 对比确认 Telerik/DevExpress/Syncfusion 三家均有成熟 WPF 全套，而 WinUI 3 仅 Syncfusion 活跃。 |
| E24 | [官方文档] | Optimizing Performance: Text - WPF | 当前版 | WPF 文本 | https://learn.microsoft.com/en-us/dotnet/desktop/wpf/advanced/optimizing-performance-text | WPF 文本分三层：Glyphs/GlyphRun 最快、FormattedText 次之、TextBlock/FlowDocument 最易用但性能最低；642 页单章若要稳 16.7ms 需走 GlyphRun 级方案。 |
| E25 | [官方文档] | Optimizing Performance: Taking Advantage of Hardware | 当前版 | WPF 渲染 | https://learn.microsoft.com/en-us/dotnet/desktop/wpf/advanced/optimizing-performance-taking-advantage-of-hardware | WPF 有硬件/软件两条渲染管线；硬件管线最低只要求 DirectX 7.0 + PixelShader 2.0，软件管线纯 CPU（SSE/SSE2）；说明 WPF 不是现代 D3D11/12 原生管线。 |
| E26 | [官方文档] | Microsoft .NET Framework - Microsoft Lifecycle | 2026-12-25 访问 | .NET Framework 4.8.1 | https://learn.microsoft.com/en-us/lifecycle/products/microsoft-net-framework | .NET Framework 遵循 Component Lifecycle Policy，4.8.1 作为 Windows OS 组件随 OS 生命周期支持；这是 Win10 消费版唯一可用的 WPF 保底分支，但属遗留运行时。 |
| E27 | [社区报告] | dotnet/sdk issue #46678: .NET 10 drops supports Windows 10 and macOS Ventura | 日期未核 | .NET 10 SDK | https://github.com/dotnet/sdk/issues/46678 | 社区标题即指出 .NET 10 不再支持 Windows 10（与 E2 官方矩阵一致）；佐证 Win10 消费版用户升级 .NET 10 会遇到官方不支持问题。 |
| E28 | [社区报告] | Microsoft Spooks Windows Desktop Developers By Calling WPF a 'Community Run Project' - Slashdot | 2022-12-20 | WPF | https://developers.slashdot.org/story/22/12/20/1812259/microsoft-spooks-windows-desktop-developers-by-calling-wpf-a-community-run-project | 2022 年微软文档把 WPF 描述为「community-run project」引发社区恐慌；虽非官方路线图，但反映 WPF 长期投入预期偏弱。 |
| E29 | [社区报告] | CTCO 第三方控件表（同 E7） | 2026-12-16 | WPF/WinUI 3 | https://www.ctco.blog/posts/winui-vs-wpf-2026-practical-comparison/ | WPF：Telerik/DevExpress/Syncfusion 三家 Full suite mature；WinUI 3：Telerik 仅维护、DevExpress 已停售、Syncfusion 活跃——WPF 生态是压倒性优势。 |

## 3. 最可能失败的场景与不可接受缺陷

### 3.1 场景一（阻断级）：Windows 10 普通家庭版/专业版不在 .NET 10 官方支持矩阵
- 证据 E2：微软官方 Install .NET on Windows 页面写明「Windows 10 support is limited to Long-Term Servicing Channel (LTSC) and Enterprise editions only」，表格只列 Windows 10 21H2/1809/1607 的 LTSC/Enterprise。
- 影响：StackView 目标写「Windows 10/11 x64」但未定最低版本；中国漫画/小说用户大量仍是 Win10 22H2 家庭版/专业版。若上 WPF .NET 10，这些用户属于「官方不支持」环境（可能能跑，但无安全补丁承诺、崩溃不保）。
- 可选退路：① WPF .NET Framework 4.8.1（随 OS 支持，但遗留运行时、现代 C#/性能特性受限，E26）；② 留在 .NET 8（已于 2026-11-10 EOL，E1，不可接受）；③ 接受 Win10 消费版不受支持。
- 修复状态：无官方计划；这是平台政策而非 bug。严重性：阻断。

### 3.2 场景二（高）：Working set 与冷启动双双越过 flash/lite 红线
- 证据 E6：WPF .NET 10 小应用 Working set 106.7MB（Private 61.5MB）；E7：中等复杂 LOB 空闲 Working set 约 185MB；E8：部分 Intel 核显空应用 165.2MB。StackView 红线是空闲 WorkingSet ≤80MB，当前 Win32 实测 63.3MB（硬件）/47.1MB（软件）——换 WPF 会先丢掉红线。
- 证据 E7：WPF 冷启动约 1.8s、热启动约 0.9s（.NET 9 中等复杂应用）；StackView 的「flash、启动快」要求与 1.8s 冷启动有明显冲突。
- 可缓解但难根除：ReadyToRun/裁剪不可用（E15/E17）、单文件压缩反而把 Private 提到 115.9MB（E6）、WPF 自身 render thread/CLR 基线无法消掉。修复节奏：官方无承诺，社区只能应用层优化。

### 3.3 场景三（高）：Direct2D/D3D 互操作受 D3D9 + airspace 双重限制，长图切片需重造
- 证据 E20：D3DImage 只宿主 Direct3D9 内容，且官方说「does not render as fast as pure Direct3D」「use D3DImage sparingly」；E14/E13：WPF/Win32/DirectX 每 HWND 独立 airspace，跨技术叠加/透明被禁止，airspace issue #152 自 2018 open。
- 证据 E19：BitmapImage 对 11MB JPEG 可膨胀约 100 倍；StackView 的 12000–20000px 长图 + 64MiB 缓存预算若直接用 WPF Image/BitmapImage，极易 OOM 或超预算；必须绕到 WIC 分块 + D3DImage/HwndHost，等于把现有 Win32 图像管线在 WPF 里重做。
- 结论：WPF 不能把 StackView 已有的 Direct2D/DirectWrite 自绘优势带过来，反而要额外处理互操作复杂度与性能损耗。

### 3.4 其他不可接受/需正视的缺陷

| 缺陷 | 证据 | 严重性 | 修复状态/节奏 |
|---|---|---|---|
| WPF 不支持 trim/Native AOT，包体与启动优化天花板低 | E15/E16/E17 | 高 | 2020 起 open；官方路线图仅长期愿景，无版本承诺 |
| XAML 解析启动比 .NET Framework 慢 27% | E9 | 中高 | 2018 起 open，milestone 7.0.0 未兑现 |
| PerMonitorV2 下 ContextMenu/MenuItem 程序化打开缩放错误 | E18 | 中（150% DPI 直接命中） | 2020-12 起 open |
| VRR 显示器卡顿/不跟手 | E11 | 中 | 2019 起 open |
| Win11 Snap Layout 自定义标题栏缺失 | E12 | 中（原生感） | 2021 起 open，66 评论 |
| 绑定错误运行时静默（无 x:Bind 编译期检查） | E7 | 中（AI 调试成本） | 语言/框架设计，无修复计划 |

## 4. 与 StackView 项目事实的逐项匹配分析

> 先做一处事实校正：任务书称「仓库无 CI 配置」，但我只读查证发现 E:\MangaStack\.github\workflows\ci.yml 已存在（fmt/core-linux/windows/ci-gate 四个 job，Rust fmt+clippy+cargo test，2026-12-25 版 AGENTS.md 也已把它列为合并门禁）。该 CI 目前是 Rust-only，没有任何 dotnet/WPF job。

| StackView 要求/事实 | WPF 路线表现 | 判定 |
|---|---|---|
| 原生双端、无 WebView 正文、拒绝 Electron/Flutter | WPF 是微软原生 .NET UI，无 WebView；C#/XAML 编译为原生进程 | ✅ 符合红线（但仅 Windows） |
| flash/lite/低占用/启动快 | Working set 106.7–185MB、冷启动 1.8s（E6/E7）；当前 Win32 63.3/47.1MB、p95 5.4–6.5ms | ❌ 明显退步，80MB 红线难过 |
| 漫画 50%（长图切片、页漫/条漫、64MiB 缓存） | BitmapImage 整图解码陷阱（E19）；长图需 WIC 分块 + D3DImage（E20）；airspace 限制（E13/E14） | ⚠️ 可做但等于重写图像管线，风险高 |
| 小说 50%（642 页单章、char_offset 精确回句） | WPF FlowDocument/TextBlock 排版成熟；但官方建议高性能走 Glyphs/GlyphRun（E24），642 页性能无一手 WPF 实测 | ⚠️ 中等偏乐观，需 spike 验证 |
| 150% DPI / 多屏 | WPF 以 DIP 布局、天生分辨率无关（E3）；默认 system DPI-aware，PMv2 需 manifest；ContextMenu bug #3874（E18） | ✅/⚠️ 基础好，边角需实测 |
| 中文 IME（候选窗跟随光标、WM_IME_CHAR、退格/选区） | WPF TextBox/输入法栈成熟，优于当前 Win32 自绘 + 原生 EDIT 混合；自绘画布仍需 IME 互操作 | ✅ 相对优势 |
| Rust stackview-core 共享内核 | C# 经 P/Invoke 调 Rust cdylib（C ABI）可行；字符串/数组/回调需 marshalling 设计 [推断] | ✅ 可行，需桥接层 |
| MVVM / 自定义细节 | CommunityToolkit.Mvvm source generators + 官方模板 + XAML 设计器；样式/模板可深度自定义 | ✅ 生态最强项 |
| UIA/自动化/截图验证 | WPF 内建 AutomationPeer 树（E21），FlaUI（E22）；对照当前 Win32 外部 UIA 空树，这是 WPF 最实在的优势 | ✅ 可验证性显著优于现状 |
| CI 门禁 | 现有 ci.yml 仅 Rust；需新增 windows-latest 上的 dotnet restore/build/test + UI 冒烟 job | ⚠️ 需新建，不是现成 |
| AI 维护（生成/编译/调试） | C#/XAML 语料最大、dotnet build 错误信息清晰、设计器可用；但绑定错误运行时静默、XAML 样板多 | ✅/⚠️ 生成容易、验证要补 |

**针对性判断：** 若以「最快恢复功能、最少生态风险」为目标，WPF 是合理保底；但若以 StackView 的 80MB/启动快/长图切片/150% DPI 原生化目标衡量，WPF 会在四个硬点上失分。它不能复用现有 Win32 Direct2D 成果，只能重做；唯一明显能立刻改善的是 UIA 可验证性（当前 Win32 外部 UIA 空树）。

## 5. 对另一角色/官方宣称的待交叉验证点

1. **「WPF 只要 61.5MB」要统一口径**：E6 同一来源 Private=61.5MB、Working set=106.7MB；请另一角色用 StackView 的 WorkingSet 口径复核，勿拿 Private 当红线。
2. **「0.10MB 安装包」是 framework-dependent**：必须预装 .NET 10 Desktop Runtime（E6）；若要求绿色/自包含，安装包 42.69MB、落盘 139.55MB、399 文件。
3. **「WPF 支持 Win10」要问版本**：.NET 10 仅 Win10 LTSC/Enterprise（E2）；若产品要求 Win10 22H2 家庭版/专业版，WPF 现代 .NET 分支不成立，只剩 .NET Framework 4.8.1 遗留分支。
4. **「WPF 有硬件加速」不等于现代 GPU 管线**：官方最低 DirectX 7.0/PixelShader 2.0（E25），D3DImage 只吃 D3D9（E20）；请与 WinUI 3 的 SwapChainPanel/D3D11 互操作能力对比。
5. **「WPF 不支持 AOT/trim」是硬限制**：E15/E16/E17 三证；若启动速度/包体是决策关键，WinUI 3 的 Native AOT（CTCO 称 WinAppSDK 1.6 起支持）是实际优势。
6. **UIA 可能反转**：当前 Win32 外部 UIA 空树是现状最大痛点；WPF 内建 AutomationPeer/FlaUI 可能让 WPF 在「可验证性」上反超 WinUI 3（后者外部 UIA 尚未验证）。请另一角色用同一 FlaUI/Inspect 脚本对比 WPF 与 WinUI 3。
7. **WPF 的「成熟」是双刃剑**：Telerik/DevExpress/Syncfusion 全套成熟（E23/E29），但第三方控件授权 $749 起，且 WPF 自绘阅读器未必需要；不要为生态优势引入不必要的商业依赖。
8. **仓库 CI 事实**：任务书说无 CI，实际已有 Rust-only ci.yml；WPF 方案必须自带 dotnet job 与 UI 冒烟，否则「可验证性」优势无法落地。

## 6. 证据缺口与置信度

| 缺口 | 影响 | 置信度 |
|---|---|---|
| 无 StackView 本机 WPF spike：所有性能数字来自第三方不同机器/不同应用（Dawloom 小应用、CTCO LOB） | 无法确知 63.3MB 硬件渲染 vs WPF 的真实差距；需 1 个最小 WPF 阅读器壳实测 | 中 |
| 无 642 页单章、12000–20000px 长图、150% DPI、中文 IME 的 WPF 实测 | 小说/漫画 50/50 的关键场景未被一手验证 | 低-中 |
| 无 AI 生成 WPF 代码缺陷率的对照研究 | 「AI 稳定性 7.5」含推断成分，只能以语料量/工具链/绑定静默错误定性 | 低 |
| FlaUI 具体版本与 WPF .NET 10 的兼容性未实测；WinAppDriver 现状未查 | 自动化可验证性可能低于 8.0 | 中 |
| WPF 硬件渲染窗口的 PrintWindow/外部截图行为未验证；WinUI 3 spike 已出现 PrintWindow 全黑 | 截图验证方案需实测，不能假设 WPF 更好 | 低 |
| .NET Framework 4.8.1 精确支持声明页面为 JS 渲染，未取到原文 | 仅能以 Lifecycle 页 + OS 组件常识判断 | 中 |
| dotnet/wpf Issue 状态为 2026-12-25 抓取快照 | 后续可能变化；issue 编号/日期均来自当日页面或搜索结果 | 中-高 |
| WPF 在 Windows 10 LTSC/Enterprise 的实际运行表现未测 | 官方矩阵外的行为（能否跑、是否弹警告）未知 | 低 |

## 7. 结论与建议（Builder 视角）

1. **定位**：WPF 适合作为「功能与生态保底」——如果 StackView 需要最快恢复完整阅读器功能、最强第三方控件与 UIA 自动化，WPF 是成熟答案。
2. **不适合作为「性能保底」**：80MB WorkingSet、1.8s 冷启动、64MiB 长图缓存、150% DPI 细节这四项，WPF 都需要额外工程且部分无解（trim/AOT、airspace、D3D9）。
3. **若坚持 WPF，建议先做 3 天 spike（不写产品代码）**：最小 WPF 壳 + Rust P/Invoke + 1 张 20000px 长图 + 150% DPI + 中文 IME + UIA/FlaUI 脚本，测 WorkingSet/冷启动/滚动 p95；不过 80MB 或冷启动 >1s 即应放弃该路线。
4. **版本选择**：只能选 .NET 10 LTS（2028-11-14，E1）；.NET 8 已 EOL（2026-11-10）。若必须支持 Win10 消费版，则只能评估 .NET Framework 4.8.1 遗留分支（E26），并把「不引入现代 .NET 性能改进」写进风险。

---

*本报告所有外部链接均为 2026-12-25 当日可访问或检索到的原始来源；未编造 issue 编号、日期、票数或链接。Issue 状态以抓取时为准。*