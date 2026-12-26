# 栈View StackView 路线图（M 里程碑制 · 漫画 50% / 小说 50%）

> **现行唯一路线图（2026-12-25 起）**。架构与路线重设计依据见 [ADR-0003](adr/0003-dual-content-m-roadmap-and-target-architecture.md)，理念与硬约束见 [AGENTS.md](../AGENTS.md)。
> 旧 N1–N4 编号与「第 N 轮」推进编号自本日起停用（映射见 ADR-0003 §5，原文完整保留在文末「历史附录」）。
> **验收原则**：用户明确「不赶进程，要达到完美」「路线有问题可以再设计」。所有退出标准为**二元硬门**——未全部用实测证据满足，就留在当前里程碑/子项继续修，不往下盖楼。

> **工程流程**：日常开发/门禁/发布/复盘见 [docs/process/README.md](process/README.md)；2026-12-25 双端技术栈审计的独立报告与运行时证据见 [docs/audit/2026-12-25-stack](audit/2026-12-25-stack/README.md)。

> **验证环境口径（2026-12-25 用户指令）**：主验证环境固定为 **Android Studio Emulator（AVD `stackview_api36`）**；第三方模拟器（MuMu / Nox / LDPlayer / BlueStacks / MEmu）**仅作辅助**，本文件历史 Gate 中的 MuMu 证据一律视为 **auxiliary**，不等价于 AVD 或真机结论。任何 UI / 性能 / 兼容性结论必须标注验证环境。策略见 [docs/process/android-emulator-policy.md](process/android-emulator-policy.md)。

## 当前位置

- **已完成**：**M0**（技术骨架）；**M1 探索使命收口**（Logo A「破格 OFF-GRID」、霞鹜文楷、纸白/19+19/五预设/羊皮纸/书边、内联菜单 200/300ms、五卡翻页选择器、小说 PTQ 全量仿真与跨章同动画）。
- **明确非终态**：`PrototypeApp.kt`（`ui.prototype`，170 KB 单文件、`remember` 内存真源）、`paint::PrototypeState`（Windows 硬编码假数据）是 **M1 探索脚手架，不是最终架构**，自即日起**冻结新功能与新增状态**，按 M2 计划迁移退役。
- **已完成子项**：**M2.0**（内核与 DB/导入底座）、**M2.1**（Android 分包与小说/漫画双阅读器、DB 书架，主入口已切到 `StackViewApp`）——均于 2026-12-25 二元退出标准全过，证据见下节。
- **已完成子项**：**M2.2**（Windows 原生双阅读器 + Gate 0 三项清账：IME/键盘 self-test、长话+长条图 bench、UIA provider、内存红线修订后达标）——2026-12-25 过二元 Gate。
- **当前下一子项**：**M2.3（壳层 P0 成型与原型脚手架彻底退役，各 50%）**——完成后依次推进 **M2.4 在线双轨发现首页**（首页在线发现的定位修订见 [ADR-0004](adr/0004-home-discovery-and-source-access.md)：用户 2026-12-25 已明确将首页在线推荐/榜单纳入产品要求，覆盖旧「M2 前一律不做在线请求」约束；M3 仍负责完整在线书源执行与图源规则执行引擎）。

## M0–M4 总路线（漫画 50% / 小说 50%）

| 里程碑 | 状态 | 小说 50% | 漫画 50% | 二元出口硬门 |
|---|---|---|---|---|
| **M0 技术骨架** | ✅ 完成 | Win32/Compose 壳可编译运行 | 同左 + Rust v7 transform 单测 | 双端壳 + JNI 探针跑通 |
| **M1 视觉与交互探索** | ✅ 收口（代码为脚手架） | 小说阅读视觉/菜单/翻页/PTQ 仿真与跨章连续性、排版与字体基线 | 双内容定位、M1 封面书架语言、Text/Image 双轨源模型（静态） | 设计资产与规范落盘；Gate 0 欠账显式转 M2.2 |
| **M2 目标架构与本地闭环** | 🚧 **当前** | 书架/进度/书签/设置入 Rust DB；`char_offset` 精确恢复；Android/Windows 正式小说阅读器 | CBZ/ZIP 与图片目录导入；Android/Windows 原生漫画阅读器（页漫+条漫）从 0 到完美 | M2.0–M2.3 全过 + Gate 0 全清 + 双端双内容杀进程原位恢复 + 清缓存不丢进度与本地书 |
| **M3 在线源闭环与生态** | ⏳ 未开始 | Text 声明式规则执行、流式搜索→详情→目录→正文→进度；EPUB/DOCX | Image 图源独立轨搜索与页清单/图片缓存/离线；漫画型 EPUB；两轨绝不串流 | 各轨 ≥1 条公开/授权源 `live_tested` 全链通；超时/限流/部分失败不丢进度；JS 沙箱未过安全门不开 |
| **M4 极致打磨与发布** | ⏳ 未开始 | 10 万字单章、万章目录、200% 缩放、读屏全路径 | 长条巨图、千页大章、快速翻页内存峰值压测 | Release 性能预算全达标；许可/商标/签名/安装包完备 |

## M2 执行计划与验收追踪
### M2.0 · 内核契约、持久化与本地漫画导入底座（✅ 已完成并过 Gate）

**性质**：双轨共享内核底座（50/50 共同投入；导入域小说/漫画各自完整实现）。**注意**：本子项交付的是 Rust 内核与桥；主书架/阅读 UI 目前仍在旧原型内存路径运行，UI 接 DB 属于 **M2.1**。

- [x] `domain`：`ContentKind(Text|Image)`、`Locator(CharOffset | PageOffset{page_index,page_ratio})`、书架/章节/进度/书签 DTO 与跨类型防呆校验。
- [x] `storage`：`rusqlite` bundled + WAL + 外键 + `user_version` 事务迁移；`library.db`（用户库）与 `cache.db`（缓存库）分离；导入事务回滚；清缓存只清缓存。
- [x] `local_comic`：CBZ/ZIP 流式安全解包（Zip Slip、条目/体积/压缩比上限、真实字节封顶拷贝）、自然排序、staging 目录 + RAII PublishGuard 原子发布回滚；图片文件夹只读引用导入（不复制原图）。
- [x] `command` + `CoreEngine`：typed Rust API + `v:1` JSON 信封动词路由；Android 新增 `NativeCore.invoke(String)` 与 `core/bridge/CoreBridge.kt`（IO 协程预热，不阻塞 UI 线程）；旧 `importTxt` 保留兼容。
- [x] **M2.0 Gate（3/3 实测通过，2026-12-25）**。

**M2.0 实测证据**：

