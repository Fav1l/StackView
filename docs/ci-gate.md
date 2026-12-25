# CI 门禁（合并前必须为绿）

> 建立：2026-12-25（用户硬约束：CI 门禁优先于任何技术栈选型/迁移结论）。
> 工作流：[`.github/workflows/ci.yml`](../.github/workflows/ci.yml) · PR 模板：[`.github/pull_request_template.md`](../.github/pull_request_template.md)

## 门禁组成

| Job | Runner | 命令 | 目的 |
|---|---|---|---|
| `fmt` | ubuntu-latest | `cargo fmt --all -- --check` | 格式一致性 |
| `core-linux` | ubuntu-latest | `cargo test --workspace --exclude stackview-windows --locked`；`cargo check -p stackview-jni --locked` | 不依赖 Windows UI 的共享内核测试（当前 47 项）与 JNI crate 编译 |
| `windows` | windows-latest | `cargo check --workspace --all-targets --locked`；`cargo clippy --workspace --all-targets --locked -- -D warnings`；`cargo test -p stackview-core --locked`；`cargo test -p stackview-windows --locked` | 壳与内核全量编译检查、clippy 零告警、Windows 侧 5 项单测 |
| `android` | ubuntu-latest | JDK 17 + Android SDK → `./gradlew --no-daemon :app:assembleDebug :app:lintDebug :app:testDebugUnitTest`；失败时上传 lint 报告 | Android 编译、**lint 错误即失败**（`abortOnError` + `Deprecation`/`NewApi`/`RestrictedApi` 升 error）、JVM 单测 |
| `docs` | ubuntu-latest | Python 3.12 → `python tools/check_docs_links.py`；`git show --check --format= HEAD` | 全仓 Markdown 相对链接 0 坏；提交无空白错误与冲突标记 |
| `ci-gate` | ubuntu-latest | 汇总 `needs` 的五个 job | 唯一必需状态检查；任何前置失败则 gate 失败 |

`fmt` / `core-linux` / `windows` / `android` / `docs` 五个 job **并行**执行；`windows` 内 shell 与内核全量编译检查不依赖 `core-linux` 的产物；`android` 只依赖 Gradle 与 Android SDK；`docs` 只依赖 Python 与 git。

## 合并门禁设置（有远端后立即启用）

1. 推送仓库并开启 GitHub Actions。
2. 在 `Settings → Branches` 对 `main` 添加分支保护规则：Require status checks to pass → 选择 **`ci-gate`**；Require branches to be up to date；禁止直接 push。
3. 不配置“跳过 CI”的自动合并；失败时先修，不得绕过。

> 当前仓库无 git remote，因此本次只完成了工作流落盘与**本机等价验证**（见下）；GitHub 托管执行待远端建立后确认。

## 本机等价验证（2026-12-25，Windows）

```powershell
cargo fmt --all -- --check
cargo clippy --workspace --all-targets --offline -- -D warnings
cargo test -p stackview-core --offline
cargo test -p stackview-windows --offline
```

结果：fmt 通过；clippy `-D warnings` 通过（0 告警）；stackview-core 47 passed；stackview-windows 5 passed。

## 运行时冒烟（不进 GitHub 托管 runner，必须本地或自托管跑并把产物归档）

> **本机 Python 注意**：PATH 里的 `python` 是 JoyClaw 内置精简版，**缺 `_ctypes`**，所有 Win32 冒烟脚本都会在 `import ctypes` 处失败。必须用完整解释器：
> `C:\Users\LP-WIN-NXUNE\AppData\Local\Programs\Python\Python312\python.exe`（已实测 3.12.10 带 ctypes）。

托管 runner 没有交互桌面、也没有 Android Studio Emulator（AVD），因此下列脚本**不**放进 `ci-gate`，但每次涉及窗口/列表/翻页的改动必须跑并把 JSON/截图路径写进 PR：

