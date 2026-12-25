# StackView Windows 技术栈审计 · 建设者报告（win32-rust）

**审计日期**：2026-12-25（Asia/Shanghai）  
**路线**：win32-rust —— 纯 Rust + `windows` 0.101.0 + Win32 消息循环 + Direct2D / DirectWrite / WIC / GDI 自绘  
**角色**：独立子代理 · 建设者（找优势、官方推荐、性能数据、适用场景；同时如实列 2–3 个硬伤）  
**输入事实**：`E:\tools\scratch\stack-audit\project-facts.md`（只读；未修改 `E:\MangaStack` 任何文件）  
**检索说明**：`web_search` 3 次均 60s 超时；改用 `web_fetch` 直接访问 Microsoft Learn 页面与 Learn Search API、GitHub API、crates.io API、NuGet API、Stack Exchange API。下列 18 条关键证据均为本次实际访问的一手页面；未编造编号、日期或链接。

---

## 0. 一句话结论

win32-rust 是**产品哲学最贴合**的一条路线：原生 Win32、无 WebView、全自绘、单 exe、无 Windows App SDK 运行时依赖；Gate 0 的帧时间数据也已经证明它能跑满 60fps。但它当前挂着三处硬伤——**UIA 空树与 windows 0.101.0 的 UIA 事件 VARIANT 双重释放回归、条漫长图空白未定位、峰值内存 98.66MB WS / 215.12MB private 未达 80MB 目标**。因此加权 **6.48/10**：方向对、性能底子好，但必须在 Gate 0 内先清掉这三项，否则「可验证性」和漫画 50% 都会失守。

---

## 1. 路线定义与建设者视角的优势

1. **完全自绘 = 产品脸面完全可控**：纸张肌理、四边纸影、翻页动画、品牌 mark、菜单开合曲线都可以按 StackView 自己的构形实现，不受 XAML 默认控件样式与模板限制。这与 AGENTS.md §1.4「自己设计，不套模板」高度一致。
2. **Direct2D 是微软官方的高性能 2D 原生 API**：官方定义就是 “hardware-accelerated, immediate-mode 2-D graphics API”，面向 2D 几何、位图与文本，且可与 GDI/GDI+/Direct3D 互操作（E06）。
3. **DirectWrite 提供文档级文字能力**：ClearType 亚像素渲染、与 Direct2D 配合的硬件加速文本、多格式文本的测量/绘制/命中测试（hit-testing），正好对应小说阅读器的排版与 char_offset 回句需求（E07）。
4. **部署极轻**：纯 Win32 单 exe 不需要 Windows App SDK Runtime、不需要 MSIX、不需要 WebView2；对比 WinUI 3 的 framework-dependent 部署必须安装并初始化 Windows App SDK Runtime（E09）。WinUI 3 也可用 self-contained 规避安装，但项目 C# spike 实测自包含输出 148 个文件（project-facts），体积与启动面仍明显更重。这是 win32-rust 最确定的优势。
5. **Rust + windows-rs 是微软官方维护的 Rust 绑定**：microsoft/windows-rs 仓库 13,118 stars、Apache-2.0、2026-12-25 仍在推送；`windows` 0.101.0 是当前最新版，release 101（2026-11-30）还新增了 text/picker API 并修复多个 COM ownership 与 UI crates 问题（E11/E12）。
6. **性能实测已经证明底子够硬**：项目 Gate 0 最终压测小说 642 页翻 145 页，渲染 p95 硬件 5.42ms / 软件 6.55ms；150 页 CBZ 翻页 frame interval p95 16.2ms / 15.4ms，均 100% ≤16.7ms。空闲 WS 硬件 63.3MB、软件 47.1MB，冷启动 empty 仅 23.36MB（project-facts）。
7. **自绘文本输入已被工程验证可行**：进程内 `--self-test` 21/21 覆盖 DirectWrite 文楷自定义字体集合、GDI 注册、IME 候选窗/组合窗、跟随光标、中文/日文输入、退格/选区、Tab 遍历、空格激活、Ctrl+K、前台不被抢。对一个纯自绘阅读器，这是很强的可行性证据。
8. **Rust 内核与 Android 共用**：`stackview-core` 约 3900 行，47 项 cargo test；Windows 只是另一个壳层，不重复实现 DB/导入/章节/图像解码，长期看是双端一致性的资产。

---

