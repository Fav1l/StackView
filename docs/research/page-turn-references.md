# 翻页效果开源实现调研：仿真翻页可移植方案

> 任务：`task-16` · 执行：pageturn-scout · 日期：2026-12-24
> 范围：只调研“仿真翻页（page curl）”的权威开源实现，以及其余四种翻页是否应保持现状；**不改 app 代码**。
> 证据：GitHub REST API、`git ls-remote`、`--filter=blob:none` 稀疏 clone 后读源码（commit / 文件路径 / 行号均于当日核对）。未编译、未运行任何上游 demo。

## 0. 结论（TL;DR）

**首选：采用 legado 系「Canvas 贝塞尔仿真卷页」算法，在 `PagedChapterReader` 内用 Compose `GraphicsLayer` + `Path` + 渐变独立重写（不复制 GPL 源码）。**
它是中文阅读器里最成熟、被引用最广的仿真翻页写法（开源阅读 / 阅读 3.0 及其 fork），几何、翻起页背面镜像、四道阴影、按距离计时的 `Scroller` 都已成型；`huajideshutiao/legado` fork 还有一份 **Compose（`rememberGraphicsLayer` + `clipPath` + `withTransform`）** 的逐函数对照版，可直接当规格书。我们已有的 `PageContent`（行快照 composable）与它的渲染前提完全一致，**不需要把页面先栅格化成 Bitmap**。

**许可证是关键约束：** legado 是 **GPL-3.0**。当前仓库 README 写明“内部开发阶段，尚未选择开源许可证”。因此：
- 若整应用愿意 GPL-3.0 化：可直接移植 `SimulationPageDelegateCompose.kt`（最快，约 1 天）。
- 若不愿 GPL-3.0：**只按本报告的公式与分层自行实现**，不要把 GPL 的代码、注释、变量名逐行搬过来；算法/公式本身不受版权保护，表达（代码）受。
- 若硬性要求“只能复制许可证宽松的现成代码”：次选 **PTQFlipper（MIT）**，但它把 composable 内容录成 Bitmap 再用 `drawBitmapMesh` 扭曲，文件 77KB、状态机复杂、refresh 约束多——迁移成本与风险都明显高于自写一份 legado 式卷页。

**其余四种翻页保持简单，不换实现：**
| 模式 | 建议 |
|---|---|
| 0 仿真翻页 | 换成 §5 的贝塞尔卷页（唯一需要大改） |
| 1 左右覆盖 | **保持现状**：旧页静止 + 新页 `translationX` 盖入，280ms |
| 2 上下滑动 | **保持现状**：整页竖向滑动，280ms |
| 3 无动效 | **保持现状**：直接换页 |
| 4 平移翻页 | **保持现状**：两页同向水平平移，280ms |

这四种都是整页位移，视觉目标已达成，换实现没有收益；不要为了“统一架构”把它们塞进卷页引擎。详见 §6。

---

## 1. 对比总表（2026-12-24 核对）

| # | 来源 | 固定版本 | 许可证 | 形态 | 对 Compose 阅读器的适配 | 搬入工作量 | 结论 |
|---|---|---|---|---|---|---|---|
| A | **legado**（旧 Android View 版，经 `hectorqin/legado` fork 核验） | `da17bb2be` (2026-04-27) | **GPL-3.0** | `Canvas` + `Path` + 镜像矩阵 + 4 组渐变阴影；截图 3 张 Bitmap | 算法可直接照；渲染要改 Compose | 2–3 天（独立写）；1–1.5 天（允许 GPL 直接抄） | **首选（独立实现）** |
| B | **legado Compose Multiplatform fork**（`huajideshutiao/legado`） | `4c1e4171` (2026-12-21) | **GPL-3.0** | `rememberGraphicsLayer` 录制 + `clipPath`/`withTransform` 重写 A | **与我们的 PageContent 结构一一对应，最高** | 同上；可当规格书 | 首选实现蓝本 |
| C | **PTQFlipper**（`FantasticPornTaiQiang/PTQFlipper`） | `e890131` (2023-09-02) | **MIT** | Compose 包 AndroidView；内容 → Bitmap → `drawBitmapMesh` 网格扭曲 + 多状态卷页机 + 6 条阴影路径 | 需 Bitmap 快照 + Android `Canvas` 互操作；文字页会栅格化 | 3–5 天 | 宽松许可次选；不作为首选 |
| D | **android-pagecurl**（`harism/android-pagecurl`） | `7a2c8f15` (2012-06-06) | **Apache-2.0** | OpenGL ES 1.x，纹理页、圆柱卷页网格、逐顶点阴影 | 纯 Compose 不可直接用，需 GLSurfaceView/AndroidView + 纹理 | 5 天+ | 只作 3D 卷页/光照原理参考 |
| E | **轻悦时光 / qysg** | — | — | **未找到 app 源码** | — | — | 不能用；只有书源 JSON 流通 |