| 平台 | 脚本 | 断言 |
|---|---|---|
| Android | `tools/verify_android_smoke.py` | **验证环境策略**：默认自动选择 Android Studio Emulator（AVD），无 AVD 时 exit 2；第三方模拟器须显式 `--allow-thirdparty` 且报告标 `conclusion_scope="auxiliary"`；报告写入 `environment_label` / `third_party_risks`（策略见 [process/android-emulator-policy.md](process/android-emulator-policy.md)）。断言：拒绝真机序列号；安装；冷启动计时；书架/阅读器截图体积；空书架自动播种（debug `FeatureHostActivity`，夹具写入应用内部目录）；`ComicReader: restored` 日志；两次返回键落点（阅读器→书架→桌面）；无 `FATAL EXCEPTION`；`.so` LOAD 段 16 KB 对齐 |
| Windows | `StackView.exe --self-test <json>` | 21 项 IME/字体/Tab/前台不被抢 |
| Windows | `python tools/verify_win_restore.py` | 强杀（TerminateProcess）后 `char_offset` / `page_index` / `page_ratio`+`mode` 三模式原位恢复 |
| Windows | `StackView.exe --bench <dir>` | 小说 642 页、漫画 150 页、5 张 12000–20000px 长图、位图缓存 ≤ 预算（`--cache-mb`，默认 24MiB，clamp 16–256）、帧时间 p95 |
| Windows | `tools/uia_probe.cpp`（`cl /utf-8 /EHsc /MT uia_probe.cpp /Fe:uia_probe.exe /link ole32.lib oleaut32.lib uiautomationcore.lib user32.lib gdi32.lib`） | 原始 COM `IUIAutomation` 读树：`--std` 基线应得 `Edit`(`ValuePattern` 往返) + `Button`(`InvokePattern`)；对 StackView 窗口应能读到原生控件与（W0-1 完成后）自绘节点 |
| Windows | `python tools/verify_win_strip_pixels.py` | 条漫切片 trace（hits>0 / misses==0 / vis_top≥0）与像素（标尺红刻度、纸面色占比、占位色不占优）**同时**成立；异常路径 fail-closed（缺任一必需检查即失败） |

当前基线（2026-12-25）：Android 冒烟 **14/14 通过，Android Studio Emulator（AVD `stackview_api36`，primary）**；Windows 自测 20/20、强杀恢复 3/3、条漫像素门禁 9/9（Gate W0-2）、`--bench` 默认 24MiB 缓存 `gate_checks` 全项 true（含新增 `peak_ws_under_100mb`）。**内存红线 2026-12-25 修订：空闲 WS ≤70MB、全量压力峰值 WS ≤100MB**（原 80MB 经两轮深挖证明在 GPU 驱动 + D2D 栈下结构性不可达，账目见 [ADR-0005](adr/0005-windows-desktop-stack-audit.md) §5.4 W0-3；实测环境：NVIDIA / 150% DPI / 2560×1440，Release 硬件渲染）。

## 文档与流程门禁（同一 `ci-gate` 内）

- **链接**：`tools/check_docs_links.py` 扫描全仓 `.md` 的相对链接（跳过代码块与行内代码），任何一条指向不存在的路径即失败。
- **空白**：`git show --check` 拦住行尾空白、空格缩进、冲突标记。
- **文档分工**：理念/红线 → [AGENTS.md](../AGENTS.md)；架构 → `docs/adr/`；里程碑 → [roadmap.md](roadmap.md)；**怎么改/怎么验/怎么发/怎么复盘 → [process/README.md](process/README.md)**；审计与事故证据 → `docs/audit/<日期>-<主题>/`（只追加）。

## 绑定到失败模式的 AI 验证纪律

- **任何新增/修改的公共 API** 必须触发 `cargo check --workspace --all-targets --locked`（CI 的 windows job 已强制）。
- `clippy -D warnings` 不得静默放过；需要豁免时必须写清理由并最小化（当前仅 `too_many_arguments`、`unused_unsafe` 两处 crate 级 allow 有注释，其他均为具体函数级 allow）。
- **涉及窗口 / 对话框 / 列表虚拟化的改动**必须附可重复的运行时冒烟步骤（命令、环境、观察结果、日志/截图路径）；PR 模板已列必填项。
- **禁止 AI 仅凭读代码判断 COM/WinRT 生命周期正确性**：必须实际运行 + 日志/崩溃事件/截图等可复现证据；仅静态推断的结论必须标“未验证”。
