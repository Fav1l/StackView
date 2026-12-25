# ADR-0005 · Windows 桌面技术栈审计与最终决策

- 状态：Accepted（2026-12-25）
- 决策人：维护 AI（用户明确授权「最终架构决策权」，要求证据驱动、允许推翻重开）
- 影响范围：Windows 壳层 apps/windows；共享内核 crates/stackview-core 与 Android 不变
- 证据根目录：E:/tools/scratch/stack-audit/（子代理报告与 CI 日志）、E:/tools/scratch/m22-gate-final2/（Gate 0 最终压测）、E:/tools/scratch/wpf-spike/、E:/tools/scratch/winui3-spike/、E:/tools/scratch/winui3-cpp/
- 相关既有决策：ADR-0001（原生双端 + Rust 内核）、ADR-0003（M 路线与目标架构）。**本 ADR 撤销 ADR-0001 §6「Win32 原生控件路线过不了 -> WinUI 3 Shell」的回退方向**，因为该回退目标在本机被实测否定（见 §3.2、§3.3）。

## 0. 一句话结论

**Windows 壳继续走 Win32 纯 Rust 自绘（不重开）**：它是唯一同时满足「单文件 19.4MB、空闲 47–63MB、文本帧 p95 5.4–6.5ms、漫画帧 p95 15.4–16.2ms、中文 IME 自测 21/21」的路线；三个未闭环硬缺陷（外部 UIA 空树、条漫切片空白、峰值内存 98.66MB 超 80MB 红线）都是**本路线内可修**，设为阻断门槛 Gate W0。**WinUI 3 在本机自包含形态零交互 6 秒内必崩（C# 与 C++/WinRT 同偏移同错码）**；WPF 可验证性最好但空闲 WorkingSet 162MB、无 trim/AOT、D2D 互操作受限，二者均不满足「flash、lite」硬指标。置信度 **0.72**。

## 1. 项目现状审计与关键证据

### 1.1 产品目标与硬约束（用户原话锚点）

- 栈View：Windows + Android 双端**原生**阅读器，小说 50% / 漫画 50%（AGENTS §1.2）。
- 气质目标：**flash、lite、低占用、启动快、好看、原生感、细节自研**；「不怕复杂、愿为性能用底层技术」（AGENTS §1.3）。
- 红线：原生双端、**无 WebView 正文**、拒绝 Electron/Flutter/网页套壳/跨平台模拟 UI（AGENTS §3.1）。
- 硬指标：阅读器位图缓存 ≤64 MiB、长条图必须切片（AGENTS §2.6）；Windows 低占用目标 80MB，**Gate 0 未清前不得宣称达标**（AGENTS §3.7）。
- 目标系统：Windows 10/11 x64；本机 Windows 11 build 26300、屏幕 2560x1368、系统 DPI 144（150% 缩放）。Win10 已于 2025-10-14 结束支持（部署注记，不改变双端目标）。

### 1.2 现有 Windows 壳事实

- 技术：Rust + windows 0.101 crate；Win32 窗口/消息循环 + Direct2D/DirectWrite/WIC/GDI 自绘；原生 EDIT 搜索框与 BS_OWNERDRAW 按钮；worker 线程（DB 1 + 解码 3）回投 WM_APP_CORE。
- 规模：12 个源文件、约 10,400 行（含 selftest 约 1,970 行），main.rs 约 3,970 行（2026-12-25 实测；早期简报中的 6,700 行 / 2,222 行已过期）。
- 模块：library / reader_text / reader_comic / worker / ui_draw / controls / wic / fonts / bitmaps / selftest。
- 无第三方 UI 控件、无 .NET、无 WebView、无 Electron。

### 1.3 本机实测证据（Release，2026-12-25）

| 项目 | 结果 | 来源 |
|---|---|---|
| 空闲 WorkingSet | 硬件 63.3MB / 软件 47.1MB | m22-gate-final2/bench-hw、bench-sw/bench-results.json |
| **峰值 WorkingSet / Private** | **98.66MB / 215.12MB（硬）；174.04MB / 142.91MB（软）** | 同上；budget_80mb_ws_met_at_peak=false |
| 小说 642 页翻 145 页渲染 | p95 5.42ms（硬）/ 6.55ms（软），100% ≤16.7ms | 同上 |
| 150 页 CBZ 翻页帧间隔 | p95 16.20ms（硬）/ 15.41ms（软），100% ≤16.7ms | 同上 |
| 5 张 12000–20000px 长图 | 5/5 滚动，0 解码失败，最大位图 960x2048 | 同上 |
| 位图缓存峰值 | 63.78 MiB（预算 64 MiB，占用 99.7%） | 同上 |
| 进程内自测 | 21/21（文楷 DirectWrite 集合、GDI、IME 组合/候选窗/跟随光标/中日文/退格/选区、Tab 遍历、空格激活、Ctrl+K、不抢前台） | m22-win-selftest15 等 |
| 强杀恢复 | 3/3（char_offset=1011；page_index=5；page_ratio=0.78982 + mode=strip） | m22-uia-restore-run5 |
| Release 二进制 | 19.4MB | target/release/StackView.exe |
| 原始 COM UIA（W0-1 基线） | 标准 Win32 EDIT+BUTTON：6 后代、ValuePattern 往返成功、InvokePattern 可用 → **环境正常** | `tools/uia_probe.cpp` + `evidence/windows-uia-raw-standard.txt` |
| 原始 COM UIA（本应用） | 15 后代：原生 EDIT / 10 个 Button 全部可用；**自绘书架与阅读页面不在树里** | `evidence/windows-uia-raw-stackview.txt` |
| 全仓 provider 实现 | 仍为 0 行 WM_GETOBJECT / IRawElementProvider（W0-1 待做） | grep |
| 条漫切片 | **已修复（W0-2）**：根因为可见窗口把 `sy` 与 `scroll_y` 混算致全部窗口画在视口外；修复后 trace hits=3 / misses=0 / vis_top=1404，像素断言标尺红刻度 1.22%、纸面色 98.58%、占位色 0.00% | `tools/verify_win_strip_pixels.py` + `E:/tools/scratch/w0-2-strip/strip-summary.json` |
| 对照实验 | 纯标准 Win32 窗口（EDIT+BUTTON，带 GetMessage 消息泵）也被 UIA 识别为 ControlType.Pane，无 Value/Invoke | 2026-12-25 本机 PowerShell UIA |
| D2D 设备丢失处理 | 全仓 0 处 D2DERR / recreate target | grep |

