# iReader 非阅读界面 · 应用级设计语言对齐

> **后续更正（2026-12-24 23:00，lead）：** ① 旧稿“28 色自定义背景不做”已作废——用户要求并对齐了 **19 字体色 + 19 背景色**（见 [background §9](ireader-background-static-analysis.md)）；上传背景图 / 自定义取色器仍未做。② 本报告截图仍是旧标「偏转」；第七轮已换原创候选 **「出格 OUT OF FRAME」**（[新标](../brand/stackview-mark-outofframe.md)），品牌行保留新标。③ 其余 P0 壳层缺口（我的/书源/首屏/底栏/空书架）仍未实现，列下一轮。

> 状态：v1.0 · 2026-12-24 · 负责人：ireader-surface-analyst · 静态分析与文档，不改应用代码、不 git commit。
> 范围：iReader 8.7.5.2（`com.chaozh.iReaderFree`）的**非阅读界面**与应用级设计语言，对照 StackView Android 原型。
> 上游：[ireader-menu-reference.md](../product/ireader-menu-reference.md)、[round5-design-sync.md](../product/round5-design-sync.md) §2/§10/§11、[design-system.md](../product/design-system.md)、[icon-system.md](../product/icon-system.md)、[components.md](../product/components.md)、[ireader-background-static-analysis.md](ireader-background-static-analysis.md)。
> 用户约束 [U]：掌阅不只阅读体验好，**其他体验也要对齐，不能割裂**。本稿据此把壳层、管理页、搜索、我的、空态一起纳入，而不只谈阅读器。

## 0. 先看结论

1. **iReader 非阅读层的主语言是“平铺列表”，不是“信息卡”。** 设置行是 16sp 标题 + 12sp 摘要，高 52 / 66 / 76dp，通栏排布用发丝线分隔；分组标题 12sp；分组之间只留白。空态是 3dp 小圆角白卡 + 50dp 线稿，搜索框是 40dp 白色圆角输入区，CTA 是单独的 40dp 珊瑚红按钮。全程没有 20dp 圆角的“报告卡”。[A]
2. **层级更少、字更大、更少英文眉题。** iReader 的“我的”用 30sp 昵称做唯一大标题；详情/设置是 16sp 标题行的平铺页；没有 `PERSONAL LIBRARY ·`、`SOURCES ·` 这种 10sp 英文眉题。我们的 Library 在内容前叠了品牌行 + 英文眉题 + 30sp 标题 + 口号 + 状态胶囊，共 5 层，且其中 3 处是重复信息。[A][C]
3. **P0 缺口（按影响排序）：**
   - **P0-1「设置」还是构建日志。** `StatusScreen` 整页是“已接上 / 还没做（不假装已做） / 平台标识”三段说明，没有可扫读的设置或“我的”结构。[C]
   - **P0-2「书源」还是研究汇报。** 两张超大数字卡（22 / 848）+ 验证说明 + 两处导入 CTA，既不像管理页也不支持扫读。[C]
   - **P0-3 书架首屏被壳层占满。** 品牌行 + 英文眉题 + 30sp 标题 + 口号 + 状态胶囊 + 圆角继续卡 + “在栈里”行之后才见书；副标还写着已过时的“长篇小说阅读器”。[C]
   - **P0-4 应用级导航/图标不是 iReader 语法。** 底部选中是一整格灰底胶囊 + 22dp 单色线稿；iReader 是 24dp 图标、选中换成**实心填充**、无整格底。更多菜单直接用汉字“签 / 搜”当图标，⋮、›、＋、⌕ 也是文字字形。[A][C]
   - **P0-5 共享壳层规则缺位。** 需要一条“16sp 行标题 + 12.5sp 摘要 + 平铺行 + 发丝线”的壳层规则，并统一触控 ≥44/48dp；现在大量 11–13sp 小字、30–33dp 高的文本按钮。[C]
4. **P1 缺口：** 书架没有一级搜索入口（搜索只藏在阅读器 `⋮` → 全文搜索）；`SearchSheet` 仍是自定义输入框 + “⌕/清除”文字；空态只有两行字、无图无下一步；`MoreMenuSheet` 结构也与 iReader 的“左对齐线图标 + 通栏取消”不一致。[A][C]
5. **P2：** 独立书籍详情页（现在没有，且没有“可执行”的详情动作时不应为对标而新增）；双内容筛选 rail；更多动效打磨。[C]
6. **不要丢掉 StackView 自己的东西：** 品牌「页栈 PAGE STACK / 偏转」、墨 + 朱 + 琥珀色板、`ContinueCard` 封面续读、`BookTile` 2 列封面、三条目的地（书架 / 书源 / 设置）、以及“不造假开关、不假装已做”的诚实边界。iReader 的**商城、VIP、充值、福利、书城、听书/自动阅读、云同步、广告**不在范围。[U][C]
7. **对齐的是结构与语法，不是资产。** 不复制 iReader 的 logo、应用图标、插画、PNG 图标、文案、布局代码或主题 skin；icon 只要 24dp 网格、圆头线、双态语义这些**可观察的规则**，图形自己画。§5 给边界。[R]

## 1. 证据与边界

### 1.1 事实分级

| 标记 | 含义 |
|---|---|
| [A] | 本地 APK 静态事实：`aapt2 dump badging / xmltree`、缓存的 `aapt2 dump resources` 资源名与默认值、解包得到的 PNG。**不证明运行时的可见性、顺序或点击结果。** |
| [S] | 既有截图事实。此轮可用的 iReader 截图**全部是阅读器**（菜单、书签、亮度、背景、翻页）；**没有书架/搜索/设置/我的/详情截图**。非阅读界面的 [S] 只能来自已有的阅读器 chrome 颜色测量。 |
| [C] | StackView 当前文档或 Android 源码 / 截图事实。代码行号为 **22:33 快照**；当时 `PrototypeApp.kt` 仍在被其他工作项修改，行号可能漂移，函数名稳定。 |
| [I] | 推断（例如资源 → 具体屏幕的映射、交互结果、默认值）。 |
| [R] | 本稿建议，不是已实现。 |
| [E] | 需真机 / 人工评审验证。 |

### 1.2 这轮实际读了什么

- **APK**：`C:/Users/LP-WIN-NXUNE/Downloads/掌阅.apk`，78,181,599 B；badging 输出 `versionCode=80752`、`versionName=8.7.5.2`、`minSdkVersion=21`、`targetSdkVersion=30`、label `掌阅`。[A]
- **Manifest**：启动页 `com.chaozh.iReader.ui.activity.WelcomeActivity`；另有 `com.zhangyue.iReader.bookshelf.ui.ActivityBookShelf`、`com.zhangyue.iReader.search.ui.SearchActivity`、`com.zhangyue.iReader.bookDetail.ui.activity.CartoonImageDetailActivity` 等。[A] 说明这些非阅读区域在 APK 内有独立入口，但**没有证明它们与本轮截图是同一安装包**（截图文件名包名仍是 `com.XuanJunly.iReader`；APK 内无 `XuanJunly` 字节，沿用 [ireader-menu-reference.md](../product/ireader-menu-reference.md) §4.4 的边界）。
- **资源**：`E:/tools/scratch/zhangyue-resources.txt`（2,016,454 B，`aapt2 dump resources` 文本）；关键 layout 用 `aapt2 dump xmltree <apk> --file res/layout/<name>.xml` 单独 dump。资源 ID、默认字符串、dimen、color 均从这份 dump 读取。[A]
- **图标**：只把 12 个小 PNG 解到 `E:/tools/scratch/ireader-icons/` 做视觉比对，拼了一张 `E:/tools/scratch/ireader-icons-sheet.png`；**没有写进仓库、没有复用**。测量尺寸与主色见 §2.3。[A]
- **StackView 现状**：[PrototypeApp.kt](../../apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PrototypeApp.kt)（22:33 快照，约 2.9k 行）、[Theme.kt](../../apps/android/app/src/main/kotlin/app/stackview/reader/ui/theme/Theme.kt)、现有壳层截图 `docs/assets/stackview-android-library.png`、`stackview-android-sources.png`、`stackview-android-search.png`（这些截图拍摄早于 22:05 的白色 token 更新，颜色以 `Theme.kt` 与 round5 §11 为准）。[C]
- **没做**：未安装/启动掌阅、未用 adb、未录屏、未反编译 dex 为源码、未验证任何点击、未取非阅读界面真机截图。资源布局到屏幕的对应、尤其是选中态/默认值，全部是候选映射或推断。[E]

