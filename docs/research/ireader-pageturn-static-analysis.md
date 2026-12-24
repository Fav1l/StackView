# iReader 翻页五模式 · 静态逆向分析（APK 8.7.5.2）

> **后续更新（2026-12-24 23:00，lead）：** 第七轮已按本报告建议把主 `pageModes` 缩为掌阅同序 5 种（额外淡入/3D/缩放移出主选择器），「选择翻页方式」改为贴底五卡 overlay（选中 1.0 / 未选 0.4）；具体见 [round5 §12](../product/round5-design-sync.md)。native 时长/曲线/阈值仍未恢复，现有 420/280ms、≥18% 仍是我方自定值，不能称掌阅数值。

> 任务：`ireader-turn-analyst`（lead 委派） · 2026-12-24
> 对象：`C:\Users\LP-WIN-NXUNE\Downloads\掌阅.apk`，`com.chaozh.iReaderFree` 8.7.5.2，78,181,599 B。
> 范围：**只做静态分析**，不改 app 代码、不提交 git。所有“推断”与“证据”分开标注。
> 关联：[page-turn-references.md](page-turn-references.md)（开源仿真实现调研/当前 8 模式改动方案）、[ireader-menu-reference.md](../product/ireader-menu-reference.md)（S10 五卡选择器截图证据）。
>
> **后续（第二轮）**：native 深度逆向见 [ireader-pageturn-native-deep.md](ireader-pageturn-native-deep.md)。那里已还原 mode 1 仿真翻页的**圆柱卷页网格映射**（R·sin(t/R)）、R 公式（clamp(D/π, W/10, W/5 或 W/7)）、网格尺寸（round(W/mx)+2）、`drawBitmapMesh` 流程、±1.5R 旋转渐变阴影；本报告 §2.3/§3 中“几何/参数未恢复”的表述以新报告为准。

## 0. 一句话结论

**掌阅这五种翻页的真正实现在原生库 `libUiControl.so`（arm64）里，通过 JNI 驱动 `PageTurnView` + 多个 `PageView` 子 View；Java 层只有壳。** 五个选项不是名字相同而已：它们分别对应一个独立构造的 native 翻页对象（对象尺寸、构造函数、之后的分发都不同）。我们可以照着**行为规格**clean-room 重写，但拿不到可直接抄的 Java 动画代码，也没有在这个 APK 里找到可由 App 层调用的时长/曲线/阈值常量——这些都是 native 内部默认值。

