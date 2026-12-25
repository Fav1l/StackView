# StackView · Windows 桌面技术栈审计（反方 / Red Team）

## A. Win32 纯 Rust 自绘路线（windows-rs + Direct2D/DirectWrite/WIC + 原生 EDIT/按钮）

- 审计日期：2026-12-25（Asia/Shanghai）
- 审计者：win32-rust-critic-r2（独立子代理，反方角色）
- 取证范围：只读 `E:/MangaStack`（未修改仓库任何文件）；本报告写入 `E:/tools/scratch/stack-audit/`
- 证据标签：`[实测]` 项目本机已验证 / `[官方文档]` 厂商一手 / `[社区报告]` GitHub·SO·博客 / `[推断]` 工程判断

---

## 0. 一句话结论与自评总分

**一句话**：Win32 自绘是三条路线里唯一已被自己的代码证明能跑通、且在内存/帧耗时/产品气质上最贴合 StackView 理念的路线；它真正的短板不在性能，而在**可验证性（15 分）与 AI 独立开发/调试（20 分）这两个合计 35 分的高权重维度**——它把无障碍、输入法细节、触控、深色模式、视觉回归的成本全部内化为“永远自己维护”，而当前两个未定因的高危缺陷（条漫切片空白、外部 UIA 空树）正好同时踩中这两条短板。

**自评总分（按给定八维权重加权，满分 10）：6.5 / 10**

该分数衡量“作为最终路线的当前成熟度”，不是“是否该继续”。我的立场：**不反对保留 Win32，但反对在清掉三个 Gate 前把它定为终局**（见 §7）。

---

## 1. 八维度评分表

| # | 维度 | 权重 | 自评分 | 主要理由（证据编号） |
|---|---|---|---|---|
| 1 | 产品目标匹配 | 20 | 8.8 | 零 WebView、零运行时、全自绘，“每个细节自己设计”自由度最高；扣分在“原生感”包含尊重系统无障碍/深色/高对比，而当前均为 0 实现（E5/E6/E25） |
| 2 | 实际性能与资源 | 15 | 8.5 | 空闲 63.3/47.1MB、p95 5.4–6.5ms、切片 5/5、CBZ 150/150 均真实达标；扣分在仅空载单场景、缓存峰值 63.78/64MiB 已顶格、无设备丢失恢复（E7/E30） |
| 3 | AI 生成/编译/调试/验证稳定性 | 20 | 5.0 | 10,425 行 unsafe-heavy 自绘、main.rs 3,974 行单文件、无布局系统/无组件库/无设计器；条漫空白多轮 trace 未定因即为实证（E24/E30） |
| 4 | 生态与文档 | 8 | 7.0 | windows-rs 活跃（13,118 star、35 open、2026-12-25 仍在推）、MS Learn 文档完备；但无高层 UI 框架，高层封装生态停滞（E11/E12/E23） |
| 5 | 部署依赖 | 7 | 8.5 | 单 exe + 系统 DLL，无 Windows App Runtime、无 148 文件自包含目录；扣分在未开 crt-static，默认依赖 VC++ 运行库（E10/E28） |
| 6 | 可验证性（UIA/自动化/CI/截图） | 15 | 3.5 | 自绘无任何 UIA provider（grep 0 命中）、外部 UIA 返回空树、自测多为设值-回读自证、CI 不启动 GUI、WinAppDriver 事实停滞（E1–E4/E15–E20/E29） |
| 7 | 长期维护风险 | 10 | 5.5 | 无框架 churn、无厂商 EOL 风险、代码量可控（约 1.04 万行）；但每个控件、焦点环、滚动条、IME 定位、a11y 树永远自维护，bus factor = 单一 AI agent（E1/E2） |
| 8 | 已知缺陷严重性与修复状态 | 5 | 4.0 | 条漫空白（根因未定）、UIA 空树（结构+环境双重）、D2D 设备丢失未处理、深色/高对比/触控 0 实现、crt 未静态化（E24–E30） |

**加权计算**：(8.8×20 + 8.5×15 + 5.0×20 + 7.0×8 + 8.5×7 + 3.5×15 + 5.5×10 + 4.0×5) ÷ 100 = 646.5 ÷ 100 = **6.5**