1. **Rust 测试**：`cargo test -p stackview-core` → **45 passed / 0 failed**（原 26 项无回归 + 新增 19 项），编译零警告。覆盖：字符偏移/页比例边界与跨类型 Locator 拒绝、关库重开进度仍在、清缓存不动用户库与书签、外键级联删除、高版本 schema 安全拒绝、Zip Slip（`../`、绝对路径、盘符）拦截且 staging 清空、路径安全检查先于隐藏文件过滤、自然排序（`2 < 02 < 10`、中文数字）、压缩比/体积策略与真实字节封顶拷贝防 header 造假、多目录 CBZ 分章、文件夹导入只读、重导入失败保留旧书/进度/页文件且无 tmp/bak 残留、伪造 `asset_dir` 不越界删目录、`PublishGuard` 未提交 Drop 恢复旧版本。（注：本机 minimal 工具链未装 clippy 组件，未运行 clippy，不冒充跑过。）
2. **交叉编译与 Windows 回归**：`cargo ndk -t arm64-v8a -t x86_64` 成功，两 ABI `libstackview_core.so` 已更新（含内置 SQLite）；`cargo check -p stackview-windows` 通过（M2.2 才改 Windows UI）。`gradlew :app:assembleDebug` 通过。
3. **MuMu 真机/模拟器环境实测**（`127.0.0.1:16384`，Android 15，未触碰真机）：
### M2.1 · Android 分包重构与双阅读器接真内核（小说 50% / 漫画 50%）——✅ 已完成并过 Gate（2026-12-25）

- **小说 50%**：
  - [x] 正式小说阅读器 `feature/reader/text`（`TextReaderScreen` / `TextReaderViewModel`）：
    - `paginateChapterText` 让每行 `start` 直接记录它在数据库 `content_text` 中的真实字符下标（去掉缩进前缀与眉题偏移干扰），进度唯一真源为 `anchorCharOffset`；字号/间距/边距改动重分页后按 `TextAnchor.pageIndexForCharOffset` 回原句所在页，**不跳章首、不用百分比反推**。
    - 翻页模式：mode 0 为全量移植 **PTQFlipper**（`PtqPageTurn.kt`，保留 6 shadow path / mesh / 状态机与**虚拟邻章页表跨章同动画**、边缘点击在章界走 PTQ 动画），mode 1–4（左右覆盖 / 上下滑动 / 无动效 / 平移）走新的 `NonPtqPageTurn`（同样用邻章虚拟页做跨章过渡）。
    - M1 视觉与交互资产完整迁入：霞鹜文楷/宋/黑、纸白/羊皮纸/米灰/护眼绿/夜墨五预设、19+19 独立色盘与自动配字色、纸页边缘（全幅贴边）、内联菜单 200ms 进出 / 300ms 内切、五卡贴底翻页选择器、亮度/系统亮度、护眼悬浮滤镜（设置持久化）、音量键（独立 `VolumeKeyTurnGate`）。
    - 进度、阅读样式（`BookStyle` JSON）、护眼参数、书签全部写入 Rust `library.db`（样式即时生效 + 200ms 防抖写库 + 退出非阻塞刷写）。注意：当前阅读样式为**全局持久化**，「按书独立覆盖」列入 M2.3。
- **漫画 50%**：
  - [x] 正式漫画阅读器 `feature/reader/comic`：页漫全书扁平页序 `HorizontalPager`（跨章相邻页滑动，零组件重建）+ 双击缩放/拖拽；条漫连续 `LazyColumn` + 自研朱点章缝卡 + 左右侧整屏翻屏；14,000px 长图 2048px 窗口 `BitmapRegionDecoder` / `ImageDecoder` 切片 + 64 MiB 字节 LRU（ARGB_8888 保色彩）；页漫 ↔ 条漫切换锚点精确保留；模式与夜墨底色持久化。进正式主书架后实测通过。
- **书架与数据层**：
  - [x] `data/LibraryRepository` 统一走 `NativeCore.invoke`（IO 协程 + `CoreBridge` 初始化保护）；SAF 流式导入 TXT / CBZ / `DocumentsContract` 目录树（64KB 缓冲、持久 URI 读权限、临时文件清理、原文件只读）。内核新增 `import.stagedFiles`（平台流式落盘后由 Rust 校验/自然排序分章/原子发布/写库，共用 RAII `PublishGuard` 回滚）、`library.list` 一次带 `progress` 映射、CBZ 导入支持 SAF `source_key` 与真实标题。
  - [x] `feature/library` 书架（`LibraryScreen` / `LibraryViewModel`）：Logo A 品牌头、50/50 计数（小说 N · 漫画 M）、自研「页签滑轨」筛选（全部/小说/漫画 + 朱色出格小方点滑块）、跨类型「继续读」大卡直达对应阅读器与锚点、两列封面网格（漫画真封面缩略图顶对齐、小说色块封面）、TXT / CBZ / 图片文件夹三入口后台导入（非阻塞进度横幅）、原创空书架设计（**零 `books.first()` 崩溃**，实测 `pm clear` 冷启动通过）、移除 5 秒可撤销零确认弹窗。
  - [x] **主入口已提前脱离原型**：`MainActivity` 已切换到新的 `StackViewApp`（位于 `app.stackview.reader`），**MainActivity 与 `feature.*` 对 `ui.prototype` 零 import**；系统键拦截改走 `core.input.VolumeKeyTurnGate`。旧 `PrototypeApp.kt` 已无任何调用方（仅留档待 M2.3 移出主源码路径；旧独立历史 renderer 按纪律留档不删）。书内导航「目录 / 书签」两 tab 由 DB 驱动（**不含空壳笔记 tab**），支持添加/跳转/删除书签。

