# 栈View · StackView

> 一个 **flash、lite、低占用** 的原生 **漫画 + 小说** 双端阅读器：Windows（Win32 纯 Rust 自绘）+ Android（Kotlin + Compose），共享同一个 Rust 内核。

> **当前状态：V2 已完成并并入 `main`，仓库已设为只读归档。** 路线与门禁证据见 [docs/v2/roadmap.md](docs/v2/roadmap.md)。

> **本项目全部由 AI 开发**：代码、文档、测试与截图均由 AI 生成，按里程碑人工验收。
> 仓库里的 [AGENTS.md](AGENTS.md) 只是开发期间写给 AI 的协作说明，**不是使用或参与本项目的前置要求**。

<p>
  <img src="docs/assets/v2-android-novel.png" width="230" alt="Android 发现页 · 小说轨">
  <img src="docs/assets/v2-android-comic.png" width="230" alt="Android 发现页 · 漫画轨">
  <img src="docs/assets/v2-android-reader-selection.png" width="230" alt="Android 阅读器选区">
</p>

![Windows 发现页（双轨编辑台）](docs/assets/v2-windows-discovery-novel.png)

## 这是什么

- **双内容 50/50**：小说与漫画各占一半，同一套壳层/封面语言/内核底座，各有各的阅读交互。
- **本地优先**：TXT / CBZ / 漫画图片文件夹导入，进度、书签、样式、笔记全在本机 SQLite（library.db）。
- **在线发现**：小说「就爱文学」频道页（男生 / 女生），漫画「栗子」日 / 国 / 韩三榜；双端各有发现页，Android 已接在线阅读与缓存。
- **双端**：Android（Kotlin + Compose）与 Windows（Win32 纯 Rust，Direct2D 自绘）；共享 crates/stackview-core。

## 目前做到哪了（诚实版）

| 能力 | Android | Windows |
|---|---|---|
| 书架 / 本地 TXT / CBZ / 图片文件夹导入 | ✅ V2 双列书架 + 入栈 sheet | ✅ |
| 本地小说阅读器（翻页 5 模式、PTQ 仿真、样式/字号/亮度） | ✅ V2 快速面板（显式字体/行距/纸样） | ✅ |
| 本地漫画阅读器 | ✅ V2 token 化 chrome + 章/页格/书签 sheet | ✅ |
| 在线发现首页（双轨 / 频道 / 排行榜） | ✅ 就爱文学频道 + 栗子三榜 | ✅ V2 双轨编辑台（实机截图验证） |
| 在线阅读器（共用书架同款阅读器） | ✅ 小说；❌ 漫画未并轨 | ❌ 未接 |
| 全文搜索 | ✅ 本地书检索全书章节；在线阅读只检索已抓取章节 | ❌ |
| 长按选区 / 划线 / 复制 / 想法 | ✅ 长按选词（平台 ICU）＋字符级拖动扩选＋起止手柄＋松手后浮条贴选区 | ❌ |
| 划线 / 想法管理 | ✅ 「我的 · 笔记」按书聚合，逐条可删除 | ❌ |
| 统一设计 token（Compose ↔ Rust） | ✅ 生成 + 0 裸色门禁 | ✅ 同源引用 |

### 已知问题

- **阅读理解器**：选区只在本页内生效（拖出页面不会跨页扩选）；TOC 面板只有列表虚拟化与当前章定位，未加关键词过滤；PTQ 跨章中帧录屏未采集。
- **笔记**：条目可看不可跳——点击不会回到原句（`NoteCard` 还没有 onClick）。
- **在线漫画**：仍走旧的 `OnlineComicReaderScreen`，与书架阅读器未完全并轨；书源搜索页未做。
- **在线封面**：个别条目封面显示为空白块（如韩漫排行第 1 名「健身馆教练」，同屏其它封面正常），原因未定位；不用占位图或伪造封面去遮盖。
- **Windows**：`Screen::Discovery` 卡片不可点进详情；无划线/想法；DPI 截图只覆盖当前 150%。
- **性能**：Release 150% DPI 下峰值 WS `94.3MB`（≤100）、空闲 `63.2MB`（≤70）；长条漫滚动 p95 `16.90ms` 达标，但存在 `81.3ms` 单帧尖峰。
- 详细状态与欠账：[docs/v2/roadmap.md](docs/v2/roadmap.md)、[AGENTS.md](AGENTS.md)。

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

- [docs/roadmap.md](docs/roadmap.md) —— 现行路线入口（指向 V2）
- [docs/v2/roadmap.md](docs/v2/roadmap.md) —— V2 各阶段已完成项、实测门禁数字与未完成项
- [docs/adr/](docs/adr/) —— 架构决策记录（ADR-0001 … ADR-0006）
- [AGENTS.md](AGENTS.md) —— AI 开发期间使用的协作说明（非使用或贡献的前置要求，可跳过）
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
  - Material Icons（「有想法」标记的铅笔字形）：Apache 2.0 —— [docs/licenses/MaterialIcons-Apache-2.0.txt](docs/licenses/MaterialIcons-Apache-2.0.txt)

## 免责声明

- 本项目仅供学习与研究。**不提供、不托管任何内容**；「在线发现」只对公开页面做结构化解析。
- 不包含任何第三方书源 / 图源清单（docs/samples/*.json 不入库，见 [docs/samples/README.md](docs/samples/README.md)）。
- 与掌阅 iReader 等商业产品**没有任何关系**；文档中的相关提法仅为互操作性研究/参考记录，不含其素材或代码。
- 请自行确保你对任何内容的使用符合当地法律与目标站点的条款。

---

*状态：V2 已完成并归档；仓库设为只读，不再接受 issue / PR。*