> star：legado 官方 47,445；`huajideshutiao/legado` 407；PTQFlipper 91；`harism/android-pagecurl` 1,673（均为查询时点数）。
> 次级、本次**未读源码**的检索命中（不能当依据）：`Peyilo/libreadview`（MIT，30★）、`GarrettKK/Foldchiyomi`（Apache-2.0，46★，Mihon fork 的 page curl）、`AniCanon/mekuri`（MIT，0★）。没有继续评估。

---

## 2. legado / 开源阅读（重点）

### 2.1 官方仓库现状：必须用 fork 快照

- `https://github.com/gedoor/legado`，默认分支 `main`，唯一 commit `9bb0569269ed557753fc3866250970de6d454fcf`（2026-05-27，“公告”）。
- 当日 API 取树只有 2 个 blob：`README.md`（707 B）与 `公告链接.png`；`/license` 返回 404，repo 的 `license` 字段为 `null`。**与 README 里记录的“仓库仅剩 2026-05-27 侵权公告”一致，不能作为代码来源。**
- 有两个可用的 GPL-3.0 公开 fork（`LICENSE` 35,139 B，GitHub license = GPL-3.0）：
  - **`hectorqin/legado`**：`da17bb2bed44f30b12a524c2457e32a20b16fa41`（2026-04-27，19★），保留 **Android View 原版**（推荐读这份看算法）。
  - **`huajideshutiao/legado`**：`4c1e41711e259057062cd4b95adedf51f885391f`（2026-12-21，407★），已改写为 **KMP / Compose Multiplatform**（推荐读这份看 Compose 写法）。
- 两者都是第三方 fork；README 里的“官方”关系无法核实。引用时写清 fork 名 + commit，不要说成 upstream HEAD。

### 2.2 关键文件

旧 Android View（`hectorqin/legado@da17bb2be`）：
- `app/src/main/java/io/legado/app/ui/book/read/page/delegate/SimulationPageDelegate.kt`（613 行）
  - `onDraw` 247；`drawCurrentBackArea` 273；`drawCurrentPageShadow` 340；`drawNextPageAreaAndShadow` 438；`drawCurrentPageArea` 486；`calcCornerXY` 513；`calcPoints` 520；`getCross` 602
- `app/src/main/java/io/legado/app/ui/book/read/page/delegate/PageDelegate.kt` 72–82：`startScroll` 按位移算时长；`scroller` 用 `LinearInterpolator`；`keyTurnPage` 固定传 100。
- `app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt` 525–535：按 `ReadBook.pageAnim()` 选 delegate（simulation 分支新建 `SimulationPageDelegate`）。`defaultAnimationSpeed = 300`（同文件 68）。
- `app/src/main/java/io/legado/app/constant/PageAnim.kt`：cover=0、slide=1、simulation=2、scroll=3、noAnim=4。

Compose KMP fork（`huajideshutiao/legado@4c1e4171`，均在 `ui/src/sharedUiMain/kotlin/io/legado/app/ui/book/read/page/`）：
- `delegate/SimulationPageDelegateCompose.kt`（714 行）：文件头 39–62 有 Android Canvas → Compose 的**逐项映射表**；`calcPoints` 133；`buildPaths` 227；`updateMirrorMatrix` 269；`onAnimStart` 372（`Animatable(0→1) + LinearEasing` 推动 `touchX/touchY`）；`renderPages` 428–514；`drawBackShadow` 520；`drawFolderShadow` 547；`drawShadow` 577–691；阴影颜色/常量 695–713。
- `delegate/HorizontalPageDelegateCompose.kt` 278–314：`renderPageAnimation` 统一骨架（`renderPages` + 外层阴影 `Canvas`）；手势/方向判定在 53–121。
- `delegate/PageDelegateCompose.kt` 68：`DEFAULT_ANIMATION_SPEED = 300`。
- `PageViewComposable.kt`（45,630 B）、`PageContentCanvas.kt`（54,019 B）：文本页/翻页的宿主与绘制。
- `ui/src/commonMain/kotlin/.../page/PageDelegateShared.kt`：跨平台共享状态。
- `foundation/src/commonMain/kotlin/io/legado/app/constant/PageAnim.kt`：同样的 5 种 enum 值。
- 该 fork 的自述说与 app 端 `onDraw` “逐项对齐”，且修了两个坑：几何产 NaN 时跳过曲面退化直出（`pointsValid`，217–222）；背面必须画不透明阅读底色（454–458）。**这两条要在我们的实现里照做。**