- **M2.1 Gate（三项全部实测通过，2026-12-25，第三方模拟器 MuMu `127.0.0.1:16384`，均在正式主入口 `MainActivity → StackViewApp` 上验证；按现行验证环境策略属 auxiliary 证据）**：
  1. **杀进程原位恢复**：✅
     - 小说：在 `novel-small` 第2章翻到 `anchorChar=136` 后 `am force-stop`（无退出回调）→ 启动器重开 → 点「继续读」：logcat `restored ch=1 charOffset=136 fontSp=22 pageMode=0` 与可见页 `visible ch=1 page=1 anchorChar=136 fontSp=22` 完全一致；拉取 DB 校验 `locator_json = {"unit":"char_offset","char_offset":136}`。
     - 改字号同一句锚定：在 `anchorChar=693` 处连点 4 次 `A+`（18sp → 22sp，本章页数 16 → 24 页），`anchorChar` 保持 **693** 不变、首字符落在含 693 的页区间内（截图确认原锚点字符在屏）；样式 `fontSize=22` 与 `pageMode=1`（切模式后）在杀进程后从 DB `settings` 表原样恢复。
     - 漫画：页漫 `sample-folder` 翻到 `page_index=1` 后 `force-stop` → 主书架重开，日志 `restored ... ch=0 page=1 mode=PAGED`，截图 MD5 与杀前完全相同；条漫 `tall-strip` 滚到 `page_ratio=0.34714285` 后 `force-stop` → 主书架重开，`restored ... ratio=0.34714285 mode=STRIP`（条漫模式偏好一并恢复）、`offsetPx=4860`，截图与杀前正文区平均像素差 **0.0**。
  2. **跨章中帧无割裂**：✅
     - 小说 PTQ 跨章（第1章末页 → 第2章首页）：录屏抓到明确**贝塞尔卷页中帧**（弯曲纸边、纸背阴影与第2章正文露出，α≈0.77 投影帧，见 [PTQ 跨章中帧](assets/m2-1-ptq-crosschapter-mid.png)），落点 `ch=1 page=0`；非 PTQ 左右覆盖跨章同样平滑进入下一章首页。
     - 漫画页漫跨章：`第1话 第4页` → `第2话 第1页` 录屏 **37 个 distinct 帧**（[中帧](assets/m2-1-comic-crosschapter-mid.png)）；条漫章缝滚动 **40 个 distinct 帧**，自研章缝卡片自然衔接（[章缝图](assets/m2-1-comic-seam.png)）。
  3. **导入不卡 UI 与长条图**：✅
     - 真实 UI SAF 导入 **1.33MB / 80 章 TXT**（`novel-1mb.txt`）：IO 线程耗时 **39ms**，主线程 16ms 心跳 `mainTicks16ms=1`（主循环有帧跳动，零冻结）。
     - 真实 UI SAF 导入 **220 页 CBZ**：IO 线程耗时 **38ms**，`mainTicks16ms=1`；书架漫画卡显示真封面缩略图。
     - 真实 `ACTION_OPEN_DOCUMENT_TREE` 目录树导入（Documents/sample-folder 12 张 `1..12.jpg` 未补零命名）：**121ms**，`mainTicks16ms=6`（期间主线程跳 6 帧）；用户原文件夹 **12 张原图完好**；阅读页第1页 `folder-page-01`、第2页 `folder-page-02` 证明自然排序 `2 < 10`；导入后回书架显示「读至第 1 话 · 第 2 页」。
     - 14,000px（≥12,000px）长条图：窗口切片渲染标尺 `y=5000` 像素级对齐（[切片图](assets/m2-1-comic-tall-slice.png)），ARGB_8888 滚动态 PSS **125–144MB**，无任何 GPU `too large` 纹理报错、OOM 或 FATAL。

**回归与跨表完整性**：Rust `cargo test -p stackview-core` **46/46** 通过；Android JVM `testDebugUnitTest` **5/5** 通过；`assembleDebug` 通过。新增可复用校验脚本 [tools/verify_m21_db.py](../tools/verify_m21_db.py) 对实机 `library.db` 校验（`user_version=1`、`integrity_check=ok`、外键 `foreign_key_check` 0 违规、`progress` 与 `book.kind` 及章节边界一致、无孤儿章节）结果 `{"ok": true, "errors": []}`（当前实机书架 2 本小说 + 3 本漫画同架，[50/50 主书架图](assets/m2-1-shelf-5050.png)，[正式小说阅读页](assets/m2-1-text-formal-reader.png)）。

![50/50 主书架](assets/m2-1-shelf-5050.png)
![正式小说阅读器](assets/m2-1-text-formal-reader.png)

### M2.2 · Windows 原生双阅读器与 Gate 0 清账（✅ 已完成并过 Gate，2026-12-25）

- **小说 50%**：Windows 直链 `CoreEngine`；原生文件对话框 + 拖放导入 TXT；DirectWrite 正文排版（文楷内嵌合规、1.8 行距/0.4em 段距/2 字缩进）与 `char_offset` 恢复。
- **漫画 50%**：Windows WIC 解码 + D2D `ID2D1Bitmap` 漫画阅读器（页漫键盘/滚轮/Ctrl+0 适合宽度 + 条漫连续滚动），页进度持久化。
> **技术栈已定案**：[ADR-0005](adr/0005-windows-desktop-stack-audit.md) —— Windows 继续 Win32 纯 Rust 自绘，不重开；WinUI 3 本机自包含零交互 6 秒内崩（C#/C++ 同偏移），WPF 空闲 162MB 且无 trim/AOT。

- **Gate 0 原欠账清账**（2026-12-25 实测更新，证据目录 `E:/tools/scratch/m22-gate-final2/`、`m22-uia-restore-run5/`、`m22-win-selftest15/`、`w0-2-strip/`；归档副本在 `docs/audit/2026-12-25-stack/evidence/`）：
  - [x] **IME / 键盘**：进程内 `--self-test` **21/21**（文楷自定义 DirectWrite 集合、GDI 注册、`ImmGetContext`、组合窗/候选窗位置、候选窗跟随光标、中/日文 `WM_CHAR`、退格、选区替换、Tab 遍历、空格激活、Ctrl+K、前台不被抢）。**未过**：Narrator/NVDA 真实朗读（外部 UIA 空树，见下）。
  - [x] **默认字体改系统字体（2026-12-25 用户改口）**：Windows 文楷 pack 懒加载（启动零字体常驻；用户切到文楷才建 DWrite collection + GDI 注册），UI/封面字形全转系统字体族名；Android 默认 `fontFamily=2` 系统黑体，文楷降为可选。self-test 20/20（含文楷按需加载验证）、AVD 冒烟 14/14。
  - [x] **139 页长话 + 5 张长条图**：`--bench` 最终 run `gate_checks` **全项 true**（硬件/软件渲染双模式）——小说 642 页翻 145 页渲染 p95 **5.42ms / 6.55ms**（100% ≤16.7ms）；150 页 CBZ 帧间隔 p95 **16.20ms / 15.41ms**（100% ≤16.7ms）；12000–20000px 长图 **5/5**、0 解码失败；位图缓存峰值 **63.78MiB**（≤64MiB）；最大位图 960×2048（无整图入显存）。**W0-2 已过（2026-12-25）**：条漫长图切片空白的根因是可见窗口计算把屏幕坐标 `sy` 与 `scroll_y` 混算（`(scroll_y - sy)` 双重计入滚动量），全部选中窗口落在屏幕外；改为 `vis_top = scroll_y - top` 后命中正常，并增加「屏幕外窗口不绘制、不计 hit」的守卫。验收脚本 `tools/verify_win_strip_pixels.py` **同时**断言 trace（hits=3 / misses=0 / vis_top=1404）与像素（标尺红刻度 1.22% / 纸面色 98.58% / 占位色 0.00%）。
  - [x] **内存红线（W0-3，2026-12-25 修订为空闲 ≤70MB / 峰值 ≤100MB，agent 按用户授权拍板）**：缓存预算曲线（48/32/24/16MiB → 峰值 97.8/96.5/96.0/101.8MB）证明缓存非主因；字体默认改系统 + 文楷懒加载 + 条漫解码预取预算（在飞 ≤2）落地后峰值 ≈95–98MB。**结构性结论：空闲 63MB 大头是 GPU 用户态驱动与 D2D/DWrite 基础设施**（空探针 23.3MB；软渲染空闲 56.6 但峰值反升 150.9MB），可见窗口切片解码（2–3 窗 × ~7MB）是条漫阶段硬下限 → 80MB 在 Win32+D2D 硬件渲染栈内不可达（证据见 [ADR-0005 §5.4 W0-3](adr/0005-windows-desktop-stack-audit.md)）。修订后实测：空闲 **63.1MB ≤70 ✅**、bench 全量压力峰值 **97.8MB ≤100 ✅**（`peak_ws_under_100mb` 已入 `all_gate0_stress_pass`），环境标注：NVIDIA / 150% DPI / Release 硬件渲染。