### 1.4 CI 基座（先于选型结论，用户硬约束）

- 已落盘 .github/workflows/ci.yml：fmt（ubuntu）、core-linux（ubuntu，--exclude stackview-windows 的 workspace 测试 + jni check）、windows（windows-latest：全量 check + clippy -D warnings + core/windows 测试）、ci-gate 汇总。
- 本地等价验证已通过：cargo fmt --all -- --check 通过；cargo clippy --workspace --all-targets --offline -- -D warnings 0 告警；stackview-core 47 passed；stackview-windows 5 passed。
- 为通过门禁做的真实修复：全仓 cargo fmt；clippy 自动修复 + 逐项人工修复（dead_code / unused_must_use / manual_clamp / 私有过私有类型等）；删除 reader_text.rs 死表达式 + ch * 0。
- docs/ci-gate.md 记录门禁、分支保护设置与本机等价验证；AGENTS §5 已写入 CI 红线。
- GitHub Actions 实际运行需仓库有远端后首次确认（当前无 remote）。

## 2. 子代理调研摘要（建设者 / 反方分开）与交叉验证

每条路线按用户要求拆成建设者与反方两个独立子代理，互不可见、不得自评。报告全文在 E:/tools/scratch/stack-audit/。

### 2.1 A. Win32 纯 Rust 自绘

**建设者（win32-rust-builder.md，18 条一手证据，加权 6.48/10）**

- 产品匹配度最高：原生、无 WebView、全自绘、单 exe；Direct2D 是硬件加速即时模式 API，性能上限由我们控制。
- 现有实测是最大资产：帧时间优秀、空闲内存低、单文件 19.4MB。
- 如实列出的硬伤：① UIA 空树（Learn 明确自绘控件必须自写 provider）；② 条漫空白 + 峰值内存；③ 全自绘无第三方控件生态。
- 结论：有条件继续，先清 Gate 0。

**反方（win32-rust-critic.md，17 条一手证据，加权 5.8/10；r2 复核 6.5/10）**

- 核心判断：UIA 空树很可能不是本机 MSAA->UIA 桥问题，而是**自绘控件未实现 provider 时 UIA 只能拿到 HWND 级信息**（https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-providersoverview ，2025-07-14）；同时本机对照实验证明标准 Win32 窗口也拿不到子树，说明环境侧另有缺陷，两者需分别处理。
- 必须逐元素实现 IRawElementProviderFragment 五向链接与 WM_GETOBJECT(UiaRootObjectId) -> UiaReturnRawElementProvider。
- D2D 需检查 HRESULT 与设备丢失（D2DERR_RECREATE_TARGET 0x8899000C，https://learn.microsoft.com/en-us/windows/win32/direct2d/direct2d-error-codes ）。
- windows-rs 健康度：0.101.0 于 2026-11-30 发布（https://github.com/microsoft/windows-rs/releases/tag/101 ），破坏性变更含需 Rust 1.85、Weak 不再 Send/Sync、VARIANT 不再自动清空、COM 实现需 static+Send+Sync；2026-02 至 09 约 198 天无 release；UIA 事件 VARIANT 双释放回归 https://github.com/microsoft/windows-rs/issues/5572 （2026-12-11，可致 0xC0000374）。
- 环境侧 UIA 也有独立问题：https://github.com/FlaUI/FlaUI/issues/748 （Win11 26300 上 UIA3 返回零子节点，open）、https://github.com/microsoft/Hybrid-Computer-Use/issues/9 （26300 无 AX 后代，open）、https://github.com/visioncortex/ui-automata/issues/3 （26200 未正确 COM init 导致静默空结果，open）。
- 现实补口：accesskit_windows 0.35.3（2026-12-06）用 Win32 subclassing 接 WM_GETOBJECT；egui #2473 显示接入后仍需修 Win11+Narrator bug。
- r2 复核修正：windows crate 未启用 Win32_UI_Accessibility feature；无 .cargo/config.toml、无 crt-static；无截图基线；自测不进 CI；缓存峰值 63.78/64MiB = 99.7% 预算；「≤80MB 达标」只在空载单场景成立。
- 结论：不反对保留 Win32，反对在清三个 Gate 前定为终局。