### 1.3 证据缺口（必须先承认）

1. **没有任何 iReader 非阅读界面截图。** 本稿对书架、搜索、设置、我的、详情只做到“资源结构 + 字符串 + 图标资产”的静态事实；版面观感不能像阅读器那样用像素证明。[S] 缺。
2. 桌面/主 tab 的**确切组合**不能断言：APK 同时有 `ic_main_tab_bookshelf / bookstore / mine` 与 `book_shelf_main_tab_cartoon_icon / voice_icon / vip_icon / online_icon`，还有 `cartoon_icon_chun/lan/mu` 等皮肤变体；推测是渠道/主题变体。[I] 所以只建议“3 个自己的目的地 + iReader 的图标状态语法”，不判断 iReader 一定有 3 个或 5 个 tab。
3. `book_shelf_tab_layout` 只是 `TabLayout` 容器，`tabIndicatorHeight=0dp`、`tabBackground=@null`、`tabRippleColor=@null`；它是否就是书架顶栏、具体填哪些 tab，未连到运行屏幕。[I]
4. 书架顶部 `book_shelf_tool_layout`、空态 `view_bookshelf_empty_style_2` 与 `ActivityBookShelf` 的关系由字符串/ID 主题相符推断，不是运行证明。[I]
5. 动效时长、页面转场、选中变化动画在非阅读区域**没有证据**；本文不把猜的毫秒写成 iReader 事实。若需要，沿用 StackView 既有 140–180ms / 退出 90–140ms 与 reduce-motion 0ms。[R]

## 2. iReader 非阅读层设计语言（从资源读出的规则）

### 2.1 颜色、表面与圆角

| 角色 | iReader 证据（文件 / 资源） | 数值与可用性 | StackView 现状 [C] | 建议 [R] |
|---|---|---|---|---|
| 壳/窗口底 | `colorPrimary=#fffcfcfc`；`color_common_theme_background → colorPrimary`；`color_common_window_background → windowBackground`；`empty_view` / `loading_anim_layout` 根 `#fcfcfc`；阅读器 chrome 实测 `#F7F7F7` | `#FCFCFC` 为主表面；阅读器 chrome 另有 `#F7F7F7`。与 round5 §11 一致 | `Paper #F7F7F7` / `Card #FCFCFC` / `PaperDeep #EFEFEF` | **保留**这两层白；不要再引入第三种“白”。 |
| 主文字 | `colorContent=#ff222222`；`color_222222` | `#222222` on `#FCFCFC` = 15.51:1 | `Ink #1F211D` | 保留我们的墨；不要换成纯灰黑。 |
| 次级文字 | `color_FF7C7C7C=#ff7c7c7c`；`color_59222222=#59222222`（13sp 空态文案）；`menu_setting_text=#ff666666` | `#7C7C7C` = 4.07:1（不达正文 4.5）；`#59222222` 复合≈#B0B0B0 = 2.12:1（不达） | `Muted #555A52` 6.6:1；`Faint #636860` 5.33:1 | **不照搬数值**。保留我们的可读灰；空态也必须是 `Muted/Faint`，不用 iReader 的低对比。 |
| 强调色 1 | `colorAccent=#ff1680fc`，`color_mix_accent → colorAccent`；主 tab 选中 PNG 的主色 `(22,128,252)` | `#1680FC` on `#FCFCFC` = 3.7:1（可作非文本/大图形，不作正文） | `Accent #D95C36` 图形；`AccentDark #AD4321` 文本；`ActionPrimary #B54725` 按钮 | 保留我们的朱。**不引入 iReader 蓝**；选中态用墨/朱的填充或字重表达。 |
| 强调色 2 | 搜索按钮 9-patch `book_list__search_btn_background_normal.9.png` 实测 `#E8554D`；`booklist_search_common_title_bar` 左侧 3×10.5dp 竖条 `#ffe8554d` | 白字 on `#E8554D` = 3.6:1（16sp 不达 4.5） | `OnAccent #FCFAF5` on `ActionPrimary #B54725` = 5.17:1 | 学“强调只落在动作/选中”，不学这个值。 |
| 表面形态 | 设置行 `preference_item_two_line` / `preference_switch` 通栏在 `#FCFCFC` 上，无卡底；`preference_switch` 高 66dp、两行 76dp、单行 `setting_item_height=52dp`；`preference_group_title` 12sp | **平铺 + 发丝线 + 分组留白** | 20dp 圆角卡承载设置/书源，17dp padding，页内 2–3 张大卡 | 壳层设置/书源改为通栏 52–66dp 行；圆角 16–20 只留给 ContinueCard 这类唯一主卡。 |
| 小容器 | 空态行动卡 `bg_bookshelf_empty_find_book_btn_style_2`：白底、`radius=3dp`、134×180dp；`bg_bookshelf_filter` 12dp；读时长药丸 `bg_bookshelf_read_time` 20dp；搜索标题栏 chip 18dp | 小圆角/药丸形成对比 | 三处 20dp 卡 + 16/14dp 提示 | 新增的平铺管理页不用大圆角卡；空态行动卡可 12dp（我们的 `radius.md`），不照搬 3dp。 |
| 分隔线 | 长按菜单行间 `#1a000000` × 0.33dp；设置行 `item_line`；分组标题用 `divider_sect_title` 底；工具条竖线 1×10dp `#1a000000` | 很轻的线，不抢画面 | `Hairline #E5E5E4` 1dp；`border.subtle` | 保留 1dp（低密屏不消失），用在行间/分组间；**不用线当控件边界**。 |
| 圆角总体 | 3 / 12 / 18 / 20dp 各有角色；搜索按钮 9-patch 圆角；弹层本身就是白色片 | 小元素小圆角，主卡/药丸例外 | 20dp 卡片较多 | 把“圆角多大”与层级绑定：行 0、容器 12、主卡 20、药丸 full；见 §2.4。 |

**判断 [I]：** 颜色不是 iReader 最值得抄的部分——它的白、灰都已被 round5 逆向到；真正拉开差距的是**表面语言**：iReader 敢让列表裸铺、敢用大字号行标题、敢只用一条细线分组；我们却用卡片把每段信息“装起来”，像报告而不是产品。对齐的核心是删容器、抬行标题、少层级。

### 2.2 字阶与层级

| 位置 | iReader 事实（资源默认值） | StackView 现状 [C] | 建议 [R] |
|---|---|---|---|
| 我的页个人头部 | `me_head_view` `title` 30sp；`theme_big_title_color=#ff222222`；`MineHeadView` paddingTop 19dp / bottom 25dp | `BrandHeader` 23sp + 8.5sp 副标 + 10sp 胶囊；`StatusScreen` 再用 30sp 标题 | 顶层“我的”只留一个 30sp 主身份（如「本地读者」）；下方 12.5sp 状态说明；不再是品牌行 + 标题双大。 |
| 设置分组标题 | `preference_group_title` 12sp，默认 `setting_item_summary_text_size=12sp`；`divider_sect_title` 底 | 用 10sp 英文眉题 + 20dp 卡 | 分组标题 12sp、`Muted`，中文；取消英语大写字。 |
| 设置行 | 标题 `setting_item_title_text_size=16sp`；摘要 12sp；摘要 marginTop 4dp；行 52 / 66 / 76dp；`setting_item_padding_20=20dp`、`setting_item_right_left_distance=16dp` | 正文 12.5sp，长段 20 行高；卡片 17dp padding | 行标题 16sp 600（`type.h3`），摘要 12.5sp 400（`type.body-sm` 近似）；每行 1 个动作 / 1 个状态；优先 56–66dp 高。 |
| 书籍详情头部 | `book_detail_view`：书名 16sp、作者 15sp、大小/类型 15sp `#7C7C7C`；封面 92×125dp；`book_detail_gallary_view` 高 175dp | 无详情页 | 若做：书名 16、作者/元信息 13–15、封面沿用我们 3:4 封面，不再加 34sp 数字。 |
| 书内 sheet 头 | `BookNavSheet`：书头 21sp、作者/章数 12sp；三段胶囊 13sp；章行 14sp；书签计数 12sp | 同构（21sp / 12sp / 13sp / 14sp / 12sp） | 保持；这是已对齐的少数区域（§3.7）。 |
| 空态 / 加载主句 | `empty_view` 14sp `#333333`；`common_search_empty_layout` 13sp；`loading_anim_layout` 15sp `#999999`；空书架按钮 13sp 600 | 空态 15sp 主句 + 12sp 提示；搜索/列表多为 12–12.5sp | 空态主句 14–16sp；提示 12.5sp；加载 12.5–13sp；**不要 ≤11.5sp 承载动作或状态**。 |
| 顶部小工具 | 书架工具 `tv_bookshelf_edit` / `tv_bookshelf_filter` 12sp `#222222`；`tv_read_time_by_week` 12sp；中间竖线 1×10dp | 我们的导入药丸 11.5sp；非阅读内 `更多/清除/取消` 等 11–13sp | 图标按钮 44/48dp + 13sp 可见标签；不再用 11.5sp 的黑底药丸。 |
| 英文眉题 | 本轮读到的设置 / 我的 / 详情 / 搜索模板**没有**全大写英文 overline；只有中文标题与 12sp 分组 | `PERSONAL LIBRARY · 本地书架`、`SOURCES · 两条轨`、`SETTINGS · 原型状态`；`TEXT · 小说轨`、`IMAGE · 漫画轨` | **从产品壳层去掉英文眉题**；`STACKVIEW` 只保留在品牌字标/封面装饰处。 |