- [x] **UIA 无障碍（W0-1，2026-12-25 完成）**：`tools/uia_probe.cpp`（原始 COM `IUIAutomation`）先推翻「环境缺陷」判断；随后 `apps/windows/src/uia.rs` 落地 server-side provider（`WM_GETOBJECT` → `UiaReturnRawElementProvider`，根 Window 节点 + 实时屏幕摘要 Text 子节点，host provider 链保证原生 EDIT/BUTTON 不回归）。验收实测（`uia_probe.exe`，本机）：书架屏 Text=`书架：小说 0 · 漫画 0`，打开漫画后实时变 `漫画阅读：<书名> · <章名>`；descendants 15→16/17、原生 10 按钮 `invoke=1`、搜索框 `value_roundtrip=1` 全部保持。
- **Gate W0（M2.2 阻断门槛，来自 ADR-0005）**：W0-1 UIA provider + raw IUIAutomation 基线脚本；**W0-2 条漫切片像素断言（已过，`tools/verify_win_strip_pixels.py`）**；W0-3 峰值内存 ≤80MB。任一项未过不得进入 M2.3。
- **M2.2 Gate**：Windows 小说与漫画均杀进程回原位（**已过 3/3**：`char_offset=1011` / `page_index=5` / `page_ratio=0.78982` 且 `mode=strip`）；Windows Release 构建通过（**19.4MB 单文件**；分发定为安装版 + 便携版，单 exe 非硬指标）；**Gate W0 三项全过**。

### M2.3 · 壳层 P0 成型与原型脚手架彻底退役（✅ 已完成并过 Gate M2，2026-12-25）

- **双轨导航与设置**：小说目录+书签（去掉空壳「笔记」占位 tab）；漫画章节目录+页缩略图网格+页书签（自行设计构形）；设置持久化（全局默认+按书覆盖）；漫画专属菜单。
- **壳层 P0**：底栏改为 `书架 / 源 / 我的`（「源」做 Text/Image 双轨分段管理 + 能力报告，联网执行标 M3；「我的」替换构建日志）；空态/导入失败/文件移位/离线态正式设计，移除全部已知 `books.first()` 类隐患。
- **原型退役**：主入口不再引用 `ui.prototype.PrototypeApp`；有效资产全部迁入 `feature.*` 后脚手架退出主源码路径；旧独立历史 renderer/许可文件按纪律留档。
- **Gate M2（✅ 2026-12-25 四组合全部本地闭环验收通过）**：Windows 小说+漫画（杀进程恢复 3/3：`char_offset` / `page_index` / `page_ratio`+`mode=strip`，本轮 W0-3 后复跑通过）；Android 小说（AVD `stackview_api36`，primary：翻到 `anchorChar=770` → force-stop → 重开 `restored charOffset=770` + `visible page=2/18` 一致）；Android 漫画（AVD 冒烟 14/14 含自播种→恢复→返回链）；主路径零 `remember` 业务真源、**零 `ui.prototype` 依赖（原型已退役出主源码路径）**。




*
*
M
2
.
3

执
行
记
录
（
2
0
2
6
-
1
2
-
2
5
，
五
个
可
验
证
子
项
全
部
过
二
元

G
a
t
e
）
*
*
：




-

[
x
]

*
*
原
型
退
役
*
*
：
`
P
r
o
t
o
t
y
p
e
A
p
p
.
k
t
`
/
p
r
o
t
o
t
y
p
e

包
删
除
（
历
史
卷
页

r
e
n
d
e
r
e
r

移

`
u
i
/
a
r
c
h
i
v
e
`

留
档
）
、
W
i
n
d
o
w
s

`
p
a
i
n
t
.
r
s
`

死
代
码
删
除
—
—
主
路
径
零

p
r
o
t
o
t
y
p
e

依
赖
。


-

[
x
]

*
*
按
书
样
式
覆
盖
（
双
轨
共
享
底
座

+

双
端
接
线
）
*
*
：
内
核

s
c
h
e
m
a

v
2

`
b
o
o
k
_
s
t
y
l
e
`

表
（
级
联
删
除
）
+

`
b
o
o
k
_
s
t
y
l
e
.
g
e
t
/
s
e
t
/
c
l
e
a
r
`

动
词
（
4
8
/
4
8

测
试
含

r
o
u
n
d
-
t
r
i
p
/
r
e
o
p
e
n
/
c
l
e
a
r
）
；
W
i
n
d
o
w
s

开
书
覆
盖
优
先
、
改
样
式
双
写
（
全
局
默
认
+
本
书
）
；
A
n
d
r
o
i
d

同
语
义
（
`
T
e
x
t
R
e
a
d
e
r
V
i
e
w
M
o
d
e
l
`

覆
盖
优
先

+

双
写
）
。
A
V
D

实
测

s
c
h
e
m
a

迁
移

1
→
2

透
明
。


-

[
x
]

*
*
漫
画
书
内
导
航
（
漫
画

5
0
%
）
*
*
：
目
录

s
h
e
e
t

三

t
a
b
（
章
节
高
亮

/

页
格
缩
略
图
网
格

/

页
书
签
）
+

`
＋
书
签
`
，
k
e
r
n
e
l

b
o
o
k
m
a
r
k
s

`
P
a
g
e
O
f
f
s
e
t
`

落
库
；
A
V
D

实
测
加
书
签
→
列
表
→
点
击
直
达

1
/
4
→
2
/
4

页
。


-

[
x
]

*
*
壳
层

P
0
*
*
：
底
栏

`
书
架

/

源

/

我
的
`

三

t
a
b
；
源
页
双
轨
静
态
能
力
口
径
（
如
实
标
注
联
网
执
行
属

M
3
）
；
我
的
页
内
核
健
康
（
s
c
h
e
m
a

v
2

+

c
o
u
n
t
s
）
、
清
缓
存
只
清
可
再
生
区
（
实
测
反
馈
）
、
按
书
覆
盖
说
明
、
许
可
条
目
。


-

[
x
]

*
*
四
组
合
验
收
*
*
：
见
上
方

G
a
t
e

M
2
。


