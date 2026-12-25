# 安卓验证环境策略（Android Emulator Policy）

> 状态：**强制**（2026-12-25 用户指令）。本文件细化 [AGENTS.md](../../AGENTS.md) 第 7 节「设备红线」，冲突时以 AGENTS 为准。
> 落地代码：[`tools/android_env.py`](../../tools/android_env.py)（分类与风险探测）、[`tools/verify_android_smoke.py`](../../tools/verify_android_smoke.py)（冒烟门禁）。

## 1. 环境分级

| 级别 | 环境 | 用途 | 能否作为最终结论 |
|---|---|---|---|
| **主验证环境** | **Android Studio Emulator（AVD）** | 主开发、调试、IDE 预览、Layout Inspector、Profiler、Macrobenchmark、标准设备验证 | **可以**（仍不等于真机） |
| 辅助环境 | 第三方模拟器（MuMu / Nox / LDPlayer / BlueStacks / MEmu） | AI agent 自动化脚本、补充设备矩阵、特定 x86_64 场景 | **不可以**（auxiliary only） |
| 禁止 | 用户真机 `Z81QAEZ6222KH` | — | 任何情况都不允许 |

**硬规则**：

1. 不得默认用 MuMu 或其他第三方模拟器替代 AVD。
2. 第三方模拟器**不得作为唯一验证环境**，**不得承担「应用在真实 Android 设备上能否运行」的最终判断**。
3. **不得因执行速度优势把第三方模拟器升格为主验证环境。**
4. `emulator-5554` 之类序列号本身不代表「官方」——必须用 `adb emu avd name` 是否返回 AVD 名来判定（MuMu 也会占用 5554 / 16384 这类端口）。

## 2. 环境分类实现

`tools/android_env.py` 用可核验的运行时事实分类，不靠端口或猜名字：

| 判据 | 含义 |
|---|---|
| `adb emu avd name` 返回非空 | **Android Studio Emulator（AVD）**，唯一主环境判据 |
| `ro.kernel.qemu=1` 或 `ro.hardware` 为 ranchu / goldfish / cuttlefish，或 model 命中第三方关键字，但**没有** AVD 名 | 第三方模拟器 |
| 无任何模拟器标记 | 物理设备（禁止） |

实测（2026-12-25）：

| 序列号 | 分类 | 依据 |
|---|---|---|
| `emulator-5556` | `android-studio-avd`（AVD `stackview_api36`） | `adb emu avd name -> stackview_api36` |
| `127.0.0.1:16384` | `thirdparty-emulator`（MuMu，`YOK-AN10`） | 有 qemu 标记但无 AVD 名 |
| `emulator-5554` | `thirdparty-emulator` | 同上（是 MuMu 的别名端口，不是官方窗口） |

## 3. 第三方模拟器的已知风险（必须记录并排除后才能引用结果）

| 风险 | 表现 | 处置 |
|---|---|---|
| **ADB 版本冲突** | 第三方自带旧 adb 抢占 **5037** 端口，踢掉 SDK 的 adb server，导致设备反复断开、安装失败 | 固定用 `E:/tools/android-sdk/platform-tools/adb.exe`；`third_party_risks()` 读出 5037 监听进程路径并判断是否为 SDK 版；模拟器更新后重新核对 |
| **ARM 翻译层脆弱** | x86_64 宿主跑 arm64-only 载荷依赖 houdini 等翻译层；若环境修补过 ART native-bridge，会出现指向 AARCH64 的 `UnsatisfiedLinkError` | 读取 `ro.dalvik.vm.native.bridge` / `ro.product.cpu.abilist` 记录；**此类崩溃不得归因到应用业务代码** |
| **GMS 缺失** | 部分第三方镜像不带 Google Play 服务 | 探测 `com.google.android.gms`；Firebase / Maps / 推送类能力**不得**在第三方模拟器做最终验证 |
| **消费级运行时** | 第三方多为游戏运行时，不是开发模拟器 | 其行为**不得**替代官方模拟器对 Android 设备行为的判断 |

`third_party_risks()` 输出字段：`adb_server{port,pid,path,is_sdk}` / `arm_translation{native_bridge,abilist,active}` / `gms{present}` / `consumer_runtime`。

## 4. 结论标注规则

任何 UI、性能、兼容性结论都必须标注验证环境，三种标注互不等价：

| 标注 | 含义 |
|---|---|
| `Android Studio Emulator (AVD <name>)` | 官方模拟器结果，可作为「模拟器通过」结论 |
| `third-party emulator (<serial>, model <model>) - auxiliary evidence only` | 辅助证据，**不得**当作真机或官方模拟器结论 |
| `physical device` | 禁止出现（用户真机不碰） |

- **模拟器通过不等于真机通过。** 相机、NFC、蓝牙、真实 GPS、厂商 ROM 差异按需真机验证；当前真机红线禁止，故只能**明确标注为未验证**，不许冒充已验证。
- 冒烟报告由 `conclusion_scope` 字段承载：`primary`（AVD）/ `auxiliary`（第三方）。

## 5. 脚本行为（已实现）

```bash
# 主环境：自动挑选 AVD（没有 AVD 就拒绝运行，退出码 2）
python tools/verify_android_smoke.py

# 辅助环境：必须显式声明，报告带 third_party_risks 且 conclusion_scope=auxiliary
python tools/verify_android_smoke.py --allow-thirdparty --serial 127.0.0.1:16384
```

- 拒绝真机序列号（硬编码 `BANNED_PHYSICAL_SERIALS`）。
- 拒绝未知环境（除非显式 `--allow-thirdparty`）。
- 报告 fail-closed：缺少任一必需检查项即判失败，不允许「只跑出部分检查就通过」。

## 6. 本机 AVD 现状

| 项 | 值 |
|---|---|
| 组件 | `emulator` 37.3.10 + `system-images;android-36;google_apis;x86_64` |
| AVD | `stackview_api36`（pixel_6 模板，1080x2400，512MB SD） |
| AVD 路径 | `C:/Users/<user>/.android/avd/stackview_api36.avd` |
| 加速 | `emulator -accel-check` 得到 `WHPX(10.0.26300) is installed and usable` |
| 启动 | `emulator -avd stackview_api36 -port 5556 -no-snapshot -no-boot-anim -no-audio -gpu auto` |

**注意**：不要用 `-no-window` 起主环境（用户看不到窗口，也无法做 IDE / Layout Inspector 验证）。

## 7. CI 与托管 runner

- GitHub 托管 runner **没有交互桌面、也没有 AVD**，因此运行时冒烟**不**放进 `ci-gate`，由本地或自托管执行并把 `smoke-summary.json` 与截图归档。
- CI 里能做的只有静态部分：`assembleDebug` + `lintDebug` + `testDebugUnitTest`（见 [ci-gate.md](../ci-gate.md)）。
- 若将来接自托管 runner，必须先用 `tools/android_env.py` 确认拿到的是 AVD，否则结论标 `auxiliary`。