**规则 [R]：** 不新造一套字阶，先用现有 token 对号：`type.h1` 30 仅顶层个人头；`type.h2` 22 只给极少数大区块；`type.h3` 16 给所有管理/设置行标题与独立子页顶栏；`type.body` 13 给段落；`type.body-sm` 12.5 给摘要；`type.label` 13/600 给按钮；`type.caption` 11.5 只给非关键元信息。停止使用 8.5 / 10 / 10.5sp 承载信息；30sp 页标题不再和另一个 23sp 品牌标题同屏。

### 2.3 图标与按钮

**图标（[A]，实测解包 PNG）：**

- 主 tab：`ic_main_tab_bookshelf/_selected`、`ic_main_tab_bookstore/_selected`、`ic_main_tab_mine/_selected`，xxhdpi 72×72px → **24dp**。未选中是约 2dp 圆头线性图标，主色 `#222222`；选中是**实心填充**，主色 `#1680FC`（选中图内有白色负形）。[A]
- 空态：`ic_find_book`、`ic_import_book` 各 150×150px（xxhdpi → 50dp），深灰 `#222222` 线稿，放在圆形浅灰底（约 120×120dp 的 `ic_find_book` 图上能看到浅灰圆盘）后配 13sp 标签；`book_list__cloud_book_shelf__empty_icon` 48×48px 是 48px 的哭脸线稿；`book_list_close` 48×48px；`setting_right_arrow` 36×72px（12×24dp 形态，浅灰）。[A]
- 视觉规则：线稿以圆弧、圆头收口、单线为主；小图标无文字、无字母；选中不靠换颜色一种线索，而是**实心 + 蓝色 + 同形**；主 tab 和空态不是一个尺寸体系（24dp vs 50dp）。
- StackView 的 `assets/icons/*.svg` 是 24×24、1.8 描边、圆头圆角的「格位线 GRIDLINE」；[icon-system.md](../product/icon-system.md)。已落 Android 的 `ic_m1_*` 有 17 个：bookshelf / cache / chapter_step / chevron / continue_read / discover / empty / info / list / more / offline / reading_mode / refresh / search / stack_add / tune / warning。[C]
- **不做：** 不把 iReader PNG 改色后使用；不描它的书、笑脸、圆盘；不把我们的 1.8 线改成它的 2.0。**要做：** 24dp 网格、圆头、单线；为我们的 3 个主 tab 画**自己的实心选中态**（轮廓同几何），选中用墨/朱，未选中保留 `Muted`。

**按钮 / 点击层（[A]）：**

| 场景 | iReader 事实 | 我们的现状 [C] | 建议 [R] |
|---|---|---|---|
| 顶部工具 | 书架工具条 `编辑` / `筛选` 为 12sp 文本按钮，中间 1×10dp 竖线；无实心胶囊（`book_shelf_tool_layout`） | 书架“＋ 导入本地 TXT”是 `Ink` 黑底胶囊，13dp 横 padding + 8dp 纵 padding，11.5sp 字 → 约 33dp 高；书源页又有一个整宽同名 CTA | **一屏一个该动作的入口**；图书馆用顶部 44dp `导入` 图标/文本动作，删“在栈里”右侧黑药丸；书源的整宽 CTA 改为普通入口行；高度 ≥48dp。 |
| 搜索 | 输入区 40dp 高 + 右侧 72.5×40dp 独立 `搜索` 按钮，16sp 白字，底色珊瑚红 9-patch（`book_list__search_book_result_view`） | `SearchSheet` 无搜索按钮，输入边打边搜；`清除` 是 12sp 文本，4dp padding ≈ 24dp 高 | 不要求加搜索按钮；但把**清除**做 44dp 图标按钮（`ic_m1_close`），搜索框 48dp、放大镜图标 + 占位。CTA 只保留一个主动作。 |
| 设置行 | 整行可点，右尾 chevron/switch，行高 52–76dp；无按钮描边 | 目前无设置行 | 整行可点，点击层 ≥56dp；右尾 `ic_m1_chevron` 16–20dp 或真实 switch；不要行内再嵌小按钮。 |
| 更多 sheet | 见 S02：动作是圆形淡底 + 线图标 + 标签，左对齐一行两个；分隔线；底部**通栏** `取消`（无标题、无把手） | `MoreMenuAction(glyph=“签”/“搜”)` 用汉字当图标，56dp 圆底，横向中心对齐；`取消` 是 16dp 圆角药丸、14dp 纵 padding | 换成 `ic_m1_bookmark`（需新增，按我们的风格）+ `ic_m1_search` 24dp，圆底 44–48dp，标签 13–14sp；布局左对齐两列；`取消` 通栏 48dp，中上 1dp hairline。 |
| 危险动作 | 本轮未取得其确认对话框证据 [I]；iReader 有确认弹窗字符串（如 `wether_add_shelf`） | 我们原型尚无删除/重置等破坏性确认 | 真要做时：标题 16sp 600、正文 13sp、按钮 48dp、默认焦点在取消；只在真实危险动作时出现，不为了对齐而造假弹窗。 |

### 2.4 密度、动效与间距

- iReader 横向边距：设置行左右 `16dp`、行内 padding `20dp`；搜索页输入区上下 20dp；空态卡 134×180dp；书详封面 92×125dp，顶部 padding 20dp；书内 sheet 左右 20dp。[A]
- 我们的壳层：页面左右 22dp；卡片 padding 16–17dp；2 列封面间隔 12dp，行距 16dp；底部 nav 高约 51dp + 8dp。22dp 与 iReader 的 16–20dp 不完全一致，但不是主要矛盾；**先统一 16–20dp 的壳层边距、行高，再微调**。[C][R]
- iReader 非阅读界面的动效证据缺位；不要写“iReader 用 200ms”之类。壳层切换继续用已有 `AnimatedContent(fadeIn 140ms / fadeOut 90ms)` 与 reduce-motion 0ms；新增的选中实心切换可 120–140ms 交叉淡入，不弹跳、不缩放。[C][R]

## 3. 逐屏对照：iReader 模式 vs StackView 现状 vs 建议

### 3.1 书架 / 首页

**iReader 模式 [A]：** `ActivityBookShelf` 是 manifest 里的独立 Activity。工具条 `book_shelf_tool_layout` 是一行轻量工具：左侧 `本周读3h50分钟` 12sp 药丸（底色 `#F5F5F5`、20dp 圆角）；右侧 `编辑 | 筛选` 两个 12sp 文本按钮（1×10dp 竖线）；`bookshelf_gridview_*` 的存在说明书架用网格；`bookshelf_gridview_item_horizontalSpacing`、`_padding`、`_item_with` 等是网格参数。空态见 §3.9。[A][I] **没有**证据表明 iReader 书架顶部还有 23sp 品牌名 + 英文眉题 + 口号 + 状态胶囊。[S] 缺。