### 2.3 算法：一张纸角被拖动的贝塞尔卷页

几何（旧版 `calcPoints`，与 KMP 版 133–222 等价的数学）：

1. **选页脚** `C`：触点 `T` 在左半 → `C.x=0`，右半 → `C.x=W`；上半 → `C.y=0`，下半 → `C.y=H`。并记 `flipSide = (C.x==0 && C.y==H) || (C.y==0 && C.x==W)`（“右上/左下”），阴影与镜像方向都依赖它。
2. **中点** `M=(T+C)/2`，过 `M` 作两条双曲线型的控制点：
   - `c1 = (M.x − (C.y−M.y)²/(C.x−M.x), C.y)`
   - `c2 = (C.x, M.y − (C.x−M.x)²/(C.y−M.y))`（分母为 0 时用 0.1 兜底）
3. **起点**：`s1 = (c1.x − (C.x−c1.x)/2, C.y)`；`s2 = (C.x, c2.y − (C.y−c2.y)/2)`。
   - 越界修正（旧版 543–575）：当 `T.x∈(0,W)` 且 `s1.x` 跑出 `[0,W]`，按比例把 `T`、`M`、`c1`、`c2`、`s1` 重算，保证纸边不飞出屏幕。
4. **交点** `e1 = 直线(T,c1) ∩ 直线(s1,s2)`，`e2 = 直线(T,c2) ∩ 直线(s1,s2)`（`getCross`：把两条线写成 y=ax+b 求交；**要防除零/NaN**）。
5. **顶点** `v1=(s1+2c1+e1)/4`，`v2=(s2+2c2+e2)/4`（二次贝塞尔在 t=0.5 的点）。
6. **旋转角** `deg = atan2(c1.x−C.x, c2.y−C.y)`，给背面阴影/折痕阴影的渐变带定向；`mTouchToCornerDis = |T−C|` 决定阴影带宽度。

四层裁剪（NEXT：底页=当前页，露出=下一页；PREV：底页=上一页，露出=当前页）：

| 层 | 路径 | 画法 | 对应旧版 |
|---|---|---|---|
| L0 当前页未翻起部分 | `cut` = s1 → quad(c1) → e1 → T → e2 → quad(c2) → s2 → C → 闭 | 把底页 **clipOut(cut)**，只留未翻部分 | `drawCurrentPageArea` 486 |
| L1 露出的目标页 + 背面阴影 | `reveal` = s1 → v1 → v2 → s2 → C → 闭；裁 `cut ∩ reveal` | 画目标页内容；在 `s1` 处按 `deg` 旋转一条宽度为触点—角点距离 1/4 的渐变带 | `drawNextPageAreaAndShadow` 438 |
| L2 翻起页的背面 | `back` = v2 → v1 → e1 → T → e2 → 闭；裁 `cut ∩ back` | 先铺 **不透明** `tone.bg`；再用**以 c1 为轴的镜像矩阵**重画底页；再画折痕阴影（宽 `f3=min(f1,f2)`；f1 是 s1 与 c1 中点到 c1 的横向距离，f2 是 s2 与 c2 中点到 c2 的纵向距离） | `drawCurrentBackArea` 273 |
| L3 翻起页正面的两道阴影 | 两个三角形（T、e 侧、c1/c2、s 侧） | 仅在 `cut` 的补集 ∩ 三角形内，绕 c1、c2 旋转画 **25px** 宽线性渐变带 | `drawCurrentPageShadow` 340 |