**交叉验证**：两份报告在「产品匹配最高、帧时间强、UIA/provider 必修、内存峰值未达标」上一致；分歧仅在 UIA 空树归因（环境 vs 实现）。本 ADR 采纳「两者都成立、分账处理」（见 §5.4 W0-1）。

### 2.2 B/C. WinUI 3（C++/WinRT 与 C#）

**C# 建设者（winui3-cs-builder.md，12 条证据，加权 5.9/10）**

- 官方定位：WinUI 3 是「recommended native UI framework for building new Windows desktop applications」（https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/winui3/ ，2026-12-14）。
- 1.6 起支持 PublishAot（https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/release-notes/windows-app-sdk-1-6 ，2024-09-04）；社区 AOT 启动 0.09–0.18s；libwinui 基准 minimal 首帧 174ms、private 69MB。
- UIA 有结构优势（FrameworkElementAutomationPeer 内建）、winapp CLI 支持 UIA pattern；150% DPI 与中文 IME 由框架兜底。
- 硬伤：框架基线 50–70MB + 我们 64MiB 位图缓存 -> ≤80MB 无余量；不能单文件 EXE；2.x 元包夹带 AI/ML DLL；半年一 major + .NET 8 已 EOS。

**C# 反方（winui3-cs-critic.md，加权 3.4/10）**

- **本机实测 2 次中 2 次崩溃**：非打包 + 自包含 + net8.0 + WASDK 1.8.260921001，窗口仅 TextBlock+TextBox+3 Button，1 秒 WS 177.3MB -> 3–5 秒 312.5MB -> 第 6 秒退出 0xC000027B；事件日志 Microsoft.UI.Xaml.dll 3.1.8.0、偏移 0x3a7515、WER P7=0x80004005——与 C++/WinRT spike 同偏移同 P7。
- .NET 8/9 于 2026-11-10 EOS（https://devblogs.microsoft.com/dotnet/dotnet-8-9-end-of-support/ ，2026-06-29）。
- 非打包无包标识；官方明写自包含输出显著变大、PublishSingleFile 不能用于 WinUI 3（https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/unpackage-winui-app ，2026-11-20）。
- https://github.com/microsoft/microsoft-ui-xaml/issues/12554 （open，2026-11-04，WASDK 2.6.4）：非打包自包含在 Win11 build 26300.9818、zh-CN 下 **CJK IME 候选窗完全不显示**；同二进制注册为 MSIX 即正常——与本机形态逐字对应。
- https://github.com/microsoft/microsoft-ui-xaml/issues/11139 （open，2026-06-02，2.0.1 确认未修）：跨进程 UIA 客户端读 BoundingRectangle/ElementFromPoint -> RPC_E_WRONG_THREAD -> RaiseFailFastException 终止进程，「应用层无法防御」；修复 PR #13243 仍 open。
- https://github.com/microsoft/WindowsAppSDK/issues/8736 非打包内存 2023-08-09 开放至今；https://github.com/microsoft/WindowsAppSDK/issues/6963 MSIX 首装 4.15s；https://github.com/microsoft/microsoft-ui-xaml/issues/13344 Absolute LinearGradientBrush 一次 resize 涨 >500MB（修复 PR #13468 已合但未随版本发布）。
- PublishAot 需自行 root 所有类型、未适配 AOT 的依赖运行时出问题；1.6 Known issue：Native AOT 应用翻页后可能因 .NET GC 线程竞态挂起（.NET #104582）。
- 结论：路线 C 在当前分发形态下不可交付。

**C++/WinRT（winui3-cpp）**：两个子代理均因模型侧错误中断，无报告；以本机一手 spike 替代：cppwinrt 生成 403 头；C++20 C3779、缺 Controls.Primitives.h、缺 Automation namespace 等连续受阻后 exit 0；必须嵌入 946 条 activatableClass 合并 manifest 才能启动；启动到 OnLaunched->Activate->hwnd->恢复前台成功，但数秒内同偏移崩溃 0xC000027B（未嵌 manifest 时 P7=0x80040154 REGDB_E_CLASSNOTREG）；PrintWindow 全黑；外部 UIA 0 后代。

**交叉验证**：建设者与反方在「官方推荐、AOT 可行、UIA/IME/DPI 有结构优势」上一致；但反方用本机可复现崩溃 + 同 build CJK IME open issue + 跨进程 UIA 杀进程，把「能用」判为「不可交付」。以实测为准。

### 2.3 D. WPF + C# + MVVM

**建设者（wpf-cs-builder.md，17 条证据，加权 6.5/10）**