### M2.4 · 在线双轨发现首页与搜索兜底分工（🚧 进行中，2026-12-25 内核+Android 首页已落地）

> **⚠ 2026-12-26 盘点欠账：Windows 端 M2.4 完全未做（仅 Android）。** Windows 源码（apps/windows）最后改动在 12-25 14:54（M2.3），M2.4 的在线双轨首页/就爱文学/栗子/在线阅读/搜索/划线都没有 Windows 版（`lizi|jiuai` 命中 0）。违反 AGENTS §1.2「漫画与小说各占权重 50%」的双端纪律——下一步优先补 Windows 同构：Screen::Discovery 新屏 + platform.jiuai.home/platform.lizi.rank/platform.jiuai.channel 接线 + 在线阅读器共用 TextReader/ComicReader。

**已完成（2026-12-25，提交 31b7559 → b3325e4）**：

- [x] **内核平台直连底座**：`crates/stackview-core/src/platforms/`（与 sources.rs 平级互不调用）。栗子 `lizi.rs`（首页三栏目 / 三排行 / detail / chapter-v3 页图 / search / banner swiper / 280ms 限速 / 线路延迟自筛 manshe↔官方明文域 / DoH 回退 dns.alidns.com）；就爱文学 `jiuai.rs`（10 大榜 / 手机版五区 parse_mobile_home / 全目录 toc / 正文 #ccontent 清洗 / 封面 prefix 直拼）。均 live_tested 全链通（证据 evidence/platform-live-m24.json、platform-reading-m24.json）。
- [x] **在线书真源**：schema v3 三表（online_books / online_progress / reading_history）+ 六动词（online.record_open / progress.save+get / history.list+clear / book.get）。打开即入历史（栗子阅读助手式），progress 章节级+章内 Locator。
- [x] **缓存纪律**：首页/榜单写 cache/platform/（TTL 24h 内部规则不重拉），refresh=true 强刷按钮，拉取失败回退旧快照标 stale=true「上次缓存（非实时）」——离线诚实纪律。
- [x] **首页 UI（Android）**：底栏三 tab（首页/书架/我的）；DiscoveryScreen 极简头部 + 便携隐藏式轨道切换（双轨/漫画/小说，animateContentSize + AnimatedContent 250ms 自然过渡）+ 栗子三栏目数据渲染 + 刷新按钮 + stale 标注。AVD 实测真实数据。
- [x] **我的页**：QQ 头像（q.qlogo.cn 直链，未绑定显示品牌色默认头像「栈」）、源管理一级按钮跳转、历史记录（合并显示 + 全部/漫画/小说筛选 + 点击续读）、内核状态、清缓存、许可。
- [x] **在线阅读接线**：点首页卡片 → online.cache_novel / cache_comic_chapter 缓存（内容落本地）→ 复用正式阅读器（TextReader charOffset / ComicReader 页漫条漫）——不另起简化阅读器。JNI catch_unwind + DNS 预解析修复 AVD SIGABRT。
- [x] **稳定性**：ureq 0-IP DNS panic 拦截（DNS 预解析 + DoH 回退 IP 直连）、线路延迟自筛（manshe↔官方域探测取最低缓存 10 分钟）、JNI panic hook。

- **漫画 50%（进行中）**：
  - [x] 原生栗子直连适配器：推荐三栏目（各 12）+ 排行三组（各 32）+ banner swiper（home_swiper_list）+ 搜索（search/full 实测 201，verb 已暴露）+ 分类 tags 数据已取（分类专用端点未定，M3 细化）。
  - [x] Android 首页 UI：banner 横滑 + 三栏目卡片 + 编辑推荐横滑卡 + 热门/最新小说列表 + 榜单 chips（数据+UI 全通，AVD 实测）。
  - [ ] 多首页切换器：栗子 / 包子（接口已梳理，接入前 live_tested）/ 并行首页。
- **小说 50%（进行中）**：
  - [x] 原生就爱文学适配器：10 大榜单 + 手机版五区（编辑推荐 / 排行 / 热门 / 最新 / 热门专题分类导航）+ 全目录 + 正文 + 搜索 + 分类页（/sort/{cat}-{page}.html，30 本/页，sort_page + platform.jiuai.sort verb）。**用户确认「全部实现，都是重要的」。AVD 实测渲染。**
  - [x] Android 首页 UI 接入编辑推荐横滑卡 / 热门小说列表 / 最新小说列表（数据 + UI 全通）。
  - [ ] 小说搜索兜底入口接酷我检索（路径已验证，verb 未写）。
  - [ ] 在线阅读完整闭环：点首页卡片 → 缓存 → 阅读器 → 历史落库 → 我的页可见（架构已通，端到端验证待 AVD 实测）。
- **M2.4 退出门（二元，计划）**：双端小说与漫画首页各有真实在线 `live_tested` 推荐/榜单与封面加载实测证据（失败/超时/离线快照有明确非实时标识，不伪造数据）；多平台切换与并行不串轨；主线程零网络零解码实测；清缓存只清封面/首页缓存不丢书架与进度。

## M3 / M4 要点（详细见 ADR-0003 §4.2–4.3）

- **M3（各 50%）**：`runtime` 统一出网（280ms 限速/退避/熔断/`job_id` 取消，适配器禁依赖 `reqwest`/`rusqlite`）；声明式规则执行与 Text/Image 双轨独立搜索和在线阅读；缓存与预读（4/8/12 页、500 MiB LRU、用户主动离线任务）；JS 沙箱仅在非 WebView 且安全门过后开放；EPUB/DOCX 只读导入。
- **M4**：Release 性能预算（对照 ADR-0001 §5）双内容分别实测全绿；极限长书/巨图、200% 缩放与读屏；按 AGENTS §1 逐屏做视觉/细节终审；签名、许可随包与正式商标检索。

---

# 历史附录：M1 探索期路线与轮次记录（已停用编号，仅作背景）

> 更新：2026-12-24 23:55 · 状态：**漫画 + 小说双内容**（第五/六轮按用户反馈改回；旧 M0/M1 封面 UI 已回归书架视觉，但真实漫画阅读器仍未完成，不假装完成）。旧 ADR-0002 的小说-only 口径由本轮补丁修订（见 [ADR-0002](adr/0002-stackview-novel-pivot.md) 顶部）。
> 这不是交付承诺表；每一关的退出标准必须由实测证据满足。

## 已完成（历史 + 本轮转向基础）