- **镜像矩阵**（Householder 反射，旧版 310–324；KMP `updateMirrorMatrix` 269–292）：`dis=hypot(C.x−c1.x, c2.y−C.y)`，`u=(C.x−c1.x)/dis`，`v=(c2.y−C.y)/dis`；`[a,b;b,d] = [1−2v², 2uv; 2uv, 1−2u²]`；以 c1 为原点：`translate(c1) · R · translate(−c1)`。KMP 把平移项直接并进 4×4 的 `Matrix`（286–291）。
- **阴影颜色**（KMP 695–713 对齐旧版 GradientDrawable）：背面阴影 `0x00111111→0xFF111111`；折痕 `0x00333333→0xB0333333`；正面阴影 `0x80111111→0x00111111`（方向取决于 `flipSide`）。旧版另有 `ColorMatrix` 滤镜但当前是单位矩阵（KMP 注释 54–55），**不要额外把背面整体调暗**。
- **动画**：不是按 progress 插值几何，而是 **插值触点**：释放后 `startScroll(touchX, touchY, dx, dy)`，`LinearInterpolator`；`duration = speed·|dx|/W`（旧版 `PageDelegate.kt` 72–82，默认 speed 300；键盘/音量键用 100）。释放的 `dx/dy` 在 `onAnimStart`（旧版 208–239）分成“翻过去 / 取消回弹”两支。拖动中 `isCancel` 是回弹条件。KMP 用 `Animatable(0f).animateTo(1f, tween(duration, LinearEasing)) { touch = from + delta*value }`（413–420）。
- **手感细节**（旧版 165–206）：起点落在屏幕中 1/3 时把 `touchY` 吸到屏底（`PREV` 或中段），一些区域 `touchY=1`，避免“斜着拖出奇怪角度”。方向判定在 `setDirection`：PREV 用 `(startX, H)`/镜像；NEXT 仅在 `startX<W/2` 时 `calcCornerXY(W−startX, startY)` 重算。**这些不是可选装饰，缺了会出现角点抖动。**

### 2.4 适配性

- **高**：`PageContent` 就是每页的 composable；KMP 版用 `rememberGraphicsLayer()` 在 `drawWithContent` 里 `record { drawContent() }`，再 `clipPath(...) { drawLayer(baseLayer) }`；背面 `withTransform({ transform(mirror) }) { drawLayer(baseLayer) }`。完全不需要 Bitmap、不需要 AndroidView、也不需要把文字行重新绘制。
- 无网格变形 / 无逐像素 3D，属于 2.5D“纸角卷起”的经典效果，与掌阅的仿真不是逐像素一致；但这是我们当前“弧形裁切 + 左侧渐变”的**正确升级路径**，也是中文读者熟悉的那种效果。
- 性能：每条路径/矩阵可复用（KMP 注释 57），每帧只 reset/populate；绘制 3 张页面层 + 4 条渐变。我们的 `PageContent` 已经是行快照（无 reflow），录一次 layer 即可。
- 工作量：**独立实现 2–3 人日**（几何函数 + 4 层绘制 + 手势/动画接线 + 测试），若获准直接移植 GPL 版 ≈1 人日。风险主要是几何 NaN / 小屏越界 / 背面底色不透明 / 手势方向细节。

### 2.5 许可证义务（若复制/改写 GPL 代码）

- **GPL-3.0**：分发应用时，整个衍生作品需以 GPL-3.0 提供完整对应源码、保留版权与 `LICENSE`、标注修改；不得加额外限制；GPL 无 “App Store 例外”，分发渠道/静态链接等需法务确认。当前 README（119 行）说“尚未选择开源许可证”→ **直接搬会把整个 app 拖成 GPL-3.0**。
- 独立实现（只采用不受版权保护的算法/公式，不复制代码结构与文字）不承担 GPL 义务；但“看过 GPL 代码再写”在法务上有边界，建议：以本报告 §5 的公式草图为唯一规格、不要照抄变量名/注释/函数切分；提交记录里写“独立实现，算法依据见 page-turn-references.md”。这不是法律意见，正式发布前请法务确认。
- 无论哪条路，**不要**把 `SimulationPageDelegateCompose.kt` 里的中文注释整段贴进我们代码。

---

## 3. PTQFlipper（MIT，次选）

