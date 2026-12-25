# 2026-12-25 双端技术栈审计存档

> 本目录是**只读证据存档**，不是流程文档：记录 2026-12-25 Windows / Android 双端技术栈审计的原始输入、独立子代理报告、运行时证据与结论指向。
> 结论正文在 [ADR-0005](../../adr/0005-windows-desktop-stack-audit.md)（Windows）与 [ADR-0006](../../adr/0006-android-stack-audit.md)（Android）；流程见 [docs/process](../../process/README.md)。

## 1. 为什么存档

- 审计结论（继续 Win32 纯 Rust / 继续 Kotlin + Compose）**依赖具体版本、具体系统 build、具体缺陷编号**。没有原始报告，半年后无法判断结论是否仍然成立。
- 后续复核触发条件（ADR-0005 §9、ADR-0006 §9）要求「拿证据重评」。本目录就是重评基线。
- 反方报告里大量「已知缺陷 + 修复状态」条目可直接转成回归用例，不应随会话丢失。
- 存档是**只追加**的：新审计建新日期目录（`docs/audit/<YYYY-MM-DD>-<主题>/`），不改写历史。

## 2. 目录

| 路径 | 内容 |
|---|---|
| `facts/project-facts.md` | 交给子代理的 Windows 项目事实基线（代码规模、Gate 0 实测、spike 结果） |
| `facts/android-facts.md` | Android 项目事实基线（版本矩阵、AI 失败模式清单、评分权重） |
| `reports/win32-rust-builder.md` / `-critic.md` | Windows 现行路线：建设者 6.48 / 反方 5.8–6.5 |
| `reports/winui3-cs-builder.md` / `-critic.md` | WinUI 3 + C#：建设者 5.9 / 反方 3.41 |
| `reports/wpf-cs-builder.md` | WPF：建设者 6.5（反方子代理因模型侧中断未产出，缺口登记于 ADR-0005 §9） |
| `reports/android-compose-builder.md` / `-critic.md` | Android 现行路线：8.09 / 7.07 |
| `reports/android-cmp-builder.md` / `-critic.md` | KMP + CMP：6.3 / 5.2 |
| `reports/android-crossplatform-critic.md` | 跨端共享路线反方：5.47 |
| `reports/android-flutterrn-builder.md` / `-critic.md` | Flutter 5.9 / 5.23；React Native 4.6 / 3.25 |
| `evidence/bench-hardware.json` / `bench-software.json` | Windows Gate 0 最终压测（硬件 / 软件渲染）原始结果 |
| `evidence/windows-self-test.json` | Windows 进程内 21 项自测结果 |
| `evidence/windows-kill-restore.json` | Windows 强杀（TerminateProcess）原位恢复三模式结果 |
| `evidence/android-smoke.json` | Android 运行时冒烟 12 项结果（含 16KB 对齐） |
| `evidence/windows-strip-pixels.json` | Gate W0-2 条漫切片双证据（trace + 像素断言，修复后 9/9 通过） |

## 3. 决定性证据（一句话版）

### 3.1 Windows