- M0 技术路线：Rust 共享内核 + Win32/Direct2D/DirectWrite + Android Compose；双端可构建、真机可运行。
- 漫画 M1（已归档）：设计系统、24 图标、漫画功能规范、双端漫画原型；仅作历史。
- **转向交付（2026-12-24）**：
  - 平台品牌几经迭代：用户偏好旧 D 的抽象度后，以 D 为种子重做平台级 v2 **偏转 DEFLECT**；旧 Page Stack v1 归档备选。白/墨座/纸空位/45°朱菱/琥珀回声已接入 Android 与 Windows 原型及启动图标。
  - 小说体验宪章（30 秒读到第一段，一次点击回原句；章 + 字符偏移）、小说排版/阅读规范（五主题、版心、字号、HUD、无障碍）。
  - 双源契约 v2：开源阅读书源（Text）与异次元图源（Image）硬分轨；能力分级、安全、默认测试源策略。
  - Rust `sources`（22/22 + 848/848 解析归一化、静态能力报告）、`local_import`（TXT 编码/章节/字符偏移）；26 项测试。
  - Android 小说原型真机：书架、继续读→第二章、下一章、返回进度、系统文件选择器导入 TXT 并阅读、书源双轨页。
  - Windows 小说原型：新品牌、3 本小说书架、正文阅读器。
- **第二轮迭代（2026-12-24，参考掌阅）**：
  - Android 阅读设置：内置霞鹜文楷 Lite（OFL 1.1；+8.6MB debug APK）、文楷/宋/黑、字号 14–26、行距、段距、2 字缩进、5 主题、目录 sheet；桌面 Aa 设置改为真实面板。
  - [掌阅 iReader 参考拆解](product/ireader-reference-review.md)：Keep/Adapt/Defer/Drop；自动阅读、听书、仿真翻页、完整 23 项设置页明确 Defer/Drop。
  - 品牌候选板、四场景应用板、图标与 D2D 旋转主标；字体许可记录见 [LXGWWenKai-Lite.md](licenses/LXGWWenKai-Lite.md)。

- **第三轮迭代（2026-12-24，用户明确要求 · 沉浸式阅读）**：
  - Android：打开书即全屏分页（点中间呼出 chrome）；「全屏模式」「显示系统状态栏」（透明沉浸式状态栏）；5 种翻页效果（仿真 / 左右覆盖 / 上下滑动 / 无动效 / 平移，仿真为弧形裁切 + 阴影近似）；音量键翻页；OLED 纯黑夜间 / 护眼快捷与主题；进度 显示/隐藏 × 全书/本章 × 百分比/页码；修好单行 Text 忽略 lineHeight 的 1.8 行距问题；真机实测 26 号字第一章 2 页与 5 种转场中帧。
  - 文档：[沉浸式阅读记录](product/immersive-reading.md)；README 与 [掌阅参考拆解](product/ireader-reference-review.md) 已注明用户覆盖 Defer/Drop 的边界。
- **第四轮迭代（2026-12-24 晚，掌阅菜单 + 调研校准 + 长书）**：
  - 菜单：中心菜单（上一章—滑杆—下一章 + 目录/亮度/夜间/设置）；⋮ 添加书签/全文搜索；目录/笔记/书签三 tab；亮度遮罩+护眼；更多间距 5 滑杆；点击区改为远边切章/中心菜单/侧边翻页（边缘 clamp(10%,44–72dp)）。
  - 仿真翻页：移植 MIT GoogleCurl 网格波浪（AzukiReader-Next 5a09708b / PlayLikeCurl 915a5a33），见 `docs/licenses/PlayLikeCurl-MIT.txt`；legado GPL 源码只作规格。
  - 默认：依 [阅读工效学](research/reading-ergonomics.md) 改为段距 0.4em、标题 1.5em 随字号、段距随 sp、<360dp 16dp / 宽屏 32em 自适应；文楷默认是用户偏好，不称“更科学”。
  - 《仙逆》13.67MB / 2095 章实测：修 O(n²) 导入耗时（90s+→约 4s 内）、书名作者解析、搜索命中并跳到最后一章；内存 PSS 打开后约 155MB。
  - 文档：[沉浸式阅读 §10](product/immersive-reading.md) · [掌阅菜单拆解](product/ireader-menu-reference.md) · [阅读工效学](research/reading-ergonomics.md) · [翻页调研](research/page-turn-references.md)。

- **第五轮迭代（2026-12-24 晚，用户反馈后）**：
  - 书架恢复旧 M1 漫画 UI 的封面网格（继续读带封面、在栈里 2 列大色块、Deflect 品牌保留）；不再用文字书脊列表。
  - 设置/亮度改内联底部面板（同位置切换，再点还原）；快捷设置仅留 A−/字号/A+/字体、行距 4 图标、5 色点、更多间距/更多背景、仿真翻页/更多设置；其他设置进全屏子页；`AnimatedVisibility`/`AnimatedContent` 过渡，底部 tab 加 140ms 淡切。
  - 护眼改为 SYSTEM_ALERT_WINDOW 全屏暖色悬浮滤镜：1000–6000K、蓝光 0–80%、背光 0–40%，默认 1500K/25%/5%，需授权、前台生效、后台移除；不再是“绿色主题”。
  - 文档：[沉浸式阅读 §12](product/immersive-reading.md)；新截图见 assets。

- **第六轮迭代（2026-12-24 晚，掌阅质感 + 跟手 + 平台同步）**：
  - 掌阅背景静态逆向：纸白 `#F6F5F3` + `#3A3938`（默认纯色，无 grain）；**四周纸页边缘质感**（左 31 列阴影 / 上下 17 行淡影 / 右 31 列叠页条纹，逐 hex）；UI 白 `#F7F7F7`、surface `#FCFCFC`、hairline `#E5E5E4`；对比度复算通过。
  - 翻页：**跟手拖动**（dragProgress；<18% 回弹、≥18% 完成）+ **跨章动画**（下一章首页/上一章末页）+ 新增 淡入淡出 / 3D 翻转 / 缩放 → **8 种**；章界不再是瞬间跳章。
  - Windows 部分对齐：白底 M1 封面书架、继续读、分页 chrome、目录/亮度/夜间/字号/键盘；未接 TXT/书签/搜索/护眼/子页/动画/持久化。
  - 产品定位改为 **漫画 + 小说**；真实漫画阅读器/图源加载仍是缺口（列回主线）。设计规范多份已同步（round5-design-sync §11 + round6 补丁）。