**StackView 现状 [C]：** `LibraryScreen`（`PrototypeApp.kt:432`）→ 10dp Spacer → `BrandHeader`（38dp DeflectMark + 23sp 「栈View」+ 8.5sp `STACKVIEW · 长篇小说阅读器` + 10sp 胶囊）→ 24dp → 10sp `PERSONAL LIBRARY · 本地书架` → 30sp `我的书架` → 14sp 口号 → 20dp → `ContinueCard`（20dp 圆角，continue 眉题 10sp + 22sp 书名 + 13sp 按钮 + 12sp meta）→ `在栈里` + `N 本` + 11.5sp 黑底导入药丸 → 2 列 `BookTile`（14sp 标题，10.5sp meta）→ 页脚 10.5sp 演示说明。底部 nav 见 §3.2。

**建议 [R]：**
- **P0 · 一个头部，不重复。** 品牌行左侧保留 DeflectMark（30–34dp）+ 20–22sp 「栈View」；删掉 `STACKVIEW · 长篇小说阅读器` 副标（它还把双内容产品说成“长篇小说”，与 round5 §10.1 矛盾）；右端放 44dp 搜索图标 + 44dp 导入动作。下方**直接**进入 ContinueCard；删 `PERSONAL LIBRARY` 英文眉题、`我的书架` 30sp 标题与口号，或反过来只保留一个 30sp `我的书架` 而把品牌缩成 24dp 标记 + 字标；**不要同时要品牌行与 30sp 标题**。[R]
- **P0 · ContinueCard 是唯一主卡，保留 20dp 圆角 + 1dp hairline。** 但把 10sp「继续读」眉题与按钮里的「继续读」二选一（建议留按钮）；标题 22sp 可维持（唯一 hero 例外）；meta 12sp 保留。卡片仍整卡可点，按钮 44–48dp 命中。[C][R]
- **P0 · 移除书架上的第二颗黑药丸。** 导入只有一个入口：书架头右端 44dp 的 `导入`（用 `ic_m1_stack_add` 或 `download` + 文本）或「在栈里」行右端 quiet 文本动作，高度 ≥44dp。**别**在书源页再重复一个同义大 CTA；书源页把它改为普通行（§3.4）。[C][R]
- **P1 · 「在栈里」→ 行标题 16sp；数量 12sp；元数据 10.5sp → 12sp（或 `type.caption` 11.5 最低）。** 页脚“演示样章…内存…”移到「我的 → 关于 / 构建状态」；如果保留，只能 12.5sp 一行，不要 10.5sp。[C]
- **P1 · 封面上 `STACKVIEW` 的 0.62 alpha 与 round5 §2.4 的“取消低对比 alpha”不一致**（`PrototypeApp.kt:553`）。这不是非阅读层，但同属壳层质量；下一轮统一处理，不在本稿展开。[C]
- **P2 · 书架上的长按操作**：iReader 的 `bookshelf_bottom_new_more_content` 是通栏图标 + 14sp 文本 + 发丝线的底部动作菜单（书籍详情/更换封面/相似书/添加到桌面快捷方式/查看在手机中的位置/书架排序）。我们只在真有可执行动作时加：例如删除/重命名（尚未实现），不要先加假项；若加，复用该结构、图标自绘。[A][R]

### 3.2 底部导航 / 顶部 tabs

**iReader 模式 [A]：** 三个主 tab 图标资产以 `ic_main_tab_bookshelf / bookstore / mine` 成对出现（选中实心蓝、未选中 `#222222` 线稿、24dp），字符串 `tab_bookshelf=书架`、`tab_bookstore=书城`、`tab_me=我的`，另有 `tab_novel/出版/发现/首页/会员/福利` 与 cartoon/voice/VIP 变体图标。**具体显示哪几个 tab 不可证实 [I]**，不要写“iReader 就是 5 tab”。顶部 tab：`book_shelf_tab_layout` 把 `tabIndicatorHeight=0dp`、`tabBackground`/`tabRippleColor` 置空；颜色 `sliding_tab_title_text_color → color_common_text_secondary`、`sliding_tab_rip_indicator_color → color_common_text_accent` → 文字型 tab，无下划线、无 Material 蓝条。[A]

**StackView 现状 [C]：** `BottomNav`（`:611`）：labels `书架/书源/设置`；icons 为 `ic_m1_bookshelf / list / tune`，22dp；每个 tab 是整格 `PaperDeep` 圆角 12dp 背景 + `Ink` 图标，未选中 `Muted`；12sp 标签，active 600；垂直 padding 8dp。顶栏没有任何 tab；`书源` 内部把两类源堆叠成两张卡。另外底部 `Spacer(8dp)` 不是 `navigationBarsPadding`。

**建议 [R]：**
- **P0 · 保留 3 个目的地，不动产品结构；第 3 个改叫「我的」（或「我的 / 设置」但视觉上以「我的」为主）。** `BookNavSheet` 已有胶囊三段导航，不必再加一个 Material TabRow。书源页加 `小说源 | 漫画源` 胶囊分段（真实两类数据）；双内容上线后再在书架加 `全部 / 小说 / 漫画` 筛选 rail，不要预先加假 tab。[C][R]
- **P0 · 底部 tab 改成 iReader 的双态语法、我们自己的图形。** 去掉整格 `PaperDeep` 选中底；图标 24dp；未选中线稿 + `Muted` + 12sp/400；选中实心（为 3 个主 tab 画我们自己的填充变体）+ `Ink` 或 `AccentDark` + 12sp/600；不要只靠颜色，实心/线性已是非颜色线索。加 `navigationBarsPadding()`，把 `Spacer(8dp)` 删除；整格 ≥48dp 高。[R]
- **P1 · 顶部 tab 的文字语法规格：** 14sp 600 选中、`Muted` 未选中，无下划线；如果采用胶囊，则与 `BookNavSheet` 的 13sp 胶囊一致；不要同时出现下划线和胶囊。[R]
- **P2 · 不要引入书城/会员/福利/发现/听书 tab。** 这些是 iReader 的商业入口，我们没有对应真实内容；从 `tab_*` 与 icon 资产可以看出它们存在，但我们的“所有表面”指现有的本地阅读器表面，不是复制一个内容商城。[R]

### 3.3 搜索

**iReader 模式 [A]：** `SearchActivity` 在 manifest；`book_list__search_book_result_view`：顶部 40dp 高输入区（`book_list__search_input_background` 9-patch；白底、细灰边、约 20px 圆角），20dp 上下 margin；EditText 15sp `#333333`，hint `输入作者、书名、关键词`；有 clear view；右侧 `72.5×40dp` 独立按钮，16sp 白字 `搜索`，珊瑚红 9-patch；下方结果 ListView；空态 `暂无匹配内容` 11sp `color_common_text_tertiary` + 顶部图标 `book_list__cloud_book_shelf__empty_icon`。另一条 `book_list_search_title_bar`：50dp 高，`完成` 14sp，`搜索书城` hint 14sp，输入底 `corner18_0d222222`（18dp 圆角、约 5% 黑）；`booklist_channel_search_ll` 是 40dp 高、23dp 放大镜、15sp `#999999` 占位。全局搜索入口与 `搜索本地或书城` 字符串同在。[A]

**StackView 现状 [C]：** 无书架/全局搜索入口。唯一搜索是阅读器 `⋮ → 全文搜索` → `SearchSheet`（`PrototypeApp.kt:1997`，22:33 快照）：`ModalBottomSheet`，22sp 标题 `全文搜索` + 13sp `取消`；输入区 `RoundedCornerShape(12dp)` + `tone.selected` 底，无描边，左 `⌕` 字形（19sp），BasicTextField 15sp，右 `清除` 文本 12sp（4dp padding）；输入即搜索（无防抖；`LaunchedEffect(query)` 每次变动就进 `Dispatchers.Default`）；提示「输入关键词，搜索《…》全书正文。最多显示前 40 条。」；结果 13.5sp 标题 + 12sp 摘要；无高亮、无自动聚焦/IME Search、无图标空态。