---

## 2. 一手证据清单

格式：编号 / 来源类型 / 日期 / 版本 / URL / 关键事实。

### 2.1 官方文档（厂商一手）

**E1** `[官方文档]` UI Automation Providers Overview · Microsoft Learn · 页面标注 Last updated 2025-07-14
https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-providersoverview
> “Microsoft includes a provider for each of the standard controls... **If your application includes any custom controls, you need to implement UI Automation providers for those controls** to make them accessible to accessibility client applications.”
> “Without a proxy, such a control is **largely opaque to UI Automation**, which can supply only basic information available from the window handle (HWND), such as the control location.”

**E2** `[官方文档]` Implement a Server-Side UI Automation Provider · Microsoft Learn · 2025-07-14
https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-serversideprovider
> “**You must implement a UIA provider for each UI element that needs to be accessible** ... each element must implement IRawElementProviderFragment while the root element ... must implement IRawElementProviderFragmentRoot. In addition, each provider element should link to a: parent / prior / next / first child / last child.”
→ 对“书架 N 本书 + 阅读画布 M 段”意味着每元素一个 COM 对象与五向链接；这是**按元素规模增长**的维护成本，不是一次性开关。

**E3** `[官方文档]` How to Expose a Server-Side UI Automation Provider · Microsoft Learn
https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-howto-expose-serverside-uiautomation-provider
> 必须处理 `WM_GETOBJECT`，当 lParam == `UiaRootObjectId` 时调用 `UiaReturnRawElementProvider(hwnd, wParam, lParam, pRootProvider)`。
→ 本项目 `grep WM_GETOBJECT|UiaReturnRawElementProvider|IRawElementProvider` = **0 命中**，这条链一行都没写。

**E4** `[官方文档]` Labeling Owner-Drawn Controls · Microsoft Learn
https://learn.microsoft.com/en-us/windows/win32/winauto/labeling-owner-drawn-controls
> “developers should define a label ... for all owner-drawn controls, **even if the label is not visible on the screen**. The label must come **immediately before** the control that it is labeling, and must be in the next item in the tab order.”
→ 自绘按钮/自绘阅读区若无此约定，读屏器只能读出空名字。

**E5** `[官方文档]` Accessibility Best Practices · Microsoft Learn
https://learn.microsoft.com/en-us/windows/win32/winauto/accessibility-best-practices
> “**Custom controls, however, require additional work** to ensure that they are fully exposed so that assistive technology vendors can identify and manipulate elements.”；另：“Ensure that **all UI elements can correctly scale by any DPI setting**.”；“Show the Keyboard Focus ... One item should always have keyboard focus.”

**E6** `[官方文档]` Supporting High Contrast Themes · Microsoft Learn
https://learn.microsoft.com/en-us/windows/win32/controls/supporting-high-contrast-themes
> “**Avoid using hard-coded colors. Instead, use the system colors** because they are based on the [theme].”
→ 正文色板是产品硬需求（纸白 #F6F5F3 等），但 chrome（输入框/按钮/滚动条）仍应跟随系统；当前 `grep HighContrast|SPI_GETHIGHCONTRAST|WM_SETTINGCHANGE` = 0 命中。

**E7** `[官方文档]` Direct2D Error Codes · Microsoft Learn
https://learn.microsoft.com/en-us/windows/win32/direct2d/direct2d-error-codes
> `D2DERR_RECREATE_TARGET 0x8899000C` — “A presentation error has occurred that may be recoverable. **The caller needs to re-create the render target** then attempt to render the frame again.”
→ 本项目 `grep D2DERR|recreate_target|create_target` = 0 命中；`EndDraw` 返回值在 paint.rs L456 直接上抛，无重建分支。

**E8** `[官方文档]` High DPI Desktop Application Development on Windows · Microsoft Learn
https://learn.microsoft.com/en-us/windows/win32/hidpi/high-dpi-desktop-application-development-on-windows
> “**Most UI frameworks used by desktop applications ... do not support automatic DPI scaling, requiring developers to resize and reposition the contents of their windows themselves.**”；PMv2 下 “the application being notified when the DPI changes (both the top-level and child HWNDs)”；“If an application does not resize itself for the new DPI, the application UI will appear too small or too large.”

