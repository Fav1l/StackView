# 仿真翻页开源项目核对（用户提供清单，2026-12-25）

> 针对用户列的跨平台项目做资料核对。已读源码：PTQFlipper（MIT）。libreadview zip 下载不完整，未读其源码（只列用户描述，不当作证词）。轻悦时光(qysg)按用户指示不再采用。

## Android
- **libreadview (Peyilo)** — MIT, Kotlin. 用户描述：EffectFactory 可切 CURL / GOOGLE_CURL / IBOOK_SLIDE / COVER / SLIDE / SCROLL，支持 TXT。状态：zip 下载未完整，未读源码。
- **PTQFlipper / PTQBookPageView (FantasticPornTaiQiang)** — MIT, commit e890131. **已读源码**（`ptqbookpageview/src/main/java/ptq/mpga/ptqbookpageview/widget/PTQBookPageViewInner.kt`, 77,132 B）：Compose implementation；`AllPoints` + `quadraticBezierTo` 构造多条 Bezier 边；**distortionInterval=25 / bezierEdgeDownSampling=50**（示例 NovelActivity 用 20）；`nativeCanvas.drawBitmapMesh(distortBitmap, bitmapMeshCount…)` 扭曲；6 条 shadowPaths + RadialGradient 光泽（shadow12Color 0.28、shadow3 0.6、lustre 0.02）；有按压拖动状态机 Loose/WMin/ThetaMin/Tight。结论：**是「贝塞尔边缘 + 网格扭曲」的 Compose 版**，与我们的 clean-room 贝塞尔同思路，但完整状态机/网格要 77KB，本轮不整库接入。
- android-PageFlip (eschao) — Apache-2.0，OpenGL ES 2.0 3D curl；不适用于当前 Compose Canvas 方案。
- xiaoyangmoa/eBook, woodwen/readerView — 完整阅读器参考，未读源码。

## 其他（用户清单，未逐一看源码）
- iOS: iOS-PageCurl-OpenGL、XBPageCurl；UIPageViewController .pageCurl。
- Web: StPageFlip (Nodlik)、xiuxian-novel。
- Flutter: turnable_page、flutter_page_curl。

## 我们采用的
按用户「改用贝塞尔吧」：mode0 改用 `PageCurlBezier.kt` 的 clean-room legado 式贝塞尔纸角卷页（公式来自 docs/research/page-turn-references.md §2.3）：M→c1/c2→s1/s2→e1/e2→v1/v2 的 cut/reveal/back 三条 quadratic Bezier 路径、Householder 镜像背面、越界重投影。旧 PageCurlCylinder 留档未用。


## 全部移植完成（第十一轮）
已将 PTQFlipper 5 个 Kotlin 源文件整库复制入 `apps/android/app/src/main/java/ptq/mpga/ptqbookpageview/widget/`（MIT，版权见 docs/licenses/PTQFlipper-MIT.txt），PagedChapterReader mode0 → PtqMode0Reader。