关键硬证据（均可复现，产物在 `E:\tools\scratch\ireader-pageturn\`）：

1. `classes5.dex` 的 `com.zhangyue.iReader.JNI.controler.PageTurnView` 只做转发：`onDraw → nativeOnDraw`、`computeScroll → nativeComputeScroll`、`drawChild → nativeOnDrawChild`、`dispatchTouchEvent → nativeFixYOffset`、`isCoverTurnMode → nativeIsCoverTurnMode`。
2. `libUiControl.so`（arm64）`.dynsym` 导出 `Java_com_zhangyue_iReader_JNI_controler_PageTurnView_nativeOnDraw` 等 5 个 native 方法，以及 `Java_com_zhangyue_iReader_JNI_controler_PageView_nativeOnDraw`。
3. 原生 `setConfigEffectMode` 最终把 mode 存到 `configObj+0x6c` 并进入 9 项跳转表 `0x3c3f0c`：mode 0/1/2/3/8 各自 `operator new` 一个**不同尺寸、不同构造函数**的翻页效果对象，4–7 落到和 1 相同的默认构造。
4. UI 取值来自字符串资源：`pageturn_effect_null_value="0"`、`pageturn_effect_page_value="1"`、`pageturn_effect_full_value="2"`、`pageturn_effect_scroll_value="3"`、`pageturn_effect_translate_value="8"`。

## 1. 五选一 UI：选项、编号、存储（高置信）

### 1.1 资源与编号

`E:\tools\scratch\zhangyue-resources.txt` L36066–36099：

| 界面文字 | 资源名 / 取值资源 | 持久化的 `BookEffectMode` 值 |
|---|---|---|
| 仿真翻页 | `pageturn_effect_page` / `pageturn_effect_page_value` | **1** |
| 左右覆盖 | `pageturn_effect_full` / `pageturn_effect_full_value` | **2** |
| 上下滑动 | `pageturn_effect_scroll` / `pageturn_effect_scroll_value` | **3** |
| 无动效 | `pageturn_effect_null` / `pageturn_effect_null_value` | **0** |
| 平移翻页 | 只有 `pageturn_effect_translate_value`（L36098） | **8** |

> 注意 `平移翻页` 没有 `pageturn_effect_translate` 文字资源，只有 `_value="8"`；`full/scroll/page/null` 的 `_value` 与旧式 `pageturn_effect_*` 文字并存。

另有 `flip_mode_page/full/scroll/null/translate` 与 `flip_mode_*` 图标（`ic_read_flip_*`）是选择器卡片用资源，名字与上面 5 个一一对应。

### 1.2 选择器与写入链路（`classes6` / `classes5`）

`com.zhangyue.iReader.ui.window.WindowReadFlipMode`（classes6）：

- `buildView(ViewGroup)` 用 `findViewById` 绑定 5 张卡片（`C..G`）和 5 张图（`H..L`）；每张卡的 `android:tag` 不是写死整数，而是 `Integer.parseInt(APP.getString(...))`——上面 5 个 `*_value` 字符串。卡片 id 对应：`C → 0x7f11057f(page_value=1)`、`D → 0x7f11057b(full_value=2)`、`E → 0x7f110581(scroll_value=3)`、`F → 0x7f11057d(null_value=0)`、`G → 0x7f110582(translate_value=8)`。
- 点击监听由外部注入（`setOnReadTypeClickListener`），真实实现在 `hd.l0`（classes5）。`hd/l0.f1` 取 `view.getTag()`（非法空 tag 走 NPE 分支），检查后 post `hd/e` → `hd/l0.Z → N0`；`N0` 才真正落盘：`ConfigChanger.turnBookEffectTo(mode)`、`Config_Read.changeTurnBookEffectTo(mode)`、`setConfigEffectMode(mode)`、`setEnablePageTurnScrollAction(true)`、`reloadTurnEffect()`。
- 持久化：`Config_Read.changeTurnBookEffectTo(int)` → `mBookEffectMode = v`，写入 `SharedPreferences` 键 **`BookEffectMode`**（`Config_Read` 构造时 `getInt("BookEffectMode", ...)`）。**不是** `pageTurn_mode` / `pageTurn_mode0`（后两者在 `Platform.Collection.behavior.BID`，是埋点字段）；也**不是** `flip_mode_*`（那是布局/资源名，不是存储键）。
- 选新翻页会触发 `setConfigEffectMode` + `setEnablePageTurnScrollAction(true)` + `reloadTurnEffect()`，即**立刻用原生工厂重建当前翻页对象**。

### 1.3 选择时的特判（从 `hd/l0.f1` 读到，字符串文案未解析）

- 若选中的是 **1（仿真）** 且屏幕为横向（`Configuration.orientation==2`）且 `mEnableTwoPage` 为真：`APP.getString(...)` + `showToast` 后 `return`，**不应用**（`f1 0034–0044`）。
- 若选中 **3（上下滑动）**：还额外调用 `ConfigChanger.readModeTo(Config_Read$b.o)`；其他模式调用 `readModeTo(Config_Read$b.n)`。并且在 `f1 0045–0062` 有守卫：`mBook.i0()` 为真时 toast 取消；`f1 0062–0076`：`mCore.isHtmlFeePageCur()` 为真时 toast 取消。
  → **这是最重要的模式差异线索：3 不只是“换一种翻页动画”，它还切换阅读模式**（`readMode`）。`Config_Read$b` 是混淆后的枚举，`n/o` 语义未确认；结合值名 `scroll`、本模式单独走 `readModeTo(o)`、并检查 HTML 付费页，**推断它是纵向滑动/滚动阅读模式**（不是简单把两页上下平移）。置信：中。

### 1.4 是完整五选吗？

- **UI 完整就是这 5 张卡**（`WindowReadFlipMode` 里正是 5 个 view/5 个 image、5 个 tag），没有第 6 张；用户截图 S10/X2 与代码一致。
- **内部枚举却不止 5 个**。`com.zhangyue.iReader.app.CONSTANT`（classes5）里有（dexdump 静态值）：

| 常量 | 值 | 备注 |
|---|---|---|
| `PAGE_TURNING_EFFECT_NONE` | 0 | 无动效 |
| `PAGE_TURNING_EFFECT_HORIZONTAL_SCROLL` | 1 | 旧枚举名 ≠ 新 UI 语义 |
| `PAGE_TURNING_EFFECT_VERTICAL_SCROLL` | 2 | 〃 |
| `PAGE_TURNING_EFFECT_HORIZONTAL_EXPAND` | 3 | 〃 |
| `PAGE_TURNING_EFFECT_VERTICAL_EXPAND` | 4 | UI 未提供 |
| `PAGE_TURNING_EFFECT_REALBOOK` | 5 | UI 未提供；从名字看最像“仿真/真书” |
| `PAGE_TURNING_EFFECT_FADEINOUT_SCROLL` | 6 | UI 未提供 |
| `PAGE_TURNING_EFFECT_TO_NEXT_SCROLL` | 7 | UI 未提供 |
| `PAGE_TURNING_EFFECT_TO_PRE_SCROLL` | 8 | UI 未提供，但新 UI 的“平移翻页”正是值 8 |

原生工厂明确接受 0..8（`cmp w20,#8; b.hi default`，0..8 跳表）；4/5/6/7 与 1 落到同一构造（走 default 分支）。**结论：五卡是当前 UI 的完整选项集；但 native 枚举定义了 9 个值（0..8），其中 4 个没有入口。** 这给“其余 3 个旧模式（淡入淡出/3D/缩放）以后要不要留”留了口子，但不能凭枚举名断言它们 = 我们的淡入淡出/3D/缩放。

