# iReader 阅读菜单、翻页方式与按钮动效静态分析

> **后续更正（2026-12-24 23:00，lead）：** 本报告成稿时沿用旧稿的「更多背景 28 色 / 产品只保留 5 主题」范围；后经用户纠正确认：iReader 的 `custom_color_font_array` 与 `custom_color_bg_array` **各 19 色**（不是 28/14），第七轮已按 19+19 落地，见 [background §9](ireader-background-static-analysis.md)。§3.5 / §4.3 / §5 / §6 中“28 色 / 不扩色盘”的范围陈述作废；其余动效证据（200ms / 300ms / alpha / 选中态）仍成立。

> 状态：v1.0（2026-12-24，静态分析） · 负责人：ireader-ui-motion-analyst
> 范围：只读 `C:/Users/LP-WIN-NXUNE/Downloads/掌阅.apk`（`com.chaozh.iReaderFree` 8.7.5.2，78,181,599 B），不改应用代码、不安装、不录屏、不复制 APK 素材；只写本文件。
> 上游：[ireader-menu-reference.md](../product/ireader-menu-reference.md)（截图与资源拆解）、[round5-design-sync.md](../product/round5-design-sync.md)（已定交互与 140–180 ms 约束）、[ireader-background-static-analysis.md](ireader-background-static-analysis.md)（底色/边缘）。
> 标记：**[A]** APK/反汇编静态事实；**[S]** 已有截图事实（不是本轮重新截屏）；**[I]** 静态推断；**[C]** 移植建议；**[E]** 需真机或动态验证。

## 0. 一句话结论

**静态代码里没有“花哨按钮动画”。** 这版 iReader 的“稳”来自三件事：

1. 阅读菜单以独立 `WindowBase` 覆盖层出现；整块从底部滑入 100% 自身高度并同时 0→1 淡入，**200 ms，accelerate-decelerate**；退出 200 ms 原路返回（[A] §2）。顶部条单独从上方滑入，约 200 ms、decelerate（[A] §2.2）。
2. 同一底部 overlay 里切换亮度/设置等内容，用**两个并行的 ValueAnimator** 做布局高度与 alpha 联合过渡，调用方传入 **300 ms**，不是单纯 140 ms 淡切（[A] §3）。
3. 按钮反馈主要是**按下背景态 / 立即改变 alpha 与 selected 状态**。翻页方式卡片未找到缩放、弹簧、旋转、RippleDrawable、触感或音效；更多背景色块也未找到逐项动画（[A] §4–5）。

因此，“一模一样”首先应当改**时长、缓动、整块运动结构、选中态与按下态**，而不是新加 bounce/scale。已有原型 140–180 ms 的约束是产品选择，不是对 8.7.5.2 的测量；若要贴合本包，菜单/底部面板应改为 **200 ms 进出、300 ms 内容切换**。

## 1. 证据与边界

### 1.1 工具与可复核路径

- 资源：`aapt2 dump xmltree` 读 layout、anim、drawable；`resources.arsc` 缓存映射 id 到名称/值。
- 代码：7 个 dex 用 Android SDK `dexdump -d` 反汇编；对 `WindowReadMenu`、`ReadMenu_Bar`、`WindowReadFlipMode`、`WindowCustomBackgroundTheme`、`ImageStyleView`、`WindowBase` 及 `WindowReadMenu$5..$9` 逐方法读。
- 只把 APK 资源解到 scratch 做尺寸/像素检查，**没有把任何 APK 图片、字体、布局或代码复制进仓库**。
- 既有截图与本 APK 的包名不一致（截图文件名 `com.XuanJunly.iReader`，包为 `com.chaozh.iReaderFree`）。本文把 APK 作为 8.7.5.2 实现证据、把旧文档的 S01–S10 作为画面证据；**不能宣称二者已由运行时证明同版本**（[E]）。

### 1.2 先纠正上一份文档里的两处 layout 映射