- 功能保底最成熟：UIA AutomationPeer 树 + FlaUI（MIT，3.2k stars）可自动化；文本性能三层 Glyphs > FormattedText > TextBlock。
- 硬伤：.NET 8/9 已 EOL，唯一 LTS 是 .NET 10（至 2028-11-14）；而 .NET 10 对 Windows 10 仅支持 LTSC/Enterprise（https://learn.microsoft.com/en-us/dotnet/core/install/windows ）。
- 社区实测：同一小应用 WS 106.7MB（Private 61.5MB）、self-contained 落盘 139.55MB/399 文件、单文件压缩版 WS 198.1MB；中等复杂 LOB 空闲 WS ~185MB、冷启动 ~1.8s、10k 行滚动 45–55fps。
- https://github.com/dotnet/wpf/issues/7704 （2023-04-11 -> 2026-06-19 仍 open）：部分 Intel 核显上空 WPF 启动即 165.2MB。
- WPF 不支持 Native AOT/trim（https://github.com/dotnet/wpf/issues/3811 open；https://github.com/dotnet/wpf/issues/11205 closed 未实现；NETSDK1168）。
- airspace：https://github.com/dotnet/wpf/issues/152 （2018 创建仍 open）；https://learn.microsoft.com/en-us/dotnet/desktop/wpf/advanced/technology-regions-overview 明确每 HWND 独占 airspace；D3DImage 只宿主 Direct3D9 且官方建议 sparingly。
- https://github.com/dotnet/wpf/issues/3874 （open）PerMonitorV2 下程序化打开菜单缩放错误，直接命中 150% DPI；https://github.com/dotnet/wpf/discussions/9434 BitmapImage 默认整图解码内存涨约 100 倍，与 64MiB 切片预算冲突。
- 结论：最成熟的「功能保底」，不是「性能保底」。

**反方**：子代理因模型侧错误中断，无报告；以本机一手 spike 补：WPF 8 行程序在 150% DPI 下外部 UIA **完全可用**（根 ControlType.Window、1 个 Edit 带 ValuePattern、3 个 Button 带 InvokePattern、点击日志成功、进程稳定），但空闲 **WS 162.24MB / Private 120.03MB**，是 80MB 红线两倍。证据缺口如实记录（见 §9）。

### 2.4 E. Windows Reactor（用户指定三条缺陷逐条核实）

- 定义：windows-reactor 0.101.0（https://crates.io/crates/windows-reactor ，2026-11-30，19,727 下载，MIT OR Apache-2.0），readme 自述 **Reactor is a preview; public APIs may change**，默认使用已安装 Windows App Runtime 2.6.4。
- https://github.com/microsoft/windows-rs/issues/5440 （open，2026-11-19）：ContentDialog + TitleBar 关闭窗口必 ACCESS_VIOLATION；维护者 kennykerr 2026-11-24 原话「Reactor isn't handling that reliably yet; I haven't established that this is a WinUI bug」，修复 PR #5451 因不完整被关闭。
- https://github.com/microsoft/windows-rs/issues/5287 （closed as not planned，2026-11-02 -> 11-04）：带 TitleBar 的窗口每次关闭泄漏约 22 GDI 对象、27 句柄、0.9MB private；根因转入 microsoft-ui-xaml#12210；维护者原话「We don't have a confirmed safe Reactor-side workaround to apply」。
- https://github.com/microsoft/windows-rs/issues/5085 （closed completed，2026-10-13 -> 10-24）：ItemsRepeater 虚拟化静默失效，1000 行 ~730ms 停顿 / ~60MB 额外内存；https://github.com/microsoft/windows-rs/pull/5201 已合并（200 行启动 1010 -> 51 次行创建；峰值 178 -> 114MB，max tick ~730 -> ~106ms），但 PR 明说 Pivot/FlipView SelectedIndex 等仍会 over-realize，存在回归史。
- **对现状判定**：当前 Win32 壳 0 处使用 TitleBar / ContentDialog / ItemsRepeater（grep 0 命中），三条缺陷不命中现状；但若采用 Reactor，其底层仍是 WinUI 3 + WASDK 2.6.4，**继承本机 312MB 与 0xC000027B 崩溃**，且三条缺陷全部落在壳层必用控件上。故不选。

### 2.5 F. Iced / Slint / GPUI（Rust 内部 UI 替代）

- 元数据（crates.io / GitHub API，2026-12-25）：iced 0.14.0（2025-12-07，MIT，4.05M 下载）；gpui 0.3.0（2026-12-09，Apache-2.0，1.10M 下载）；slint 元数据抓取失败（证据缺口）。
- windows-rs 仓库 13,118 stars、35 open issues、2026-12-25 仍有推送；GPUI 被微软 Xbox PC 应用采用（媒体转述，非一手），但 GPUI 无 semver 公共 API 承诺；Slint 为 DSL + GPL/商业双授权。
- 三者都没有本项目需要的「CJK IME 候选窗跟随 + 150% DPI 混合屏 + 长图切片 + UIA 无障碍」生产级证据；改成它们等于重写壳层并丢掉已实测的 21 项 IME 自测与 D2D 切片能力。**保留观察，不入选**（未做本机 spike，置信度低）。

### 2.6 交叉验证结论（冲突点处理）

1. 「UIA 空树是环境问题」vs「自绘无 provider 必然空树」：**后者对、前者错**。原始 COM 探针（W0-1）证明本机环境正常、标准 EDIT/BUTTON 与我们的原生控件全部可用；早期空树来自 .NET `UIAutomationClient` 包装层。真正缺口只有「自绘内容没有 provider」。
2. 「WinUI 3 稳定运行」（早期 C# spike 只调 ShowWindow 未 Activate）vs「6 秒必崩」（零交互实测）：以后者为准；前者是视觉树未挂载的假稳定。
3. 「Win32 空闲 63.3MB 达标」vs「峰值 98.66MB 未达标」：两者都真；红线按峰值判定 -> W0-3。
4. 「WPF UIA 好」vs「WPF 162MB」：可验证性与低占用冲突，产品红线优先。

## 3. 候选路线「已知缺陷与失败场景」清单