## 2. 渲染结构：Java 壳 + native 引擎（高置信）

`com.zhangyue.iReader.JNI.controler.PageTurnView extends FrameLayout`（classes5，`safe_com_..._PageTurnView.txt`）字段：`List pageViewList`、`AndroidVDC mVDC`、`ArrayList mDrawingOrderedChildren`、`Runnable mInvalidateRunable`、`long preTime`、继承的 `long mHandler`。

- `createDrawPage()`：`new PageView(context, this)`，`addView(pageView, MATCH_PARENT,MATCH_PARENT)`，`pageView.setZIndex(pageViewList.size())`，再 add 进 list。**翻页期间是多个整页 `PageView` 子 View 叠加，不是一张 bitmap 拼动画。**
- `PageView` 字段：`Bitmap mBitmap`、`Bitmap viewScreenShoot`、`Canvas mCanvas`、`AndroidVDC mVDC`、`int mZIndex`、`PageIndex pageIndex`（枚举 `current/previous/next` 等）、`float pageTranslationX/Y`、`PageTurnView pageTurnView`；方法 `setZIndex/getZIndex`、`setPageTranslationX/Y`、`prepareBitmap`、`getViewScreenShoot`、`pagePostInvalidateOnAnimation`。→ **页面是真正的 View，可带文字选中/高亮层；native 控制截图、平移和 z 序。**
- `drawChild`：先 `canvas.save()`，让 `mVDC.setCanvas(canvas)` 后调 `nativeOnDrawChild(handler, mVDC, pageIndex.ordinal())`；native 返回 false 才退回 `super.drawChild`。`onDraw` 同理调 `nativeOnDraw`。即 **每页是否画、如何画、阴影/卷曲/平移都由 native 决定**。
- `dispatchTouchEvent`：先 `nativeFixYOffset(handler, event.getX(), event.getY())` 得到 y 偏移，`event.offsetLocation(0, y)` 后再 `super.dispatchTouchEvent` 并还原——native 会修正命中坐标（推断用于页面在翻页中位移后的触摸对齐）。
- 触摸主链不在 `PageTurnView`：阅读页的手势由 `MainView$OnGestureListener_Read`（classes5）转发——`onScroll` → `UICore.onScroll(int×4, float, float)`（`48ff06`），`onFling` → 走 `GestureDetector` 默认 + 后续 `onTouchEventAfterGST`，`MainView` 里还能看到 `onTouchEventBeforeGST`。**所以跟手/松手判定也在 native，不在 Java 的 GestureDetector 子类里。**
- z 序：`setChildrenDrawingOrderEnabled(true)` + `getChildDrawingOrder` 按 `mDrawingOrderedChildren.get(i).getZIndex()` 返回 → 绘制顺序**由 native 改的 zIndex 决定**。
- `PageView.onInterceptTouchEvent`（classes5）：`if (pageTurnView.isCoverTurnMode() && pageIndex != PageIndex.current) return true;` 其余走 super。→ **只有“左右覆盖”模式（`nativeIsCoverTurnMode`）会吞掉非当前页的触摸**；这是 Java 层唯一按翻页模式分支的行为。