- Repo：`https://github.com/FantasticPornTaiQiang/PTQFlipper`，`e8901310f0653924ee62dfeb9b3f27612d4fe790`（2023-09-02，91★）。`LICENSE` = MIT，`Copyright (c) 2023 MPGA`。
- 文件（`ptqbookpageview/src/main/java/ptq/mpga/ptqbookpageview/widget/`）：`PTQBookPageView.kt`（6,692 B）、`PTQBookPageViewInner.kt`（77,132 B，核心）、`PTQBookPageViewState.kt`、`PTQBookPageViewScope.kt`、`PTQBookPageBitmapController.kt`。
- 实现方式：`PTQBookPageView` = `AndroidView` 包 `AbstractComposeView`，在 `dispatchDraw` 把内容画进 Bitmap（`PTQBookPageView.kt` 84–119）；`PTQBookPageViewInner` 在 Canvas 上用 **`drawBitmapMesh`** 扭曲 Bitmap（640–700），另有 6 条阴影 Path、径向/线性渐变高光（707–760，`buildPath` 1178–1354）。卷页有 4 个几何状态：`Loose / WMin / ThetaMin / Tight`（`PTQBookPageViewInner.kt` 80–82），组件状态机 `Idle / EnterAnimStart / Draggable / ExitAnimStart / ExitAnimPreStart`（85–94）。常量：`shadowThreshold=26f`、`shadowPart3to1Ratio=1.5f`、`shadow3VerticalThreshold=30`、`shadow12Color=Black 0.28`、`shadow3Color=Black 0.6`（61–75）。有 “Tight” 紧贴边缘态。
- **适配性中低**：为了 3D 纸张曲率，它把 composable 内容录成 Bitmap；README 明说 “不支持动态内容、背景不能透明、不能圆角、不支持 offset/size modifier、LazyColumn 这类须手动 refresh”（74–77、157）；API 要求 `contents { … refresh() }`。我们的 `PageContent` 每页是普通列布局，录 Bitmap 可行，但放大字号的清晰度、深色底、性能与内存都需重新验证；77KB 的几何状态机迁移难度大。
- 若要用：MIT 义务下方 §7；可作为 “纸页 3D 曲率 + 高光” 的**视觉标杆**和备选（比如以后想做更真的 3D）。
- 工作量：3–5 人日；性能风险中高。

---

## 4. android-pagecurl（Apache-2.0，仅作参考）与 qysg

### 4.1 harism/android-pagecurl

- Repo：`https://github.com/harism/android-pagecurl`，`7a2c8f152bb4f1b0de3b1aa72b3cb79e1fe8e3bd`（2012-06-06，1,673★），`LICENSE` = **Apache-2.0**（README 20 行说明：源码 Apache-2.0，但示例图片等另有例外，见 `NOTICE`）。
- 文件：`src/fi/harism/curl/CurlRenderer.java`（`onDrawFrame` 94）、`CurlMesh.java`（32KB，`curl()` 223；`mMaxCurlSplits` 85，构造参数限制 1..；三角形条带 + 纹理坐标 + 逐顶点阴影色）、`CurlView.java`（手势/页面切换）、`CurlPage.java`（前后两面纹理）。
- 算法：**OpenGL ES 1.x（GL10）** 的纹理页 + 圆柱卷页；按手指位置算 curl 圆心/方向/半径（还有压力调半径），沿最大分割线把页面切成条带生成顶点、纹理坐标，逐顶点算 drop shadow + self shadow；支持单/双页。`CurlRenderer.java` 有 `USE_PERSPECTIVE_PROJECTION` 开关（45 行）。
- **不适合**我们的 Compose 阅读器：需要 GLSurfaceView/AndroidView 互操作，内容要先变纹理；和现有 `PageContent` 的模型不搭。适合研究“真实 3D 卷页/光照”的参考，不适合本轮落地。工作量 5 天+。
- **Apache-2.0 义务**：保留 `LICENSE` 与 `NOTICE`、给修改说明；若在 NOTICE 中有署名需保留；专利授权条款。复制前先读 `NOTICE`（本次未读其全文）。

### 4.2 轻悦时光 / qysg

- GitHub repository 搜索（`轻悦时光 阅读`、`qysg reader`）**没有发现 app 源码仓库**；相关结果只有 `shidahuilang/shuyuan-bak`（GPL-3.0，263★，书源 JSON 合集，不是 app）与 `tenlon-m/NovelReader`（MIT，第三方 C# 阅读器，兼容其书源）。**无翻页实现可考，不能作为来源**。
- Librera / Readium：本次未拿到可确认的卷页实现文件（Librera 的 GitHub 路径 `Librera/LibreraReader` 无法访问；Readium Kotlin toolkit 不是卷页渲染器），**不作为候选**。不要用“记得它有”当依据。