| 旧说法 | 本轮静态证据 | 结论 |
|---|---|---|
| S07 快捷设置 → `pop_read_type.xml` | `WindowReadMenu` 加载的是 `pop_adjust_bottom` → `pop_adjust_jump3` + `pop_adjust_bright2`；设置分支 `pop_adjust_setting` → `pop_adjust_setting_font` + `pop_adjust_setting_style`。`pop_read_type` 自身是“4 个翻页文字胶囊 + 全屏/自动/屏幕 3 图标 + 更多设置”，由 `WindowReadType` 加载 | **S07 当前四行快捷设置应看 `pop_adjust_setting*`，不是 `pop_read_type`**（[A]；运行时对应仍 [E]）。`pop_read_type` 像是另一入口/旧版 |
| S10 `选择翻页方式` 仅由 layout 字面量对上 | `WindowReadFlipMode.buildView` 直接 `findViewById`：`iv_flip_page/full/scroll/null/translate`、`pageturn_effect_*`；`build` 加载 `R.layout.pop_read_flip_mode` | 映射现在为高置信（[A]）；控制器继承 `WindowBase` |
| S09 更多背景 | `WindowCustomBackgroundTheme` 加载 `window_theme_setting`，持有 `window_theme_font_color_layout` / `window_theme_back_color_layout`、添加背景按钮 | 映射高置信（[A]）；选中 `ImageStyleView`，行内动态生成 |

### 1.3 无法从静态分析得到的东西

- 没有真机点击，不能证明某个面板在本机一定从哪条入口打开、是否会先播哪一帧。以下“时长/缓动/方法”是代码事实；用哪一版菜单属于静态推断（[I]）。
- `smoothScrollBy/To` 的真实时长由 Android `OverScroller` 与设备动画缩放决定，APK 未显式传 duration；不能写成固定 250 ms（[E]）。
- 不把“这几个类没调用”写成“整个 App 没调用”。触感/音效结论只覆盖检查过的阅读菜单类与相关资源（§5.3）。

## 2. 阅读菜单的层级与进出场

### 2.1 已确认的类 / layout

| 区域 | 类（包名省略 `com.zhangyue.iReader`） | layout | 证据 |
|---|---|---|---|
| 主菜单 overlay 基类 | `ui.window.WindowBase` | — | `onEnterAnimation` / `onCloseAnimation`；有 `mTitleBarLayout`、`mButtomLayout` |
| 主菜单（底部内容） | `ui.window.WindowReadMenu extends WindowBase` | `pop_adjust_bottom`、`pop_adjust_jump3`、`pop_adjust_bright2`、`pop_adjust_setting_font/style` | 类常量引用这些 layout id；`showBottomLayout`、`showLayout` |
| 顶部条 | `ui.window.ReadMenu_Bar extends WindowReadMenu` | `read_menu_head`（48dp 高） | 类常量 `0x7f0c03f7`；`onEnterAnimation`、`onCloseAnimation` |
| 选择翻页方式 | `ui.window.WindowReadFlipMode extends WindowBase` | `pop_read_flip_mode` | `buildView` 逐个 id；继承 `WindowBase` 进出场 |
| 更多背景 | `ui.window.WindowCustomBackgroundTheme extends WindowBase` | `window_theme_setting` | `WindowBase` 子类；无自有进出场 override |
| 旧翻页四项面板 | `ui.window.WindowReadType extends WindowBase` | `pop_read_type` | 不是 S10；保留为“别把它当当前选择翻页方式”的对照 |

### 2.2 整块进出场（最重要的可移植事实）

`WindowBase.getAnimResId()` 直接返回 `R.anim.options_panel_enter`（[A]）。`onEnterAnimation()` 加载它并启动；`onCloseAnimation()` 加载 `options_panel_exit`。`WindowReadFlipMode`、`WindowReadType`、`WindowCustomBackgroundTheme` **没有重写**这两个方法，所以共享这一基线。

| 方向 | 资源 | 运动 | 时长 | 缓动 |
|---|---|---|---|---|
| 进入 | `res/anim/options_panel_enter.xml` | `translateY: 100% → 0`（相对自身高度）+ 同时 `alpha 0 → 1` | `@android:integer/config_shortAnimTime`，Android 36 定义 = **200 ms** | `@android:anim/accelerate_decelerate` |
| 退出 | `res/anim/options_panel_exit.xml` | `translateY: 0 → 100%` + 同时 `alpha 1 → 0` | 同为 **200 ms** | XML 未写 interpolator；Android `Animation` 默认 **accelerate-decelerate** |