**E9** `[官方文档]` Why Use Text Services Framework · Microsoft Learn · 2019-08-23
https://learn.microsoft.com/en-us/windows/win32/tsf/why-use-text-services-framework
> “TSF is device-independent and enables text services for multiple input devices including **keyboard, pen, and microphone**.”
→ IMM32（`ImmSetCompositionWindow`/`ImmSetCandidateWindow`）是旧路径；项目自测只覆盖 IMM32 形状。

**E10** `[官方文档]` Microsoft Visual C++ Redistributable latest supported downloads · Microsoft Learn
https://learn.microsoft.com/en-us/cpp/windows/latest-supported-vc-redist
> “a Microsoft Visual C++ Redistributable package **at least as recent as the build tools used to build your app** must be installed on the target system along with the app.”
→ Rust x86_64-pc-windows-msvc 默认**动态**链接 vcruntime；本项目无 `.cargo/config.toml`、无 `crt-static`（grep 0 命中）。

**E11** `[官方文档/仓库元数据]` microsoft/windows-rs 仓库状态 · GitHub API · 抓取于 2026-12-25
https://github.com/microsoft/windows-rs
> stars 13,118 / forks 713 / **open_issues 35** / **pushed_at 2026-12-25T03:00:12Z** / archived=false。
→ 活跃、健康、非弃坑；这是该路线最硬的正面证据，也是建设者最容易主张的点。

**E12** `[官方文档]` windows-rs Release “101” · 2026-11-30
https://github.com/microsoft/windows-rs/releases/tag/101
> “All crates now share the same version.”；“**Both umbrella crates now require Rust 1.85.**”；`windows-core`：“**`Weak` is no longer `Send` or `Sync`**”；`windows`：“**`VARIANT` and `PROPVARIANT` no longer clear themselves on drop**”；`windows-implement`：“**COM implementations now require `'static + Send + Sync`**”；同段另有 “fixes across COM ownership and **the UI crates**”。
→ 升级不是 patch bump：**COM 实现签名收紧 + VARIANT drop 语义变化**，正是手写 COM 生命周期最怕的两类变更。

**E13** `[社区报告/GitHub]` windows-rs issue #3818 —— `IUIAutomationPropertyChangedEventHandler` 数组型属性事件导致堆损坏 · 状态 closed
https://github.com/microsoft/windows-rs/issues/3818
> “registering against array type property events causes heap corruption”
→ UIA 绑定层本身曾有内存安全坑；自写 provider + 事件需此类经验。

**E14** `[社区报告/GitHub]` windows-rs issue #1320 —— `IUIAutomationElement::CurrentNativeWindowHandle()` 签名错误 · created 2021-11-13，closed
https://github.com/microsoft/windows-rs/issues/1320

**E15** `[社区报告/GitHub]` FlaUI #748 —— “**UIA3 5.0.0 returns zero children on Windows 11 build 26300 (26H2) while System.Windows.Automation sees them**” · open
https://github.com/FlaUI/FlaUI/issues/748
→ 与本机同 build（26300）。**注意方向与我们相反**：此报告里托管 UIA 能看到、UIA3 看不到；本项目里托管 UIA 也看不到。应判定为“26300 上 UIA 客户端栈存在分裂/不稳定”，而非“OS 全面坏掉”。

**E16** `[社区报告/GitHub]` microsoft/Hybrid-Computer-Use #9 —— “Windows provider returns **no AX descendants** on Windows 11 build 26300 (FlaUI UIA3 yields zero children)” · open
https://github.com/microsoft/Hybrid-Computer-Use/issues/9

**E17** `[社区报告/GitHub]` visioncortex/ui-automata #3 —— “desktop tools **silently return empty results** on Win11 26200 — in-process UIA calls on threads **without proper COM init**; errors swallowed as empty vec” · open
https://github.com/visioncortex/ui-automata/issues/3
→ 任何“UIA 返回空”的结论，必须先排除客户端线程未 `CoInitialize`/未 STA 这一自伤项。