## 2. 8 维度自评分（0–10）与加权总分

| # | 维度 | 权重 | 自评 | 加权 | 评分依据（建设者视角） |
|---|---|---:|---:|---:|---|
| 1 | 产品目标匹配 | 20% | 9.0 | 1.80 | 原生、无 WebView、全自绘、单 exe、可控制每一像素；与「flash、lite、美学、自研细节」最贴近。扣分仅因峰值内存未达 80MB 目标。 |
| 2 | 实际性能与资源 | 15% | 7.5 | 1.13 | 帧时间优秀（小说 p95 5.42/6.55ms；漫画 16.2/15.4ms，100%≤16.7ms）；空闲 WS 63.3MB 很好；但 peak WS 98.66MB、peak private 215.12MB、软件渲染 tall 阶段 153–174MB 未达 80MB 红线。 |
| 3 | AI 生成/编译/调试/验证稳定性 | 20% | 5.5 | 1.10 | Rust 编译器和类型系统能挡住大量错误，21 项 self-test 可回归；但全自绘 UI 没有 XAML/设计器可依托，COM/unsafe/消息循环细节多，且已出现「hits=2 misses=0 pending=0 仍空白」这类语义 bug，AI 很难靠编译发现。 |
| 4 | 生态与文档 | 8% | 6.5 | 0.52 | Win32/Direct2D/DirectWrite 官方文档齐全且仍在维护（D2D/DWrite 页面 2018 年的 ms.date 说明 API 极稳定）；windows-rs 官方活跃；但纯 Win32 自绘没有第三方控件生态，Rust UI 组件市场也远小于 WinUI 3（E17）。 |
| 5 | 部署依赖 | 7% | 9.0 | 0.63 | 单 exe、无 Windows App SDK Runtime、无 MSIX、无 WebView2；framework-dependent WinUI3 需部署 Runtime（E09）。扣分只在 WIC HEIF/WebP 需 Store 扩展等格式面。 |
| 6 | 可验证性（UIA/自动化/CI/截图） | 15% | 4.0 | 0.60 | 进程内 self-test 21/21 是亮点；但外部 UIAutomationClient 对纯自绘窗口返回空树，纯自绘无内建 UIA provider（E04/E05）；项目本机连标准 EDIT/BUTTON 对照窗都返回 Pane，外部可观测性未建立。 |
| 7 | 长期维护风险 | 10% | 5.0 | 0.50 | Win32 ABI 三十年稳定是最大护城河；但 6700 行自绘 UI、2222 行 main.rs 全归自己维护，UIA provider、IME、DPI、字体回退、设备丢失都要长期投入；windows-rs 仍在 0.x 快速演进（E12/E13）。 |
| 8 | 已知缺陷严重性与修复状态 | 5% | 4.0 | 0.20 | 三个高严重度问题未闭环：UIA 空树、条漫空白、内存峰值；其中 UIA 还叠加 windows 0.101.0 的 UIA 事件双重释放回归（E13）。 |
| | **加权总分** | **100%** | — | **6.48** | 1.80+1.13+1.10+0.52+0.63+0.60+0.50+0.20 = **6.48 / 10** |

> 口径：分数是「审计时点」判断。1/5 看路线本身；2/6/8 看当前实测；3/4/7 看工程与维护。6.48 不是否决，而是「有条件继续」：先清 Gate 0 三项，再谈 M2 后续。

---

## 3. 关键证据（18 条）

### E01 · Microsoft Learn：WinUI 3 是新建 Windows 应用推荐 UI 框架
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：Windows app development documentation
- **日期**：ms.date 2026-10-30
- **版本**：文档页，无软件版本
- **URL**：https://learn.microsoft.com/en-us/windows/apps/desktop/
- **关键事实**：页面首段原文 “Build native Windows apps with WinUI 3, the recommended UI framework for new Windows apps”。这是微软对「新应用」的明确官方推荐；纯 Win32 不在推荐首位，必须在 ADR 中写明「为什么仍然选 Win32」。

### E02 · Microsoft Learn：Windows App SDK 是推荐开发平台
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：Build desktop Windows apps with the Windows App SDK
- **日期**：ms.date 2026-09-10
- **版本**：文档页
- **URL**：https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/
- **关键事实**：原文 “The Windows App SDK is the recommended development platform for building new Windows desktop applications.” 同一句说明它同时服务 WinUI 3 与 WPF/WinForms/Win32，即 Win32 仍被支持，但官方主推的是 Windows App SDK 平台。