### 2.1 native 导出（`libUiControl.so` arm64 `.dynsym`，部分）

`Java_..._controler_PageTurnView_nativeComputeScroll` (`0xc5674`)、`nativeFixYOffset` (`0xc57fc`)、`nativeIsCoverTurnMode` (`0xc5888`)、`nativeOnDraw` (`0xc56c0`)、`nativeOnDrawChild` (`0xc5750`)；`Java_..._controler_PageView_nativeOnDraw` (`0xbd970`)；`Java_..._JNI_UICore_setPageTurnAnimationTime` (`0xc11a0`)、`setEnablePageTurnScrollAction` (`0xc1290`)、`reloadTurnEffect` (`0xbf464`)、`onFliping` (`0xbe2d8`)；`Java_..._JNI_core_setConfigEffectMode` (`0xb5ec4`)、`setConfigPageTurn3DShadowParams` (`0xb64a8`)、`setConfigPageTurnCoverShadowParams` (`0xb6454`)。我只在 arm64 上做符号/反汇编；APK 同时带 armeabi，未逐一核对。

### 2.2 模式 → 原生对象 的工厂跳表（高置信，实证）

`libUiControl.so`：`setConfigEffectMode` JNI (`0xb5ec4`) → `0xea8bc` → （x0=`this[0x38]`, w1=mode 原样传入）`0xe2e74` 把 mode 存到 `[this->[0x38]->[0x18]+0x6c]`。`reloadTurnEffect` → `0xf7bfc` → 读 `[0x6c]` → `0xf7250`，其中 `cmp w20,#8; b.hi default`，再查 9 项跳表 **base `0x3c3f0c`**。解出的目标：

| mode（UI 标签） | 跳表目标 | 分配字节（`operator new`） | 构造函数 | 说明 |
|---|---|---|---|---|
| 0 无动效 | `0xf72e8` | `0xf8` | `0x1109e4` | 也走 `0x1109e4` 的“无效果”对象，**native 仍在场**（负责触摸/直跳） |
| 1 仿真翻页 | `0xf7330` | `0x230` | `0x10cdc8` | 五者里最大；实为 default 分支同一 ctor，4–7 也落这里 |
| 2 左右覆盖 | `0xf734c` | `0x108` | `0x114684` | 有 `isCoverTurnMode` 特判 |
| 3 上下滑动 | `0xf7368` | `0x188` | `0x108de0` | 会换 readMode；见 §1.3 |
| 8 平移翻页 | `0xf73bc` | `0xf8` | `0x111020` | 与 0 同尺寸但不同类 |
| 4,5,6,7（未暴露） | `0xf7330` | `0x230` | `0x10cdc8` | 同仿真 ctor |