**E18** `[社区报告/GitHub]` vercel-labs/agent-desktop #569 —— “elevated window ... **CUIAutomation8 reads zero children from a medium-integrity process**” · open
https://github.com/vercel-labs/agent-desktop/issues/569

**E19** `[社区报告/GitHub]` microsoft/WinAppDriver —— #1550 “Update on WinAppDriver” open（created 2021-07-01，**updated 2026-01-04**）；#1371 “State of WinAppDriver” open（created 2020-11-18，updated 2025-12-10）；#2018 “Is WinAPPDriver dead or still maintained?” open
https://github.com/microsoft/WinAppDriver/issues/1550
https://github.com/microsoft/WinAppDriver/issues/1371
https://github.com/microsoft/WinAppDriver/issues/2018
> “官方状态更新”自 2021 年挂到现在仍 open，是**事实上的停滞**证据。

**E20** `[社区报告/第三方]` “WinAppDriver in 2026: Status and What to Use Instead” · Katalon · 2026
https://katalon.com/resources-center/blog/winappdriver
> 第三方同样把它定性为“需要替代品”。

**E21** `[社区报告/crates.io]` accesskit_windows 0.35.3 · 更新于 **2026-12-06**
https://crates.io/crates/accesskit_windows
https://docs.rs/accesskit_windows/latest/accesskit_windows/struct.Adapter.html
> “**Uses Win32 subclassing to handle WM_GETOBJECT messages on a window that provides no other way of adding custom message handlers.**”
→ 这是**关闭 UIA 缺口最现实的工程路径**（不必从零手写 IRawElementProviderSimple）；但 AccessKit 只提供传输与树结构，**节点/角色/名字/边界/动作仍需应用自己产生并保持同步**。

**E22** `[社区报告/GitHub]` emilk/egui #2473 —— “AccessKit updates: macOS text editing, **critical fixes for Windows 11 with Narrator**”
https://github.com/emilk/egui/issues/2473
→ 即使采用成熟 a11y 适配层，Windows 11 + Narrator 组合仍在持续修 bug；这是“接 AccessKit 就一劳永逸”的反证。

**E23** `[社区报告/crates.io]` native-windows-gui 最新 1.0.13 · **updated 2022-09-05**（下载 2,348,492）
https://crates.io/crates/native-windows-gui
→ 对比 windows-rs/accesskit 的 2026 年活跃：**Rust 的 Win32 高层 UI 封装生态基本停滞**，等于确认这条路只能用 windows-rs 裸 API，没有中间层。

### 2.2 项目内部只读核验（`[实测]`，仅读，未改）

**E24** 代码盘点（`Get-ChildItem apps/windows/src/*.rs` 行数）
> 12 个文件合计 **10,425 行**：main.rs **3,974**、selftest.rs **1,969**、paint.rs 1,014、reader_text.rs 684、library.rs 622、reader_comic.rs 536、worker.rs 435、wic.rs 379、ui_draw.rs 313、controls.rs 223、fonts.rs 170、bitmaps.rs 106。
→ 与主代理简报的 main.rs 2222 / selftest 1190 / 约 6700 行**不符**，实际已显著增长（简报数字过期，建议更正）。

**E25** `grep` 结果（apps/windows，`*.rs`）
- `WM_GETOBJECT|UiaReturnRawElementProvider|UiaHostProviderFromHwnd|IRawElementProvider` → **0**
- `SPI_GETHIGHCONTRAST|HighContrast|WM_SETTINGCHANGE` → **0**
- `WM_POINTER|WM_TOUCH|RegisterTouchWindow|EnableMouseInPointer` → **0**
- `D2DERR|recreate_target|create_target` → **0**
- `theme|dark|Dark`（main.rs）→ **0**；`SetWindowTheme|DwmSetWindowAttribute|WM_CTLCOLOR` → **0**
- `apps/windows/Cargo.toml` 启用了 `Win32_UI_Input_Ime`、`Win32_UI_Controls`，但**没有 `Win32_UI_Accessibility`**
→ 无障碍/深色/高对比/触控/设备丢失五块，不是“有 bug”，而是**没有代码**。

