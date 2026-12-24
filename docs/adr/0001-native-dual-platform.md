# ADR-0001：Windows + Android 双原生架构

> 注：本 ADR 的技术栈决定（Rust 内核 + Win32/Direct2D/DirectWrite + Compose）仍有效；产品定位、命名、源模型与阅读路径已由 [ADR-0002](0002-stackview-novel-pivot.md) 修订。

- 状态：**已接受**（2026-12-24）
- 范围：漫栈 MangaStack v1，Windows + Android，无 iOS / Web 目标
- 决策依据：[框架选型复核](../research/framework-comparison.md)、[多源适配契约](../research/source-contract.md)、[体验版图](../research/experience-landscape.md)、[体验宪章](../product/experience-charter.md)
- 说明：当前仓库是 **M0 技术验证骨架**，尚未实现可用的漫画阅读；截图中的界面与标记仅为路线验证壳，不是最终 UI / Logo。

## 1. 背景与优先级

用户对产品的要求按顺序是：**flash、lite、占用低、美学设计好、体验好**；偏好「原生、硬核」，愿意为性能使用 Win32 级原生技术，也明确表示不怕周期长、复杂，要求把搜索、漫画展示、收藏、阅读等每个体验做扎实，创新优先，Logo 要让人第一眼喜欢。

因此本轮**推翻默认 Flutter 的初稿倾向**：不能为了省工程成本，把一个自绘 UI 引擎放进用户每天要打开很多次的阅读器。工程成本在权重里只占 10%，原生体验、启动、内存和操作手感才是主目标。

非目标（v1）：iOS、Web、社交/评论、云账户与云同步、自建内容托管、远程源商店、内嵌浏览器、Windows 版小程序运行时。具体源的准入与合规边界见 source-contract。

## 2. 决策

### 2.1 技术栈

| 层 | 选型 | 说明 |
|---|---|---|
| Windows UI | **Rust + Win32 + Direct2D 1.1 + DirectWrite**（`windows` crate 0.101） | 原生 HWND、消息循环、逐显示器 DPI v2、Direct2D 自绘阅读画布；可编辑文本用 Win32 EDIT/RichEdit，不自己实现 IME/TSF |
| Android UI | **Kotlin 2.3 + Jetpack Compose + Material 3** | 系统 IME、TalkBack/semantics、预测性返回；R8 / Baseline Profile 成为后续门槛 |
| 共享内核 | **Rust 1.100.1，edition 2024，tokio** | 领域模型、源适配、HTTP、限流、缓存、SQLite、图片变换与无头集成测试都在这里；UI 不解析上游数据 |
| Windows ↔ 内核 | 同进程，直接链接 `mangastack-core` | 无 FFI / 无 JVM / 无 WebView；窗口线程不阻塞，异步任务由内核 worker 执行 |
| Android ↔ 内核 | **手写薄 JNI（`jni` 0.21）** | 只有动词与 DTO 跨边界，不暴露 Rust 对象图；不走 JNA、不加载任意脚本。等 M2 接口稳定后先走 JNI；UniFFI 只作备选 |
| 网络 | `reqwest` + `rustls`（M2 接入） | 全应用一个出网层：超时、重试预算、限流、熔断、镜像选择、原始响应缓存；禁止在适配器里各自建客户端 |
| 数据 | **rusqlite（bundled SQLite，WAL）** | 用户库（书架/进度/历史/设置）与缓存索引分库；图片只落文件，不进 BLOB；迁移用 `PRAGMA user_version` |
| 图像变换 | 纯 Rust，确定性、无 I/O | 第一批：栗子 v7 xorshift32（seed u32、逻辑右移、按响应头）；未知 transform 一律失败关闭 |
| 构建 | Cargo workspace + Gradle（wrapper 9.1.0）/ AGP 9.0.1 | 版本钉在 `Cargo.lock`、`gradle/wrapper`、`rust-toolchain.toml`；Java 17；Android compile/target SDK 36、minSdk 24 |
| 发布 | Android：按 ABI 的 APK/AAB（arm64-v8a 主，x86_64 仅调试 emulator）；Windows：先绿色目录，随后签名安装器 | Release 必须 strip / LTO / R8；性能只用 Release 测 |

### 2.2 为什么不选其他方案