跳表原始 9 个 int32（`0x3c3f0c`）：`dc33d3ff 2434d3ff 4034d3ff 5c34d3ff 7834d3ff 9434d3ff 2434d3ff 2434d3ff b034d3ff`。反汇编脚本 `n7.py / jt.py`，切面 `n4.py / n5.py`。

### 2.3 时长、阴影参数：**App 层没有传**（高置信的“未发现”）

- `setPageTurnAnimationTime(int)` 只在 `UICore` 里出现（JNI 壳），**classes.dex…classes6.dex 中没有任何 Java 调用者**（全 dex 字符串扫描 `PageTurn` 只命中 classes5/6 且都在这几个类）。native 叶子 `0x116d68` 把 int 存 `[0x280]+0xe0`；唯一调用点 `0xfb654` 就是该 JNI。→ **时长是 native 默认值，App 不会改它。**
- `setConfigPageTurn3DShadowParams(int,int,int,float)` / `setConfigPageTurnCoverShadowParams(int,int,float)` 同理：只有 JNI 壳，没有 Java 调用者。叶子分别写 `[obj+0xcc..0xd4]` 与 `[0xd8..0xe4]`。→ **阴影参数是 native 默认值。**
- `setEnablePageTurnScrollAction(true)` 在每次切模式时被调用（`ConfigChanger.turnBookEffectTo`），是通用开关，不能当“某模式专有”。

**未恢复（诚实边界）**：因为叶子逻辑、几何网格、阴影常量都在已 strip 的 native 代码里，本次没有完成对 5 个效果类虚函数（onTouch/onDraw/onRelease）的逐条还原，**没有拿到可信的时长毫秒数、插值曲线、拖动阈值、阴影半径/透明度、卷页网格参数**。任何声称“掌阅仿真就是 420ms / 阈值 0.18”的数字都不是从 APK 来的，不能写。

## 3. 逐模式规格（证据 / 推断分开）

| 模式 | 值 | 实现层 | 确定性事实 | 行为推断（clean-room 目标，置信） |
|---|---|---|---|---|
| 仿真翻页 | 1 | **native**，对象 0x230，ctor `0x10cdc8` | 5 个里对象最大；有专用 `3DShadowParams(3×int+float)` 与 `CoverShadowParams(2×int+float)` 两个仅在 native 生效的旋钮；横向双页时被 UI 拒绝并 toast（`f1 0034`）；不是 Java 动画。 | 页面卷起/翻起（真书纸感），带 3D 阴影；跟手拖动、松手按进度/速度收尾。**高**（名字+REALBOOK 常量+专用阴影）。具体卷角几何、镜像最可能是 2.5D 弧形卷页而非 OpenGL 纹理；无纹理/GL 符号证据，不支持“3D 引擎”说法。 |
| 左右覆盖 | 2 | **native**，0x108，ctor `0x114684` | `nativeIsCoverTurnMode` 为真时，`PageView.onInterceptTouchEvent` 只让 current 页接触摸；有专用 `CoverShadowParams`；`ConfigChanger` 不改变 readMode。 | 旧页原地不动，新页从前进方向盖上来；跟手时只有新页（或旧页）动，**不做双页平移**；应该有页缘投影。**高**（模式名“覆盖”+cover flag+单独的 cover shadow 参数）。 |
| 上下滑动 | 3 | **native**，0x188，ctor `0x108de0` | 唯一会 `readModeTo(Config_Read$b.o)` 的模式；`f1` 有额外守卫（`mBook.i0()` / `isHtmlFeePageCur()`）；`setEnablePageTurnScrollAction(true)` 每次切换都调。 | 纵向跟手滑动；**可能是连续滚动阅读（scroll read mode）而非两页上下平移**。按“内容随手指走、松手惯性/回弹”做更接近。**中**（readMode 切换是硬线索，但 `o/n` 语义未验证）。 |
| 无动效 | 0 | **native**，0xf8，ctor `0x1109e4` | 工厂确实为它 new 了对象、仍走 native 触摸；没有任何 Java 直跳快捷分支。 | 松手/点击立即换页，无插值；但拖动阈值与翻页/不翻判定仍在 native。**高**。 |
| 平移翻页 | 8 | **native**，0xf8，ctor `0x111020` | 值 8 不是 4；与 `PAGE_TURNING_EFFECT_TO_PRE_SCROLL=8` 同值（旧枚举名不可当语义）；不切 readMode；无 cover flag。 | 两页一起同向水平平移（连续纸带感），跟手 1:1，松手收尾/回弹；与覆盖的差别是旧页也一起走。**高**（“平移”+独立 ctor+尺寸小）。 |