### E03 · Microsoft Learn：WinUI 3 是推荐的原生 UI 框架
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：WinUI 3 - Windows apps
- **日期**：ms.date 2026-12-14
- **版本**：文档页
- **URL**：https://learn.microsoft.com/en-us/windows/apps/winui/winui3/
- **关键事实**：原文 “WinUI 3 is the recommended native UI framework for building new Windows desktop applications.” 并强调 Fluent Design、高性能渲染、XAML 编程模型、Windows 10 1809+。说明 2026 年微软的默认答案仍是 WinUI 3，而不是手写 Win32。

### E04 · Microsoft Learn：自定义控件必须自己实现 UI Automation provider
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：UI Automation Providers Overview
- **日期**：ms.date 2025-07-14
- **版本**：Win32 文档
- **URL**：https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-providersoverview
- **关键事实**：原文 “Microsoft includes a provider for each of the standard controls... If your application includes any custom controls, you need to implement UI Automation providers for those controls to make them accessible to accessibility client applications.” 即：标准控件自动有 provider，**自绘控件不会自动有**；这是 win32-rust 可验证性的结构性成本。

### E05 · Microsoft Learn：HWND 自定义控件要处理 WM_GETOBJECT 并返回 provider
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：Handling the WM_GETOBJECT Message
- **日期**：页面 Last updated 2025-07-14
- **版本**：Win32 文档
- **URL**：https://learn.microsoft.com/en-us/windows/win32/winauto/handling-the-wm-getobject-message
- **关键事实**：当 UI Automation 发来 `WM_GETOBJECT` 且对象标识为 `UiaRootObjectId` 时，provider 应返回 `IRawElementProviderSimple`；文档明确给出通过 `UiaReturnRawElementProvider` 获取该接口的路径。也就是说，每个自绘控件树都要自己接消息、建 fragment、实现 control pattern。

### E06 · Microsoft Learn：Direct2D 是硬件加速的即时模式 2D API
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：Direct2D Overview
- **日期**：ms.date 2018-05-31（API 稳定，文档长期未改）
- **版本**：Direct2D / Windows 7+
- **URL**：https://learn.microsoft.com/en-us/windows/win32/direct2d/direct2d-overview
- **关键事实**：原文 “Direct2D is a hardware-accelerated, immediate-mode 2-D graphics API that provides high performance and high-quality rendering for 2-D geometry, bitmaps, and text.” 对 StackView 的纸感、长图切片、翻页动画都是对口的底层能力。

### E07 · Microsoft Learn：DirectWrite 提供 ClearType、硬件加速文本与命中测试
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：DirectWrite
- **日期**：ms.date 2018-05-31（API 稳定）
- **版本**：DirectWrite
- **URL**：https://learn.microsoft.com/en-us/windows/win32/directwrite/direct-write-portal
- **关键事实**：页面列出 “High-quality, sub-pixel, Microsoft ClearType text rendering”“Hardware-accelerated text, when used with Direct2D”“measuring, drawing, and hit-testing of multi-format text”。这直接支撑小说阅读器的排版、选区、char_offset 回句与自定义字体。

### E08 · Microsoft Learn：Direct2D 位图尺寸受设备纹理上限约束，软件/WARP 为 16 兆像素
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：ID2D1RenderTarget::GetMaximumBitmapSize method
- **日期**：ms.date 2018-12-05
- **版本**：Direct2D / d2d1.h
- **URL**：https://learn.microsoft.com/en-us/windows/win32/api/d2d1/nf-d2d1-id2d1rendertarget-getmaximumbitmapsize
- **关键事实**：返回值为 “the maximum texture size of the Direct3D device”；备注 “The software renderer and WARP devices return the value of 16 megapixels (16*1024*1024).” 项目把 12000–20000px 长图切成 960×2048 是正确方向；但任何长图整图塞 GPU 都会踩上限，切片/缓存逻辑必须严格检查 HRESULT。

