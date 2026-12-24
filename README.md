# 漫栈 · MangaStack

> 一个 **flash、lite、低占用、好看、好用** 的原生漫画阅读器。Windows 与 Android 双端，独立开发。

**当前状态：M0 技术路线验证完成，M1 体验设计 + 双端可交互原型进行中（2026-12-24）。** 技术路线已确定，双端壳均可构建，共享内核已有可测模块；M1 已建立设计系统、图标系统与功能规范，并在 Windows / Android 落地了可点击的书架与阅读器原型。**还不是可用的漫画阅读器**，原型中的书单均为演示数据。

![Windows M0 技术验证壳](docs/assets/m0-windows.png)

### M1 设计与原型（2026-12-24）

- **设计系统**：颜色 / 字阶 / 间距 / 动效 / 状态 / 双端差异 / 无障碍，含对比度修订。
- **图标系统**：24 个原创语义 SVG，`fill=none`、`stroke=currentColor`、1.8 描边，已过 16px 实测。
- **功能规范**：11 个屏幕、F-01–F-11、质量门 G1–G6、约 100 条验收标准。
- **双端原型**：Windows 书架 + 阅读器可点击/键盘滚动；Android 书架 + 阅读器已上真机，点击「继续读」→ 滚动阅读 → 返回后进度可见。
- **已知缺口**：原型目前的语义色是设计系统的本地镜像，尚未从 `mangastack-core` 的统一 token 直接读取；下一小步是把 Windows / Android UI 改为只引用共享 token，避免两套 UI 再各存一份。

![Windows M1 书架原型](docs/assets/m1-windows-library.png)

![Windows M1 阅读器原型](docs/assets/m1-windows-reader.png)

![Android M1 书架原型](docs/assets/m1-android-library.png)

![Android M1 阅读器原型](docs/assets/m1-android-reader.png)

![Android M1 阅读后返回书架（进度已更新）](docs/assets/m1-android-library-after.png)

## 已确定的路线（ADR-0001）

**Rust 共享内核 + Windows 原生 Win32/Direct2D/DirectWrite + Android 原生 Kotlin/Jetpack Compose**

- **Windows UI**：Rust + `windows` crate 直接调 Win32 / Direct2D / DirectWrite；原生 HWND、DP/DPI、原生 EDIT/RichEdit 处理输入法。**无 WebView、无 Electron、无 JVM**。
- **Android UI**：Kotlin + Jetpack Compose；系统 IME、语义树/无障碍；与 Windows 共用同一 Rust 内核（薄 JNI）。
- **共享内核**：Rust；领域模型、源适配、HTTP、限流、SQLite、缓存、图片变换全部在这里；UI 不解析上游数据。
- **数据**：SQLite（WAL，用户库与缓存索引分库）+ 文件图片缓存；清缓存不删书架与进度；默认 500MiB LRU。
- **预读**：默认前方 4 页，自适应上限 8，绝对上限 12；共享限速 280ms、限流退避、当前页优先、可取消。不是「进一章全拉完」。

完整取舍、候选对比、失败条件与回退路线：[ADR-0001](docs/adr/0001-native-dual-platform.md)。

## M0 验证结果（实测）

| 项目 | 结果 |
|---|---|
| `cargo test -p mangastack-core` | **5 passed**：v7 xorshift32 已知密钥流/参考向量/可逆与长度边界/seed=0 |
| Windows Release 构建 | `target/release/MangaStack.exe` **167,936 bytes**（不含系统 DLL） |
| Windows 渲染 | PrintWindow 在 150% 缩放（1800×1200）下完整自检通过 |
| Windows 窗口出现 | 启动轮询约 **0.05–0.08s**（窗口创建；不等于首帧可交互） |
| Windows 空闲内存（5s） | **WS 115.6MB / private 123.2MB — 未达 80MB 目标，待定位** |
| Android Debug 构建 | **12,782,952 bytes** APK（含 JNI `.so`）；`compileSdk/targetSdk 36`，`minSdk 24` |
| Rust JNI 桥 | 宿主机 `cargo check` 通过；Android `.so`：arm64-v8a **465,016 B** / x86_64 **444,440 B** |
| Android 真机运行 | **已验证**：魅族 17 / Android 13 / arm64 安装并冷启动成功；页面显示 **「Rust 核心已连接 · v0.1.0 · app.mangastack.reader」** |
| Android Debug 基线 | `am start -W TotalTime` 777–1046 ms（冷启 3 次，Debug）；静止 PSS **108,044 KB**；不是 Release 指标 |
| 真实 v7 加密/明文对 | 本地 148,614 字节逐字节一致（验证脚本不随仓库分发样图） |
| 最终 UI / Logo | **未定稿**；正在做体验研究与 3 个原创方向探索 |