### 3.1 A. Win32 纯 Rust 自绘（当前）

| 缺陷 | 证据 | 严重性 | 状态 |
|---|---|---|---|
| 外部 UIA 空树：自绘控件无 provider | 全仓 0 行 WM_GETOBJECT/IRawElementProvider；Learn 要求自绘控件实现 provider；本机对照标准 Win32 也无子树 | 阻断（无障碍/自动化） | 未修复；可修（W0-1） |
| 条漫切片空白 | trace hits=2 misses=0 pending=0 仍画占位色 | 阻断（漫画 50%） | 根因未定；可修（W0-2） |
| 峰值内存超线 | 98.66MB WS / 215.12MB private（红线 80MB） | 高 | 未修复（W0-3） |
| 位图缓存 99.7% 预算 | 63.78/64MiB | 中 | 调参可解 |
| 无 D2D 设备丢失重建 | 0 处 D2DERR 处理 | 中（长期运行/驱动更新） | 未修复 |
| windows-rs UIA 事件回归 | #5572（2026-12-11，0.101.0，VARIANT 双释放可致 0xC0000374） | 中（仅启用 UIA 事件时） | 上游 open；规避=不启用事件 handler |
| WIC 仅内置解码器 | HEIF/WebP 需 Store 扩展 | 低（CBZ 常用 JPEG/PNG） | 已知，可接受 |

最可能失败场景：① 写 provider 后本机外部 UIA 仍空（环境缺陷），验收链断裂；② 条漫空白是 D2D 绘制坐标/裁剪语义 bug，修不动导致漫画路径不可用；③ 内存优化到 80MB 需牺牲缓存命中，帧时间回退。

### 3.2 B. WinUI 3 + C++/WinRT

| 缺陷 | 证据 | 严重性 | 状态 |
|---|---|---|---|
| 自包含非打包启动崩溃 | 本机 C++/C# spike 同偏移 0x3a7515、0xC000027B、P7=0x80004005；C# 零交互 6 秒 | 阻断 | 根因未定，无 workaround |
| 内存结构性超线 | 空白壳 312.5MB WS | 阻断（lite） | 无修复承诺 |
| 部署形态受限 | 非打包无包标识（无自动更新/文件关联）；自包含输出 323 文件/137.6MB；PublishSingleFile 需首启解包到 temp。**注：单文件已不是本项目硬指标（2026-12-25 用户定案）**，按「体积与升级链」计 | 中 | 设计如此 |
| C++/WinRT 工程摩擦 | 403 头生成、C3779、缺头文件、946 条 manifest 手工嵌入 | 中（AI 稳定性） | 可复现踩坑链 |
| 工具链版本 | WASDK 1.8 已非 Current（2.7.2 stable，2026-12-08）；2.x 夹带 AI/ML DLL | 中 | 需重基线 |

### 3.3 C. WinUI 3 + C#（.NET 8 / AOT）

| 缺陷 | 证据 | 严重性 | 状态 |
|---|---|---|---|
| 自包含启动崩溃 | 同上（本机 2/2 复现） | 阻断 | 未修复 |
| CJK IME 候选窗不显示 | microsoft-ui-xaml #12554（open，同 build 26300 zh-CN，非打包自包含） | 阻断（中文输入刚需） | 仅 MSIX 可绕 |
| 跨进程 UIA 杀进程 | microsoft-ui-xaml #11139（open，PR #13243 open） | 阻断（自动化/读屏） | 未修复，应用层不可防 |
| .NET 8/9 EOL | 2026-11-10 官方公告 | 高 | 需 .NET 10；本机无 .NET 10 SDK |
| 非打包内存 | WindowsAppSDK #8736（2023 开放至今） | 高 | 未修复 |
| 非打包无包标识 + 自包含体积大 | 官方明写不能单文件；但单文件已非本项目硬指标，真正代价是无自动更新/文件关联与 137MB 级自包含 | 中 | 设计如此 |
| AOT 限制 | 需 root 类型；未适配依赖运行时失败；GC 线程竞态挂起已知 | 中 | 逐版本补齐 |

### 3.4 D. WPF + C# + MVVM

| 缺陷 | 证据 | 严重性 | 状态 |
|---|---|---|---|
| 空闲内存 162MB（本机） | wpf-spike 实测 WS 162.24/Private 120.03；社区 106.7–185MB；#7704 空应用 165.2MB | 阻断（lite） | 无解（框架基线） |
| 无 trim/Native AOT | dotnet/wpf #3811 open、#11205 closed 未实现、NETSDK1168 | 高 | 不会修 |
| .NET 8/9 EOL + Win10 消费版不受 .NET 10 支持 | 官方公告与 install/windows | 高 | 需改目标或留 4.8.1 |
| D2D 无法直连 | D3DImage 只吃 D3D9；airspace 禁跨技术 alpha | 高（切片/自绘阅读区需重造） | 设计限制 |
| 150% DPI 菜单缩放 bug | dotnet/wpf #3874 open | 中 | 未修 |
| BitmapImage 整图解码 | dotnet/wpf discussions #9434 | 中 | 需自写分块 |

### 3.5 E. Windows Reactor

继承 3.3 全部 WinUI 3 阻断项，另加：ContentDialog+TitleBar 关闭必崩（#5440 open，维护者承认不可靠）、TitleBar 窗口 GDI/句柄泄漏且无 Reactor 侧 workaround（#5287 closed not planned）、ItemsRepeater 虚拟化回归史（#5085/#5201）。当前壳未使用这些控件，故不命中现状；采用即全部命中。