### E09 · Microsoft Learn：WinUI 3 的 unpackaged 部署必须带 Windows App SDK Runtime
- **来源类型**：官方文档（Microsoft Learn）
- **标题**：Windows App SDK deployment guide for framework-dependent unpackaged apps
- **日期**：ms.date 2026-11-18
- **版本**：Windows App SDK（文档页）
- **URL**：https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/deploy-unpackaged-apps
- **关键事实**：文档开篇即说明要 “deploy the Windows App SDK runtime and initialize its Framework dependency for framework-dependent unpackaged desktop apps”。对比之下，纯 Win32 单 exe 无此依赖，这是 win32-rust 的确定性部署优势。

### E10 · Microsoft Learn：Windows App SDK 2.x 已进入 Current，1.8 已结束维护
- **来源类型**：官方文档（Microsoft Learn）· release notes / 版本表
- **标题**：Windows App SDK release channels
- **日期**：ms.date 2026-12-07
- **版本**：2.0（2026-04-29 首发，最新 2.7.2 2026-12-08，Current）；1.8（2025-09-09，最新 1.8.260921001 2026-09-24，Maintenance，End of servicing 2026-09-24）
- **URL**：https://learn.microsoft.com/en-us/windows/apps/windows-app-sdk/stable-channel
- **关键事实**：项目 WinUI 3 spike 用的 1.8.260921001 已在 2026-09-24 结束 servicing；若认真评估 WinUI 3，应重基线到 2.7.2。这条同时说明 WinUI 3 路线的版本/服务成本并不低。

### E11 · GitHub：microsoft/windows-rs 是活跃的官方 Rust for Windows 仓库
- **来源类型**：GitHub 仓库（一手）
- **标题**：microsoft/windows-rs — Rust for Windows
- **日期**：查询于 2026-12-25；pushed_at 2026-12-25T03:00:12Z
- **版本**：仓库 master；`windows` crate 0.101.0
- **URL**：https://github.com/microsoft/windows-rs
- **关键事实**：13,118 stars、713 forks、35 open issues、license Apache-2.0，描述 “Rust for Windows”。这是微软官方仓库，不是社区第三方绑定；对长期使用是正面信号。

### E12 · GitHub Release 101：windows-rs 全 crate 统一版本，新增 text/picker API
- **来源类型**：GitHub release notes（一手）
- **标题**：Release 101
- **日期**：2026-11-30T18:12:42Z
- **版本**：windows / windows-sys / windows-core 等全部 0.101.0；要求 Rust 1.85
- **URL**：https://github.com/microsoft/windows-rs/releases/tag/101
- **关键事实**：release notes 原文 “All crates now share the same version. This release brings simpler binding generation, new text and picker APIs, and fixes across COM ownership and the UI crates.” 说明微软在持续投入 Rust 的 UI/文本能力；但「0.101.0 统一版本号」也意味着升级是一次全 crate 同步动作。

### E13 · GitHub issue #5572：windows 0.101.0 的 UIA 事件 VARIANT 双重释放回归
- **来源类型**：GitHub issue（一手，高严重度）
- **标题**：`VARIANT` double free from #3818 seems to be back in 0.101.0
- **日期**：创建 2026-12-11；关闭 2026-12-13
- **版本**：`windows` 0.101.0（另在 0.62.2 复现）
- **URL**：https://github.com/microsoft/windows-rs/issues/5572
- **关键事实**：实现 `IUIAutomationPropertyChangedEventHandler` 时，`HandlePropertyChangedEvent` 收到的 `VARIANT` 被 Rust 侧 drop 后又被 UI Automation 释放；在 Windows 11 24H2 + page heap 下崩在 `oleaut32!VariantClear`，不开 page heap 则数小时后以 `0xC0000374` 堆损坏出现。issue 称 #3886 的修复没有进入 release，#5505 又把 `Drop` 带回来了。**如果 StackView 在 0.101.0 上写 UIA provider 并订阅属性变更事件，这是直接踩雷点。**

### E14 · crates.io / docs.rs：windows-reactor 0.101.0 —— 官方 Rust 声明式 WinUI 3 库（preview）
- **来源类型**：crates.io + docs.rs（一手）
- **标题**：windows-reactor 0.101.0 — Declarative Windows UI library for Rust
- **日期**：crates.io 创建 2026-04-27；0.101.0 更新 2026-11-30；查询 2026-12-25
- **版本**：0.101.0；文档称 “Reactor is a preview; public APIs may change”，默认目标 Windows App Runtime 2.6.4
- **URL**：https://crates.io/crates/windows-reactor · https://docs.rs/windows-reactor/latest/windows_reactor/
- **关键事实**：docs.rs 原文 “Build native WinUI 3 applications with Rust components, state, and typed messages.” 创建 8 个月、约 19,727 次下载。这是「Rust + WinUI 3」的官方中间路线：如果 UIA/控件生态成为硬门槛，它比纯 Win32 自绘更省控件成本；但仍是 preview，且默认 Runtime 2.6.4 落后于当前 2.7.2。