**建议 [R]：**
- **P1 · 让搜索成为一级入口（不只阅读器内）。** 在书架头部右侧放 44dp `搜索` 图标（`ic_m1_search`）；进入一个本地搜索面：先查书架书名/作者，再在书内全文搜索。iReader 有明确 `SearchActivity` 和搜索控件证据，但我们的搜索只做本地，不出现“书城”占位。若本轮预算不够，至少把 `SearchSheet` 换皮，并把全局入口留到下一迭代，不要放一个假“搜索”按钮。[R]
- **P1 · 输入区重做：** 48dp 高（我们触控下限，不照搬 40dp），`bg.surface` + 1dp `border.control`（白底必须可辨），左 `ic_m1_search` 20dp，右清空 `ic_m1_close` 20dp、44dp 命中；1 个可见标签或占位 15sp；聚焦自动弹 IME；IME action=Search。删除 `⌕` 字形与 `清除` 文本。[R]
- **P1 · 状态分离：** `正在搜索 N 章…` 12.5sp 保留 inline（不用全屏 spinner）；无结果用 `ic_m1_empty` 48–64dp + 13sp `没有找到「…」` + `清空关键词` 文字动作（≥44dp）；搜索中保留原输入、不清空。输入防抖 200ms 且不以 IME 组字中间值触发（可用 `AnnotatedString` 高亮命中，属增强非证据事实）。[C][R]
- **P2 · 结果：** 先显示命中数 12sp；同书结果按章分组，章节标题 13–14sp 600 + 摘要 12.5sp；点按跳转位置（已有 `onPick(chapterIndex, fraction)`）。[R]

### 3.4 书源 / 来源控制

**iReader 模式：** iReader 没有“用户书源规则”这层产品概念；没有可对齐的 iReader 证据，不要假装有。但它的**管理列表语法**是明确的：`fragment_me`、`ItemLineView` 16sp 行、设置模板 16/12、icon+label 底部菜单、`settings_item` 52/66/76dp 行。来源状态行可借用这个语法，而不是商城卡片。[A][I]

**StackView 现状 [C]：** `SourcesScreen`（`:630`）→ BrandHeader → 10sp `SOURCES · 两条轨` → 30sp `书源` → 13sp 说明 → `SourceCard` × 2（20dp 圆角、17dp padding；每卡有 34sp 数字 22 / 848 + 11.5sp 单位、12sp stats 两行、12sp body 两行；`TEXT · 小说轨` 10sp 眉题）+ 16dp 圆角“本轮已验证 / 未验证”勾圈卡 → 整宽 `Ink` 按钮 `＋ 导入本地 TXT · 走 Rust 核心`。此时页面是**研究汇报 + 两个互不相干动作**；书源本身不可管理，两轨的 22/848 是审计数字而不是用户数据。

**建议 [R]：**
- **P0 · 换成真实的管理页，而非两个大卡。** 顶部（品牌行后）30sp「书源」+ 12sp 一句状态「22 条样本 · 0 已启用 · 仅本地静态审计」；其下 48dp 高胶囊分段 `小说源 | 漫画源`（强关联 `BookNavSheet` 的三段胶囊；同一组件，2 段）；下面是一个通栏列表：`开源阅读书源` 16sp 600 + 摘要 `22 条样本 · 4 条声明式候选 · 17 条含 JS · 1 条需登录` 12.5sp + 右端 `未启用` 状态/`ic_m1_chevron`（先不放可点开关，因为尚未实现规则执行；**不要造开关**）。`异次元图源` 同理（`848 条图源 · 413 条声明式候选 · 384 条含 JS · 31 条不完整`）。[C][R]
- **P0 · 导入降级为入口行。** 书源页最末一行 `导入本地 TXT`（16sp 标题 + 12.5sp 摘要「从系统文件选择器导入 · 经 Rust 核心」+ 右 `ic_m1_chevron`，48–56dp）；或更简单——**只保留书架头右端的导入动作**，书源页不放重复 CTA。不要再出现两个加号按钮。[R]
- **P1 · 验证边界收进详情/关于。** 现在“✓/○”长句移入 `书源详情`（点击一个源）或「我的 → 关于 → 构建状态」：用 16/12.5 的两行行，比如「结构解析 — 已完成；规则执行 — 未接入；JS 沙箱 — 未接入」。保留诚实原句，不从产品面上删除信息，只是别再让它抢首屏。**不要显示真实“启用”开关或“联网搜索”入口直到有实现。** [R]
- **P1 · 圆角/留白：** 段落容器最多一个 12dp 圆角 `bg.surface` 的“当前状态”块（或干脆无卡，全部平铺 + hairline）；删 20dp 卡、34sp 大数字、英文眉题。[R]
- **P2 · 单源详情：** 如要做，使用 50dp 顶栏 + 16sp 标题、16/12.5 的属性行、`ic_m1_info` 证据卡；可展示来源样本统计；不要出现 iReader 的 `书城`、`会员`、`书豆` 等词。[R]

### 3.5 设置 / 我的 / 账号

**iReader 模式 [A]：** `fragment_me` 是 `ScrollView`：`MineHeadView`（昵称 30sp、徽章 12sp、头像/语音入口、paddingTop 19/bottom 25）→ 多个通栏 `ItemLineView` / `AccountLineView`，文本 16sp（`slid_item_text_size`），ID 包含 `me_list_item_account` / `_mybooks` / `_setting` / `_like` / `_nightmode` / `_help` / `_msg` / `_vip` 等，各行之间是细分隔线（`mine_head_line` 是 0.7dp）。`mine_title_*` 字符串：我的账户、我的书籍、设置、帮助与反馈、夜间模式、我的阅读偏好、我的VIP、我的礼品、满意度评分、消息、个性化广告、剪切板设置等。设置页 `activity_setting` = 工具栏 + 内容 + 底部阴影；行模板 `preference_item_two_line` 76dp（16sp 标题 + 12sp 摘要）、`preference_switch` 66dp、单行 52dp。**账号/会员是 iReader 的，不是我们的必备。**

**StackView 现状 [C]：** `StatusScreen`（`:702`）= BrandHeader → 10sp `SETTINGS · 原型状态` → 30sp `设置` → 20dp 圆角卡「已接上」三段长句 → 20dp 圆角卡「还没做（不假装已做）」一段 → 11.5sp「平台标识…」段；没有设置行、分组、开关、跳转；tab 名叫「设置」，实际是构建说明。底部 nav active 在「设置」。

**建议 [R]：**
- **P0 · 把「设置」升为「我的」hub。** nav 标签改「我的」；头部：DeflectMark 32–40dp + 30sp「本地读者」/「栈上读者」+ 12.5sp「本地模式 · 无账号 · 不上传」；不使用 iReader 昵称/头像/VIP 资产，也不放“登录”。这也对齐 iReader 用 30sp 个人身份头 + 平铺行的语法。[R]
- **P0 · 真实行，按组平铺。** 建议只放已存在或有真实目的地的行：
  - 内容：`导入本地 TXT`（导入入口）、`书源管理`（切到书源 tab）、`阅读设置`（如有全局入口；当前按书设置，可先不列）。
  - 外观 / 阅读：`夜间模式` 仅当有 app 壳级夜间时；现在没有，则**不放**。阅读器里的主题/亮度不搬到这里来假装全局。
  - 关于：`开源与许可`、`构建状态 / 已知限制`、`版本 0.1 · Android 原型`。
  行结构：16sp 600 标题 + 12.5sp 摘要（必要时）+ 右 `ic_m1_chevron` 16dp / 真状态值；高 56–66dp；左右 20dp；行间 1dp `Hairline`；组间 12dp + 12sp 组标题。**取消 20dp 信息卡。** [R]
- **P0 · 把“已接上 / 还没做”移去「关于 → 构建状态」并改造成可读的 16/12.5 行。** 如「本地 TXT 导入 — 可用」「规则执行 — 未接入」「SQLite 持久化 — 未接入」「书源联网搜索 — 未接入」；保留“静态审计≠联网兼容”的诚实句子，但不要放 800 字长段在首屏。不要在 `我的` 顶层写开发笔记。[R]
- **P1 · 账号边界：** 我们不实现登录/云端/同步；明确写「无账号 · 仅本机」，不做“未登录 → 去登录”的假入口。iReader 的 `我的VIP`、`我的礼品`、`消息`、`满意度评分`、`个性化广告` 等一律不引入。[R]
- **P1 · 行尾动作：** 无 chevron 的纯信息行（例如“版本 0.1”）不可点、不要 hover 态；真实可点行整行 ≥48dp；用 `ic_m1_info` 给构建状态入口。[R]

### 3.6 书籍详情

**iReader 模式 [A]：** `book_detail_view` 是横向结构：`paddingTop=20dp`；`Cover_detail_image` 92×125dp，右侧 `RelativeLayout` 同高 125dp；书名 16sp、作者 15sp、文件长度 15sp `#7C7C7C`、类型 15sp `#7C7C7C`，右端 `setting_right_arrow`；`activity_book_summary` 另有 50dp 顶栏（返回/标题/分享）；`book_detail_gallary_view` 175dp 图廊 + 25dp 文本。字符串有 `书籍详情`、`加入书架`、`立即阅读`、`已加入`。**没有找到与完整详情 Activity 一一对应的 layout；上述是 include 级事实，不能当成整页截图。**[I]

