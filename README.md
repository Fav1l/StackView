# 栈View · StackView

> 一个 **flash、lite、低占用** 的原生 **漫画 + 小说** 双端阅读器：Windows（Win32 纯 Rust 自绘）+ Android（Kotlin + Compose），共享同一个 Rust 内核。

> **⚠️ 已废弃（unmaintained / archived）—— This repository is no longer maintained.**
> 这是一个未完成的学习型项目；代码按原样（as-is）保留，不再更新、不再接受 issue / PR。
> 如想继续，请自行 fork。项目背景与遗留问题见 [docs/roadmap.md](docs/roadmap.md) 与 [AGENTS.md](AGENTS.md)。

![Android 首页：双轨发现](docs/assets/stackview-android-home.png)

## 这是什么

- **双内容 50/50**：小说与漫画各占一半，同一套壳层/封面语言/内核底座，各有各的阅读交互。
- **本地优先**：TXT / CBZ / 漫画图片文件夹导入，进度、书签、样式、笔记全在本机 SQLite（library.db）。
- **在线发现（部分完成）**：小说「就爱文学」频道页（男生 / 女生），漫画「栗子」三大排行；已接在线阅读、缓存、全文搜索。
- **双端**：Android（Kotlin + Compose）与 Windows（Win32 纯 Rust，Direct2D 自绘）；共享 crates/stackview-core。

## 目前做到哪了（诚实版）

| 能力 | Android | Windows |
|---|---|---|
| 书架 / 本地 TXT / CBZ 导入 | ✅ | ✅（M2.3 基线） |
| 本地小说阅读器（翻页 5 模式、PTQ 仿真、样式/字号/亮度） | ✅ | ✅ |
| 本地漫画阅读器 | ✅ | ✅ |
| 在线发现首页（双轨 / 频道 / 排行榜） | ✅ 部分 | 🚧 仅 Screen::Discovery 初版、未实机验证 |
| 在线阅读器（共用书架同款阅读器） | ✅ 小说；❌ 漫画未并轨 | ❌ 未接 |
| 全文搜索（已缓存章节） | ✅ | ❌ |
| 划线 / 想法（选区） | 🚧 有已知缺陷，见下 | ❌ |

### 已知问题

- **M2.4 未完成**：在线漫画还走旧的 OnlineComicReaderScreen（与书架阅读器不一致）；书源搜索页未做；PTQ 仿真翻页没有长按；选区交互有 bug（拖动不实时、无起止手柄、浮条不跟随选区）。
- **Windows 同构仅到 cargo check**：Screen::Discovery 只有 text-only 初版；频道页 / 在线阅读 / 搜索未接。
- 若干 UI 细节不一致、配色反复迭代未定稿。
- 详细状态与欠账：[docs/roadmap.md](docs/roadmap.md)、[AGENTS.md](AGENTS.md)。

## 仓库结构

    apps/android/                 Android 客户端（Kotlin + Jetpack Compose）
    apps/windows/                 Windows 客户端（Win32 纯 Rust 自绘，Direct2D/DirectWrite）
    crates/stackview-core/        共享 Rust 内核（SQLite 存储 / 领域模型 / 平台直连 / command 动词）
    crates/stackview-jni/         Android JNI 桥
    docs/                         ADR、roadmap、调研、审计与截图
    tools/                        校验脚本与证据工具

## 快速开始

### 环境

- Rust **1.100.1**（见 rust-toolchain.toml）
- Android：JDK 17、Android SDK（API 36）、NDK 30.0.16248370、Gradle（apps/android/gradlew）
- Windows：Windows 10/11（仅 stackview-windows 需要）

### 测试 / 构建（Rust）

    cargo fmt --all -- --check
    cargo clippy --workspace --all-targets --offline -- -D warnings
    cargo test --workspace
    cargo build -p stackview-windows --release       # → target/release/StackView.exe

### Android 构建

    $env:JAVA_HOME = '<JDK 17>'
    $env:ANDROID_HOME = '<Android SDK>'
    $env:ANDROID_NDK_HOME = '<NDK 30.0.16248370>'
    cd apps/android
    .\gradlew.bat :app:assembleDebug

JNI 库（apps/android/app/src/main/jniLibs 里已有编译产物）重编：

    cargo ndk -t arm64-v8a -t x86_64 -P 24 -o apps/android/app/src/main/jniLibs build --release -p stackview-jni

## 文档地图

- [docs/roadmap.md](docs/roadmap.md) —— 里程碑（M0 → M2.4）、已完成 / 未完成、验收证据入口
- [docs/adr/](docs/adr/) —— 架构决策记录（ADR-0001 … ADR-0006）
- [AGENTS.md](AGENTS.md) —— 产品理念与工程红线（写得很长，但这就是这个项目的「为什么」）
- [docs/process/](docs/process/README.md) —— 流程：工程手册、发布、事故复盘、AVD 策略
- [docs/research/](docs/research/) —— 调研（字体、阅读工效学、平台接口实测）
- [docs/audit/](docs/audit/) —— 审计 / 证据快照

## 贡献

见 [CONTRIBUTING.md](CONTRIBUTING.md)。提交前请跑 cargo fmt --check / clippy / cargo test（见上）。
行为准则：[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)。安全问题：[SECURITY.md](SECURITY.md)。

## 许可

第三方组件与许可清单（必读）：[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)（第三方代码/字体各自保持原许可，不随本项目协议变更）

- 本项目代码：**MITNC-1.1（MIT + No Capture License，source-available，非 OSI 开源协议）**，见 [LICENSE](LICENSE) 与上游说明 [the-shop/mitnc](https://github.com/the-shop/mitnc)。
- 第三方许可（随仓库保留，勿删）：
  - 霞鹜文楷 Lite 字体：OFL 1.1 —— [docs/licenses/LXGWWenKai-Lite-OFL.txt](docs/licenses/LXGWWenKai-Lite-OFL.txt)
  - PTQFlipper（仿真翻页移植来源）：MIT —— [docs/licenses/PTQFlipper-MIT.txt](docs/licenses/PTQFlipper-MIT.txt)

## 免责声明

- 本项目仅供学习与研究。**不提供、不托管任何内容**；「在线发现」只对公开页面做结构化解析。
- 不包含任何第三方书源 / 图源清单（docs/samples/*.json 不入库，见 [docs/samples/README.md](docs/samples/README.md)）。
- 与掌阅 iReader 等商业产品**没有任何关系**；文档中的相关提法仅为互操作性研究/参考记录，不含其素材或代码。
- 请自行确保你对任何内容的使用符合当地法律与目标站点的条款。

---

*状态：已废弃（archived · unmaintained）。*