### E15 · GitHub issue #5369：windows-text 只支持 LTR/RTL，缺少竖排文本绑定
- **来源类型**：GitHub issue（一手）
- **标题**：Any plans to support vertical text?
- **日期**：2026-11-12 创建，已关闭
- **版本**：windows-rs 的 `windows-text`（0.101 期）
- **URL**：https://github.com/microsoft/windows-rs/issues/5369
- **关键事实**：issue 原文 “windows-text currently supports only LEFT_TO_RIGHT and RIGHT_TO_LEFT reading directions. The bindings (text.txt) don't include DWRITE_READING_DIRECTION_TOP_TO_BOTTOM, SetFlowDirection, or SetVerticalGlyphOrientation.” 并指出竖排是日语/中文等东亚语言的常见需求。StackView 当前是横排，但若未来做竖排/古籍模式，Rust 绑定层需要自己补。

### E16 · GitHub issue #5614：windows-reactor 的 TextBox/RichEditBox 仍缺关键属性
- **来源类型**：GitHub issue（一手）
- **标题**：TextBox/RichEditBox: expose `resource_overrides` and attached `ScrollViewer.*` properties
- **日期**：2026-12-17 创建，仍 open
- **版本**：windows-reactor 0.101.0，WinUI 3 desktop app
- **URL**：https://github.com/microsoft/windows-rs/issues/5614
- **关键事实**：TextBox/RichEditBox 不暴露 `resource_overrides`，也不支持 attached `ScrollViewer.VerticalScrollBarVisibility`，导致无法构建嵌在其他 surface 里的无边框文本框（焦点/悬停透明、超过 MaxHeight 不显示滚动条）。说明即便走官方 Rust + WinUI3 中间路线，控件 API 仍有真实缺口。

### E17 · NuGet：WinUI 3 第三方控件生态有 766 个匹配包
- **来源类型**：第三方控件生态 / NuGet API（一手查询）
- **标题**：Packages matching “WinUI 3”
- **日期**：查询 2026-12-25
- **版本**：Uno.WinUI 7.0.65（12,744,726 downloads）；Syncfusion.Core.WinUI 36.1.30（2,119,017）；SkiaSharp.Views.WinUI 4.159.0（2,111,995）
- **URL**：https://www.nuget.org/packages?q=WinUI+3 · API：https://azuresearch-usnc.nuget.org/query?q=WinUI%203
- **关键事实**：NuGet 返回 766 个匹配包，含 Uno、Syncfusion、SkiaSharp 等成熟第三方控件/绘图包。纯 Win32 自绘 + Rust 没有同等规模的「买控件」生态；这是 win32-rust 的全自研成本来源，也是若未来改走 WinUI 3 / windows-reactor 的迁移理由之一。

### E18 · Stack Overflow：WinUI 3 的设计器缺口（社区历史证据）
- **来源类型**：Stack Overflow（社区问答）
- **标题**：Where is the designer view in WinUI 3?
- **日期**：2021-12-09；查询时 score 20、1 个回答
- **版本**：WinUI 3 / Windows App SDK（2021 年时点）
- **URL**：https://stackoverflow.com/questions/70292470/where-is-the-designer-view-in-winui-3
- **关键事实**：社区高票问题直接问 WinUI 3 的设计器视图在哪里，反映其早期工具链缺少可视化设计器。**这是 2021 年历史证据，2026 年工具链可能已改善，不应作为当前唯一判断依据**；但说明「官方推荐」不等于「开箱即用」，WinUI 3 路线同样有学习/工具成本。

---

## 4. 最可能失败场景（3 个）