| 方案 | 否决原因（按当前权重） |
|---|---|
| **Flutter 3.50.4** | 单代码库、好看、交付快，这是真的；但 Windows 自绘引擎的原生感靠模拟，3.47 起 Impeller 的启动/内存第三方基准互相冲突，不能拿旧 0.26s 当承诺。Dart 引擎、Canvas 文本层与原系统控件仍是另一层。**保留为唯一成本回退**：仅当 Win32 的 IME/UIA 门槛过不了且 WinUI 3 也失败、并且同机实测 Flutter 达标时重开 |
| **Compose Multiplatform / KMP 桌面** | Windows 侧仍是 JVM + Skiko（约 399MB 内存量级、1.3s 启动的第三方基准），与「低占用、启动快、硬核原生」直接冲突；Android 原生 Compose 保留 |
| **Tauri 2 / Electron + Capacitor** | WebView/Chromium 是另一层浏览器运行时；启动、内存、原生感都输，且离线大图/长条控制更绕。不进入发布物 |
| **React Native Windows** | 包体大（约 200MB 量级）、Windows 生态和版本滞后；Hermes 计算也非优势 |
| **纯双端分立、不共享内核** | 两套网络/缓存/数据库/解析会导致数据串源与长期双修。保留「双原生 UI」，但所有取数、解析、缓存只在 Rust 内核实现一次 |

### 2.3 与框架复核文档的差异

复核文档建议 Windows 界面可用 C++20 + Win32，以获取 COM/TSF/UIA 示例优势。本 ADR 选择 **Rust + windows-rs 直接调 Win32/Direct2D**：
- Windows 端不作为独立 FFI 边界，内核与界面同语言直接链接，少一层 C ABI 维护；
- 可编辑文本仍走原生 EDIT/RichEdit，所以不需要在 Rust 里重写 IME；所需 UIA COM 接口用 windows-rs 实现；
- 若 P0 发现 Rust 侧 TSF/UIA 集成成本不可接受，按预案切 **WinUI 3 Shell**（内核不变），而不是直接退回 Flutter。

Android 桥选择手写薄 JNI 而不是 UniFFI：不引入 JNA，APK 更小、边界更透明。代价是 DTO 要手动对齐，靠契约测试约束。

## 3. 架构

```text
 Windows 原生壳                         Android 原生壳
 Win32 / Direct2D / DirectWrite         Kotlin / Jetpack Compose
         │                                      │ 薄 JNI（动词 + DTO）
         └──────────────┬───────────────────────┘
                        ▼
              mangastack-core（Rust）
  SourceRegistry → SourceRuntime → FetchBroker → reqwest/rustls
        │                │              └ 重试/限流/熔断/镜像
        │                ├─ PageListCache / ImagePipeline / transforms
        │                └─ SQLite（用户库 + 缓存索引，单写者）
        └─ 领域模型 / 错误语义 / 无头测试
```

### 3.1 目录与依赖规则

```text
apps/windows/                  Rust + Win32 壳；只调用内核命令，不解析源站
apps/android/                  Kotlin + Compose；Gradle wrapper 已固定
crates/stackview-core/        当前：M0 种子（APP_ID、v7 transform + 单测）
crates/stackview-jni/         Android 薄桥（appId/coreVersion 探针）
docs/adr/                      架构决策记录（本文件）
docs/research/                 选型、源契约、体验与品牌研究
docs/product/                  体验原则、任务流、设计系统
docs/assets/                   M0 实测截图
tools/                         仅开发脚本（窗口截图、验证），不进入发布物
```

**进入 M2 时**按 source-contract 把 `mangastack-core` 拆出 `domain / source-api / source-builtin / runtime / image` 等 crate；不预建空壳。依赖图必须满足：适配器只依赖 `source-api` 与领域类型，禁止出现 `reqwest`、`rusqlite`、UI 依赖；仅 runtime 出网、写库。

### 3.2 跨端命令与状态

- 内核公开「动词」：search、discover、detail、chapters、pages、ensurePage、saveProgress、library 操作、clearCache 等；返回版本化 DTO 与结构化错误。
- UI 线程：Windows 消息线程 / Android main 线程，绝不执行网络、SQLite 长查询或图片解码。
- Windows：核心 worker 在后台执行，完成后用消息唤醒窗口并重绘；Android：Kotlin 在 `Dispatchers.IO` 调 JNI，结果回 `StateFlow`。
- 取消：每个请求有 `job_id`；离开页面/切章即取消未开始任务，不允许旧请求回写覆盖新状态。

### 3.3 关键取数与缓存策略

- **搜索**：本地优先（书架/历史命中即时显示），远端启用源渐进返回；源独立超时，某一源失败不清空其他源；结果保留来源标签，不因同名自动合并。
- **预读窗口**：默认只预读前方 **4 页**，连续平稳阅读可扩到 **8 页**，绝对上限 **12 页**；当前页优先、可取消；全话自动下载不是默认行为（默认值相对 source-contract D7 的 12 页做了收敛，以实测/限流为准）。
- **限速与退避**：全应用图片调度共享；请求启动最小间隔 280ms；限流信号冷却 5s → 15s → 30s；重试有预算与抖动；403/登录/未解锁不伪装重试。
- **图片缓存**：默认上限 500 MiB，按 LRU 淘汰；按书/章目录组织，清缓存不伤书架与阅读进度；原子写入+校验；章节页列表缓存与最终图片缓存分开。
- **内存**：阅读器图片缓存目标 ≤64 MiB 级；按显示宽度采样，长条（过高）分块解码；列表虚拟化，只保留可见窗口；离页释放。
- **数据**：`library`、`reading_progress`、`history`、`settings` 在用户库；`chapter_pages_cache`、`image_cache_index` 在缓存库；清除缓存不能删进度。