### 3.6 F. Iced / Slint / GPUI

| 缺陷 | 证据 | 严重性 | 状态 |
|---|---|---|---|
| 无本项目级 CJK IME/DPI/UIA 生产证据 | 仅元数据与个别 issue；未做本机 spike | 高 | 证据缺口 |
| GPUI API 未稳定 | 0.3.0，无 semver 承诺 | 高 | 上游策略 |
| Slint 授权/DSL 成本 | GPL/商业双授权 | 中 | 需选型谈判 |
| 重写即丢失已实测资产 | 21 项 IME 自测、D2D 切片、恢复验证 | 高 | 事实 |

## 4. 评分（权重与理由）

权重：产品目标匹配 20、实际性能与资源 15、AI 生成/调试/验证稳定性 20、生态与文档 8、部署依赖 7、可验证性 15、长期维护风险 10、已知缺陷严重性与修复状态 5。

| 路线 | 产品 | 性能 | AI | 生态 | 部署 | 可验证 | 维护 | 缺陷 | 加权 | 备注 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| **A Win32 Rust（现行）** | 9.0 | 7.0 | 5.0 | 5.5 | 8.5 | 3.5 | 5.5 | 4.0 | **6.2** | 三项 Gate 可修；修后性能/维护分预计 +1 |
| B WinUI3 C++/WinRT | 7.0 | 3.0 | 3.5 | 6.5 | 3.0 | 2.5 | 3.0 | 1.5 | 4.0 | 子代理报告缺失，低置信 |
| C WinUI3 C# | 7.0 | 2.0 | 3.5 | 5.0 | 3.0 | 2.5 | 3.0 | 2.5 | 3.8 | 本机 2/2 崩溃 |
| D WPF C# | 6.5 | 3.0 | 7.5 | 9.0 | 5.0 | 8.0 | 4.5 | 3.0 | 6.1 | UIA 最好，但 162MB + 无 AOT |
| E Windows Reactor | 7.0 | 2.0 | 3.0 | 3.5 | 3.0 | 2.5 | 2.5 | 1.5 | 3.5 | 继承 WinUI3 + 三缺陷 |
| F Iced/Slint/GPUI | 6.0 | 6.0 | 4.0 | 4.5 | 7.0 | 2.0 | 3.0 | 3.0 | 4.3 | 未 spike，暂定，低置信 |

评分说明：加权分不等于可交付性。**WPF 6.1 高于 WinUI3 但仍在 lite 红线外；A 6.2 且三项缺陷均为路线内可修**，故决策取 A。A 的 AI 稳定性与可验证性得分确实低于 WPF，这是真实短板，用 Gate W0 与 CI 补。

## 5. 最终决策

### 5.1 技术栈

- **Windows UI：Win32 纯 Rust 自绘壳**（windows 0.101；Win32 消息循环 + Direct2D/DirectWrite/WIC/GDI；原生 EDIT 搜索框与自绘按钮；worker 线程回投）。
- **语言：Rust**（壳与内核）。C++ 仅在出现可测量的单点热点时以极小静态库引入（当前无需求，不预置）。
- **共享内核 crates/stackview-core 不变**（SQLite 三区、导入、char_offset、切片）。
- **不引入**：.NET/WPF/WinUI 3/Windows Reactor/Electron/WebView2/Flutter/跨平台模拟 UI。

### 5.2 部署

- **分发形态：安装版（主）+ 便携版（副）**，不强求单 exe（2026-12-25 用户定案：「我可以接受安装与便携版，不强求单exe，我本人经常使用安装版」）。
  - 安装版：提供安装器（开始菜单/桌面快捷方式、卸载项、可选文件关联），默认数据目录在用户目录（三区分离）。
  - 便携版：解压即用，数据默认随程序目录；与安装版共用同一份内核与同一套三区规则。
  - 两者都必须能独立完成「导入 → 阅读 → 杀进程原位恢复」，不得出现「安装版能读、便携版读不到」的分叉。
- 目标静态 CRT（+crt-static）以消除 VC++ Redist 依赖；单文件/单 exe 只是加分项，不作为 Gate 条件。
- 技术兼容 Windows 10 1809+，主测 Windows 11；Win10 已于 2025-10-14 EOL，文档如实标注。
- 数据目录三区分离不变；不做管理员权限、不写系统目录；安装/卸载不得删除书库、进度与导入资产。

### 5.3 是否重开

**不重开。** 现有 Win32 壳是唯一满足已实测硬指标的路线；重开到 WinUI 3/WPF 会同时失去内存与帧时间优势，且 WinUI 3 在本机不可运行。ADR-0001 §6 的「Win32 过不了 -> WinUI 3 Shell」回退方向**撤销**。

### 5.4 Gate W0（M2.2 阻断门槛）