- 这是**整块**的入/出；不是逐按钮/逐行 stagger。底部 panel 在 `mButtomLayout`，顶部条在 `mTitleBarLayout`（字段名见 [A] `WindowBase.onStartButtomAnimation` / `onStartTitleAnimation`）。
- `WindowReadMoreMenu` 也显式加载同两个 anim，并在代码里再 `setDuration(200)`；与 XML 一致，是冗余保险（[A]）。
- 没有找到 overshoot、anticipate、自定义弹簧或用 `ViewPropertyAnimator` 的菜单进出（[A] 这些类）。

### 2.3 顶部条单独动

`ReadMenu_Bar.onEnterAnimation()`：先调 `super.onEnterAnimation()`（底部面板按上节进入），再加载 `slide_in_top` 并交给 `onStartTitleAnimation`（[A]）。`onCloseAnimation()` 加载 `slide_out_top`。

| 资源 | 运动 | 时长 | 缓动 |
|---|---|---|---|
| `res/anim/slide_in_top.xml` | 从屏幕上方外侧 `translateY → 0`（AXML 的 fromYDelta 被写成 `16777215%` 这一哨兵/越界值，**不要照抄数值**；从代码与名称可判定方向） | `config_shortAnimTime` = **200 ms** | `anim/interpolator_decelerate`：`decelerateInterpolator factor=1` |
| `res/anim/slide_out_top.xml` | `translateY 0 → 上方外侧` | **200 ms** | 同上 |

即：**顶部条与底部 panel 同时进出，上下各自 200 ms；顶部是减速缓入，底部是加速-减速**。`ReadMenu_Bar` 另有针对礼包图标的 `translationX` 抖动，见 §5.4，不是通用按钮反馈，不建议移植。

### 2.4 菜单内部换内容：300 ms，不是 140 ms

`WindowReadMenu.showBottomLayout(int)` 把值 **300** 传给 `showLayout(old, new, extra, duration)`（[A]，`3cd058` 的常量 300 与 `invoke-virtual showLayout`）。`showLayout`：

1. 依次记录三个 View 的初始高度（`p0(View)`）；
2. 建 `ValueAnimator.ofFloat(0f, 1f)`，更新时对三个 View 调 `r(view, value, initialHeight)`；`r → E0` 明确执行 `layoutParams.height = (int)(value * height)`；
3. 同时建第二个 `ValueAnimator.ofFloat(0.3f, 1f)`，更新时调 `s → D0` 设置 `view.alpha`；对 `NightShadowLinearLayout` 还在 `z=true` 时按 `alpha*255` 改背景 drawable alpha；
4. 两个 animator `AnimatorSet.playTogether`，时长都为传入的 300 ms。

**可下的结论（[A]）：**底部 overlay 内部的画面切换是**同期进行的高度变化 + 透明度过渡，300 ms**；透明度线性从 0.3 起步（不是 0），且**没有独立提到自定义 interpolator**（ValueAnimator 默认 accelerate-decelerate）。具体 old/new/extra 三个 View 的角色我没有运行时映射（[E]），但“300 ms 高度 + alpha 同时过渡”由调用参数与 helper 字节码直接支持。

**不要把它简化成 140 ms 的 `AnimatedContent` 纯交叉淡切**，如果目标是 iReader 同款：高度也在动，且时长是 300 ms。相反，独立打开的翻页方式/背景页不是这段 300 ms——它们是新的 `WindowBase` 覆盖层，走 §2.2 的 200 ms。

## 3. 布局与量测

以下数值均来自 `dimen` / layout 属性（[A]）；是“面板本身”的几何，不含机型系统栏/安全区。

### 3.1 顶栏（`read_menu_head`）

- 根 `NightShadowLinearLayout`：高 `48dp`；`window_menu_head_height` = 48dp。
- 左 back：`ImageView` 宽 54dp（20dp left + 10dp right padding），全高；图标位于 48dp 行内。
- 右 `read_more`：`34dp` 宽 + `10dp` left margin + `20dp` right margin；图标容器 `44–54dp` 高。
- 标题/其它按钮在大布局里仍存在，但运行时按状态 `GONE`；这就是 S01 只剩两角图标的原因（[A] 布局 + [S] S01）。