Android 真机截图：[顶部](docs/assets/m0-android.png) · [下滑后的 JNI 连接状态](docs/assets/m0-android-bottom.png)。手机屏幕为 1080×2340 / 440dpi。

低占用数字未达门槛这一点已明确写入 ADR；不会把“待优化”写成“已实现”。下一轮 Gate 0 先做内存基线拆分、Win32 输入法与无障碍、139 页长话压测、Android 运行时实测。

## 文档地图

- [技术路线 ADR](docs/adr/0001-native-dual-platform.md) — 决策、架构、SLO、风险与回退
- [路线图](docs/roadmap.md) — M0 → M4 的退出标准与不做的范围
- [框架选型复核](docs/research/framework-comparison.md) — Flutter / Compose / Tauri 等对比证据
- [多源适配契约](docs/research/source-contract.md) — 领域模型、SourceAdapter、限流、缓存、错误语义
- [体验版图](docs/research/experience-landscape.md) — 11 个参考、12 个机会点、3 个首批原型（v1）
- [体验宪章](docs/product/experience-charter.md) — v0.2：已吸收研究，给出具体任务级交互规范
- [品牌与 Logo 探索](docs/research/brand-explorations.md) — 3 个原创方向与概念板
- [品牌方向决定](docs/product/brand-direction.md) — A 已被否决；第二轮 D「破格」主推、E「页签」备选

## 仓库结构

```text
apps/windows/        Rust + Win32 原生壳（当前为 M0 技术验证屏）
apps/android/        Kotlin + Compose 原生壳（当前为 M0 技术验证屏，Gradle wrapper 固定）
crates/mangastack-core/  共享内核种子（APP_ID、v7 transform + 单测）
crates/mangastack-jni/   Android 薄 JNI 桥
docs/                 ADR、研究、路线图、截图
tools/                仅开发用途（截图工具等，不进入发布物）
```

## 本地构建

工具链（本机已验证）：Rust **1.100.1**（`rust-toolchain.toml`）、VS2022 Build Tools（MSVC 14.44 + Windows SDK 10.0.26100）、JDK 17、Android SDK（API 36 / build-tools 36.1）、NDK 30.0.16248370、Gradle wrapper 9.1.0 / AGP 9.0.1 / Kotlin 2.3.20。

```powershell
# 共享内核单测
cargo test -p mangastack-core

# Windows 原生壳（Release；dependencies 用 Cargo.lock 复现）
cargo build --release -p mangastack-windows
.\target\release\MangaStack.exe

# Android（需 JAVA_HOME 指向 JDK 17，并设置 ANDROID_HOME）
cd apps/android
.\gradlew.bat :app:assembleDebug
# -> apps/android/app/build/outputs/apk/debug/app-debug.apk
```

JNI 静态库需要在有 NDK 的环境交叉编译（产物在 `apps/android/app/src/main/jniLibs/`）：

```powershell
$env:ANDROID_NDK_HOME = "<你的 Android SDK>\ndk\30.0.16248370"
cargo ndk -t arm64-v8a -t x86_64 -P 24 -o apps/android/app/src/main/jniLibs build --release -p mangastack-jni
```

本机 SDK 装在 `E:\tools` 下，不属于仓库；`local.properties` 不入库。`rust-toolchain.toml` 固定 Rust 1.100.1（需要时先 `rustup target add aarch64-linux-android x86_64-linux-android`）。

## 产品硬约束（写进代码与验收）

1. **不自绘可编辑文本**：Win32 用原生 EDIT/RichEdit；Android 用系统 IME/Semantics。
2. **发布物无 WebView / Electron / JVM**；Windows 直接 Win32，Android 原生 Compose。
3. **性能只用 Release 测**；没有目标机实测的数字不承诺。
4. **不把用户进度当缓存**：清缓存绝不删书架/进度；默认限速、可取消、可退避。
5. **设计优先于堆功能**：先任务流与体验原型，再做界面；动效必须服务反馈，不能拖慢操作。
6. **版权与源边界**：只接经评审的公开/授权来源；不绕过登录、付费、DRM 或验证码；不随应用分发受版权保护的漫画图片。

## 下一步

M1：体验版图 → 体验宪章 → 搜索/展示/收藏/阅读的关键任务原型 → Logo 三方向选型 → 设计系统 → Gate 0 技术 spike。当前界面与标记会在这一步被替换。

---

内部开发阶段，尚未选择开源许可证；依赖各自遵循其许可证。