1. **W0-1 无障碍（环境已排除，只剩 provider）**：
   - **已完成（2026-12-25）**：`tools/uia_probe.cpp` 用**原始 COM `IUIAutomation`**（绕开 .NET 包装层）做基线。标准 Win32 `EDIT`+`BUTTON` 窗口 → 6 个后代、`Edit` 的 `ValuePattern.SetValue` 往返成功、`Button` 有 `InvokePattern`；我们自己的窗口 → 15 个后代，原生 `EDIT` 与 10 个 `Button` 同样可用。**结论：本机 UIA 环境正常，早期「空树 = 环境缺陷」判断被推翻，空树来自 .NET `UIAutomationClient`。**
   - **待做**：为自绘内容实现 `WM_GETOBJECT(UiaRootObjectId)` → `UiaReturnRawElementProvider` + `IRawElementProviderSimple/Fragment`，至少覆盖书架卡片、阅读页面、自绘页签三类；验收 = `uia_probe.exe <hwnd>` 能在自绘区域读到带 Name / ControlType / 正确 BoundingRectangle 的节点，且原生控件行为不回归。脚本落 `tools/` 可重复执行。
2. **W0-2 条漫切片（2026-12-25 已过）**：根因是可见窗口计算用屏幕坐标 `sy` 反推页内偏移（`scroll_y - sy`），把滚动量计入两次，选中的窗口全部落在视口之外；改为 `vis_top = scroll_y - top`，并增加「屏幕外窗口不绘制、不计 hit」守卫。
   验收 = `tools/verify_win_strip_pixels.py` **同时**断言 trace（`strip_draw_dbg` hits>0 / misses==0 / vis_top≥0）与像素（标尺红刻度占比、纸面色占比、占位色不占优），失败即阻；已覆盖 12000px / 9000px / 1200px 三档（长图窗口切片 + 非切片页混排）。
3. **W0-3 内存（2026-12-25 用户裁定：先深挖优化，达标才算过；两轮已做完）**：
   - **第一轮（缓存预算曲线）**：`--cache-mb` 参数化（默认 24MiB，clamp 16–256）。预算 48/32/24/16 MiB → bench 总峰值 WS **97.8 / 96.5 / 96.0 / 101.8 MB**：位图缓存不是峰值主因（16MiB 反而因重解码升高）。证据：`E:/tools/scratch/stack-audit/w0-3-cache-budget-curve.json`。
   - **第二轮（字体默认 + 解码预算）**：① 用户改口「默认 = 系统字体、文楷可选」已落地双端（Windows 文楷 pack 改为**懒加载**——启动只落盘，用户选到文楷才建 DWrite collection + GDI 注册；Android 默认 `fontFamily=2` 系统黑体）；② 条漫窗口切片解码加**预取预算**（可见窗口始终解码，预取窗口在飞数 ≤2，每个在飞解码约 7MB 像素缓冲）。实测：系统字体默认峰值 102.9MB（≠ 降低，DWrite 对系统字体与内嵌字体的 WS 记账不同）、预取预算 0（纯可见窗口）94.8MB / 预算 2 → 97.8MB（+3MB 换滚动预渲染，保留）。
   - **结构性结论（本轮深挖后）**：空闲 63MB 里**空探针（仅 DWrite+D2D 初始化）23.3MB、NVIDIA 用户态驱动（nvgpucomp64 110MB / nvwgf2umx 89MB 映射， touched 页入 WS）与 D2D/DWrite 基础设施占大头**；软件渲染（`--software-rt`）空闲降到 56.6MB 但峰值反升到 **150.9MB**（整幅表面进系统内存），不可取。可见窗口切片解码本身（2–3 窗 × ~7MB）是条漫阶段峰值的硬下限。**即：在 ADR-0005 锁定的 Win32+D2D 硬件渲染栈内，本机（NVIDIA、150% DPI、bench 全量压力）峰值地板 ≈95MB，80MB 红线结构性不可达**；两轮优化已按用户裁定完成，红线修订请用户拍板（维持唯一待裁定点）。
   - 期间顺手修复：`verify_win_restore.py` 前台采样窗口收窄到重启动前后（原 30s+ 全用例窗口被桌面焦点漂移误报，条漫用例连续误挂）。

任一项在 M2.2 内未过，则不进入下一子项；若判定结构性不可达，按 5.5 回退顺序重评。

### 5.5 回退顺序（仅当 W0 判定失败）

1. **R1 WPF**：UIA/生态最稳，但需用户同意把内存红线改到 ~180MB 并接受无 AOT/无 D2D 直连。
2. **R2 WinUI 3 + MSIX**：仅当系统 build 更新后零交互 10 分钟不崩且 WS 能进 200MB 级；需重做 spike 与 IME 验证。
3. **R3 Iced/Slint**：仅在 R1/R2 均失败且用户同意重开时评估。
4. 永不选：Reactor（继承 WinUI 3）、WebView2/Electron/Flutter（红线）。

### 5.6 置信度

**0.72**。高置信：WinUI 3 本机不可运行、WPF 内存超线、Win32 帧时间/空闲内存/单文件体积优势。中置信：条漫空白与内存峰值可在 M2.2 内修复。低置信：本机 UIA 环境缺陷真实范围（build 26300）。

## 6. 淘汰路线为什么不合适（具体缺陷）