### 3.2 底部四入口与章导航（`pop_adjust_bottom` / `pop_adjust_jump3`）

| 项 | 值 |
|---|---|
| 底部固定四入口的点击格 | `menu_setting_lineitem_height_75` = **75dp 方形** |
| 入口图标 | 24dp（`menu_setting_icon_size`） |
| 入口文字 | 10sp；`menu_setting_text` = #FF666666；与图标 gap 4dp |
| 章导航行 | 高 60dp + 上下各 10dp padding；`上一章` / `下一章` 12sp、左右内边距 9dp、外 margin 11dp；中间 `Line_SeekBar` 吃剩余宽度 |
- 入口不是“图标+大按钮”，是 75dp x 75dp 的无显式边框单元；命中区天然大于现产品的 44dp 要求。图标与文字用 `MenuItem` 设置；`g0(MenuItem)` 里的 `LinearLayout.setBackgroundDrawable(v0)` 实际传的是 null（清除背景，[A]）。因此**不要用 g0 证明主菜单入口有 pressed 背景**；它的实际按压反馈在我读到的这几个方法里未定义（[E]）。

### 3.3 亮度 / 快捷设置（`pop_adjust_bright2` / `pop_adjust_setting_*`）

- 亮度：`Line_SeekBar` 高 **64dp**；下面两个 `Line_SwitchCompat_Land` 各 **48dp** 高，等宽左右排；背景透明。
- 字号行（设置第 1 行）：高 **32dp**，左右 16dp margin，top margin 20dp；`A−`/`A+` 是 ImageView + `shape_read_font_bg` 背景；中间数值宽 32dp，左右 gap 6dp；字体胶囊可占剩余宽度、文字 14sp。
- 行距行/色点行/详情入口行：每行 32dp 高，左右 16dp、行间 top margin 20dp。
- 四入口没有被这些子内容替换：`pop_adjust_bottom` 始终是 **上半 FrameLayout 放内容 / 中缝 / 下半四入口** 的结构（[A]）；这是它“不移动入口”的实现基础。现原型的 inline chrome 可以继续沿用这一结构。

### 3.4 选择翻页方式（`pop_read_flip_mode`）

| 属性 | 值 |
|---|---|
| 面板头 | 48dp 高；标题 16sp `#A6222222`；左 `ic_read_menu_close`，左 margin 10dp，padding 10/5/20/5；标题相对整个根居中 |
| 分隔 | 高 **1px**，颜色 `#1A222222`，下 margin 10dp |
| 容器 | `HorizontalScrollView`，下一层水平 `LinearLayout`：上 margin 10dp、下 padding 24dp |
| 每个选项卡 | 宽 **69dp**；第一个左 margin 16dp，后续左 margin 14dp，最后一个右 margin 20dp → 16 + 5×69 + 4×14 + 20 = **437dp** 内容宽；所以 360dp 宽屏第 5 张必然被右缘裁出，这是**横向可滚**的直接证据 |
| 配图 | `ic_read_flip_*.png` 为 xxhdpi 197×262px（≈ **65.7×87.3dp**）；ImageView 四周 3dp padding；五张图都自带外框与文字条示意 |
| 文字 | 12sp（`menu_setting_text_12`），图下 margin 10dp；无额外文字说明 |
| 选中态 | 不是换 layout、也不是另加描边：`setPageItemSelector` 对选中项 `setSelected(true)`，并设 **选中 alpha = 1.0，其它四项 alpha = 0.4**（`WindowReadFlipMode.m` / `setPageItemSelector`，[A]） |
| 夜间态 | `m` 中对当前主题 `theme_bg_yejian7` 把图标的 Drawable alpha 改为 **102**；其它主题 **255**，随后再去乘 view alpha（[A]） |
| 按下态 | 每个 ImageView 的背景被设成仅含 `android.R.attr.state_pressed` 的 `StateListDrawable`，pressed drawable 由 `Util.getShapeRoundBg` 生成；**未看到 RippleDrawable**（[A]） |

**修正截图结论：**S10 里“第 1 张 2px 深色描边 = 选中”不是代码加的选中框。五个 PNG 本身都画了细边框/卡片；代码只把未选项整体压到 40% opacity。因此移植时不需要“给选中项额外画 2px 框”；要用**整张卡片 alpha 0.4 vs 1.0**并保留 `selected` 语义。这是本轮最直接可纠正体验差异的一条。

