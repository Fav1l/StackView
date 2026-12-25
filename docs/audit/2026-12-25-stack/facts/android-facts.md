# StackView 安卓端事实（主代理核实，2026-12-25）

## 产品
- 栈View：Android + Windows 双端原生阅读器，小说 50% / 漫画 50%。
- 理念：flash、lite、低占用、启动快、好看、原生感、细节自研、不赶工期。
- 红线：原生、无 WebView 正文、拒绝 Electron/Flutter 套壳/跨平台模拟 UI（AGENTS.md §3）。

## Android 现状（实测 2026-12-25）
- Kotlin 2.3.20 + Compose BOM 2026.03.01 + AGP 9.0.1 + Gradle 9.1.0；compileSdk/targetSdk 36、minSdk 24；JVM 17。
- 单 Activity（MainActivity）+ FeatureHostActivity；未使用 androidx.navigation / Navigation 2 / Nav3，导航为自写状态机（StackViewApp.kt 的 open 状态 + BackHandler）。
- 依赖极少：core-ktx、lifecycle 2.10、activity-compose 1.13、compose ui/foundation/material3；无支付/推送/地图/相机/统计 SDK；无 Koin/Hilt；无 Room（数据层走 Rust JNI：CoreBridge -> stackview-core SQLite library.db）。
- 源码：40 个 .kt，约 10,975 行。ui/prototype/PrototypeApp.kt 170KB 为 M1 脚手架（AGENTS 已冻结、待 M2.3 退役）；PTQFlipper 5 文件整库移植（PTQBookPageViewInner.kt 77KB）；正式 feature.* 含 Library/TextReader/ComicReader。
- 自绘重负载：PTQ 仿真翻页（三页 Bitmap 缓存 + Canvas 合成）、条漫长图切片（BitmapRegionDecoder）、Canvas 文本分页。
- 无 Baseline Profile，无 Macrobenchmark 模块。
- 无 Android CI：.github/workflows/ci.yml 只有 Rust fmt/clippy/test，无 Gradle job。
- 实测：assembleDebug 成功；lintDebug 初始 5 errors / 47 warnings / 13 hints（已修：List#removeFirst->removeAt、windowLightNavigationBar 移入 values-v27、ComponentActivity.dispatchKeyEvent 改 onKeyDown/onKeyUp），修复后 assembleDebug + lintDebug BUILD SUCCESSFUL。
- 状态更新：原 38 处 _state.value = 赋值、0 处 _state.update（正在批量改为 update{}）。
- 列表：LibraryScreen items(key={it.id})；ComicReaderScreen itemsIndexed(key=item.key)；TextReaderScreen 章节/书签仍 items(count) 无 key。
- 返回：androidx.activity.compose.BackHandler；manifest 未声明 enableOnBackInvokedCallback。
- targetSdk 36；已 enableEdgeToEdge()；manifest 无 screenOrientation / resizeableActivity / windowOptOutEdgeToEdgeEnforcement。
- 模拟器：MuMu 1080x1920 Android 15（127.0.0.1:16384）；用户真机绝不可碰。

## 已知 AI 失败模式（需逐条核查）
- Navigation 2 代际错误；Nav3 stable 但需 pin alpha。
- 弃用 API：ContextualFlowRow、TestCoroutineDispatcher、FlowRow overflow、AnchoredDraggableState.confirmValueChange。
- _state.value= 竞态；LazyColumn 缺 key/contentType；GlobalScope 泄漏。
- target API 36：edge-to-edge 不可 opt-out；>=600dp 不得锁方向/限制 resize；预测返回启用后不再走 onBackPressed/KEYCODE_BACK。
- Baseline Profile 必须覆盖应用代码（Macrobenchmark），Compose 自带 profile 只覆盖库内部。
- 模拟器 != 真机（相机/NFC/蓝牙/GPS/厂商 ROM）。
- KMP/CMP：AI 会生成 Android-only 的 Room/LocalContext/R.string/Jetpack Navigation，Android 编译通过而 iOS 构建失败。

## 评分维度与权重（满分 10）
产品目标匹配 20%；实际性能 15%；AI 生成/调试稳定性 20%；生态与文档 8%；部署依赖 7%；可验证性 15%；长期维护 10%；已知缺陷 5%；Play 政策合规 5%。