### 场景 A：UIA 空树 + 0.101 UIA 事件回归 → 无障碍与自动化验收双失（概率：高 / 影响：高）
- **触发**：外部 UIAutomationClient 需要读取窗口内容；或测试/读屏软件依赖 UIA 树。当前项目实测 Descendants=0，纯标准 EDIT/BUTTON 对照窗也返回 Pane。
- **证据**：E04/E05 说明自绘控件必须自写 provider；E13 说明在 windows 0.101.0 上实现 UIA 属性变更事件还有 VARIANT 双重释放回归。
- **后果**：Narrator/读屏不可用；AI 驱动的 UI 自动化无法点击/断言；Windows 11 无障碍要求不达标；如果为了「可验证」临时写 provider，又可能引入随机 `0xC0000374` 崩溃。
- **早期信号**：UIA 树始终只有 1 个 Pane；Accessibility Insights 扫不出任何子元素；事件订阅后长时间运行偶发堆损坏。
- **处置**：先写最小 `IRawElementProviderSimple` + `WM_GETOBJECT` + Text/Button/Scroll 的 control pattern；在 0.101.0 上避开 `IUIAutomationPropertyChangedEventHandler` 数组类型属性，或等修复版本；把「UIA 可用」列为 Gate 0 二元项。

### 场景 B：条漫长图空白 + 内存峰值 → 漫画 50% 核心路径不可用（概率：高 / 影响：最高）
- **触发**：打开 12000–20000px 长条图并滚动；硬件/软件渲染切换；长时间翻页。
- **证据**：project-facts 的 Gate 0 明写 5 张长图 5/5 滚动、0 解码失败，但「条漫长图切片在屏幕显示空白占位色（trace hits=2 misses=0 pending=0，根因未确认）」；E08 说明 D2D 位图受设备纹理上限约束，软件/WARP 仅 16 兆像素；软件渲染 tall 阶段 WS 153–174MB、peak private 215.12MB。
- **后果**：漫画 50% 里的条漫形态直接不可用，且「低占用」不能宣称；若空白根因在 D2D 资源/格式/裁剪路径，可能在别的页面随机复发。
- **早期信号**：hits/misses/pending 计数正常但像素为空白占位色；D2D 调用没有检查 HRESULT；软件渲染内存飙升。
- **处置**：在每个 `CreateBitmap`/`DrawBitmap` 后检查 HRESULT 并落 trace；对 D2DERR_EXCEEDS_MAX_BITMAP_SIZE、D2DERR_RECREATE_TARGET 做显式处理；做 per-resource 内存归因，先把 peak WS 压回 80MB 内。

### 场景 C：全自绘控件 + AI 迭代 → 工程吞吐/质量崩塌（概率：中高 / 影响：高）
- **触发**：继续加首页、书架、设置、搜索、下载管理等真实产品界面；每个界面都需要自绘列表、滚动条、菜单、对话框、tooltip、焦点环、拖拽、无障碍。
- **证据**：项目目前 6700 行、main.rs 2222 行、selftest.rs 1190 行；纯 Win32 无第三方控件生态（E17 对比 WinUI 3 有 766 个 NuGet 包）；windows-reactor 仍是 preview 且 TextBox API 有缺口（E14/E16）；windows-rs 0.101 仍是 0.x 且刚出 UIA 事件回归（E12/E13）。
- **后果**：每加一个功能都要同时补输入、焦点、DPI、无障碍、撤销/重做、剪贴板、IME；AI 生成的 COM/消息循环代码容易出现「编译过、运行错」的语义 bug；迭代速度随功能线性下降。
- **早期信号**：每个新页面新增数百行 main.rs；回归靠人工截图；self-test 数量增长但覆盖不到新控件；同一类输入 bug 反复出现。
- **处置**：把窗口/绘制/文本/IME/UIA 拆成独立模块并各自有可运行测试；优先复用系统标准对话框（IFileDialog 等）；为每个自绘控件建立「输入 + 焦点 + UIA + DPI」四件套契约；若团队规模不增，评估 windows-reactor 或 WinUI 3 作为壳层替代。

---

## 5. 证据缺口（未检索到 / 未验证）