**E26** DPI 实现（正面证据，必须承认）
- main.rs L3674：`SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2)`
- main.rs L3205-3237：`WM_SIZE|WM_DPICHANGED` → 重取 DPI、按 lParam 建议矩形 `SetWindowPos`、`target.Resize`、重排控件、`rebuild_ui_font_for_dpi`
- main.rs L528-546：删除旧 HFONT → 重建 → `set_hwnd_font` 下发给 search_lbl / search / 所有按钮
→ 全仓**最扎实的一块**，直接回应 AGENTS.md §7 的血泪教训；但仍属单屏 144 DPI 验证，无 100%↔200% 跨屏拖动证据。

**E27** IME 自测的真实覆盖边界（关键）
- selftest.rs L244-312：`ImmSetCompositionWindow(18,42)` → `ImmGetCompositionWindow` 回读等于 18/42；`ImmSetCandidateWindow(18,66)` → `ImmGetCandidateWindow` 回读等于 18/66。
- selftest.rs L340-355：中文/日文“输入”是 `send_char`，即 `SendMessageW(WM_CHAR)` 注入。
→ “21/21” 中 IME 部分本质是**我设了什么就读回什么的自证** + **绕过 IME 转换直接送 WM_CHAR**。它证明 EDIT 是 Unicode、能收中文、光标移动时候选窗坐标在变；**不证明**微软拼音真实组合串、候选窗在 150% DPI 下落在正确屏幕位置、日文 IME 可用。这是建设者最可能被高估的一条证据。

**E28** 部署面
> 无 `.cargo/config.toml`、无 `crt-static`（grep 0 命中）→ 默认动态链接 vcruntime140；无 Windows App Runtime 类负担（相对 WinUI3 的真实优势）。