- **WinUI 3（C++/WinRT 与 C#）**：本机自包含非打包零交互 6 秒内 0xC000027B（C#/C++ 同偏移 0x3a7515、P7=0x80004005），空白窗口 WS 312.5MB，#12554 同 build CJK IME 候选窗不显示，#11139 跨进程 UIA 直接杀进程。不是「不够好」，是「本机不可交付 + 内存差 4 倍」。
- **WPF**：UIA 确实最好（本机 ValuePattern/InvokePattern 全通过），但空闲 WS 162.24MB（社区 106.7–185MB、#7704 空应用 165.2MB），无 trim/AOT（#3811/#11205），D3DImage 只吃 D3D9 + airspace 禁叠加，PerMonitorV2 菜单缩放 bug（#3874）命中 150% DPI，BitmapImage 整图解码与 64MiB 切片预算冲突。它保「功能」不保「lite」。
- **Windows Reactor**：preview API 无稳定性承诺；#5440 维护者承认关闭协调不可靠、#5287 无 Reactor 侧 workaround、#5085 有虚拟化回归史；底层仍 WinUI 3 + WASDK 2.6.4，继承崩溃与内存。
- **Iced/Slint/GPUI**：无本项目级 CJK IME/DPI/UIA 证据；GPUI API 未 semver；Slint 双授权；重写即丢失已实测 IME 自测与 D2D 切片资产。
- **Win32 + C# 混合 / WebView2 壳**：前者引入 .NET 运行时与两套生命周期（D2D 互操作仍要过 airspace）；后者违反无 WebView 红线。

## 7. 实施计划（M2.2 收口顺序）

1. **W0-1**：写 raw IUIAutomation 基线脚本（标准 Win32 EDIT 对照）-> 实现 provider 骨架（窗口根 + 搜索框 + 书架卡片）-> 扩到阅读页面与按钮 -> 验收脚本入 tools/。
2. **W0-2**：对条漫切片分层定位（解码位图内容 -> D2D bitmap 创建 -> DrawBitmap src/dst 坐标 -> 裁剪/变换），每层加像素断言；修复后把「截图非空白」写成回归脚本。
3. **W0-3**：缓存预算参数化 `--cache-mb`（默认 24MiB）；复跑 --bench 扫预算曲线（48/32/24/16），确认缓存非峰值主因；峰值仍 ≈96MB → 出证据请用户裁定红线（唯一需用户拍板的点）。
4. **部署**：验证 +crt-static 构建；实现安装版（安装器/开始菜单/卸载/可选文件关联）与便携版（解压即用），两者共用三区数据目录规则并各自跑一遍「导入→阅读→强杀恢复」；更新构建脚本与文档。
5. **CI**：Android job 加入 ci.yml（assembleDebug + lintDebug + testDebugUnitTest）；Windows 运行时冒烟保持本地脚本（--self-test / verify_win_restore.py / --bench）并把产物路径写进 PR 模板。
6. **文档**：roadmap 更新 M2.2 状态与未过项；README 同步 Windows 现状；本 ADR 与 ADR-0006（Android）加入 AGENTS 指引。

## 8. 性能优化重点、部署注意、CI 验证门禁

- **性能重点**：位图缓存预算与可见窗口驱逐；D2D 设备丢失重建；条漫每帧上传片数上限；642 页分页缓存 LRU；启动路径字体集合加载；长图缩放用 WIC 流式采样而非整图。
- **部署注意**：静态 CRT；分发采用**安装版（主）+ 便携版（副）**，单 exe 非硬指标；WIC 仅内置解码器（JPEG/PNG/BMP/GIF/TIFF）；数据目录三区分离；不做管理员权限；Win10 EOL 如实标注。
- **CI 门禁**：fmt / core-linux / windows / ci-gate 已生效（本地等价全绿：fmt 通过、clippy -D warnings 0、core 47、windows 5）；Android job 新增（assembleDebug + lintDebug + testDebugUnitTest，本地已全绿）；运行时冒烟为本地可重复脚本 + 产物归档（runner 无交互桌面，不假装能跑 GUI）；窗口/对话框/列表改动必须附冒烟步骤（PR 模板已强制）。

## 9. 禁止事项、风险兜底、复核触发条件、证据缺口

- **禁止**：不引入 WebView/Electron/Flutter；未过 W0 前不宣称「占用低达标」；未写 provider + 验收脚本前不宣称「UIA 已支持」；不以 PrintWindow 全黑判定渲染失败（合成渲染固有）；未符号化 dump 前不断言崩溃根因；不启用 windows-rs 的 UIA 事件 handler（#5572 未修）；不因「Rust」就把 Reactor 当成当前壳。
- **风险兜底**：UI provider 用 raw COM 最小实现 + 进程内测试；windows-rs 升级先读 Release 101 类破坏性说明；条漫修复若超时，先保证页漫 50% 与文字 50% 不回归；内存若不可达，出完整证据再请用户裁定红线。
- **复核触发条件**：① 系统 build 更新后 WinUI 3 spike 零交互 10 分钟不崩且 WS ≤ 120MB；② 用户修订内存红线；③ W0 任一项判定结构性不可达；④ windows-rs 修复 #5572 且 provider 稳定；⑤ 产品新增系统级控件需求（富文本编辑/媒体播放）使自绘成本超阈值。
- **证据缺口**：winui3-cpp 两个子代理报告缺失（仅本机 spike）；WPF 反方报告缺失（仅 builder + 本机实测）；本机 build 26300 UIA 环境缺陷范围未定；未跑 Narrator/NVDA 真实朗读（不打扰用户会话）；中文 IME 仅 WM_CHAR 注入，未做真实拼音组合串；条漫空白根因未定；未验证 +crt-static；Iced/Slint/GPUI 未做本机 spike；GitHub Actions 实际运行未验证（仓库无 remote）。