**StackView 现状 [C]：** 没有 `DetailScreen`；`BookTile` 点击直接 `onOpenBook` 进阅读器；`BookRow`（旧组件，未在 Library 用）也没有详情；书只有 title/author/origin/chapters/bookmarks/style。没有“加入书架/购买”等概念（本地书已在书架）。

**建议 [R]：**
- **P2 · 不急着新增整页。** iReader 的详情有商店购买/试读/推荐等大量我们没有的内容；硬造会变成空壳。**先保持 tile → 继续读**；若需要，可做 `BookInfoSheet`（书封 + 书名 16sp + 作者 13sp + 来源 12.5sp + 进度 12.5sp + 已有动作 `继续读`），使用通栏行，不做 34sp 数字、不放假按钮。[R]
- **P2 · 如果要升为独立页：** 50dp 顶栏 `ic_m1_chevron` + 16sp `书籍详情`；内容沿用 92×125 或不小于现有 78×104 的封面；标题 16sp 600、作者/元信息 13–15sp；动作只放真实可用的「继续读」「打开目录」；不出现 `加入书架`（本地书已在）、`立即购买`、`VIP`、`相关推荐`。入口用长按或 overflow，不改变“点封面即读”的主路径。[R]

### 3.7 书内目录 / BookNavSheet（已接近，主要做收尾）

**iReader 模式 [S]（S03–S05、S01）：** 书头（书名 + 作者 + arrow）→ 三段胶囊 `目录 / 笔记 / 书签` → 元信息左 `已完结 共2080章`、右 `正序` → 章节单行列表（当前章粗体、无 accent 条）；书签按章分组：章名行 + 浅底圆角卡（小书签图标 + 2–3 行摘录 + 淡色时间）；空态两行居中字；底部四入口与 sheet 同层。底部四入口是 iReader 的，不一定要照搬。

**StackView 现状 [C]：** `BookNavSheet`（`:1150`）`ModalBottomSheet`，`skipPartiallyExpanded`，底 `tone.bg`；`《书名》` 21sp、`作者 · 共 N 章` 12sp；3 段胶囊 13sp、高约 37dp；`ChapterListTab` 12sp `共 N 章` + `正序`（`accentText` 12sp，padding 8h/6v ≈ 24dp）；列表 14sp 行、选中 `tone.selected` 整行 + 3dp accent 条 + 600；`NotesEmptyTab` 两行；`BookmarksTab` 计数 12sp + 每卡章名 14sp + `「摘录」` 12.5sp + 时间 11sp + `删除` 11.5sp（padding 8h/4v ≈ 20dp）；无书签图标；有 `删除` 是比 iReader 好的地方（S05 看不到删除）。

**建议 [R]：**
- **P0/P1 · 命中先修：** 胶囊 tab 与 `正序`、`删除`、`取消`、`清除`、`知道了` 这些文字动作都要 ≥44dp 命中（当前约 20–38dp）；可以外扩 `minimumInteractiveComponentSize` 或改为 44–48dp 高的 `IconButton`。这是无障碍与 iReader 更大的行密度共同要求。[C][R]
- **P1 · 别复制 iReader 的缺陷：** 保留当前章 3dp accent + 600 + `tone.selected`（比 iReader 的纯粗体更可辨）；保留书签的可见删除（iReader 没有）；隐藏**笔记** tab 直到有实现（当前 `NotesEmptyTab` 写着“尚未实现”，是空占位，不符合我们“不造假”的原则）。[C][R]
- **P1 · 书签卡：** 加一个我们自己的 `ic_m1_bookmark`（若新增）16–20dp，和 iReader 的“图标 + 摘录 + 时间”语法一致；按章分组标题可用 14sp 600，减少每张卡重复章名；时间 12sp 而不是 11sp。[R]
- **P1 · 元信息：** `共 N 章` 12sp 保留；`正序` 改中性色 12.5–13sp + 44dp 命中，不抢 accent；未完结状态若有真实数据再显示 `已完结`，没有就不显示（不编造）。[R]
- **P1 · 不要加 iReader 的底部四入口到 sheet 里。** 我们的阅读器 chrome 已经在 sheet 后面，Round 5 §3.3 的“只有目录/更多/全文搜索是 sheet”是已定状态机；为对齐把四入口塞进 sheet 会破坏父面板返回链。[C][R]

### 3.8 MoreMenu / 搜索 sheet / 通知 / 对话框

**iReader [S]：** S02 `⋮` 更多 = 全屏暗幕 + 底部白 sheet（无标题、无把手）；上一行两个左对齐的“圆形淡底图标 + 文字”（书签轮廓、放大镜）；细分隔线；底部**通栏** `取消`（不是药丸）。空的笔记 tab（S04）是 iReader 的弱项，我们不学。[A] `bookshelf_bottom_new_more_content` 也显示长按菜单是图标 + 14sp 文本 + 0.33dp 分隔的行列表。

**StackView 现状 [C]：** `MoreMenuSheet`（`:1439`）用 `MoreMenuAction`（`:1462`），glyph 直接是汉字 `签` / `搜` 放在 56dp 圆底，横向 `SpaceEvenly` 居中；`取消` 是 16dp 圆角、14dp 纵 padding 的 `tone.selected` 药丸；`SearchSheet` 的 `⌕` 与 `清除`、阅读器顶栏 `⋮` 也是文本字形。`NoticeCard` 是 `AmberSoft` 琥珀软底 14dp 圆角 + `知道了` 文本动作（~20dp 命中）。没有 `AlertDialog` 或其他确认框。

**建议 [R]：**
- **P0 · 把“字当图标”全部换掉。** 非阅读壳层至少有：`⋮`→`ic_m1_more`；`⌕`→`ic_m1_search`；`›`/`→`→`ic_m1_chevron`；`＋`→`ic_m1_stack_add` 或新增 plus；`签`→新增 `ic_m1_bookmark`（按 24×24、1.8、圆头、格位线几何自绘）；`搜`→`ic_m1_search`。阅读器内的同类字形（亮度 ☼/☀、更多 ⋮、✓ 等）另开一轮一起清；**本稿只要求壳层不再有“汉字/符号当图标”**。[C][R]
- **P0 · `MoreMenuSheet` 改 iReader 语法。** 24dp 图标 + 44–48dp 淡底圆 + 13–14sp 标签，两个动作左对齐（或 2 等宽格但左对齐图标）；分隔线；`取消` 通栏 48dp、无圆角药丸；保持底部 sheet 的无标题、无把手。移除文字 glyph。[R]
- **P1 · 通知分语义。** 导入成功用中性/成功色 inline 12.5sp 文本（可自动消失或 `×` 44dp 关闭）；失败用 `status.danger.fg` + 12.5sp + `重试`（≥44dp）；现在成功和失败都进 `AmberSoft` Warning 卡，看起来像警告。`知道了` 至少扩到 44dp。[C][R]
- **P1 · 弹窗规则（无证据，按我们规范）：** 只在破坏性动作（如以后有“清除全部数据/删除书”）使用；标题 16sp 600、正文 13sp、两个 48dp 按钮，默认焦点/顺序以取消优先；不新增“确认/确定”空框来凑界面。[R]

### 3.9 空态 / 加载 / 失败

**iReader 模式 [A]：**
- 空书架（`view_bookshelf_empty_style_2`）：两块并排 134×180dp 白底 **3dp** 圆角按钮，`ic_find_book` / `ic_import_book`（150px = 50dp 线稿）在上、13sp 600 `去找书` / `去导入` 在下。**没有大标题和大段说明。**
- 通用空态（`empty_view`）：`#FCFCFC` 满屏，居中 `ImageView` + 15dp + 14sp `#333333` tips；旁有 `BallProgressBar` 用于切加载。
- 搜索空态（`common_search_empty_layout`）：`#FCFCFC`，`llNotResult_init` 的 `ic_book_invalid` 140×90dp + 20dp + 13sp `暂无书籍，去书城逛逛吧`；搜索无结果用 `暂无匹配内容` 11sp + `drawableTop` 小图标，另有一行 13sp `去书城搜搜看` 文字链接（`select_click_text_red`）。[A]
- 加载（`loading_anim_layout`）：`#FCFCFC`，居中 70dp `MaterialProgressBar`，或 `online_loading_frame` 图 + 15sp `#999999` `正在加载…`；`online_loading_prompt_view` 一行小动画点 + 16sp `加载中...`。**是先文字+小动画/居中指示，不是卡片骨架。**[A]
- 失败：`online_error` / `cloud_note_error=网络拥堵，点击重试` / `idea_loading_error=想法获取失败，点击重试...` 等，文字自带下一步。[A]