- **第七轮迭代（2026-12-24 22:20–22:55，Android 阅读面对齐；工作区未提交）**：
  - 「更多背景」= 字体 19 + 背景 19 **两个独立色盘**（APK `custom_color_font_array` / `custom_color_bg_array`，不是 14 / 28）；选背景且未选字色时自动取最高对比内置字色；实时「字/底对比度 x : 1」+ 3 / 4.5 阈值提示；恢复纸白；快捷预设 / 夜间会清自选；上传背景图 / 取色器未做。
  - 快捷 5 预设改为 **纸白 `#F6F5F3` / 羊皮纸（纹理）/ 米灰 `#E6DED5` / 护眼绿 `#CCDBBF` / 夜墨 `#393435`**；旧 暖黄 / 青绿 / 深灰 / 纯黑 退出快捷面板；纯黑仍可经更多背景 `#000000`；夜间 = 纸白 ↔ 夜墨。**羊皮纸不是平色**：自生成 1080×2340 grain（`drawable-nodpi/reader_paper_grain.jpg`，实测 mean≈231.7 / 215.7 / 182.1，σ≈4.8 / 4.5 / 4.8；未用 iReader paper.jpg），用于正文 + 仿真离屏；只有默认纸白是纯色无 grain。
  - 书边效果 `showPageEdges` 默认开、更多设置可关；`ReaderPaperEdges` 由实测 RGB 换算 α 自适应当前浅底；chrome 收起时向上 / 下延伸 safe inset 全幅贴边（MuMu 1080×1920：y=0 `#DFDEDC`…y=18 `#F6F5F3`；关后 y=0 / x=0 `#F6F5F3`；状态栏开仍 y=0 `#DFDEDC`）。
  - 翻页主列表回到掌阅五选：仿真 / 左右覆盖 / 上下滑动 / 无动效 / 平移（上轮额外 3 个隐藏不可达）；「选择翻页方式」改**底部 overlay**（48dp 头、69dp 横滑卡、66×88 自绘缩略图、未选 α0.4 / 选中 1.0、无额外边框，360dp 第 5 张裁出可滑）。iReader 五模式是 native `libUiControl.so`；**420 / 280ms、18% 跟手、MIT 仿真、上下仍为页滑**都是我们自己的，不是掌阅值；iReader 上下滑动可能是连续纵向滚动（中置信），仍是差距。
  - 阅读 chrome 200ms（顶栏 200ms decelerate / 底栏整块 200ms）；内部换 panel 300ms（`fadeIn(initialAlpha=0.3)` + `animateContentSize` 高度近似）；顶栏 48dp icon-only；新原创 `ReaderGlyphs`（Menu/Sun/Moon/Gear/ChevronDown）；logo 用户选定 **A「破格 OFF-GRID」**（`StackViewMark` 改回旧 D `mark-d` 几何，app header + launcher 深底变体；Windows `draw_brand_mark` 也换 A）。
  - **未做（下一轮 P0）**：app 壳层对齐——设置页仍是构建日志（→「我的」30sp 头 + 16sp 平铺行）、书源仍是研究卡（→真实管理列表 + 双轨分段）、书架头 5 层 / 旧「长篇小说阅读器」副标、底栏灰胶囊 + 字形图标（→24dp 两态 / 第三 tab「我的」/ ≥48dp）、空书架 `books.first()` crash。见 [app 壳层对齐报告](research/ireader-app-surface-alignment.md)。**Windows 仍第六轮、本轮未改；漫画阅读器仍未完成**。
  - 文档：[round5-design-sync §12](product/round5-design-sync.md) · [immersive-reading §14](product/immersive-reading.md) · [翻页静态分析](research/ireader-pageturn-static-analysis.md) · [菜单动效静态分析](research/ireader-ui-motion-static-analysis.md) · [背景/19+19 §9](research/ireader-background-static-analysis.md)。
- **第八轮迭代（2026-12-24 23:20–23:55，Android 仿真翻页重构 + Logo 选项；工作区未提交）**：
  - **mode 0 换引擎**：旧 MIT `PageCurlWaveRenderer`（64×48 正弦波）不再走 UI 路径（文件 / 许可保留历史）；新 `PageCurlCylinderRenderer`（`PageCurlCylinder.kt`）接管。口径是 **iReader-style cylindrical curl built from recovered native formulas + runtime measurements**，不是 complete port、不是 pixel-identical。其他 4 个模式不变；额外 3 种仍隐藏。
  - **静态证据**：iReader mode 1 vtable `0x4963d8`，`Canvas.drawBitmapMesh` 圆柱网格；顶点映射 `0x10cbd4`；`R=clamp(D/π, W/10, W/5)`、卷心 A、折线端点 P1/P2、子分网格 + 两 bitmap、旋转线性渐变 `±1.5R`（非 blur / 非 GL）。**运行时 60fps（MuMu 1080×1920，350ms 水平 swipe）**：折线严格竖直、`x_fold≈x_touch−56px`、旧页左侧逐像素不变、24px 折痕、30% 镜像旧页 ghost、平台 0→242px、258px 不对称阴影槽（最低约 37% 暗、58% 谷底）；松手重置 fold 后 133ms 收尾（无平台、折痕更浅）；斜向 / 右上 / 右下是弯曲狗耳。
  - **我们实现**：forward 水平拖动（`|totalY|<0.30|totalX|`）用实测竖直折线（fold=touchX−56、24px crease、opaque strip + 30% flipped ghost、258px shadow stops `0/.44/.58/1`、peak α.36、新页从 shadow start 可见；plateau/shadow 查运行时表）；斜向 / 角落 / 点击用 clean-room 圆柱网格（right/left 锚点、top/bottom 由 drag-start Y、合成 path `dx=1.05W·p, dy=0.70H·p`、A / P1 / P2 → `R·sin(t/R)` / `πR−t` → `drawBitmapMesh`、±1.5R gradient）；backward 水平走 cylinder（未实测 prev）。
  - **app 实测（MuMu 1080×1920）**：水平 1600ms 中帧 fold≈500、折痕 500–523、平台≈62px、阴影≈186px、阴影最低 L≈163 vs 背景 246、旧页左侧不变；斜向右上 p≈0.5 出现弯曲狗耳 + 翻起 backface 文字 + 折痕阴影；p≈0.3 仅阴影（还没顶点越过 πR）——**p 控制几何阶段**。不是与 iReader 的像素对账。
  - **未解 / 不能声称**：iReader 动画时钟 / 时长 / 缓动 / release 阈值未知；420 / 280ms、≥18%、`anchorTop` 取 drag-start Y、斜向合成 path、松手继续 progress、backward 路径、阴影颜色都是我们自己的近似。iReader 松手会重置并丢 plateau；zone→anchor 表未完全解；无 pixel equality / complete port 声明。
  - **Logo 已定（23:50 用户选 A）**：**A「破格 OFF-GRID」**（旧 D）为最终采用；B 偏转 / C 出格 / D 叠扇 / E 缺口 / F 叠圆归档。已换 Android 顶栏 + 启动图标 + Windows 标；[选项板](brand/stackview-logo-options.md) · [图](assets/stackview-logo-options.png)。Windows 其余仍第六轮。
  - **范围**：本轮只改 mode 0；Windows 仍第六轮；app 壳层 P0 仍下一轮；README / 截图由 lead。文档：[round5-design-sync §13](product/round5-design-sync.md) · [immersive-reading §15](product/immersive-reading.md) · [native deep](research/ireader-pageturn-native-deep.md) · [runtime frames](research/ireader-pageturn-runtime-frames.md)。