---

## 5. 推荐落地方案（Compose 移植蓝图）

### 5.1 和我们现有代码的接口（只读核对）

- `apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PrototypeApp.kt`
  - `PageContent(page, style, tone, modifier)` **1076–1096**：`Column` + 每行固定高 `Text`，整页 `background(tone.bg)`（不透明，好）。
  - `PageCurlShape` **1012–1035**、`PageCurlShade` **1038–1073**：当前仿真 = 单条三次曲线 + 左侧 14% 横向渐变 → **本轮替换对象**。
  - `PagedChapterReader` **1102–1294**：`turning / turnTo / turnDir / turnAnim` 1151–1179；`requestTurn` 1156–1186（420ms / 280ms）；拖拽只判阈值 1224–1246；渲染分支 1251–1290。
  - 页面数据是稳定行快照 `ReaderPage`（无 reflow），可直接进图层录制。
- 文档：`docs/product/immersive-reading.md` §4（30–43 行）目前如实写着“轻量近似”。实现换成真正卷页后要改这句；设置面板 `PrototypeApp.kt` 790 的说明也要改。
- Compose BOM `2026.03.01`（`apps/android/gradle/libs.versions.toml`）→ `rememberGraphicsLayer` / `drawLayer` / `clipPath` 可用。若走 `GraphicsLayer`，API 是 `androidx.compose.ui.graphics.rememberGraphicsLayer`。

### 5.2 建议结构（新建一个小文件，别把引擎继续堆进 1343 行的 PrototypeApp）

1. `PageCurlMath.kt`：纯函数、无 Compose 依赖：`curlGeometry(touch, corner, size): CurlGeometry?`，返回三条 `Path`（或纯点集，Path 在 UI 层构建）、镜像 `Matrix`、`deg`、阴影宽。
   - 逐条实现 §2.3 的 1–6；任何分母 `|C.x−M.x| < ε`、`|C.y−M.y| < ε`、交叉直线平行、结果 `!isFinite` → 返回 `null`，调用方退回“整页直线裁切/直接切页”（KMP `pointsValid` 的做法）。
   - 用 `Float` 即可；在 1080×2340 上检查：四角 + 边中点 + 中央 + 越界；对 `s1.x` 越界做 old 543–575 的重投影。
2. `SimulationTurn`（Composable）：给 `PagedChapterReader` 的 `when(pageMode)` 0 分支使用。
3. 状态：`turning` 保留；新增 `touch: Offset`（px 相对页面左上）、`corner: Offset`（在 ACTION_DOWN 选）；`touch` 用 `mutableStateOf` 或 `Animatable` 每帧写，但 **只在 draw lambda 里读** 以免整棵树重组。
4. 手势（对齐旧版 165–206）：`detectDragGestures` 的 down 记起点并 `calcCornerXY`；移动时若起点在垂直中 1/3 → `touchY=H`（NEXT 再对 1/3–1/2 段设 `touchY=1`）；方向判定后按 `setDirection` 规则重算 corner。松手：位移够/速度够 → 动画到翻过去，否则回弹；动画期间 lock 沿用现有 `turning`。
5. 点击/音量键：起点取翻页角（下一页从 `(W,H)` 附近，上一页从 `(0,H)`），释放后走同一动画；不要用 0→1 progress 去改变几何（否则不会像纸被“拉”过去）。

### 5.3 渲染顺序（照 KMP `renderPages` 428–514 的 4 个 Box/Canvas）