**StackView 现状 [C]：** 书架无空态分支——`continueBook = books.firstOrNull{...} ?: books.first()`，如果 `books` 为空会直接异常（现在因有 3 本 demo 从不触发）；`NoticeCard` 只用于 notice。搜索：初始是一行 12sp 说明；搜索中一行 `正在搜索 N 章…`；无结果是 `没有找到「…」` 12.5sp 文本，无图标/无动作；书签空态/笔记空态是 15sp + 12sp 两行；导入是 `notice="正在导入本地 TXT…"` 文本，无 spinner/按钮禁用。无 Skeleton 组件。

**建议 [R]：**
- **P1 · 先补书架空态并防 crash。** `LibraryScreen` 入口先判断 `books.isEmpty()`：`ic_m1_empty` 64dp（自绘，放在 96dp `PaperDeep` 圆或不用圆）+ 16sp「书架还空着」+ 12.5sp「导入一本 TXT，或去书源看看」+ 两个真实动作：48dp 主按钮 `导入本地 TXT`、quiet `去书源`（切 tab）。不能借 iReader 的 `ic_find_book` 图，也不写“去书城”。[C][R]
- **P1 · 搜索三态：** 初始 12.5sp 说明；搜索中 inline 12.5sp `正在搜索 N 章…`（已有）——本地查找 <100ms 时避免闪 loading；无结果用 48dp `ic_m1_empty`/`search` + 13sp 主句 + `清空关键词` 44dp 文字动作。保留用户输入。不要再加假“去书城”。[R]
- **P1 · 导入加载：** 按钮保持宽度，文字前 16dp spinner（`motion.delay.busy 100ms` 后才显示）；成功后用成功语义 inline 通知（可关闭），失败给原因 + `重试`；连续点只发一次。不要用整屏 spinner 遮住所有内容。[R]
- **P1 · 书签 / 笔记空态：** 书签空态 15sp + 12.5sp，可加 44dp `添加书签` 入口（现在只有一行提示“点菜单右上角 ⋮”，是一个隐蔽路径）；笔记 tab 隐藏直到实现（§3.7）。[R]
- **空态用我们自己已有的 `ic_m1_empty / offline / warning / search / info`**；如果需要一个插画，自己画 48–64dp 线稿，不用 iReader 的圆盘/哭脸/书本资产。[R]

## 4. 缺口清单与优先级（交付用）

| ID | 优先级 | 缺口 | 落点 | 验收 |
|---|---|---|---|---|
| G-01 | P0 | 设置页是构建日志；无“我的”结构 | `StatusScreen` → 「我的」+ 分组平铺行 + 关于/构建状态 | 首屏不见长段开发说明；每行 16/12.5、≥56dp；无假入口 |
| G-02 | P0 | 书源页是研究汇报 + 两个导入 CTA | `SourcesScreen` → 源分段 + 通栏行；CTA 唯一 | 22/848 成为行摘要，不再 34sp；分段真实切换；不造假启用开关 |
| G-03 | P0 | 书架 5 层头部 + 旧 tagline；导入黑药丸太小 | `BrandHeader` + `LibraryScreen` 头部 | 只剩一个头部；无英文眉题；无“长篇小说阅读器”；导入入口 ≥44dp；ContinueCard 是唯一 20dp 主卡 |
| G-04 | P0 | 底栏整格胶囊选中、22dp 图标、无实心选中；字形当图标 | `BottomNav`、`MoreMenuAction`、顶栏/搜索 | 24dp、实心选中/线稿未选中；无汉字/符号图标；整格 ≥48dp；第三 tab 为「我的」 |
| G-05 | P0 | 壳层字阶与卡片过密；小字承载信息 | 全局壳层样式 | 行标题 16、摘要 12.5、按钮 13–14；不出现 8.5/10/10.5 信息字；管理页 0 个大圆角卡 |
| G-06 | P0/P1 | 交互命中区不达 44/48dp | tab、清除、删除、知道了、正序、导入药丸、取消 | 每个文字/图标动作命中 ≥44dp；200% fontScale 下不裁切 |
| G-07 | P1 | 无书架级搜索；SearchSheet 仍字形/无图标/无空态 | 书架头部 + `SearchSheet` | 一级搜索入口存在；48dp 输入 + 44dp clear；空/加载/结果状态都有 |
| G-08 | P1 | 无书架空态且空列表会 crash；加载/失败不分语义 | `LibraryScreen`、`NoticeCard`、导入 | 空架有两动作；成功/失败语义分开；导入中防重复 |
| G-09 | P1 | `BookNavSheet` 文字命中/笔记空 tab/书签卡缺图标 | `BookNavSheet` | 隐藏笔记 tab；命中修；书签卡有自绘 bookmark 图标；保留当前章可辨 |
| G-10 | P1 | `MoreMenuSheet` 药丸取消；通知一律 Warning 色 | `MoreMenuSheet`、`NoticeCard` | 左对齐、图标线稿、通栏取消；成功用成功色 |
| G-11 | P1 | ContinueCard 重复「继续读」；10.5sp 元数据 | `ContinueCard`、`BookTile`、页脚 | 文案唯一；元数据 ≥12sp；页脚移到关于 |
| G-12 | P2 | 无书籍详情；无顶部内容筛选 rail | 详情 / 书架顶部 | 有真实动作才做详情；双内容上线后才做筛选 rail |

## 5. 不要越过的边界

**可以学（结构 / 语法）**
- 平铺列表优先于卡片、16sp 行标题 + 12sp 摘要 + 12sp 分组头、52–76dp 行高的密度节奏。
- 文本型顶部工具（编辑/筛选）与图标型主 tab 的分工；24dp 网格、线稿未选中 / 实心选中的两态；按钮只在关键 CTA 上着色。
- 空态：小型自绘线稿 + 13–16sp 一句话 + 1–2 个真实动作；加载：inline、克制、不伪造进度。
- 目录 sheet 的三段胶囊、书头、当前章与书签卡的结构（我们已做了大半）。

**不复制（品牌 / 资产 / 代码 / 内容）**
- 不复制 iReader / 掌阅的名称、logo、应用图标、启动图、`掌阅` 字样、任何商标或宣传语；不放“iReader 同款”商标字。
- 不复用它的任何 PNG/9-patch/illustration/字体（含 icon PNG、`ic_find_book`、圆盘、哭脸等）；本稿解包到 `E:/tools/scratch/` 的图标仅做分析，**不进仓库**。我们的新 icon 要按 [icon-system.md](../product/icon-system.md) 从 24×24 网格自绘。
- 不复制它的 layout XML、style、颜色 skin、完整代码、数据库或 strings；只学可抽象的结构与比例；如需共享文案，用我们自己的中文产品语气（例如不抄 `去书城逛逛吧`）。
- 不使用它的专属字体文件；正文/UI 仍用已许可的霞鹜文楷 Lite 和系统字体。
- **不引业务与内容**：书城、商城、书单社区、VIP/会员、充值、礼品、代金券、广告（含“个性化广告”设置）、任务/福利、直播、听书/自动阅读、云同步、推送/消息中心、签到、阅读任务、`我的VIP`、`书城`搜索、推荐流、付费章节/试读、28 色自定义背景/上传、23 项阅读设置。
- **不复制 iReader 自身的低可及性做法**：`#7C7C7C`/`#999999`/`#59222222` 的次级文本照搬到我们的白底；11sp 空态文案；只有颜色/无文字图标的 tab/色块；0 命中区域；无描述的图标。
- 不把 iReader 的默认/截图状态当它的产品默认值；不写“iReader 用 X ms”这类没有证据的话。

## 6. 下一轮里程碑（建议给 lead）