### 3.5 更多背景（`window_theme_setting`）

- 头部与翻页方式同：48dp 高；标题 16sp；关闭图标；额外右侧 `还原上次设置`（13sp，右 margin 20dp）；分隔线 = 0.33dp。
- `ScrollView` 内容；字体颜色、背景颜色各一个 `HorizontalScrollView`，里面容器由代码动态建色块；最后是 `⊕ 上传背景图` 按钮。
- 代码有 28 色（`0x1c`）相关常量与分页/取行逻辑，但具体几列由运行时构建；不复刻 28 色数据与素材。

## 4. 按钮反馈、选中态与背景色块

### 4.1 普通按钮/菜单入口

- 主菜单入口是 75dp cell；`WindowReadMenu.g0` 创建 `menu_item_defaut` 后先 `setBackgroundDrawable(null)` 清背景，再绑定 icon/text/点击（[A]）。**未找到**对这个入口的 `scaleX/scaleY`、`translationZ`、`ObjectAnimator` 或 `ViewPropertyAnimator` 调用；`g0` 里也没有赋 pressed drawable。主菜单的按压视觉仍需真机/继续追主题背景（[E]）。
- `shape_read_menu_icon_bg` / `_press`（旧图标按钮样式）显示该包确实有“小方块按下变色”的语言：37×37dp、圆角 6dp、1dp #FF494949 描边；常态透明，pressed `#26000000`。这是一条可用的**静态参照**，不等于当前底部 75dp 入口的实际背景（不要把它说成 S01 的事实）。
- `shape_read_font_bg` 是 `Selector`：`selected` 用 33dp 大圆角、`pressed` 用另一种填充；不是动画，是状态瞬时切换。

### 4.2 翻页方式卡片

- 选中的视觉：`alpha 0.4 → 1.0`（上面 §3.4），并在最后对所有项 `setSelected(false)` 后仅给选中项 `setSelected(true)`。**这一步是瞬时的**；未找到 alpha 的 ValueAnimator/Transition（[A]）。
- 点击目标绑定在 69dp 的 `LinearLayout` 包上（`n(View)`），不是只有图片；但按下背景只加在 ImageView 上，所以按下的可视图层是缩略图，不是整块 69dp 卡片。若要“同款”，按压缩放应落在图而不是卡片外框。
- 无障碍：代码有 `Util.setContentDesc` 更新为 `paging_effect_*/on/off`；`selected` 被真实设置。旧文档“只靠视觉、对读屏不友好”应按代码修正为**已有选中语义与状态描述**；仍需真机 TalkBack 验证（[E]）。

### 4.3 更多背景色块

- 选中：`updateBackgroundSelect()` 遍历 `ImageStyleView` 子项，比较 tag/主题后 `setIsSelect(Boolean)`。
- `ImageStyleView.setIsSelect` 的字节码只有三步：写 boolean → `invalidate()` → `View.setSelected(z)`，并同步 `Drawable.setState`（[A]）。**没有动画**；不要给色块加 scale 或 delay。
- 布局里的 `updateAddImageBtnSelect()` 对上传按钮也只是 `LinearLayout.setSelected`（[A]）。
- 选中项定位：`resetTheme(...)` 在更新选中后对两个 `HorizontalScrollView` 调 `K(...)`；`K` 计算目标项 scrollX 后调用 `smoothScrollBy(dx, 0)`（或 `smoothScrollTo(0,0)`）**把选中项滚到可见**（[A]）。这是色块里唯一“动态”的部分，且是平台平滑滚动，不是自定义动画，duration 不可硬写。

### 4.4 礼包图标抖动（不移植）

`ReadMenu_Bar.V0` 专门针对 `R.id.menu_head_item_gift` 创建 `ObjectAnimator.ofFloat(imageView, "translationX", 0f, -D, +D, -D, 0f)`：`duration = 300 ms`、`startDelay = 200 ms`；`D` 来自 `item_book_shadow_top` = **4dp**（[A]）。用途是营销礼包引导；**不是按钮通用反馈，也不建议在本地阅读器引入**（[C]）。