### 3.1 共用的翻页宿主行为（证据）

- **z 序**：绘制顺序 = `getZIndex()`，zIndex 在 `createDrawPage` 初始化为 list 下标，native 运行时可改；`best 绘制顺序` 由 native `nativeOnDrawChild` 返回成功与否决定是否用默认 drawChild。
- **触摸坐标**：`dispatchTouchEvent` 先经 `nativeFixYOffset` 修正 y，再交给子 View；子 View 的 `onInterceptTouchEvent` 只在覆盖模式对非 current 页返回 true。
- **滚动动画驱动**：`computeScroll()` 调 `nativeComputeScroll(handler)`（`mHandler != 0` 时）；`postInvalidate` / `postAnimationInvalidate` 等 runnable 也是 native 驱动失效重绘。→ 动画帧由 native 驱动，不是 Java `Animator`。
- **章节边界**：`CONSTANT` 里有 `MSG_JNI_PAGE_TURN_ALREADY_FIRST_PAGE`、`MSG_JNI_PAGE_TURN_ALREADY_LAST_PAGE`、`..._LAST_PAGE_ONLINE`，`UICore` 有 `onFliping`、`setEnableSendPageTurnMsg`、`setEnableTTSPageTurn` —— **native 在“已经是第一页/最后一页”时向 Java 发消息**，再决定是否翻章。具体 Java 处理器、章间是否跨页动画，本次未追到（低置信“未找到”）。

## 4. 对 MangaStack 的落地建议（不改代码，仅方案）

现状（`apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PrototypeApp.kt` L666，L2240–2629；`PageCurlWaveRenderer` 在 mode 0 使用）：`pageModes = 仿真翻页, 左右覆盖, 上下滑动, 无动效, 平移翻页, 淡入淡出, 3D 翻转, 缩放切换`；前 5 个与我们 0..4 对齐。除仿真 420ms 外统一 280ms；拖动进度=位移/W，松手判定 `dragProgress >= 0.18f`；拖动无阈值（仅 `abs(axis)>1f` 起手）；点击：最外 10%（44–72dp）= 上/下一章，34%–66%=菜单，其余=翻页；无动效走 56dp 松手阈值。

### 4.1 推荐映射