```kotlin
// 结构草图（独立表达；不是 legado 源码）。g = curlGeometry(touch, corner, pageSize) ?: 退化分支
Box(Modifier.fillMaxSize()) {
    // L0 底页未翻起：录一次图层，按 cut 的补集画
    Box(Modifier.fillMaxSize().drawWithContent {
        baseLayer.record { this@drawWithContent.drawContent() }
        val g = curlGeometry(touch(), corner, pageSize)
        if (g == null) { drawLayer(baseLayer); return@drawWithContent }
        clipPath(g.cut, ClipOp.Difference) { drawLayer(baseLayer) }
    }) { PageContent(basePage, style, tone) }

    // L1 露出的目标页 + 它上面（折起页投下）的阴影
    Box(Modifier.fillMaxSize().drawWithContent {
        val g = curlGeometry(touch(), corner, pageSize) ?: return@drawWithContent
        clipPath(g.cut) { clipPath(g.reveal) { drawContent(); drawFoldBackShadow(g) } }
    }) { PageContent(revealPage, style, tone) }

    // L2 翻起页背面：底色 → 镜像底页 → 折痕阴影； L3 正面两道阴影（另一个 Canvas 覆盖层）
    Canvas(Modifier.fillMaxSize()) {
        val g = curlGeometry(touch(), corner, pageSize) ?: return@Canvas
        clipPath(g.cut) { clipPath(g.back) {
            drawRect(tone.bg)                              // 必须不透明（KMP 454–458）
            withTransform({ transform(g.mirror) }) { drawLayer(baseLayer) }
            drawCreaseShadow(g)                            // 绕 (s1) 旋转 deg 的渐变带
        } }
        drawFrontShadows(g)                                // 以 cut 补集 ∩ 两个三角 Path 裁，绕 c1/c2 旋转
    }
}
```

- `rememberGraphicsLayer()` 放在 `SimulationTurn` 顶层；**同一个 baseLayer 在 L0 的 draw 中 record，再在 L2 用**。KMP 就是每帧在 `drawWithContent` 里 record；更省的做法是用 `pageIndex/style` key 触发 record，但先保证正确。
- 第二条 Box 的 `drawContent()` 是 `PageContent(revealPage)`，本身有 `tone.bg` 不透明底。勿重复加背景。
- 阴影：用 `Brush.horizontalGradient/verticalGradient` + `withTransform { rotate(deg, pivot) }` + `drawRect`。渐变颜色/宽度在 §2.3。`25f` 是旧版物理 px，建议换 `~10–12.dp.toPx()` 或屏宽 1.5–2%，避免 xxxhdpi 下阴影细成一条线。
- 阴影绘制顺序：L1（露出的下一页上）的 back shadow 在内容之后；L2 的 fold shadow 在镜像之后；L3 的 front shadows 在最顶。
- 只让 mode 0 走这条路；mode 1/2/4 继续用现有的 `graphicsLayer translationX/Y` 代码，mode 3 立即切页。

### 5.4 动画与状态机要点

- 时长：`duration = 300 * abs(dx) / W`（旧版默认 speed 300，规模按位移成比例）；键盘/音量键用 100 的旧值，或保底 180ms；对现版 420ms 可保留为上限。**不要用 `FastOutSlowInEasing`**，旧版是 `LinearInterpolator`（观感更像手指带着纸走）；如果要 easing，小步 `CubicBezier(0.2,0.0,0.2,1)` 只用在未拖动、点击触发的场景。
- 释放目标：`dx = if (corner.x>0 && dir==NEXT) −(W+touchX) else W−touchX`，并处理 `dy` 到屏边；cancel 则相反方向回到起点（旧版 208–239）。
- 动画结束：`anchor = pages[target].startOffset`，`turning=false`，沿用现有 `onProgress`。
- **回弹**：松手但未过阈值 → `isCancel=true` 动画回原位，不能直接切页。
- 边界：拖到一半反向 → 需要判断 `isCancel`（同 KMP 107 行）；否则“往回拖反而翻过去”的 bug 会复发。
- 可访问性：翻页后进度播报沿用现有；减少动画模式（系统 `areAnimatorsEnabled()`）直接跳页，不跑 curl。

### 5.5 工作量与验收（建议）

- 工程：2–3 人日（独立实现）或 1–1.5 人日（GPL 直接移植）；测试/真机截图 0.5–1 天。
- 验收：① 四角起拖；② 中段起拖；③ 阈值上下松手（翻/回弹）；④ 拖到一半反向；⑤ 下一章/上一章边界；⑥ 字号 14/26、行距 1.6–2.0、5 种阅读主题下背面不透明且无透字；⑦ 1080×2340 与窄屏；⑧ 连续快速翻页不卡死（沿用 turning lock）；⑨ mid-frame 截图（`animator_duration_scale=10`）确认背面/折痕/阴影都在；⑩ TalkBack/音量键路径仍正常。
- 改了实现后，同步删/改：`docs/product/immersive-reading.md` 42 行“轻量近似”、`PrototypeApp.kt` 790 行设置说明；README 里若提过“弧形裁切近似”也要查。
- 回滚：保留现有 `PageCurlShape` 代码一天，作为几何 NaN 时 fallback 的退化路径（保留 small cut），验收通过后再删。