### 3.4 原生输入 / 无障碍硬规则

1. **不自绘可编辑文本**：搜索、源地址、登录、设置等所有输入一律用 Win32 EDIT/RichEdit（或必要时 WinUI 3 TextBox）。Direct2D 只画只读标签、封面、列表与阅读器。
2. 自绘交互控件必须暴露 UIA（name/role/invoke 等）；工作路径必须能用纯键盘完成，Narrator/NVDA 可读。
3. 系统文件选择器、菜单、消息框用原生；不自造文件选择器。
4. Windows 快捷键：Ctrl+K 搜索；阅读器 PageUp/PageDown/空格/方向键、Esc 退出，Ctrl+0 适合宽度；Tab 顺序与焦点环清楚。
5. Android 用系统 IME、语义树、预测性返回；不拦系统手势；触控目标 ≥ 44dp。

## 4. 体验设计先于成品 UI

「能跑」不等于「好读」。UI 设计以 [体验版图](../research/experience-landscape.md) 与 [体验宪章](../product/experience-charter.md) 为准，先做任务级原型再写完整界面：
- 关键任务：首次打开 → 搜索 → 判断结果 → 详情/目录 → 入栈 → 继续读 → 翻页/切章 → 清缓存；每步定义「最快路径、反馈、失败出口」。
- 每个交互都要回答：为何更快（flash）、更轻（lite / 内存）、更美、下一次是否更顺手；不得拿动效拖慢操作。
- **Flash**：缓存/本地数据首帧即显示，不用全屏 spinner；乐观更新 + 可撤销；进入阅读器不等网络。
- **Lite**：只引入必要依赖；不做无意义阴影与浮层；启动路径不碰磁盘扫描/网络；后台任务可取消。
- **Aesthetic**：暖纸、墨色、单一柿橙强调色；字体与留白优先；动效 120–220ms、尊重减少动态效果。
- **Surprise**：第一眼（Logo/启动）和关键小瞬间（首次入栈、章节读完、离线可用）要有记忆点，但不打断、不喧宾夺主。

M0 页面只用同一组颜色/logo 占位来证明壳能渲染；**最终界面、Logo、图标与动效尚未定稿**，待品牌探索与原型评审后替换。

## 5. 性能门槛（P0，Release 实测后才算数）

| 指标 | 目标（Windows） | 目标（Android） | 当前 M0 |
|---|---:|---:|---|
| 冷启动至首帧可交互 p50 | ≤ 400ms | TTID ≤ 150ms | 未测（窗口出现约 0.05–0.08s，不等同于可交互） |
| 温启动 p50 | ≤ 200ms | — | 未测 |
| 空闲内存 | ≤ 80MB Working Set | PSS ≤ 100MB | **Win 115.6MB WS / 123.2MB private（5s 后），未达标** |
| 浏览峰值 | ≤ 250MB | PSS ≤ 300MB | 未测 |
| 发布体积 | ≤ 15MB 安装包 | ≤ 12MB arm64 APK | Win exe 167,936B（不含系统 DLL）；Android debug APK 12.78MB（含 JNI `.so`） |
| 滚动 | ≥ 95% 帧 ≤ 16.7ms | 同左 | 未测 |
| 数据 | 1 万条本地搜索 p95 ≤ 20ms | 同左 | 未测 |
| 输入/无障碍 | 3 种 IME + Narrator/NVDA + 纯键盘 | TalkBack + IME | 未做（最高风险） |

**Gate 0（先于源与完整 UI）**：① Win32 原生 EDIT 中文/日文输入 + 候选窗 + 光标/退格 + 纯键盘 + UIA；② Rust JNI 最小调用在真机/模拟器上跑通；③ 139 页长话 + 5 张长条图的解码/滚动/内存；④ 定位 M0 的 115MB 内存来源并压到门槛或解释并重定预算。任何一项失败：先按 `§6` 回退，不要带着已知不可用继续堆功能。

**内存实测说明**：115.6MB 是 1800×1200（150% 显示缩放）M0 壳、启动 5 秒后的数值（`Get-Process` WorkingSet64 / PrivateMemorySize64），未做 D2D/DirectWrite 基线拆分；可能是图形运行时/字体/渲染目标基数，而不是泄漏。下一轮用空窗基线与 D2D 单步开关定位。未定位前不宣布「占用低」已达成。