### 4.5 触感、音效

- 在 `WindowReadMenu`、`ReadMenu_Bar`、`WindowReadFlipMode`、`WindowReadType`、`WindowCustomBackgroundTheme`、`WindowBase`、`ImageStyleView` 的反汇编中未发现 `Vibrator`、`performHapticFeedback`、`HapticFeedback*`、`SoundPool`、`ToneGenerator`、`playSoundEffect` 或 `MediaPlayer` 调用。
- ZIP 中以 click/press/menu/page/turn/tab/sound 等关键词命名的 `.ogg/.mp3/.wav/.m4a` 只发现无关的 `assets/prefix_audio.mp3`；没有找到菜单按钮 click 音效包。
- 结论限定：**这些类没有触感/音效代码，相关资源也未发现**；系统默认触摸音仍可能存在，需真机验证（[E]）。

## 5. 能直接移植、需新做与不该复制

| 项 | 结论 | 说明 |
|---|---|---|
| 200 ms 底部整块 `slideY + fade` / `accelerate-decelerate` | **可直接移植** | 用 Compose `slideInVertically { it } + fadeIn(tween(200, easing=AccelerateDecelerateEasing))`；退出对称 200 ms。与现产品 reduce-motion 规则结合：系统/产品减动时 0 ms |
| 顶部条 200 ms `slideY` + decelerate | **可直接移植** | 与底部同时开始；顶部只负责自身 48dp 条，不移动正文 |
| 同 overlay 内部 300 ms 高度+alpha | **可移植机制，不能逐行照抄像素** | 两个并行值动画 + 内容高度动画。需在 Compose 重新做测量/内容切换；这项不能只换一个 duration 常量 |
| 翻页卡选中 alpha 0.4 vs 1.0，selected 语义 | **可直接移植并建议修旧结论** | 选中不另加边框/勾；但为满足本产品无障碍，可按既有规范额外保留 selected 名称（iReader 代码本来也有 on/off contentDescription） |
| 五张翻页插图 | **必须新做素材** | APK 为 197×262px PNG；只能复刻“69dp 竖卡、细边框、三条灰文字条、翻页箭头/折角”的**结构与尺寸**，不能复制图片或原样临摹像素。可改为 `Canvas`/Vector 示意 |
| 2px 选中描边 | **不应直接复制** | 图像本身带边框；代码无此选中边框。改 alpha + `selected` |
| 更多背景 28 色盘/上传图 | **不复制范围** | 本轮产品只保留 5 主题；只借用“色块即时选中 + 选中项平滑滚到可见 + 200 ms 面板进出”。若某天恢复 28 色，代码是逐项动态生成，不需要 28 个独立素材 |
| 按下时缩放/弹簧/Ripple | **不要新增** | 未找到；iReader 是立即 pressed drawable / selected。Material 的默认 Ripple 会带来额外的扩散，不属于本包这套实现 |
| 礼包图标 300 ms 抖动 | **不移植** | 营销性 attention nudge，不是通用反馈 |
| 音效 / 触感 | **不新增** | 这组类中无实现；保持安静 |

## 6. 对 Android Compose 的优先建议

> 以下 [C]。前提：完成这项“同款”回溯需要接受与 round5 现有“全屏 ReaderSubpage”决策的冲突；我先列出冲突，再给最小改动路线。

### P0：先拥有 iReader 的真实运动 token（不改变信息架构）

1. 新增阅读 chrome 专用 token，不要用全局 140–180ms 覆盖 iReader 的测值：
   - `readerPanelEnter = 200ms`、`readerPanelExit = 200ms`、`readerPanelSwitch = 300ms`。
   - `readerPanelInEasing = AccelerateDecelerateEasing`（对应 Android accelerate_decelerate）；顶部条 `DecelerateInterpolator(factor=1)`；退出也按 200ms 反向（不要在设计稿里误写 `FastOutSlowIn`，那不是 XML 里用的）。
   - 翻页动画独立，不用套这组 token。
2. 所有 iReader 对应的底部面板统一：**整块从自身高度下方进入/退出**，不加缩放、不 stagger 图标。持续按下不放不会改变进出动画。

### P0：把“选择翻页方式”先做成真正的底部 overlay（若要一模一样，这是必要项）