- **第九轮补记（2026-12-24 晚，Android mode 0 数值；工作区未提交）**：
  - **tap 250ms**（实测 249.5ms 总 / 232.9ms 稳；两段式最后一段近 linear R²=.968）→ 用 250ms token；`requestTurn` mode0 420→**250ms** `LinearEasing`。**release 133ms LinearEasing**：x 264→0 66.7ms 线性 R²=.992 + ~50ms 阴影淡出；finish 260→**133ms**。
  - **取消 18% 阈值**：400ms 横拖 1000→end_x 50..950 全 COMPLETE（无固定距离阈值）；只有 50ms 极快 D≤200 cancel、80ms D=200 complete（时间 / 采样效应）→ mode0 `complete` 恒 true；其他模式不变。
  - **zone→anchor 全表已解**：T20 `[0,5,2,0,5,2]` / T40 `[3,5,5,3,5,5]` / T60 `[3,4,5,3,4,5]` / T80 `[3,4,5,0,1,2]`（=(state+3)%6）；idx33 2×2 / 3×2；anchor 0→(left,top)、1,2→(left,centerY)、3→(centerX,top)、4,5→(centerX,centerY)。**代入 P1/P2 得斜线 vs runtime 竖线 x=touch−56 → 几何 / anchor 语义未闭环，不得称 validated**。
  - **阴影**：静态 alpha `[0,0,0.33,0.66]+50` → s8=1 `[0,0,21,42,50]/255`；颜色 = 主题背景 RGB（不是黑）；s8 未知 → 用 runtime band profile stops；代码已改 theme bg RGB alpha stops。
  - 文档：[round5-design-sync §13.7](product/round5-design-sync.md) · [immersive-reading §15.8](product/immersive-reading.md) · [native deep2](research/ireader-pageturn-native-deep2.md) · [runtime frames2](research/ireader-pageturn-runtime-frames2.md)。覆盖前轮「时长 / 阈值未知、420ms、≥18%」说法。
**已明确未完成**：联网规则执行、JS 沙箱、EPUB/DOCX、SQLite/持久化、**真实漫画阅读器/图源加载**、笔记/划线、更多背景上传图 / 自定义取色器（19+19 已接入）、自动阅读/听书、真正的 charOffset 续读、**app 壳层对齐（我的 / 书源 / 底栏 / 空书架）**、**Logo 已选 A「破格」**；见 ADR-0002 §3。

## N1 — 可用的本地小说闭环（当前优先级最高）

目标：不联网也能把一本自己的小说读完，且重启还在原句。

- SQLite（WAL）持久化：书架、ChapterPosition（章 + charOffset）、历史、书源状态、导入元数据。
- Android 与 Windows 都用「章 + 字符偏移」恢复；改字号、换窗口、换章、杀进程后仍回同一句。
- 本地 TXT 导入预览：标题、编码、章数、章节列表；失败/按全文导入的降级提示；取消不留半本书。
- Android 用 SAF 的系统选择器；Windows 文件对话框 + 拖放；TXT 原文件绝不移动/删除。
- 排版设置：字体/字号/行距/段距/缩进/五主题已在 Android 原型落地（当前只在内存）；继续补版心、亮度、按书记住 + 全局默认、无障碍重排。
- 目录与搜索目录（长列表虚拟化）；书签（与目录合并为两 tab）；上一章/下一章。

**退出标准**：关掉进程再开，Android/Windows 都能一键回到同一句；1MB TXT 导入不冻结 UI；不丢书架/进度；核心测试覆盖 charOffset 边界。

## N2 — 声明式书源的在线闭环

- Rust 规则执行器：URL 模板（含 `{{key}}`/`{{page}}`）→ CSS / XPath / JSONPath 选择 → 字段后处理 → 正则替换；统一错误分类（网络/解析/空/不支持）。
- 先在 4 条开源阅读声明式候选与部分图源候选上跑真实请求，记录 `live_tested` 结果；失败就降级为能力报告，不伪装成功。
- 书源管理：导入 JSON、能力报告、逐项搜索/详情/目录/正文、启用前确认、重复去重、默认停用；**图源拒绝进小说轨**并指向图源管理。
- 搜索/详情/目录/正文完整链路 + 部分失败、超时、重试、取消；源限速、`no-store`/缓存分清；隐私。

**退出标准**：至少一条公开测试源经授权后完成 搜索→详情→目录→正文→持久进度 的实测闭环；错误与不支持项可见；不存在 848 条自动启用。

## N3 — 生态扩展与体验成型

- JS 沙箱（超时、内存限额、网络白名单、无宿主逃逸）；`java.*` 白名单 API；喵公子扩展字段的逐项支持决定。
- EPUB / DOCX 导入（只读容器解析、复杂样式降级并明示、DRM/空文本明确失败）。
- 书源发现/筛选/健康度？只做与阅读有关的；图源轨独立阅读器（漫画）另立里程碑，不与小说搜索混。
- 排版与阅读体验全家桶：亮度、主题、分页/滚动、单手可达、键盘快捷键；无障碍 200% / 高对比度。
- 导入导出用户数据（不含版权内容）。

## N4 — 压测、优化与发布

- Release 内存/启动/滚动/导入耗时实测；Windows 115.6MB 基线拆分到目标；Android PSS。
- 200% 缩放、读屏（TalkBack/Narrator）、IME/输入法、长目录、10 万字一章/1MB+ 文件边界。
- 法务与验收：版权政策、来源白名单、隐私；回收临时原型数据。

## 明确不做（当前）

多源聚合的“自动换源”假成功、WebView 登录/验证码绕过、付费/DRM 绕过、分发受版权保护内容、云端账号同步、社交/评论、发现榜单/推荐流、iOS/Web 客户端、把异次元图源混进小说搜索。

## 参考

[ADR-0002](adr/0002-stackview-novel-pivot.md) · [小说体验宪章](product/novel-experience-charter.md) · [小说排版规范](product/novel-typography.md) · [源格式研究](research/source-format-study.md) · [双源契约 v2](research/source-contract-v2.md)


- **第十轮（2026-12-25 凌晨）**：用户改选贝塞尔；mode0 换 `PageCurlBezierRenderer`（clean-room legado 式），旧 cylinder 留档；PTQFlipper 源码核对（Compose 贝塞尔+mesh）。


- **第十一轮（2026-12-25 凌晨）**：全部移植 PTQFlipper（MIT）——5 文件整库入 app，mode0 走 PtqMode0Reader，含 6 shadow path/bitmapMesh/状态机。

- **第十二轮（2026-12-25 早晨）**：PTQ mode0 章界同动画——`PtqMode0Reader` 引入虚拟邻章页表（上一章末页 / 本章 / 下一章首页），末页前翻与首页后翻先走 PTQ 卷页再切章，音量键与章界边缘点击一致；MuMu 录屏验证前向 11 个 distinct 帧、边缘点击 8 个 distinct 帧。新增根目录 `AGENTS.md` 归档用户产品理念与硬约束。