| 掌阅五卡 | 我们的 mode | 现状是否“像” | 要改什么 |
|---|---|---|---|
| 仿真翻页 | 0（PageCurlWaveRenderer） | **方向对**，几何不是掌阅的 | 只此一处保留/加强卷页：跟手由 touch 位置推几何（不是 0..1 progress）；起拖角=翻起页角；补四角起拖、背面镜像、折痕阴影；松手按 `progress` **或** 甩速；时长 420ms 可留，改为按速度估算。别为其它 4 个加几何。 |
| 左右覆盖 | 1 | **基本对**：旧页静、新页 `translationX=(1−p)W·dir` 盖入 | 保持**只新页动**，不要双页平移；给新页左缘加 12–18dp 软阴影（掌阅覆盖有独立 CoverShadowParams）；拖动中旧页完全静止；松手阈值可用现在的 18% 或甩速；时长 280ms 合理。与平移翻页要一眼可区分。 |
| 上下滑动 | 2 | **语义可能偏了**：我们只是两页一起纵向平移 | **先决定要不要按证据改成纵向连续滚动**。若要最像掌阅：1) 选此模式时切到纵向滚动阅读（连续内容，不再分页），或至少内容轴=Y、单页跟手；2) 松手用速度+偏移；3) 不要和“平移”一样两页等速平移。若不愿改阅读模型，就保留纵向翻页但接受它不如掌阅。 |
| 无动效 | 3 | 对（直接换页） | 保持；别在无动效时保留任何 native-like 过渡；滚动/拖动阈值可只用于判断，不展示动画。 |
| 平移翻页 | 4 | **对**：源页和目标页都 `translationX=±p·W` | 保持**两页一起走**（与覆盖对照）；跟手 1:1、无缩放无阴影；时长 260–280ms；不要复用覆盖的阴影/停旧页。 |
| 淡入淡出 | 5 | 掌阅五卡没有 | 从主选择器移出（可放“更多动效”）；映射到掌阅的 `FADEINOUT_SCROLL=6` 只作彩蛋、未验证 |
| 3D 翻转 | 6 | 无 | 从主选择器移出；若要保留，注明是新实现，不是掌阅行为 |
| 缩放切换 | 7 | 无 | 同上 |

**选择器**：若要复刻“选择翻页方式”，按 `ireader-menu-reference.md` S10/X2 的 5 卡 + 选中态（建议文字/勾 + 深边）；选项顺序/名字与 `pageModes` 前 5 一致，无需新设置键。当前 `pageModes` 是 5+3，建议主列表只留 5，其余 3 个折叠或下沉，避免用户拿掌阅五感来对比我们第 6–8 个。

### 4.2 五感分档（按“像掌阅”的优先级）

1. **覆盖 & 平移**：现在最接近，只需保证“一个页动 vs 两页动”真的分开；这是性价比最高。
2. **无动效**：几乎零成本。
3. **上下滑动**：先定语义（纵向滚动 vs 纵向翻页），证据偏向“换阅读模式”；不改阅读模型就只能做到“大概像”。
4. **仿真**：唯一需要大改、且掌阅的几何/阴影参数没拿到；按 [page-turn-references.md](page-turn-references.md) §5 贝塞尔卷页 clean-room 做，目标“手感像纸”而非像素一致。

### 4.3 我们 8 模式 vs 掌阅：是否退回 5 个

- **产品取舍**：用户说“我还是更喜欢掌阅里的”。建议主设置让五卡与掌阅一一对应；`淡入/3D/缩放` 不作为“掌阅模式”呈现（它们与掌阅 enum 4–7 没有证据对应，别把 `VERTICAL_EXPAND` 等名字硬贴上去）。
- **可访问性/系统设置**：`areAnimatorsEnabled()` 关闭时，五个都直接跳页（保留现有“减少动画”行为即可）。

## 5. 可信度与来源