iReader 的实现不是 `ModalBottomSheet`，也不是 present 的 `PageModePage` 全屏页：它是 `WindowReadFlipMode extends WindowBase`，只是一个贴底的独立覆盖层。S10 仍是阅读页上下文，头 48dp + 横滑卡片，无底栏。

- 建议抽一个 `ReaderBottomOverlay`（自管 `AnimatedVisibility` + `Box` 底层，不用 MaterialBottomSheet 的拖拽/默认 scrim/inset 行为），仅用于 PageModes / MoreBackgrounds；保留现有 `BackHandler` 层级和父 `chromePanel`。
- 若本轮不能改信息架构，至少保留现在的全屏 `ReaderSubpage` 时，**不要把它的 140ms 淡切换称作 iReader 同款**；这一项需 lead 决定是否接受这个偏差。
- 面板底栏四入口：若在 L3 隐藏，进入用 200ms 独立 overlay；返回关闭 200ms，父 panel 状态不动。

### P1：翻页方式卡片的精确实现清单

- 外层 `Column` 贴底；头部固定 48dp：左侧 `ic_close` 风格图标（iReader 的视觉图约 20dp，外围有 padding/margin；**移植时请用透明命中区补到 44–48dp**），标题 16sp 居中；分隔线源资源是 **1px**（在 xxhdpi 约 0.33dp；用 1dp 是 Compose 适配，不是原始测量），标题栏下 10dp。
- `LazyRow`：`contentPadding = PaddingValues(start = 16.dp, end = 20.dp)`；`horizontalArrangement = Arrangement.spacedBy(14.dp)`；每项 `width(69.dp)`，底部 24dp 留白、顶部 10dp。
- 每项：69dp 宽，顶部插图 `63×87dp` 内容区（四周 3dp padding；重画一个 65.7×87.3dp 的圆角示意）；图下 10dp；标签 12sp；整项是一个可点击目标。
- 选中：只做 `alpha(if (selected) 1f else 0.4f)`，并在语义上 `selected = true`；**不做**额外的 2dp 框，不在选中时放大，不加勾（除非本产品自己的无障碍规范要求额外线索，可留 1dp selected indicator 作为产品差异并记录）。
- 按压缩放：无。按下的可视图层放在插图（图片背景的 pressed 层），不要给 69dp cell 加 ripple/scale。最简单准确的 Compose 实现：以 `MutableInteractionSource.collectIsPressedAsState()` 驱动该插图的半透明按下底色，不改尺寸。
- 横向滚动到第 5 张：用 `LazyRow` 自己的平台滚动即可；iReader 只是 `HorizontalScrollView`，没有 pager snap 或自定义跟手。不要加 viewpager snap。

### P1：更多背景

- 保留当前 5 个主题（产品决策），不扩到 28 色与上传图。用同一 `ReaderBottomOverlay`：48dp 头、两行标签/色块、已有 `还原上次设置`/`恢复默认`语义。
- 色块选中：瞬时切换 `selected`/`alpha`（如现有 selected ring 与勾，可保留，但这是本产品无障碍增强，不是 iReader 原样）。**不要**加逐色 scale/bounce。
- 若色块横向超出一屏：选中后用约 200–250ms `animateScrollToItem` 只是产品近似；iReader 调 `HorizontalScrollView.smoothScrollBy`，没有显式 duration（[E]）。不要把这个时间写成“测得”。
- “更多背景”/“翻页方式”从快捷设置进入：200ms 覆盖层进入；返回 200ms。

### P1：保留 4 入口位置稳定；内部切换 300ms

- 结构沿用现在的 inline chrome，但把 Center↔Brightness↔Quick 的内容切换从纯 140ms fade 改为**300ms 内容高度变化 + alpha**。可用 `animateContentSize(tween(300))` 包内容容器，`Crossfade`/`AnimatedContent` 用 `tween(300)`，并确保内容高度在测量时不把四入口挤出屏外；不要用 `AnimatedContent` 默认的 sizeTransform/spring 替代。
- 四入口行必须位于内容容器之外、固定坐标；它不随内容高度上下移动（iReader `pop_adjust_bottom` 就是外层固定 + 中间内容区）。

### P2：实现边界与验收