## 6. 风险与回退条件

| 风险 | 应对 | 何时回退 |
|---|---|---|
| Win32 中文输入 / 无障碍 | 原生 EDIT/RichEdit；P0 用微软拼音、搜狗、日文 IME + Narrator/NVDA/纯键盘验收 | 原生控件路线仍过不了 → WinUI 3 Shell；再不行且同机 Flutter 实测达标才回退 Flutter |
| 双 UI 维护量 | 设计 token/行为验收共享，内核 70–90% 复用 | 双端修复成本长期 >2× 且无法收敛 → 重估 UI 层 |
| Rust ↔ Android 桥 | 薄 JNI、命令级测试、最小探针先跑通 | M2 前真机/模拟器调不通 → 换 UniFFI 或 C ABI，仍不通则降级/重估 |
| 长图 OOM / 限流 | 视口采样、分块、LRU、预读窗口/限速/退避；139 页长话压测 | 压测峰值超预算且一周内不可修 → 调整解码/分块或渲染方案 |
| 源站变化 / 合规 | 适配器隔离 + 契约测试；只接经评审的源；不绕过登录/付费/DRM | 单源失效只下线该源，不破坏本地书架/进度 |

## 7. 里程碑

- **M0 技术路线与可验证骨架（本轮）**：选型 ADR；Windows/Android 壳可编译、可截屏；Rust 内核 v7 transform + 单测；双端截图/验证记录。
- **M1 体验与品牌设计（进行中）**：体验版图研究；体验宪章；关键任务流原型；Logo 3 方向与选型；设计 token / 组件规范；Win32 输入/UIA P0 spike。
- **M2 内核与首个完整闭环**：领域模型/DB/缓存/拉取/适配器；Windows 端到端（搜索→详情→目录→阅读→进度）；Android JNI + 同等闭环。
- **M3 体验成型**：书架/收藏/历史/设置/缓存；搜索流式结果；键盘与传统手势；空态/错误态/离线态；无障碍。
- **M4 压测与发布**：长话/长图/大书架压测；内存定位与优化；安装包、签名、基准与发布说明。

## 8. M0 实测记录（2026-12-24）

| 检查 | 结果 |
|---|---|
| `cargo test -p mangastack-core` | 5 passed（v7 已知密钥流、参考向量、可逆/边界、seed=0） |
| `cargo build --release -p stackview-windows` | 成功；`target/release/MangaStack.exe` 167,936 bytes |
| Windows 渲染 | PrintWindow 1800×1200（150% DPI）自检通过；窗口在启动轮询中约 0.05–0.08s 出现 |
| Windows 内存（5s 后） | WorkingSet 115.6MB / Private 123.2MB —— 未达 80MB 门槛，待定位 |
| Windows 实测真实 v7 对（仅本地、未入库） | 148,614 字节逐字节一致（前 65,536 字节解密；属于外部验证，不随仓库分发图片） |
| Android `:app:assembleDebug` | 成功；APK **12,782,952 bytes**（含 JNI `.so`）；88s（首次 13m 02s 含依赖下载） |
| Android 运行时/UI 走查 | **已在魅族 17（Android 13, arm64, 1080×2340/440dpi）实机安装并冷启动**；M0 顶部/底部截图见下 |
| Rust ↔ Android JNI | 宿主机 `cargo check` 通过；`cargo ndk` 构建 arm64-v8a **465,016 B**、x86_64 **444,440 B**；真机页面显示 `Rust 核心已连接 · v0.1.0 · app.stackview.reader`，APK 内符号/库均已核对 |
| Android Debug 基线 | 冷启 `am start -W TotalTime` 三次 1046 / 802 / 777 ms（Debug，含 adb 启动开销，非 TTID）；静止 PSS 108,044 KB（Debug）。Release 与 Macrobenchmark 仍待做 |
| Flutter SDK | 仅用于选型对照，未进入工程；不随应用发布 |

M0 截图：[Windows M0 技术验证壳](../assets/m0-windows.png) · [Android M0 顶部](../assets/m0-android.png) · [Android M0 下滑后（Rust 核心已连接）](../assets/m0-android-bottom.png)。

## 9. 后果与下次复核

- 接受两套 UI 与 Rust+NDK+JNI 的工程复杂度；以内核单一来源、设计 token、同构命令/验收矩阵抵消。
- 下次复核时间点：M1 体验原型 + Gate 0 实测完成后；若 Win32 输入/无障碍或 115MB 内存不能过门槛，重开本 ADR。
- 设计系统与体验决策将以独立文档追加，不因本案已定而冻结。