| 里程碑 | 内容 | 优先级 | 完成条件 / 证据 |
|---|---|---|---|
| M1 · 壳层语法定稿 | 把本稿 §2.1–2.4 的规则写进 `round5-design-sync.md` §2（取代/修订现有 5 层书架规范）与 `design-system` 的壳层 type/spacing 补充；改 `components.md` 的行高/命中/按钮 | P0 | 文档 diff 只涉及设计规范；每条都能在本稿找到 [A] 或 [R] 依据 |
| M2 · 「我的」hub | `StatusScreen` 改成 30sp 本地身份头 + 3 组通栏行；关于/构建状态接收长文；nav 第 3 项「我的」 | P0 | 截图：无长段开发笔记；行 16/12.5、≥56dp；无假登录/VIP；返回链只一层 |
| M3 · 书源管理 | 分段 `小说源 / 漫画源`；两行代替两卡；摘要数字；单一导入入口；验证说明进详情/关于 | P0 | 截图：无 20dp 大卡、无 34sp 数字；切换真实；无假启用开关与假网络搜索 |
| M4 · 导航 / 图标 / 命中 | `BottomNav` 24dp + 实心选中；删灰胶囊；新绘 3 个选中态 + bookmark/plus（如需）；替换壳层文字 glyph；修所有 <44dp 动作 | P0 | Android 截图：3 个 tab 两态；grep 壳层无 `Text("签"` / `⋮` / `⌕` / `›` 当图标；每个动作命中 ≥44dp |
| M5 · 书架首屏 | 一个头部 + 移除英文眉题/旧 tagline/口号；ContinueCard 唯一 hero；一个导入入口；页脚移走 | P0 | 360dp 截图：首屏在 1 个头部后直接见续读卡；200% fontScale 不裁切 |
| M6 · 搜索 | 书架头部一级入口；`SearchSheet` 48dp 字段 + 图标清空 + 空态 + 防抖/取消；结果/计数 | P1 | 截图 3 态；输入 1000 章规模不卡（[E] 真机）；不显示在线/书城 |
| M7 · 空态 / 加载 / 错误 + BookNavSheet | 书架空态、搜索空态、导入 loading/成功/失败；隐藏笔记 tab；书签图标；命中修复 | P1 | 空架不 crash；空态有下一步；成功/失败语义分开；笔记 tab 不存在 |
| M8 · 详情（可选） | 仅当有真实动作才做 `BookInfoSheet` / 独立详情；否则不做 | P2 | 不新增购买/推荐/VIP；主路径点封面仍直接读 |

**建议执行顺序：** M1 → M4（先定图标/命中语法，后面都受益）→ M2 → M3 → M5 → M6/M7 → M8。M1 的文档修订应由 lead 决定，避免多份规范打架；本稿不直接改上游设计文件。

**下轮验收（壳层）**
- [ ] 截图：书架、我的、书源、搜索（输入/加载/空/结果）、更多 sheet、目录 sheet、空书架；360dp 与 200% 字号各 1 张。
- [ ] `PrototypeApp.kt` 的壳层不再有英文大写字眉题、旧“长篇小说阅读器”副标、汉字/符号图标、20dp 信息卡堆叠。
- [ ] 所有主/次按钮命中 ≥44dp（Android 推荐 48dp）；每个 icon-only 按钮有 contentDescription；tab 有 selected 语义（可读“已选中”）。
- [ ] 空态、加载、失败都有可见文字 + 唯一下一步；空架不 crash；不出现假入口。
- [ ] 无 iReader 资产/名称/图标/字符串进入 `apps/` 或 `assets/`；新增图标符合我们的 24/1.8/圆头规范。
- [ ] Windows 端不要求与 Android 同屏布局完全一致，但共享“16/12.5 行 + 平铺 + 双态图标”的语义与文案；不得把 Android 的未实现项包装成已实现。

## 7. 未决问题 / 还需一次真机截图才能升级为 [S] 的点

1. iReader 书架究竟是大标题还是工具条优先？底部实际是 3、4 还是 5 个 tab？`ActivityBookShelf` 与 `book_shelf_tool_layout` 的实际拼装。[E]
2. iReader 的“搜索”入口在书架顶栏还是在底部发现的哪一处？搜索是边打边出还是按“搜索”按钮？[E]
3. “我的”页是否真的没有大品牌头、行高是否就是 16sp；`fragment_me` 的运行时可见项（会员/活动行的位置）未验证。[E]
4. `BookNavSheet` 的胶囊 tab 高度/点击区；`正序` 点击是下拉还是 toggle；书签长按是否支持删除；空“笔记” tab 是否在某些版本隐藏。[E]
5. iReader 非阅读页面的动效时长与是否有按下态/涟漪；本稿依据 0 条动效证据，不发明数字。[E]
6. 截图包名与 APK 不同源，**非阅读资源证据只代表这个 APK 8.7.5.2**，不能证明与用户当日看到的 iReader 同版本。[E]

## 附：关键资源证据索引（便于复核）

| 主题 | 资源 ID / 名称 | 事实 |
|---|---|---|
| 主 tab 图标 | `ic_main_tab_bookshelf` 0x7f080550 / `_selected` 0x7f080551；`ic_main_tab_bookstore` 0x7f080555；`ic_main_tab_mine` 0x7f08055f / `_selected` 0x7f080560 | 72×72px (xxhdpi → 24dp)；未选 `#222222` 线稿，选中 `#1680FC` 实心 |
| 顶部工具 | `layout/book_shelf_tool_layout`；id `tv_bookshelf_edit` / `tv_bookshelf_filter` / `tv_read_time_by_week` | `编辑`、`筛选` 12sp #222222；`本周读3h50分钟` 12sp 药丸；1×10dp 竖线 |
| 空书架 | `layout/view_bookshelf_empty_style_2`；`drawable/bg_bookshelf_empty_find_book_btn_style_2`；`ic_find_book` `ic_import_book` | 两块 134×180dp 白底 3dp 圆角；50dp 线稿；13sp 600 `去找书` / `去导入` |
| 通用空/加载 | `layout/empty_view`、`layout/loading_anim_layout`、`online_loading_prompt_view` | 14sp #333333 空态；70dp MaterialProgressBar 或图 + 15sp #999999 `正在加载…`；`#FCFCFC` 根 |
| 搜索 | `layout/book_list__search_book_result_view`、`book_list_search_title_bar`、`booklist_channel_search_ll` | 40dp 白 9-patch 输入区（15sp，#333；hint `输入作者、书名、关键词`）；72.5×40dp 珊瑚红按钮 16sp；空态 11sp `暂无匹配内容` |
| 详情 | `layout/book_detail_view`、`book_detail_gallary_view`；string `bksh_detail=书籍详情` | 92×125dp 封面；16sp 书名、15sp 作者、15sp #7C7C7C 元信息；无完整详情 layout 可直接对应 |
| 我的 | `layout/fragment_me`、`me_head_view`、`mine_head_line`；ids `me_list_item_*` | 30sp 昵称；通栏行 16sp；`mine_head_line` 0.7dp；`MineHeadView` 19/25dp padding |
| 设置行 | `preference_item_two_line`、`preference_switch`、`preference_group_title`；dimen `setting_item_title_text_size` / `setting_item_summary_text_size` / `setting_item_two_height` / `menu_setting_list_item_height_item` | 16sp / 12sp / 66dp / 76dp；摘要 marginTop 4dp；分组标题 12sp |
| 更多 sheet | S02（19594318）；`layout/bookshelf_bottom_new_more_content` | 线图标 + 文字动作、分隔线、通栏 `取消`；长按菜单行 0.33dp 线、14sp |
| 色 | `colorPrimary` #FCFCFC；`colorAccent` #1680FC；`colorContent` #222222；`color_FF7C7C7C` #7C7C7C；`color_59222222` ≈#B0B0B0 复合；`#E8554D` 搜索 9-patch | 见 §2.1；低对比灰不采用 |
| 主 tab / 顶部 tab | `layout/book_shelf_tab_layout`（indicator 0、bg null、ripple null）；`tab_bookshelf` / `tab_bookstore` / `tab_me` 字符串 | 文字型 tab 无下划线；主 tab 的确切组合不可证 |

**复核命令（本机）：**

```powershell
$aapt = "E:/tools/android-sdk/build-tools/36.1.0/aapt2.exe"
$apk = "C:/Users/LP-WIN-NXUNE/Downloads/掌阅.apk"
& $aapt dump badging $apk
& $aapt dump xmltree $apk --file res/layout/preference_item_two_line.xml
# 资源名/默认值：E:/tools/scratch/zhangyue-resources.txt（Select-String 查 setting_item_title_text_size 等）
```

—— 完。以上 [R] 均未改代码；落实前请由 lead 把 M1 规范修订与 M2–M8 排期合并。