**E29** CI 与自测的可验证性缺口
[.github/workflows/ci.yml](file:///E:/MangaStack/.github/workflows/ci.yml) 有 4 个 job（fmt / core-linux / windows / gate），windows job 跑 `cargo check --all-targets`、`clippy -D warnings`、`cargo test -p stackview-core`、`cargo test -p stackview-windows`。但：
1. `apps/windows` 内 `#[test]` 仅 **5 个**（reader_text 3 + reader_comic 1 + 另 1），**21 项 `--self-test` 不在 cargo test 内**；
2. 没有任何 job 启动 GUI、截图，或调用 `tools/verify_win_restore.py` / `tools/verify_win_uia.ps1`；
3. `git status` 显示 **`.github/` 仍是 `??` 未跟踪**——即 AGENTS.md 新写的“合并门禁”尚未提交，更没有一次绿色运行记录。

**E30** 两个高危缺陷的代码级线索
- 条漫空白：截图空白而 trace 为 `ImageReady 到达 / hits=2 misses=0 pending_imgs=0 / cache 63.5MB`。bitmaps.rs L77-93 的 `evict_if_needed` 在 `total_bytes > max_bytes && len > 1` 时按 LRU 逐出；实测峰值 **63.78MiB ≈ 预算 99.7%**。`[推断]` 候选根因：(a) 异步 `ImageReady` 后页面高度/`bounds` 未重算导致绘制 y 偏移；(b) 缓存饱和后逐帧抖动（本帧插入的切片被同帧后续插入挤掉）。
- 更重要的事实：**本项目没有任何像素级断言能自动发现它**——150/150 解码成功 + 21/21 自测全绿，可以与“屏幕空白”同时成立。
- UIA 空树：`tools/verify_win_uia.ps1` 已写好断言（`visible_button_count >= 6`、`edit_count >= 1`、ValuePattern 回读 + `search_changed` trace、InvokePattern 点“小说/漫画/全部”），但该脚本不被 CI 调用；且对照实验（纯标准 EDIT/BUTTON 窗口也返回空树）表明**本机无法区分“我们没做 provider”与“环境桥接坏了”**。

---

## 3. 最可能失败的场景与不可接受缺陷

| 场景 | 触发条件 | 严重性 | 当前状态 | 修复路径与节奏可靠性 |
|---|---|---|---|---|
| **A. 无障碍彻底失败**：Narrator/NVDA 读不出书名、读不出正文、焦点乱跳 | 真实视障用户或合规检查 | **阻断** | 0 行 provider（E25）；外部 UIA 空树（E15–E18） | 需 IRawElementProviderSimple/Fragment（E2）或接 AccessKit（E21）；工作量随元素数量线性增长，且**本机无法自验**，节奏不可控 |
| **B. 条漫切片持续空白** | 5 张长图 / 大缓存场景 | **阻断**（漫画 50% 直接归零） | 多轮 trace 未定因（E30） | 根因未定 → 无法给节奏；且缺像素回归，修好也可能再坏 |
| **C. 视觉/交互回归不可自动化** | 任何布局改动 | 高 | 无截图基线、无 UIA 树、self-test 不进 CI（E29） | 需自建截屏 + 差异阈值；一次性成本中等，长期要维护基线 |
| **D. D2D 设备丢失白窗/崩溃** | RDP 断连、驱动重置、TDR、睡眠唤醒、显卡切换 | 中高 | 未处理（E7/E25） | 修复本身简单（捕获 D2DERR_RECREATE_TARGET → 重建 + 清缓存 + 重绘），但需要可复现的注入手段 |
| **E. 触控/笔/精确触控板不可用** | Win11 触屏/平板/手写笔 | 中 | 0 行 WM_POINTER/RegisterTouchWindow（E25） | 需补指针消息 + 惯性滚动 + 捏合缩放；中等工作量 |
| **F. 深色模式“割裂”** | 系统深色 + 自绘深色主题 | 中 | 原生 EDIT/STATIC 无 `WM_CTLCOLOR`/暗色主题（E25） | 深色下白底输入框/标签会直接违背“边角割裂比没做更差”（AGENTS.md §1.5） |
| **G. 高对比度/文本缩放不跟随** | 高对比度主题或 Win11 文本缩放 225% | 中 | 0 行（E6/E25） | 正文可主张“阅读器自带配色”，chrome 必须跟随；文本缩放需读系统比例 |
| **H. 部署缺 VC++ 运行库** | 干净 Win10 老机器 | 低中 | 未开 crt-static（E10/E28） | 一行 `+crt-static` 或随包 vcruntime；易修但易忘 |
| **I. windows-rs 升级踩坑** | 想修 COM/UIA 缺陷时升级 | 中 | 固定 0.101.0（E12） | 101 有破坏性变更（Rust 1.85、`'static+Send+Sync`、VARIANT drop）；需专门升级窗口 |

**不可接受缺陷判定**：A（无障碍）与 B（条漫空白）属于不能带进终局的级别；C（不可自动化视觉验证）属于会持续制造 A/B 类事故的**元缺陷**。

---

## 4. 与 StackView 项目事实的逐项匹配

**4.1 150% DPI（本机 144）** —— 匹配良好。PMv2 + `WM_DPICHANGED` + `AdjustWindowRectExForDpi` + HFONT 重建/下发都到位（E26），与 AGENTS.md §7 纪律一致。风险：仅单屏 144 验证；跨屏 100%↔200% 拖动、`WM_DPICHANGED_AFTERPARENT`、非客户区自绘未见证据。官方明确“框架不自动缩放、应用自己负责”（E8），意味着这是**永久自担**能力。

**4.2 中文/日文 IME** —— 部分成立。强项：EDIT 是原生 Unicode 控件，`ImmSetCompositionWindow`/`ImmSetCandidateWindow` 已接（E27）。弱项：自测是设值-回读自证 + WM_CHAR 注入，**不是真实 IME 组合**；IMM32 是旧路径，TSF 设备无关且含笔/语音（E9）。若将来要做自绘搜索框或自绘输入，需从零处理 `WM_IME_COMPOSITION`/`WM_IME_STARTCOMPOSITION` + 候选窗坐标 + 150% DPI 换算，成本陡增。

**4.3 长图切片与内存** —— 设计正确（2048 源像素窗口 + 64MiB 预算 + LRU + 无整图入显存），实测 5/5、150/150；但**显示层未验证**且已出现空白（E30）。缓存峰值 63.78/64MiB 说明**预算已顶格**：将来加封面网格、缩略图、预取任何一项都会立刻进入 LRU 抖动区。这是“内存达标”背后的隐藏债——**达标是靠卡在极限上达成的**。

**4.4 <=80MB 内存目标** —— 63.3MB（硬件）/47.1MB（软件）达标，但属空载单场景。缺失：5 张长图连续滚动 + 章节切换 + 搜索 + 书架封面同时存活、连续 10 分钟翻页的 WorkingSet 曲线、Private Bytes（提交内存）与 GDI/USER 对象计数。**建议补“峰值/长期”两个口径，否则 63MB 只是瞬时快照。**

**4.5 UIA 无障碍** —— 结构性缺口（0 行 provider，E25）+ 环境性阻断（26300，E15–E18）。关键判断：**不能把本机 UIA 空树当作任何路线（含 WinUI3）的判据**，因为对照实验证明纯标准控件窗口同样为空；但也**不能因此把 a11y 记为“环境问题已豁免”**——provider 一行没写是**独立于环境的事实**。两者必须分开记账。

**4.6 自包含部署** —— 相对 WinUI3 是显著优势：无 Windows App Runtime、无 148 文件自包含目录、无 merged manifest 946 个 activatableClass、无 PRI 资源。唯一欠账是 crt-static（E10/E28）。此维度 Win32 明显胜出。

**4.7 AI 独立开发与调试** —— 最大结构性风险，且已被现实证明：10,425 行自绘、main.rs 3,974 行单文件、无布局引擎/无组件库/无设计器/无热重载；调试只能靠 trace + 截图，而**截图本身正在被骗**（条漫空白）。等价于：AI 需同时扮演 UI 框架作者、a11y provider 作者、IME 专家、D2D 专家。这应直接压低 20 分权重上的评分。

**4.8 视觉一致性与“割裂”红线** —— 自绘保证“自己的构形”，但 D2D 画布 + 原生 EDIT/STATIC/OWNERDRAW 混排是割裂高发区：字体（DWrite 文楷 vs GDI 字体）、圆角、暗色、高对比度、焦点环、动画节奏各走一套。当前深色模式下原生控件无人管，正好命中用户“边角割裂比没做更差”的原话。

---

## 5. 对另一角色/官方宣称的待交叉验证点

1. **“WinUI3 的 UIA 天然更好”未成立**。对方 spike 自己在 `window_shown` 后得到 `FromHandle` 根为空、`Descendants=0`（且只调了 Win32 `ShowWindow` 未调 `Window.Activate()`）。请用**完全相同的** `tools/verify_win_uia.ps1`、同一 build 26300、同一 DPI 复测，并用 Inspect.exe / Accessibility Insights 三方对照。若 WinUI3 同环境同样为 0，则“可验证性”不能记作 WinUI3 优势——这 15 分要在所有路线上同时扣。
2. **C++/WinRT WinUI3 约 10 秒崩溃 0xC000027B / P7=0x80004005 E_FAIL**：请给出“是否缺 PRI/资源”的一手证据（WER、ETW、XAML 诊断）。解释清楚前，“WinUI3 能稳定跑”不成立；若根因是自包含初始化不完整，属可修但仍需证据。
3. **“dotnet build 23.5s、0 warning 0 error”是 hello-world 级**。请补：含 `ListView` 虚拟化 + 中文排版 + 自绘封面 + 图片解码的真实页面首次/增量构建耗时，以及启动到首帧耗时。
4. **内存没有同口径数据**：请给 WinUI3 self-contained 空窗的空闲 WorkingSet / Private Bytes（Release、同 DPI、无调试器），再与 63.3/47.1MB 对比。
5. **自绘画布在 WinUI3 里同样要写 AutomationPeer**：`SwapChainPanel`/自绘阅读区不是标准控件，a11y 不会免费；请对方明确长图阅读画布的无障碍与文本选择方案。
6. **热重载可用性**：本机无 Visual Studio，仅 dotnet CLI。请实测 XAML 热重载是否可用；否则“XAML 改 UI 更快”在本项目不成立。
7. **“MSIX/打包更现代”**：packaged 部署引入签名、安装位置、更新通道，与绿色版冲突；请给出非打包（`WindowsPackageType=None`）下的完整依赖清单与冷启动时间。
8. **对建设者“接 AccessKit 就完事”的反驳待验**：AccessKit 只解决传输层，节点语义仍需自建（E21/E22）；请对方给“接 AccessKit 后 Narrator 能读出书架第 3 本书名”的可复现步骤，而非“已接入”。

---

## 6. 证据缺口与置信度

| # | 缺口 | 影响 | 置信度 |
|---|---|---|---|
| G1 | **GitHub issue 正文未取到**：github.com 直连超时、GitHub API 403（rate limit）、r.jina.ai 超时。FlaUI #748 / Hybrid-Computer-Use #9 / WinAppDriver #1550 只有搜索摘要（标题、状态、作者、创建日期、首句） | 无法确认复现步骤、官方回应、是否已被上游修复 | **中**（方向可信，细节未核） |
| G2 | **未检索到微软官方对 Win11 build 26300 UIA 回归的 known issue** | 无法判定空树是 OS 回归、本机环境、还是桥接注册缺失 | **低** |
| G3 | **未实测 Narrator/NVDA**（不擅自启动屏幕阅读器改变用户环境） | a11y 失败严重性属推断 | 中（0 行 provider 是硬事实） |
| G4 | **未实测真实微软拼音/日文 IME 端到端**（需交互式会话，可能干扰用户输入法状态） | “IME 21/21”的真实覆盖度只能从代码读出边界 | 中高（代码证据充分） |
| G5 | **未拿到 WinAppDriver 官方“维护模式”一手页面** | 只能以 issue 长期 open + 第三方文章论证 | 中 |
| G6 | **GitHub Actions `windows-latest` 能否跑 GUI/IME 自测**：未获一手说明 | 影响“CI 可验证性”结论 | **低**（[推断] 为非交互会话，建议用一次真实 run 验证） |
| G7 | **`0.101.0` 与 release `101` 的精确对应关系**未核实（发布说明只写 All crates now share the same version） | 升级成本估算偏保守 | 低 |
| G8 | **未独立复跑性能**：63.3/47.1MB 与 p95 数值引自主代理实测 | 数值未经我二次确认 | 中（项目内 trace 自洽） |
| G9 | **未核 `crates/stackview-core` 行数/测试数**（超出本路线专项范围） | 不影响本报告结论 | — |

**置信度总评**：路线级结论（性能达标、无障碍结构性缺失、D2D/触控/深色/高对比 0 实现、CI 未覆盖 GUI、条漫空白未定因）为**高**；“26300 是否为 OS 级 UIA 回归”为**低**；“升级成本”为**低**。

---

## 7. 给主代理的三个前置 Gate（核心主张）

> 我不主张放弃 Win32；我主张**在把它定为终局前，先证明它能被验证**。以下三条不过，任何“Win32 已达标”的结论都不应写进 ADR。

- **G1 无障碍 Gate**：接入 AccessKit 或自写 `IRawElementProviderSimple/Fragment`；硬验收 = Narrator 能读出「书架第 N 本书：《书名》」与「正文第 N 段：…」；且该验收能在**至少一台非 26300 环境**跑通（本机 26300 只能作为“不通过不算失败”的排除项）。
- **G2 像素 Gate**：自建截图基线 + 区域差异阈值；覆盖 书架 / 小说 / 页漫 / 条漫 × 100% 与 150% DPI 共 8 张基线；**条漫空白必须先把 bug 变成红灯测试再修**。
- **G3 恢复 Gate**：注入 `D2DERR_RECREATE_TARGET`（RDP 断连或强制 TDR）后自动重建 target + 清缓存 + 重绘，且截图为非空白；并把“缓存饱和（>95% 预算）时连续滚动 30 秒”加入稳定性验收。

三条 Gate 工程量都不大，但它们决定这条路线到底是“已经能用”还是“看起来能用”。

---

*本报告为反方独立取证，未与建设者角色交换内容；代码行号基于 2026-12-25 09:35 提交 `36f7cc1` 之后的工作区状态（含未提交改动），主代理合并前请以最终提交为准。*