- 如果只实现“卡片 + 200ms”而未做 300ms 内部高度切换：能拿到大部分观感，但菜单换面板仍不完全同款；在交付说明里明确范围。
- 减少动态效果：本组 iReader 类里未发现读取系统动画缩放的 branch（[A] 范围有限）；**保持你的产品 reduce-motion=0ms 约束**，不要把“同款”理解为忽略无障碍。
- 验收：
  1. 帧测 Center→Brightness→Quick 切换，确认不是 140/180ms；内容 alpha 不是从 0 起（若实现 0.3 起始，不要把首帧做成全空）。
  2. PageModes：无额外选中框；未选 alpha≈0.4、选中≈1.0；横向可滑到“平移翻页”；`selected` 语义可读。
  3. MoreBackgrounds：点击色块无缩放/延迟；选中立即变化；若横向滚动，选中项进可见区；没有 300ms 的页面进入（页面自身 200ms）。
  4. Back：页面 200ms 退出后父 panel 位置/状态不跳；下层正文没有同步重新布局。
  5. 全程没有 click 音/触感（除非系统默认），没有 bounce；按钮不因按下而改变布局尺寸。

## 7. 结论与缺口

1. **能确定并直接借的“同款”**：200ms 底部整块滑入+淡入（accelerate-decelerate）、200ms 顶部下滑（decelerate）、内部内容 300ms 高度+alpha、选中 0.4/1.0、更多背景即时选中 + 平台平滑滚动、无按钮缩放/触感/音效。
2. **需要新做**：五张翻页插图（不能复制 PNG）；若坚持 in-app 完全一致，需要一个不依赖 `ModalBottomSheet` 的贴底 overlay 宿主；以及 300ms 内容高度动画的 Compose 重建。
3. **不要误移植**：营销礼包 4dp 抖动、额外选中描边、28 色/上传背景图的范围扩张、Material ripple/scale。
4. **仍需真机验证（[E]）**：截图包与 APK 是否同版本；工具栏按钮实际 pressed 背景（是否用 ripple/颜色状态）；`WindowReadType` 旧面板在本机是否还可达；`smoothScroll` 实测 duration；TalkBack 读取；reduce-motion。

## 8. 一页速查（实现时贴在手边）

| 交互 | 时长 | 曲线 | 运动/状态 |
|---|---|---|---|
| 打开阅读菜单底部 | 200ms | accelerate-decelerate | 整块 Y +100%→0，同时 alpha 0→1 |
| 关闭阅读菜单底部 | 200ms | accelerate-decelerate | 整块 Y 0→+100%，alpha 1→0 |
| 顶部条开/关 | 200ms | decelerate（factor=1） | Y 从上方外→0 / 0→上方外；与底部同时 |
| Center↔Brightness↔Quick 内容换 | 300ms | 默认 accelerate-decelerate（ValueAnimator） | 高度与 alpha 并行；alpha 从 0.3 起 |
| 选择翻页方式 / 更多背景 打开 | 200ms | accelerate-decelerate | 同底部整块，贴底 WindowBase overlay |
| 翻页卡选中 | 0（即时） | — | 未选 alpha 0.4；选中 alpha 1；selected=true；无描边动画 |
| 翻页卡按下 | 0（状态瞬时） | — | 仅 pressed StateListDrawable 背景，无 Ripple/scale |
| 更多背景色块选中 | 0（即时） | — | 写 selected/invalidate；无逐项动画 |
| 选中色块滚进视野 | 平台平滑滚 | platform | smoothScrollBy/To；无显式 duration |
| 礼包图标提示（不抄） | 300ms，延迟 200ms | — | translationX 0/-4/+4/-4/0 dp |

---

_静态证据入口（scratch，不在仓库）：`layout_pop_read_flip_mode.txt`、`layout_pop_adjust_*.txt`、`class_WindowReadFlipMode.txt`、`class_WindowReadMenu.txt`、`class_WindowBase.txt`、`class_ReadMenu_Bar.txt`、`class_WindowCustomBackgroundTheme.txt`、`class_ImageStyleView.txt`；`aapt2 dump xmltree` 的 anim 文件为 `options_panel_enter/exit.xml`、`slide_in_top/out_top.xml`。_