| 结论 | 来源 | 置信 |
|---|---|---|
| 5 个标签、5 个编号 0/1/2/3/8 | `zhangyue-resources.txt` → `pageturn_effect_*_value`；`WindowReadFlipMode.buildView` 的 tag 资源 id 逐一对应 | **高** |
| 选择 → BookEffectMode → native | `WindowReadFlipMode`/`hd.l0.N0`/`ConfigChanger.turnBookEffectTo`/`Config_Read.changeTurnBookEffectTo` 的反汇编链 | **高** |
| mode → 不同 native 对象 ctor/大小 | `libUiControl.so` 跳表 `0x3c3f0c` + `0xf7250` + 各 ctor 前 `mov w0,#size` | **高** |
| 翻页在 native、不是 Java | `PageTurnView` 的 NATIVE 方法与 JNI 导出；无 Java `PageAnim/Simulation` 类 | **高** |
| App 不传 animation time / shadow params | 全 dex 扫描无 Java 调用者；仅 JNI 壳 | **高（未找到）** |
| 覆盖模式只有 current 页接触摸 | `PageView.onInterceptTouchEvent` + `nativeIsCoverTurnMode` | **高** |
| 模式 3 会切 readMode | `hd.l0.N0 0034–004d` `readModeTo(Config_Read$b.o)` + `f1` 守卫 | **高**（`n/o` 语义未证） |
| 模式 3 = 连续滚动而非纵向翻页 | 由 readMode 证据推断 | **中** |
| 仿真 = 卷页/真书、含 3D/cover shadow | 名称 + `REALBOOK` 常量 + 两个阴影 JNI 名；未见具体算法 | **中** |
| 覆盖/平移/无动效 具体几何 | 名称 + 对象尺寸 + 各自 ctor；未见逐函数轨迹 | **中**（对“哪页动”为高） |
| 时长/曲线/阈值/阴影数值 | **未恢复**（native 已 strip，应用不改参数） | **低 / 无** |
| 章节边界 native 发消息 | `CONSTANT` 字符串 `MSG_JNI_PAGE_TURN_ALREADY_{FIRST,LAST}_PAGE`；Java 消费端未追 | **中**（名称）/ **低**（细节） |

### 5.1 明确“没找到”的东西

- 没有 Java 的 `PageAnim*/Simulation*/Cover*/Slide*/Translate*` 动画实现类；`PageView` 本身是 `com.zhangyue.iReader.JNI.controler` 的 View 壳。全 dex 搜 `Simulation / SlidePage / CoverPage / TranslatePage / NoAnim` 无相关命中（命中的都是广告 SDK 的 `BookPageView`/`Slide` 动画或无关）。
- 没有 Java `ValueAnimator`/`ObjectAnimator` 驱动翻页；`turn_time/turn_x/turn_y/turn_z` 等只是埋点/其他 SDK 字段，不是时长配置。
- `pageturn_effect_*` 之外没找到 `*duration*` 翻页时长资源在代码路径中被用（本次未穷举所有 duration 资源，仅确认动画代码不读 Java 时长）。
- 没有从 APK 中提取出可用的阴影/网格常量；不伪造数字。

### 5.2 未覆盖 / 可继续做

- `com.zhangyue.iReader.cartoon.view.CartoonPageView`（漫画阅读）是另一套流程，本次没看；漫画可能有不同翻页。
- `WindowNotebookSetting.setPageTurnType(int)`（classes5/6，笔记/PDF 场景）是另一条 `setPageTurnType` 路径，不是正文阅读的五卡；未展开。
- 若要拿数值：需对 `0x10cdc8`（仿真）/`0x114684`（覆盖）/`0x108de0`（纵向）/`0x111020`（平移）四个类的虚表逐个认 `onTouch/onDraw/tick`，或上真机 arm64 用 frida hook 读 `[0x280]+0xe0`、`+0xcc..0xe4` 与时间戳。本次静态预算内没做。

### 5.3 复现命令（产物目录 `E:\tools\scratch\ireader-pageturn\`）

```powershell
# 解压 classes*.dex 到该目录（python zipfile 或 Expand-Archive 均可）
& 'E:\tools\android-sdk\build-tools\36.1.0\dexdump.exe' -d -a classes5.dex | Out-File classes5-dump.txt -Encoding ascii
& '...\dexdump.exe' -d -a classes6.dex | Out-File classes6-dump.txt -Encoding ascii   # Config_Read/Changer、WindowReadFlipMode
# armeabi-v7a? 不需要；arm64 libUiControl.so 取自 APK lib/arm64-v8a/libUiControl.so
# 脚本：slice.py（切类）、const2.py（读 CONSTANT 静态值）、n4.py/n5.py/n7.py/jt.py（native 反汇编/跳表）
# 依赖：pip install capstone pyelftools（已装，Python 3.12）
```

> 声明：本报告只记录观察与推断，不含可复制的大段掌阅反编译源码；未修改 `apps/android`，未 commit。