---

## 6. 其他四种模式：保持简单（明确不做）

| 模式 | 现状（`PrototypeApp.kt` 1251–1290） | 决定 |
|---|---|---|
| 1 左右覆盖 | 旧页不动，新页 `translationX = (1−t)·W·dir` 盖入 | **不改**；整页位移已足够，280ms。别做卷边 |
| 2 上下滑动 | 旧页上移/新页跟入（`translationY`） | **不改**；竖向整页滑，280ms |
| 3 无动效 | 直接换 anchor | **不改**；保持 0ms |
| 4 平移翻页 | 两页一起水平移动 | **不改**；280ms |

理由：这四个是“位置”而不是“纸”的隐喻。加几何会拉高失败面且收益低；用户的“仿真翻页”诉求由 mode 0 单独承接。设置里 5 选 1 的结构与顺序保持不变。唯一要做的统一是：**切换 mode 时若正在 turning，直接落定到目标页**（现有 turning lock 已覆盖）。

---

## 7. 许可证义务速查（复制代码时）

| 来源 | 许可证 | 复制/改写后的义务 |
|---|---|---|
| legado 两 fork | **GPL-3.0** | 衍生 app 整体 GPL-3.0：提供完整对应源码、保留 LICENSE/版权声明、标注修改；不得附加限制。**当前项目未选 license，直接抄就等于 GPL 化**。独立按公式实现（不复制表达）→ 不触发。 |
| PTQFlipper | **MIT** | 保留 `Copyright (c) 2023 MPGA` + 许可全文于副本/实质部分（放进 About/开源许可页面即可）；无专利条款、无 copyleft。 |
| android-pagecurl | **Apache-2.0** | 保留 LICENSE、**NOTICE**（README 说示例图片例外，README 20 行）、署名；标注修改；专利授权。 |
| qysg | 未找到源码 | 无可用代码。 |

当前仓库（README 119 行）：“内部开发阶段，尚未选择开源许可证；依赖各自遵循其许可证。” **本次只写文档，未复制任何上游代码**；若采用 §5 方案，推荐在实现 PR 中注明“依据 page-turn-references.md 的算法摘要独立实现”，并把 GPL 源码只当阅读参考。最终请法务确认。

---

## 8. 复核方式（可重放）

```text
# 官方 legado 已清空
GET https://api.github.com/repos/gedoor/legado
  -> default_branch=main, license=null, forks=5645, size=52
GET .../commits/main -> 9bb0569269ed557753fc3866250970de6d454fcf 2026-05-27 "公告"
GET .../git/trees/main?recursive=1 -> [README.md, 公告链接.png]

# 可用 fork
git ls-remote https://github.com/hectorqin/legado.git
  -> master HEAD da17bb2bed44f30b12a524c2457e32a20b16fa41
git ls-remote https://github.com/huajideshutiao/legado.git
  -> master 4c1e41711e259057062cd4b95adedf51f885391f; archive d0c42f32...
# 稀疏 clone：git clone --depth 1 --filter=blob:none --no-checkout ...
# 只取 read/page 路径 + LICENSE
GET https://api.github.com/repos/huajideshutiao/legado/license -> GPL-3.0
GET .../huajideshutiao/legado/git/trees/4c1e...?recursive=1 -> 4506 entries, not truncated
# PTQFlipper: e8901310f0653924ee62dfeb9b3f27612d4fe790, MIT, 内容 via contents API
# android-pagecurl: 7a2c8f152bb4f1b0de3b1aa72b3cb79e1fe8e3bd, LICENSE Apache-2.0
```

**残留风险 / 未做**：没有跑上游 demo；没有读 `NOTICE` 全文；没有确认 huajideshutiao fork 与官方旧版在边角行为 100% 一致（其注释自称逐项对齐，且额外做了 `pointsValid` 保护）；Librera/Readium 未完成核验。以上足够支持“算法选型 + 起一个 2–3 人日独立实现”的决策，不够直接下结论“该 fork 可直接商用”。