1. **未检索到 Microsoft Q&A 可引用线程**：`learn.microsoft.com/answers/search` 为客户端渲染，抓取 HTML 无结果条目；因此本报告没有 Q&A 引用。
2. **未检索到独立第三方对「Win32-Rust 自绘 vs WinUI 3」的 head-to-head 基准**（启动、内存、帧时间、可访问性）。现有性能数字只有项目自己的 Gate 0。
3. **未检索到微软官方对 Win32/Direct2D/DirectWrite 的弃用或 EOL 声明**：官方只是「推荐 WinUI 3」，并未宣布 Win32 不再支持；Win32 文档仍在更新（如 UIA 页面 ms.date 2025-07-14）。
4. **未检索到官方 Rust UIA provider 样例**：windows-rs 有 UIA client 用法，但没有「自绘 HWND + IRawElementProviderSimple + control pattern」的完整 Rust 样例；自写 provider 无官方代码可抄。
5. **未检索到 12000–20000px 长条图在 Direct2D 上的公开最佳实践/已知 issue**；只有最大位图错误码（E08）与项目自测。
6. **未验证 windows 0.101.0 的 #5572 修复是否已进入任何 release**：截至 2026-12-25，docs.rs 的 `windows` 最新仍为 0.101.0；issue 12-13 关闭，但未见后续版本发布。
7. **未验证项目 `.github/workflows/ci.yml` 在 GitHub Actions 上是否绿**；AGENTS.md 2026-12-25 才把 `ci-gate` 写成硬约束，本地通过不等于远端绿。
8. **未检索到 Windows 11 build 26300 的公开 known issues**（项目机为非公开 build），无法判断 UIA 空树是否与该 build 的 MSAA→UIA 桥有关。
9. **未检索到纯 Win32 的第三方控件兼容矩阵**：该路线全自绘，本来就没有第三方控件可兼容；这既是自由，也是生态缺口（E17 是 WinUI 3 的对照）。
10. **未做本地复现**：本报告未运行 StackView 的 `--self-test`/Gate 0，也未修改仓库；性能与缺陷判断全部来自 `project-facts.md` 的既有实测记录。

---

## 6. 对 StackView 项目事实的针对性判断

1. **性能底子足以支撑 60fps，不是「Win32 自绘一定慢」**：Gate 0 的小说 p95 5.42/6.55ms、漫画 frame interval p95 16.2/15.4ms 且 100%≤16.7ms，说明 Direct2D/DirectWrite 路径已经达到流畅阅读要求。这是继续投入 win32-rust 的最强事实。
2. **「低占用」目前只能算半成立**：空闲 WS 63.3MB / 软件 47.1MB、冷启动 empty 23.36MB 很好；但 peak WS 98.66MB、peak private 215.12MB、软件 tall 153–174MB 明确超过 80MB 红线。按 AGENTS §3.7，Gate 0 未清前不能宣称「占用低已达标」。
3. **UIA 空树不能简单归因于「本机 MSAA→UIA 桥」**：E04 明确自绘控件必须自己实现 provider；即使桥正常，无 provider 的纯自绘窗口也只能暴露 HWND 级信息。标准 EDIT/BUTTON 对照窗也返回 Pane 可能是本机桥问题，但这不改变「纯自绘 = 默认空树」的结论。
4. **windows 0.101.0 恰好是 UIA 事件双重释放回归的版本**：项目直接使用 0.101.0（project-facts）。如果为了补 UIA 而订阅 `IUIAutomationPropertyChangedEventHandler`，需要先验证 #5572 的修复/规避；否则可能「补了无障碍、引入堆损坏」。
5. **条漫空白是当前最优先的 P0**：它不是「画得不够好看」，而是漫画 50% 的核心形态不可用；hits=2/misses=0/pending=0 说明计数层正常，问题更可能在 D2D 绘制路径/位图格式/裁剪/设备丢失。E08 的 16MP 软件/WARP 上限是必须纳入排查的边界条件。
6. **自绘文本输入已被验证到「可用」而非「完美」**：self-test 21/21 覆盖中文/日文 IME、候选窗、跟随光标、退格/选区、Tab、Ctrl+K，是很好的基础；但滚动中候选窗跟随、韩文 IME、组合取消、超长段落、200% 字号、字体回退仍未在证据中覆盖。
7. **部署优势是真实的，且比 WinUI 3 spike 明显**：WinUI 3 自包含输出 148 个文件、C++/WinRT spike 还出现 0xC000027B 崩溃；纯 Win32 单 exe 无 Runtime 依赖。若「下载即用、安静、轻」优先级最高，win32-rust 的部署分应保持 9.0。
8. **但「官方推荐」不可忽视**：E01/E02/E03 三处 Learn 页面都明确推荐 WinUI 3 / Windows App SDK。选择纯 Win32 需要 ADR 明确写出「为产品理念与部署/性能目标，自愿承担自绘控件、UIA、IME、DPI 的长期成本」，不能假装官方仍主推 Win32。
9. **windows-reactor 值得作为备选架构评估**：E14 证明微软自己在做 Rust 声明式 WinUI 3；如果 UIA/控件生态成为硬门槛，它可能比纯 Win32 自绘省 60–70% 的控件工作量。但它是 preview、默认 Runtime 2.6.4（落后 2.7.2）、TextBox API 有缺口（E16），不能当作成熟替代。
10. **维护风险主要是「自绘面积」而不是 Win32 本身**：Win32 ABI 稳定；但 6700 行自绘 UI、2222 行 main.rs、1190 行 selftest 全归自己维护，且无第三方控件可分担。若 M2 之后要加首页、书架、设置、搜索、下载管理，建议先做模块拆分与控件契约，再谈功能。