| 观察 | 数值 / 事实 | 出处 |
|---|---|---|
| 现行 Win32 Rust 空闲内存 | 硬件 63.3MB / 软件 47.1MB；Release 单文件 19.4MB | `evidence/bench-*.json` |
| 现行帧时间 | 小说 642 页 p95 5.42 / 6.55ms；150 页 CBZ 帧间隔 p95 16.20 / 15.41ms（均 100% ≤16.7ms） | 同上 |
| 现行峰值内存 | WS 98.66MB / Private 215.12MB（红线 80MB，**未过**） | 同上 |
| WinUI 3（C#，非打包自包含） | 零交互：1s 177MB → 3–5s 312.5MB → 第 6 秒退出 `0xC000027B`；`Microsoft.UI.Xaml.dll` 3.1.8.0 偏移 `0x3a7515`，WER P7=`0x80004005` | 本机实测（同日事件日志） |
| WinUI 3（C++/WinRT） | 同偏移、同 P7；需嵌 946 条 `activatableClass` 合并 manifest 才能启动 | 本机实测 |
| WinUI 3 同 build 已知缺陷 | 非打包 + 自包含在 Win11 build 26300 zh-CN 下 CJK IME 候选窗不显示（microsoft-ui-xaml #12554，open） | 反方报告 |
| WPF（.NET 8 最小窗口） | UIA 完全可用（`ValuePattern` / `InvokePattern` 全通过），空闲 WS **162.24MB** / Private 120.03MB | 本机实测 |
| 原始 COM UIA（**W0-1 基线，2026-12-25**） | 纯标准 Win32 `EDIT`+`BUTTON` 窗口：6 个后代、`Edit` 带 `ValuePattern` 且 `SetValue` 往返成功、`Button` 带 `InvokePattern` → **本机 MSAA→UIA 环境正常** | `tools/uia_probe.cpp` + `evidence/windows-uia-raw-standard.txt` |
| 原始 COM UIA（我们自己的窗口） | 15 个后代：原生 `EDIT` 有 `ValuePattern`（往返成功）、10 个 `Button` 有 `InvokePattern`；**自绘区域（书架卡片、阅读页面）不在树里** | `evidence/windows-uia-raw-stackview.txt` |
| 旧结论更正 | 早期「外部 UIA 空树 = 本机环境缺陷」**不成立**：空树来自 .NET `UIAutomationClient` 包装层，原始 COM 一切正常。真正缺口只剩「自绘内容没有 provider」 | ADR-0005 §2.6 / §5.4 W0-1 |
| 条漫切片（W0-2 修复后） | trace hits=3 / misses=0 / vis_top=1404；像素标尺红刻度 1.22% / 纸面色 98.58% / 占位色 0.00% | `tools/verify_win_strip_pixels.py` + `evidence/windows-strip-pixels.json` |

### 3.2 Android

| 观察 | 数值 / 事实 | 出处 |
|---|---|---|
| 冷启动（MuMu） | 644 / 908 / 1123ms（首次含 dexopt 抖动） | `evidence/android-smoke.json` |
| 帧表现（gfxinfo，滚动后） | 124 帧，janky 0%，p50/p90/p95 5ms，p99 10ms，Missed Vsync 0 | 审计会话实测 |
| 内存（MuMu） | PSS 104,795KB / RSS 190,716KB | 同上 |
| 16KB 页对齐 | arm64-v8a 与 x86_64 的 `libstackview_core.so` LOAD 段全部 `0x4000` | `evidence/android-smoke.json` |
| 预测返回 | 阅读器→书架→桌面两次返回落点正确，logcat 有 `IOnBackInvokedCallback` | 同上 |
| Flutter 能力边界 | flutter#28417「BitmapRegionDecoder equivalent」2019-02-24 起 open——Dart 层无源矩形分块解码 | 反方报告 |
| RN Windows | RNW 文档版本选择器最高 0.85（core 0.89）；自定义 `.ttf` 在新架构未支持（RNW#15316，open） | 建设者报告 |

## 4. 使用方法

1. **复核触发时**（ADR §9 条件成立）：先读 `facts/` 确认基线，再读 `reports/` 定位缺陷编号，然后按编号去一手来源核对**当前状态**，最后更新 ADR——不在会话里凭记忆重评。
2. **转回归用例**：`reports/` 中标「open / 未修复」且命中本项目路径的条目，应逐条落到 `tools/` 验证脚本或 CI 断言（已转的见 ADR-0005 Gate W0、ADR-0006 Gate A0）。
3. **引用纪律**：引用本目录时给出具体文件名与章节，不写「审计报告说」这种不可核验表述。

## 5. 已知缺口（随存档登记）

- WPF 反方报告缺失（子代理模型侧中断），WPF 结论以建设者 + 本机实测为准。
- winui3-cpp 建设者/反方报告缺失，C++/WinRT 结论以本机 spike 日志与事件日志为准。
- ~~Windows 外部 UIA 空树的环境侧成因未定~~ → **已定因（2026-12-25）**：环境无问题，空树来自 .NET 包装层；剩余缺口是自绘内容缺 provider（ADR-0005 W0-1）。
- 条漫长图切片空白根因未定（ADR-0005 Gate W0-2）。
- Android 无真实 16KB 页设备、无低端真机数据、无 Baseline Profile / Macrobenchmark（ADR-0006 Gate A0）。
