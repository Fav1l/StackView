# 第三方开源与许可 / Third-Party Notices

> 本项目自身代码采用 **MITNC-1.1**（source-available，见 [LICENSE](LICENSE)）。下面各第三方组件保持各自的原始许可，**不受本项目协议变更影响**。

本仓库用到了以下开源项目。**完整许可文本**在 docs/licenses/ 目录。

## 直接移植 / 内嵌的代码与素材

| 项目 | 用途 | 许可 | 位置 / 许可文件 |
|---|---|---|---|
| **PTQFlipper**（ptq.mpga.ptqbookpageview，© 2023 MPGA） | Android 小说「仿真翻页」5 个源文件整库移植（原包名保留） | MIT | apps/android/app/src/main/java/ptq/mpga/ptqbookpageview/widget/ · docs/licenses/PTQFlipper-MIT.txt |
| **PlayLikeCurl / GoogleCurl**（karankalsi/PlayLikeCurl @915a5a33 → AzukiReader-Next @5a09708b） | 卷页网格波浪几何（已归档页面 PageCurlWave） | MIT | apps/android/app/src/main/kotlin/app/stackview/reader/ui/archive/PageCurlWave.kt · docs/licenses/PlayLikeCurl-MIT.txt |
| **霞鹜文楷 Lite（LXGW WenKai Lite）** | 内置可选阅读字体（OFL 1.1） | SIL Open Font License 1.1 | apps/android/app/src/main/res/font/lxgw_wenkai_lite_regular.ttf · docs/licenses/LXGWWenKai-Lite-OFL.txt |
| **Material Icons**（© Google LLC） | 「有想法」标记的铅笔字形（仅内联 1 枚 edit 字形的 path data，未引入 material-icons 依赖） | Apache-2.0 | apps/android/app/src/main/kotlin/app/stackview/reader/feature/reader/text/TextReaderScreen.kt · docs/licenses/MaterialIcons-Apache-2.0.txt |

## Rust 依赖（Cargo）

完整版本与传递依赖见 [Cargo.lock](Cargo.lock)。直接依赖：

| crate | 用于 | 许可 |
|---|---|---|
| serde / serde_json | 序列化 | MIT OR Apache-2.0 |
| regex | 页面/正文解析 | MIT OR Apache-2.0 |
| encoding_rs / chardetng | TXT 编码检测与转码 | Apache-2.0 OR MIT |
| base64 | 缓存编码 | MIT OR Apache-2.0 |
| flate2 | gzip 解压 | MIT OR Apache-2.0 |
| rusqlite（bundled SQLite） | 本地数据库 | MIT（SQLite: Public Domain） |
| zip | CBZ 解包 | MIT |
| ureq | HTTP 客户端 | MIT OR Apache-2.0 |
| md-5 | 摘要 | MIT OR Apache-2.0 |
| jni（stackview-jni） | Android JNI 桥 | MIT OR Apache-2.0 |
| windows / windows-core（stackview-windows） | Win32 API 绑定 | MIT OR Apache-2.0 |

## Android 依赖（Gradle）

| 库 | 用途 | 许可 |
|---|---|---|
| Kotlin 标准库 / kotlinx.coroutines | 语言与协程 | Apache-2.0 |
| AndroidX Core / Activity / Lifecycle（viewmodel-compose 等） | 系统组件 | Apache-2.0 |
| Jetpack Compose（BOM 2026.03.01）、Material3 | 全部 UI | Apache-2.0 |
| **Coil**（io.coil-kt:coil-compose 2.6.0） | 图片加载 | Apache-2.0 |
| JUnit 4 | 单测 | EPL-1.0 |
| Gradle / Android Gradle Plugin | 构建 | Apache-2.0 |

## 仅作设计/格式参考（未包含其代码）

- **开源阅读 Legado**（LegadoTeam/legado，GPL-3.0）——书源规则格式（ruleSearch / ruleToc / ruleContent）与阅读器交互参考；**未包含其代码**。
- **Koodo Reader**、**KOReader**、**Readium / Thorium**、**Foliate**、**calibre** ——PC/移动阅读器产品设计参考。
- 掌阅 iReader —— 交互/版式最终效果参考（仅参考，无素材、无代码）。

## 工具链

Rust / cargo、Android SDK / NDK、Gradle、Python（PSF License）、Inkscape 等只用于构建与校验，不随仓库分发。
