# StackView Windows 技术栈审计 · 项目事实（主代理核实，2026-12-25）

## 产品
- 栈View / StackView：Windows + Android 双端原生「小说 50% / 漫画 50%」阅读器。
- 理念：flash、lite、低占用、启动快、好看、好用、原生感、自研细节、不赶工期、可为性能用底层技术。
- 红线：原生双端、无 WebView 正文、拒绝 Electron/Flutter/网页套壳/跨平台模拟 UI。
- 共享 Rust 内核 crates/stackview-core：SQLite library.db/cache.db（进度/书架/书签/设置真源）、TXT/CBZ/图片文件夹导入、章节切分/char_offset、图像解码与长图切片，约 3900 行。Android 端 Kotlin + Compose + Rust JNI。

## Windows 现状
- apps/windows：纯 Rust + windows 0.101 crate，Win32 窗口/消息循环 + Direct2D/DirectWrite/WIC/GDI 自绘；约 6700 行（main.rs 2222 行、selftest.rs 1190 行）。
- 无 CI 配置；stackview-core 47 项 cargo test；Windows 进程内 --self-test 21 项；Python 强杀恢复验证。
- 本机：Windows 11 build 26300 x64，屏幕 2560x1368，系统 DPI 144（150% 缩放）。.NET SDK 8.0.426/427/428；MSVC 14.44.35207；Rust 1.100.1；未安装 Windows App Runtime；NuGet 可达；NuGet WindowsAppSDK 1.x 最新 1.8.260921001，2.7.2 也可用。
- 目标 Windows 版本：Windows 10/11 x64（当前 Win11），无明确最低版本文档。

## Gate 0 实测（2026-12-25 Release，最终 run：E:\tools\scratch\m22-gate-final2）
- 最终压测 gate_checks 全项 true（硬件与软件渲染）：小说 642 页翻 145 页渲染 p95 5.42ms / 6.55ms（100% ≤16.7ms）；150 页 CBZ 翻页 frame interval p95 16.2ms / 15.4ms（100% ≤16.7ms）；5 张 12000–20000px 长图 5/5 滚动，0 解码失败；最大位图 960×2048；位图缓存峰值 63.78 MiB（≤64 MiB）。
- 但内存红线未达：空闲 WS 硬件 63.3MB / 软件 47.1MB，而峰值 overall WS 98.66MB（硬件）/ 174.04MB（软件）、peak private 215.12MB / 142.91MB；「budget_80mb_ws_met_at_peak」与 private 均为 false。tall_strip_ready 阶段 WS 98.66MB；软件渲染 tall 阶段 WS 153–174MB。
- 冷启动探针：empty 23.36MB；dwrite 23.94MB；d2d_sw 33.87MB；d2d_default 54.61MB；core 55.10MB。
- 进程内 --self-test 21/21（最新 10:57 仍全 true）：DirectWrite 文楷自定义字体集合、GDI 注册、IME 候选窗/组合窗、跟随光标、中文/日文输入、退格/选区、Tab 遍历、空格激活、Ctrl+K、前台不被抢。
- 强杀恢复 3/3：小说 char_offset=1011；页漫 page_index=5；条漫 page_ratio=0.78982 + mode=strip。
- 已知问题：本机外部 UIAutomationClient 对 Win32 窗口返回空树，纯标准 Win32 EDIT/BUTTON 对照窗口也被识别为 ControlType.Pane（本机 MSAA→UIA 桥问题，未定因）；纯自绘无内建 UIA provider；条漫长图切片在屏幕显示空白占位色（trace 显示 hits=2 misses=0 pending=0，根因未确认）。若选继续 Win32，需要自写 UIA provider 并解决条漫绘制。

## 既有 WinUI 3 spike（2026-12-25，scratch）
- C# WinUI3（net8.0-windows10.0.19041.0, UseWinUI, WindowsPackageType=None, WindowsAppSDKSelfContained=true, win-x64, WindowsAppSDK 1.8.260921001）：dotnet build 23.5s、0 warning 0 error；自包含输出 148 个文件；启动后保持运行并打印 window_shown hwnd；但只调 Win32 ShowWindow，未调 Window.Activate()，外部 UIA Descendants=0（未再验证）。
- C++/WinRT WinUI3（MSVC 14.44, C++/WinRT 3.1.261203.4）：cppwinrt 生成 403 头；经历 UTF-8、C3779、缺 Controls.Primitives.h、缺 Automation namespace 等编译错误后 exit 0；须嵌入 C# 构建生成的 merged app.manifest（946 activatableClass + dpiAwareness）才能启动；运行到 OnLaunched→Activate→hwnd→恢复原前台；但约 2–10 秒内 Microsoft.UI.Xaml.dll 崩溃 0xC000027B（WER P7=0x80004005 E_FAIL，偏移 0x3a7515；未嵌 manifest 时 P7=0x80040154 REGDB_E_CLASSNOTREG），PrintWindow 全黑、外部 UIA 0 后代。崩溃根因未确认。
- 注意：C# spike 是否也在同一偏移崩溃，待主代理核对事件日志（可能存在外部 UIA/PrintWindow 触发或自包含资源缺失）。

## 评分维度与权重（满分 10）
产品目标匹配 20%；实际性能与资源 15%；AI 生成/编译/调试/验证稳定性 20%；生态与文档 8%；部署依赖 7%；可验证性（UIA/自动化/CI/截图）15%；长期维护风险 10%；已知缺陷严重性与修复状态 5%。