---

## 7. 建设者结论：适用 / 不适用场景与建议

### 适用场景（win32-rust 的甜点区）
- 单平台 Windows 11 x64、以键鼠/触控板阅读为主，屏幕和 DPI 相对固定；
- 视觉与交互必须完全自研、拒绝任何 XAML/Web 模板痕迹；
- 对启动速度、空闲内存、单 exe 部署有硬要求，不能接受 Windows App SDK Runtime/MSIX；
- 团队有 Win32/Direct2D/Rust 经验，愿意为 UIA、IME、DPI、设备丢失写长期测试；
- 验收可以用「进程内 self-test + 截图/像素比对 + Gate 0 压测」为主，UIA 只作为加分项而非硬门槛。

### 不适用场景（应改走 windows-reactor / WinUI 3）
- 读屏/无障碍是硬性合规要求，或必须让外部 UI 自动化工具看到完整控件树；
- 需要大量标准控件（表格、树、富文本、日期选择、文件对话框）且不想全部自绘；
- 团队没有长期 Win32 维护能力，或希望用 AI 快速堆业务界面；
- 需要 Windows 10 老版本广泛兼容且不愿承担 Win32 自绘的 DPI/字体/IME 长尾。

### 建议（按优先级）
1. **P0**：先修条漫空白（D2D HRESULT/trace + 16MP 边界 + 设备丢失重建），复测 5 张 12000–20000px 长图；这是漫画 50% 的生死线。
2. **P0**：把 peak WS 压回 80MB 内，对 peak private 215MB 做 D2D bitmap / WIC 缓冲 / GDI 句柄归因；空闲 63.3MB 是很好的起点。
3. **P0**：写最小 UIA provider（WM_GETOBJECT + IRawElementProviderSimple + Text/Button/Scroll pattern），并在 0.101.0 上避开 `IUIAutomationPropertyChangedEventHandler` 数组属性或等 #5572 修复版本；把外部 UIA 树可见作为 Gate 0 项。
4. **P1**：补 DPI/IME 矩阵（100/125/150/200%、双屏、滚动中候选窗、韩文 IME）与长文本边界（>32000 字符段落），这些是 Win32 自绘最容易漏的长尾。
5. **P1**：CI 门禁必须真绿；把 `--self-test` 与 Gate 0 压测纳入 `ci-gate`，不要让「本地全 true」代替远端可重复验证。
6. **P2**：`windows = "=0.101.0"` 精确锁版本，记录升级理由；关注 #5572 的修复 release 与 windows-reactor 的 preview 进展。
7. **P2**：若 UIA/控件生态在 1–2 个里程碑内仍无法闭环，启动 windows-reactor 或 WinUI 3 的对照 spike（用 2.7.2，不用 1.8），以「可验证性 + 控件工作量」为决策轴，而不是只看部署体积。

---

## 8. 检索记录（摘要）
- `web_search`：3 次调用均 60s 超时（含单查询重试），未取得结果；已在报告中使用 `web_fetch` 替代。
- `web_fetch`：约 40 次，覆盖 Microsoft Learn 页面/ Learn Search API、GitHub 仓库/Release/Issue API、crates.io API、docs.rs、NuGet API、Stack Exchange API、Telerik/Devexpress 页面。
- 关键证据 18 条均已给出可点击完整 URL；其中 GitHub issue/PR 的编号、创建/关闭日期、版本号均来自 API 返回，未手工编造。
- 本次未修改 `E:\MangaStack` 任何文件；输出仅写入 `E:\tools\scratch\stack-audit\win32-rust-builder.md`。