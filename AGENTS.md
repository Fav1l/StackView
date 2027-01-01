# AGENTS.md · 栈View / StackView

> **本文件只是本项目在 AI 辅助开发期间写给 AI 的协作说明，不是使用、分发或参与本项目的必要条件，也不构成对使用者、fork 者或贡献者的任何要求。** 本项目全部代码、文档与测试由 AI 生成，并按里程碑人工验收。

> 本文件是**原则与红线**，不是进度流水账：记录用户的产品理念、不可违背的边界与工程纪律。现行路线与进度看 [docs/v2/roadmap.md](docs/v2/roadmap.md)，架构与路线决策看 [ADR-0003](docs/adr/0003-dual-content-m-roadmap-and-target-architecture.md) 与修订首页路线的 [ADR-0004](docs/adr/0004-home-discovery-and-source-access.md)；双端技术栈以 [ADR-0005](docs/adr/0005-windows-desktop-stack-audit.md)（Windows：Win32 纯 Rust）与 [ADR-0006](docs/adr/0006-android-stack-audit.md)（Android：Kotlin + Compose）为准，**不得**因训练偏好重新默认 WinUI 3 / WPF / KMP / Flutter。
>
> **自我进化授权（用户原话：「AGENTS.md该优化的优化，你自行进化」）**：允许并要求 agent 在本文件过时、自相矛盾、过度限制好方案或漏掉用户新约束时主动修订它。纪律：① 用户当轮明确原话与长期红线不可偷改来迎合偷懒；② 保持精炼单一权威，旧条目直接更新，不层层追加补丁；③ 修改理由写进提交说明。

## 0. 效力顺序与文件分工

1. **用户当轮明确原话**（最高，能覆盖本文件一切条款；覆盖后立刻同步修订本文件）。
2. **本文件（理念 §1 + 硬约束 §2–§7）**。
3. **现行 ADR（架构/路线决策，当前为 [ADR-0003](docs/adr/0003-dual-content-m-roadmap-and-target-architecture.md) 及修订/补充它的最新 ADR，含 [ADR-0004](docs/adr/0004-home-discovery-and-source-access.md)、技术栈 [ADR-0005](docs/adr/0005-windows-desktop-stack-audit.md) 与 [ADR-0006](docs/adr/0006-android-stack-audit.md)）与 [docs/v2/roadmap.md](docs/v2/roadmap.md)**。
4. **[README.md](README.md)**（当前可运行状态与「未做」清单）及各规范文档中**未被更新轮次/里程碑作废**的部分。
5. 历史文档与第 1–12 轮补记：只作历史背景；里面记录的用户原话如已收入 §1，以 §1 为准。

- **分工不越界**：理念、红线、工程纪律写在本文件；里程碑计划与验收证据写 `docs/v2/roadmap.md`；架构取舍写 `docs/adr/`；「现在能跑什么、还没做什么」写 `README.md`；**怎么改 / 怎么验 / 怎么发 / 怎么复盘 → [docs/process/README.md](docs/process/README.md)**；审计与事故证据 → `docs/audit/<日期>-<主题>/`（只追加，不改写历史）。不要把进度流水账堆进本文件。
- **不复活旧方案**：文档刻意保留历史。带「已作废 / 已覆盖」字样的段落、旧 `ui.prototype` 代码、历史 renderer 都不是现行做法。

## 1. 产品理念（用户原话锚点 · 一切方案的最高校准）

### 1.1 不赶进程，要达到完美；路线有问题可以再设计
> 「如果路线有问题可以再设计，我不赶进程，要达到完美」（2026-12-25）
> 「不赶工期，尽量创新，每个细节自己设计」（2026-12-25）
- **完美优先于日程**：功能「看起来有了」不算完成；边界、反向、失败态、持久化、性能、手感都要到位才算。宁可在一个里程碑里多打磨一轮，也不带着地基缺陷往下盖楼。
- **路线不是圣旨**：包括本文件和 ADR 在内的既有路线，只要被实践证明结构有问题（例如先 UI 后 DB、把漫画挤成附属轨），**有权且有义务主动重设计**，写进新 ADR 后继续推进，不必等用户替你想好。
- **Gate 是二元的**：里程碑退出条件未全过，就留在当前里程碑修到过；严禁「先记下来以后补」然后把下一层功能叠上去。
- **拒绝占位假功能**：不做空壳「笔记」tab、不把构建日志塞进设置页、不把研究报告卡冒充书源管理。功能要么做到设计闭环，要么暂不放入口（并在 README「未做」清单里如实列出）。

### 1.2 漫画与小说各占权重 50%
> 「我们的漫画和小说是各占权重50%的。」（2026-12-25）
- 栈View 是**漫画与小说平权的双内容原生阅读器**。不是「小说阅读器顺带支持一下漫画」，也不是「漫画阅读器顺带能看小说」。
- **50/50 是交付与验收纪律**：每个非纯底座里程碑都必须同时给出小说 50% 与漫画 50% 的实质进展、测试与退出证据。历史上第 3–12 轮几乎只磨小说、漫画阅读器为 0，是明确纠正过的错误，不得重演。
- 两者**共享壳层、封面语言、品牌气质与内核底座**，但**阅读交互各得其所**：小说重文字排版与 `charOffset` 精确回句；漫画重条漫/页漫手感、长图分块解码、页/格锚点与图幅缩放，绝不把小说手势硬套漫画。

### 1.2b 首页是在线双轨发现，与搜索兜底分工（2026-12-25 用户原话锚点）
> 「主页（首页）应展示漫画抓取的内容……可切换栗子、包子等或并行……热播日漫、精选国漫、精选韩漫……日漫排行、国漫排行、韩漫排行……一并展示封面以及多少话和上次更新……不同平台有不同展示内容。小说接入主流小说平台的榜单、推荐等」（2026-12-25）
>
> 后续补充：栗子作漫画首页流量主入口，小说首页定位排行榜型平台；图源与搜索型接口负责搜索兜底（具体主推平台选型属架构取舍，写 ADR，不在本文件堆站点明细）。

- **首页展示在线发现，不是只有本地书架**：本条覆盖旧「首页仅本地书架 / M2 前一律不做在线请求」的约束。漫画与小说首页均平权（各 50%），支持多平台切换或并行，本地书架平级可达。
- **栏目与卡片尊重各平台真实结构**：单平台首页呈现该平台自己的推荐/榜单栏目；卡片必带封面与进度/话数口径与更新时间（平台确实提供时），并展示平台差异化字段（评分/热度/字数/在读/标签等），绝不只列书名，也绝不伪造平台没有的数据。
- **三类东西永不混同（红线）**：**平台原生直连**（我们自写 Rust 客户端直调平台接口/CDN/解密）≠ **图源规则**（第三方站点解析规则包）≠ **书源规则**（小说搜索/换源规则）。图源规则负责漫画搜索兜底，保证找得到“任何”漫画；书源规则服务于小说搜索/换源，不能拿书源 `exploreUrl` 充当小说平台官方榜单。
- **接入方式原则**：官方公开接口/公开接口直连优先，其次公开页面结构化解析；以实测可达性与低延时说话，`live_tested` 实测后才标可用；禁止绕过登录/付费/DRM/验证码。具体平台选型、域名、字段映射与实测表见 [ADR-0004](docs/adr/0004-home-discovery-and-source-access.md)。

### 1.3 不怕复杂，把每个体验做扎实，创新优先
- 用户早期定下的顺序与心态（[ADR-0001](docs/adr/0001-native-dual-platform.md) 原话记录）：要求「**flash、lite、占用低、美学设计好、体验好**」；偏好「原生、硬核」，愿意为性能用 Win32 级原生技术，「明确表示**不怕周期长、复杂**，要求把搜索、漫画展示、收藏、阅读等每个体验做扎实，**创新优先**，Logo 要让人第一眼喜欢」。
- 框架权重里**工程成本只占 10%**（「因用户说‘不怕慢/复杂’而下调」，见 [framework-comparison](docs/research/framework-comparison.md)）。不要为了省工程量退回套壳、跨平台模拟 UI 或通用组件拼盘。
- 用户原话：「可以优化、可以重头设计；**不着急，多来些新设计**」（[stackview-platform-identity](docs/brand/stackview-platform-identity.md)）。

### 1.4 每个细节自己设计，不套模板
- 原话 **「自己设计呗」**（[stackview-mark-outofframe](docs/brand/stackview-mark-outofframe.md)）。Logo/图标/空态/菜单/筛选器/纸感肌理这类产品脸面，必须有我们自己的构形。
- 用户否决过「折页栈 M」：**「只是把 M 解释成‘漫’，太小儿科、没创新；虽然好记但不喜欢」**（[brand-explorations](docs/research/brand-explorations.md)）。拒绝直白象形、小学手工式隐喻、Material 默认拼盘、换色模板。审美气质：**developer-tool 的技术骨架 + 编辑设计/书卷气，成熟、克制、精确**。
- 用户喜欢旧 D 的抽象度：**「看着无定义，更自由，就算以后适配视频、音频也百搭」**——设计要有抽象延展性和专属记忆点，不被单一题材绑死。

### 1.5 质感挖机理，一致性不割裂
- 用户看掌阅白底：**「掌阅有质感，单纯取色没用」**（[round5-design-sync](docs/product/round5-design-sync.md)）。好质感来自结构与几何（后来逆向证实是四边纸影与叠页条纹），不是抄个 hex。遇到好参考先拆机理再自研表达。
- 一致性就是品质：「没啥问题，只是每章最后一页没有效果，这很割裂的」。**主流程精致、边角瞬间跳变，比没做更差。** 章内/章界、正向/反向、首章/末章、亮/暗、200% 字号、空/满数据都要按同一标准设计。

### 1.6 自主推进、北极星与参考/开源的分寸
- **自主设计并推进**：用户原话「M几M几的推进，自行设计并推进相关工作」。按 M 路线自己拆方案、写代码、跑测试、找证据往前走；技术选型、模块拆分、交互细节由 agent 自己拍板并写明理由，**不要拿已经讲明的原则反复问用户**，只有真正改变产品方向或红线时才请示。
- **双内容北极星**：**像本地应用一样快，像私人书架一样安静。** 打开一次点击回到上次的那一句（小说）或那一格/那一页（漫画）；阅读时界面退后，只剩内容。
- **交互做减法，设计做原创**：交互上的好创新是「拿走一步、一个等待或一个选择」（一次点击续读、零确认可撤销、本地先出），不是多加控制条和设置；视觉与细节上的创新要有自己的构形与巧思。
- **参考掌阅 = 学机理与成熟手感，不抄素材/代码/皮；移植开源 = 按用户点名完整引入引擎，产品层自己设计衔接。** 用户说「全部移植 PTQFlipper」就完整引入，不自作主张换简化版；但页面数据供给、跨章衔接、主题融合仍由我们设计到无缝。绝不用开源 Demo 换色冒充 StackView。
- **诚实也是理念**：做不到的不吹（不假称完成、不假称像素级一致、不假称源在线可用），给用户的每个错误/空/离线态都认真回答「发生了什么、内容还在吗、下一步做什么」。

### 1.7 原生优先：先问平台，再谈自研
> 「我讲了，原生，那你就该考虑安卓或 windows 本身啊」（2027-01-01）
- **原生不等于自己重写平台已有的基础能力。** 文本选区、词边界、光标与拖杆、滚动与惯性、无障碍语义、字体回退、软键盘与输入法，这些平台已经做了几十年：Android 有 `TextView`/`SelectionContainer` + `SelectionAdjustment`、`WordIterator`/ICU（UAX#29）、`BreakIterator`；Windows 有 DirectWrite、Text Services、RichEdit、UI Automation。**先查清平台 API，再决定要不要自研包装**；拿“看起来能跑”的自制规则去替代它们，就是重复踩坑。
- **自研只有两个正当理由**：平台确实没有（如 PTQFlipper 仿真翻页）、或平台实现不满足产品要求（性能/手感/无 WebView）。此时必须在代码注释或 ADR 里写清“为什么不用平台 API、差在哪里”。
- **反面教训（2027-01-01 阅读器长按选词）**：先自创“遇标点才断词”，无标点连写的行直接整行全选；接着误以为 `TextLayoutResult.getWordBoundary` 会读 `TextStyle.localeList`，实测它读 `TextPaint.textLocale`（系统 locale，本机 en-US），一整串汉字被当一个 token；最终按系统文本选区语义显式用 ICU 中文 locale 分词才正确。**结论：用平台 API 前先验它的真实输入（locale、单位、坐标系），不要按文档印象猜。**

## 2. 里程碑与目标架构硬约束（现行）

1. **只按现行 V2 子项与二元 Gate 推进**（路线：[docs/v2/roadmap.md](docs/v2/roadmap.md)；架构仍以 ADR-0003/0004/0005/0006 为准）。V2-0 / A / B / C+D / E 五个阶段已全部完成并入 `main`（tag `v2-0`…`v2-e`），旧 `main` 的 102 个提交作为第一父链完整保留；仓库随后归档为只读，CI 配置保留供 fork 使用。Gate 未过不进下一子项；旧「第十 N 轮」与 N1–N4 编号只作历史映射。
2. **当前原型架构明确不是最终方案**。`PrototypeApp.kt` / `ui.prototype.*` / `paint::PrototypeState` 是 M1 探索脚手架：
   - **冻结新功能与新增状态**：不得再往 `PrototypeApp.kt` 塞新功能、新 renderer、新设置项。只允许修阻断崩溃，或做迁移接线。
   - 新功能一律写进目标架构：Rust `stackview-core`（`domain` / `storage` / `local_import` / `local_comic` / `command`…）+ Android `core.bridge` / `data`（Repository + ViewModel + `StateFlow`）/ `feature.*`；Windows 按 ADR-0003 模块拆分。
   - **进度、书架、书签、阅读设置的真源必须在 Rust SQLite（`library.db`）**。`remember` 只能放纯 UI 瞬时态（菜单开关等），禁止拿它持久业务状态。
3. **存储三区物理分离**（防误删，M2.0 起强制）：
   - 用户库 DB（`library.db`）→ 进度/书签/书架真源；
   - 导入资产区（`imported/`）→ CBZ 解包页等本地书实体；
   - 可再生缓存区（`cache.db` / `cache/`）→ 随时可清。**任何「清缓存」操作绝不能删进度、删书架或删掉本地已导入漫画的页文件。**
4. **用户原文件只读**：导入 TXT / CBZ / 图片文件夹，绝不移动、修改或删除用户的原始文件。写库与解包要么事务完成，要么失败回滚清理临时文件，不留半本书污染书架。
5. **线程与取消纪律**：UI/主线程绝不执行 SQLite、网络或图片解码（Android 走 `Dispatchers.IO`，Windows 走 worker 线程 + 消息回投）；大页图字节不走 JSON/Base64 跨 JNI，跨桥只传清单与路径；异步任务可取消，过期响应不得覆盖新状态。
6. **漫画长条图与内存硬规则**：超出 GPU 安全纹理尺寸的长条图必须用 `BitmapRegionDecoder` 分块/切片绘制，禁止整图塞 GPU；阅读器解码 Bitmap 缓存预算 ≤64 MiB 级，按显示宽度采样解码。
7. **留档与退役的区别**：被换下的独立历史 renderer（`PageCurlWave.kt` / `PageCurlCylinder.kt` / `PageCurlBezier.kt`）、字体许可、旧品牌候选文件**留档不删**（不接 UI、标注历史）；而 `PrototypeApp.kt` 这类单体脚手架在资产迁入 `feature.*` 后**按计划退役出主源码路径**，两者不矛盾。

## 3. 产品不可逾越红线

1. **原生双端、无 WebView**：Windows Win32/Direct2D/DirectWrite，Android Kotlin/Compose，共享 Rust 内核。不引入 Electron / Flutter / WebView 正文；JS 规则即便未来支持（M3.3）也只能在非 WebView 沙箱内，未过安全门不开启。
2. **平台直连 / 图源 / 书源三类分离 + 内容轨硬分轨**：首页平台直连代码是我们自写的 Rust 客户端模块，不走第三方图源规则或书源规则解析引擎；图源（异次元第三方解析规则清单）只作漫画搜索兜底，不整包默认启用、不整包提交 git、永不进入小说搜索；书源规则服务于小说搜索/换源，与小说首页官方榜单无关。漫画内容轨与小说内容轨各 50%，数据与搜索绝不串流。
3. **不虚报兼容与版权边界**：导入成功 ≠ 在线可读；首页接口/静态候选必须实测并记录 live_tested（状态码、延迟、真实字段样本、测通时间）；**不绕过登录/付费/DRM/验证码**（遇验证码/滑块/登录墙/风控拦截即如实标不可用或走公开快照缓存，不破解、不伪造设备签名）；不做 WebView 登录绕过；不做云账号同步/社交/广告/商业推荐流操纵/自动换源/自动购买（用户要求的平台「排行榜、平台官方推荐栏目」属于内容发现展示，不是商业推荐流操纵，允许且必须做好）。不把第三方源清单整包提交 git（见 [docs/samples/README.md](docs/samples/README.md)）。
4. **不自动打扰用户**：不自动播放、不自动翻页、不自动跳章、无开屏广告与登录墙。（用户在章末/章首**主动翻页**时连续播放跨章翻页动画属于「翻页连续性」，不是自动跳章，必须保留。）
5. **不偷参考物**：掌阅 iReader 只作只读研究对象，不复制其商标 / logo / 图片素材 / 代码 / 数据库 / layout XML。
6. **第三方许可必须随包保留**：霞鹜文楷 Lite（OFL 1.1，[全文](docs/licenses/LXGWWenKai-Lite-OFL.txt)）不裁剪、不改名、不单独售卖，衍生字体不冒用保留名；PTQFlipper（MIT，[全文](docs/licenses/PTQFlipper-MIT.txt)）保留版权与许可声明。
7. **低占用继续实测（2026-12-25 红线修订：峰值 100MB，用户授权 agent 拍板）**：原 80MB 峰值红线经两轮深挖（缓存预算曲线 / 字体懒加载 / 解码预算）证明在本机 GPU 驱动 + D2D 栈下结构性不可达（证据与账目见 ADR-0005 §5.4），修订为：**Release 硬件渲染下空闲 WS ≤70MB、全量压力峰值 WS ≤100MB**，结论必须标注环境（含 GPU 驱动账目）；未达标不得宣称「占用低已达标」。

## 4. 用户已定案（非经用户本人改口，不得回退）

- **Logo = A「破格 OFF-GRID」**（旧 D 几何：`StackViewMark`、Android 启动图标、Windows `draw_brand_mark`）。偏转/出格/叠扇/缺口/叠圆均为历史候选。见 [logo options](docs/brand/stackview-logo-options.md)。
- **默认正文字体 = 用户系统字体（2026-12-25 用户改口，覆盖旧偏好）**：直接按字体族名引用系统字体，不提取、不内置；霞鹜文楷 Lite（OFL 1.1 嵌入不变）降为**可选字体**（阅读器字体切换第 0 项，按需加载）。不宣称文楷「更科学/更护眼」。见 [LXGWWenKai-Lite.md](docs/licenses/LXGWWenKai-Lite.md)。
- **阅读视觉语言（M1 已验证资产，迁入目标架构保留）**：纸白 `#F6F5F3` / `#3A3938` 与四边纸页质感（`showPageEdges` 默认开、全幅贴边）、App 白底 `#F7F7F7`、快捷五预设（纸白 / 羊皮纸自研纸纹 / 米灰 / 护眼绿 / 夜墨）、19 字色 + 19 背景色独立色盘、内联菜单（中心开合、顶栏 icon-only、自绘 `ReaderGlyphs` 线稿图标、200ms 进出 / 300ms 内切面板）。**旧暖纸 `#F4F0E7` 默认底不得回归。**
- **翻页方式主列表 = 掌阅同序五选**（仿真 / 左右覆盖 / 上下滑动 / 无动效 / 平移），底部五卡选择器（选中 1.0 / 未选 0.4）；额外 3 种不回到主选择器。
- **小说仿真翻页 mode 0 = 全量移植 PTQFlipper**（5 文件原包 `ptq.mpga.ptqbookpageview.widget`；仅适配 `dispatchDraw(Canvas)` 签名；保留 6 shadow path、mesh、状态机）。且**小说跨章必须走同一翻页动画**（虚拟邻章页表 `ptqPages` + `boundaryOffset`），章末/章首边缘点击切章在章界处同样交给 PTQ 动画，不得瞬间直跳（现位于 `PtqMode0Reader`，M2.1 迁移进 `feature/reader/text` 时此行为一并带走）。
- **首页在线发现原则已定案（2026-12-25）**：首页展示在线平台的推荐与榜单（多平台可切换/并行，封面+进度+更新+平台特色字段），与搜索兜底（漫画图源兜底、小说检索兜底）分工；具体主推平台选型见 [ADR-0004](docs/adr/0004-home-discovery-and-source-access.md)，不在本文件登记站点清单。
- **Windows 分发 = 安装版 + 便携版双形态（2026-12-25 用户原话：「我可以接受安装与便携版，不强求单exe，我本人经常使用安装版」）**：**取消「必须单 exe」的隐含约束**——单文件只是加分项，不再是任何 Gate 的退出条件。
  - 安装版为主形态（安装器、开始菜单/桌面快捷方式、卸载项、可选文件关联），便携版为副形态（解压即用）。
  - 两种形态共用同一份内核与同一套三区数据目录规则：便携版数据默认随程序目录，安装版默认在用户目录；禁止让两种形态的数据互相污染，也禁止把用户数据写进系统目录。
  - 不得要求管理员权限常驻；安装/卸载不得删除用户书库、进度与导入资产。
- **已明确不做（除非用户当轮点名）**：自动阅读、听书/TTS、悬浮「听」钮、完整 23 项掌阅设置长页、云同步。轻悦时光 qysg（JS+WebView 源生态）**用户已明确弃用（「qysg 不用了」）**，不再研究或兼容。

## 5. 证据、诚实与交付纪律

- **拿证据说话**：动效给中间帧录屏/截图序列（不是只有前后两态）；回归测试覆盖反向与边界（首章/末章、首页/末页、空书架、超长/超宽）；说「完成」前先跑过对应退出标准，未过的子项在 `docs/v2/roadmap.md` 明写未过项。
- **不夸大**：区分「静态逆向事实 / 运行时实测 / 推断」；不用 `pixel-identical`、`complete port`、`validated`、`已上线可用` 描述未达标的实现；PTQFlipper 是整库移植，不等于与掌阅像素一致。
- **更新正确文件**：里程碑进度/证据改 [docs/v2/roadmap.md](docs/v2/roadmap.md)；当前可见功能与未做清单改 [README.md](README.md)；新架构/路线取舍写新 ADR 或修订现行 ADR；理念与红线变更才改本文件（并在提交信息里写原因——2026-12-25 两次修订理由：① 用户给出首页在线推荐/榜单原话，覆盖旧「首页仅本地书架 / M2 前不做在线源」约束；② 用户提醒 AGENTS.md 只放原则与红线，具体平台选型与实测明细移入 ADR-0004，本文件保持精炼）。
- **CI 门禁（2026-12-25 用户硬约束）**：[`.github/workflows/ci.yml`](.github/workflows/ci.yml) 的 `fmt` / `core-linux` / `windows` / `android` / `ci-gate` 是合并门禁——**先有可验证基座，再谈选型或迁移**。本地通过不算，GitHub Actions 的 `ci-gate` 必须为绿；`clippy -D warnings` 不得静默放过；公共 API 改动必须触发 workspace 全量 `cargo check`；窗口/对话框/列表虚拟化改动必须附可重复的运行时冒烟步骤；**禁止只凭读代码判断 COM/WinRT 生命周期正确性**。Android 侧另有三条硬规则：lint 的 `Deprecation` / `NewApi` / `RestrictedApi` 一律按 error 失败；Lazy 列表必须带稳定 `key` + `contentType`；ViewModel 状态必须 `_state.update {}` 原子更新、禁止 `_state.value = _state.value.copy(...)` 读改写。详见 [docs/ci-gate.md](docs/ci-gate.md)。
- **提交规范**：提交标题用**里程碑编号**：`M2.0：……` 或 `M2.0 <子项>：……`（中文描述），**不再用「第十 N 轮：」当新提交前缀**；历史提交不改写。一个提交聚焦一个可验证子项，说明里写清 50/50 各自推进了什么（纯底座子项注明为双轨共享底座）。
- **提交前检查**：`git diff --check` 通过；`python tools/check_docs_links.py` 报 0 坏；相关构建与测试实际跑过；`git status` 干净；不提交 `build/`、`target/`、临时截图与第三方原始源清单。
- **企业级流程（2026-12-25 用户要求）**：日常改代码按 [docs/process/engineering-playbook.md](docs/process/engineering-playbook.md) 走五阶段 D0–D4（发现→决策→实现→验证→交付）与任务卡模板；发布按 [docs/process/release.md](docs/process/release.md)；事故按 [docs/process/incident-and-retro.md](docs/process/incident-and-retro.md) 分级与复盘。**同一人格不得同时当实现者与验证者并给出「通过」**，验证结论必须绑定命令与产物路径。

## 6. 文件与工程安全纪律（血泪教训，必须执行）

以下每条都来自本仓库真实发生过的事故，不是形式主义：

- **改文件优先用 `tools.edit` 或 `tools.apply_patch`**（有精确匹配检查）。
- **若用脚本写文件，必须「临时文件 → 校验 → 原子替换」**：先写 `<目标>.tmp-xxx`，读回校验长度非空且包含预期关键锚点，再 rename 覆盖。**严禁对源码直接裸写未校验字符串。**
- **Node `fs.writeFile` 必须显式传编码第三参数**（如 `fs.writeFile(p, text, "utf8")`）。曾因漏传第三参导致 170KB 源码变成 4 字节；也曾把 `fs.rename(tmp, dst)` 参数写反（顺序永远是 `rename(旧路径, 新路径)`）。写完必须检查目标文件本身，不看脚本“没报错”就以为成了。
- **替换字符串先兼容 CRLF，测试全绿先看测试数对不对**：仓库部分文件是 CRLF 换行，用 LF 拼 `old` 串会静默不命中。曾因此导致 `lib.rs` 新 `pub mod` 没注册上、`cargo test` 只跑旧 26 项还显示 exit 0。凡批量改文件：先规范化换行或用 `tools.edit`，改完 `grep` 确认锚点存在，跑测试时核对**测试总数/用例名符合预期**。
- **删临时文件只用精确完整文件名**，绝不使用可能匹配到刚生成截图/证据的通配符（曾用 `Remove-Item tapb-*.png` 误删同前缀基准图 `tapb-pre.png`）。测试前清理与生成文件名要分开命名。
- **不覆盖/回滚他人未提交改动**：动手前先 `git status` / `git diff --stat` 看工作区；合并前复看 diff。
- 文本文件用 `tools.read` 读；查找用 `tools.glob` / `tools.grep`，不用 shell 盲翻全目录。

## 7. 本机环境与操作边界（实测事实，省得重查踩坑）

- **Rust 工具链不在默认 PATH**：使用时设置环境：
  - `CARGO_HOME=E:\tools\cargo`，`RUSTUP_HOME=E:\tools\rust`，`PATH` 前置 `E:\tools\cargo\bin;E:\tools\cargo-direct\bin`（`cargo-ndk.exe` 在后一个目录）。
  - 已装 Rust `1.100.1`（见 `rust-toolchain.toml`），target：`x86_64-pc-windows-msvc`、`aarch64-linux-android`、`x86_64-linux-android`。cargo 源已配 `rsproxy-sparse` 镜像（可达、快）。
  - 交叉编译 Android `.so`：NDK 在 `E:\tools\android-sdk\ndk\30.0.16248370`，设 `ANDROID_NDK_HOME` 后运行 `cargo ndk -t arm64-v8a -t x86_64 -P 24 -o apps/android/app/src/main/jniLibs build --release -p stackview-jni`（输出两个 ABI 的 `libstackview_core.so`）。
  - 宿主编译含 bundled SQLite 的 C 代码时若找不到 `cl.exe`，用 `cmd /c` 先调用 `E:\tools\VS2022BuildTools\VC\Auxiliary\Build\vcvars64.bat` 再执行 `cargo test`。本机 minimal 工具链已补装 **clippy 与 rustfmt**（2026-12-25 为 CI 门禁补装）；交付前必须实跑 `cargo fmt --all -- --check`、`cargo clippy --workspace --all-targets --offline -- -D warnings`、`cargo test`（如需交叉编译 `.so`，`cargo ndk` 的 target 是 `stackview-jni`，产物在 `apps/android/app/src/main/jniLibs`）。
- **Android 构建环境变量**：`JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot`、`ANDROID_HOME=E:\tools\android-sdk`、`GRADLE_USER_HOME=E:\tools\gradle`；Gradle 拉包代理按当前节点设 `127.0.0.1:10808`（在 `apps/android` 下跑 `gradlew.bat --no-daemon :app:assembleDebug`）。
- **所有外网访问一律走用户指定代理（2026-12-25 用户再次强调：「网络问题可用代理，不要再忘记了」）**：当前节点 `http://127.0.0.1:10808`（用户会随时更换，用前先探测端口）。
  - **范围不只是下载**：`web_fetch` / `web_search`、子代理联网检索、`curl`、`git clone`、`cargo` / `gradle` / `npm` / `pip` / NuGet 拉包、API 调用，全部先设代理（`HTTP_PROXY` / `HTTPS_PROXY` / `ALL_PROXY`）或 `curl -x`。**禁止默认直连，然后把超时当成「网站挂了 / 搜不到证据」**——这是已经犯过的错。
  - 抓取失败按序排查：① 代理端口是否在听（`Test-NetConnection 127.0.0.1 -Port 10808`）；② `curl -x <proxy>` 是否 200；③ 再确认 HTTP(S)_PROXY 环境变量被子进程继承；④ 最后才考虑镜像/缓存替代。
  - **子代理提示词必须显式写明代理地址与「抓取失败先走代理」**；子代理报告若出现「web_fetch 全部超时 / 未打开正文」，一律视为无效证据缺口，由主代理用代理补取后才能写进 ADR。
  - `git clone` 经代理曾不稳，优先 `curl -x` 下载 zip/tarball。
- **设备红线与验证环境分级（2026-12-25 用户指令，强制）**：
  - **用户真机绝不碰**（序列号 `Z81QAEZ6222KH`，装有其私人 iReader 数据），任何脚本都必须硬拒该序列号。
  - **主验证环境 = Android Studio Emulator（AVD）**：主开发、调试、IDE 预览、Layout Inspector、Profiler、Macrobenchmark 与标准设备验证一律以 AVD 为准；本机 AVD 名 `stackview_api36`（API 36 / pixel_6 / WHPX 加速），启动**不要**加 `-no-window`。
  - **第三方模拟器（MuMu / Nox / LDPlayer / BlueStacks / MEmu）只作辅助**：AI agent 自动化、补充设备矩阵、特定 x86_64 场景。**不得作为唯一验证环境，不得承担「应用在真实设备上能否运行」的最终判断，不得因速度优势升格为主环境。** 注意 `emulator-5554` 也可能是 MuMu 的别名端口，是否官方只看 `adb emu avd name` 有无返回值。
  - **用第三方模拟器前必须先记录并排除**：① ADB 版本冲突（旧 adb 抢占 5037、踢掉 SDK server，故固定用 SDK platform-tools 的 adb，模拟器更新后重新核对）；② ARM 翻译层脆弱（x86 宿主跑 arm64 载荷可能 `UnsatisfiedLinkError` 且指向 AARCH64，**不得归因到业务代码**）；③ GMS 缺失（不得在第三方上终验 Firebase / Maps / 推送）；④ 消费级运行时不得替代官方模拟器判断设备行为。
  - **任何 UI / 性能 / 兼容性结论必须标注验证环境**（`Android Studio Emulator (AVD X)` / `third-party emulator (serial) - auxiliary only` / 未验证），三者互不等价；**模拟器通过不等于真机通过**，相机 / NFC / 蓝牙 / 真实 GPS / 厂商 ROM 差异只能标「未验证」，不许冒充已验证。
  - 落地：策略全文见 [docs/process/android-emulator-policy.md](docs/process/android-emulator-policy.md)；分类与风险探测在 `tools/android_env.py`，冒烟门禁 `tools/verify_android_smoke.py` 默认只认 AVD，第三方须显式 `--allow-thirdparty`。
- 临时脚本/截图/下载包统一放 `E:\tools\scratch`，不进仓库目录。
- **桌面开发先查显示缩放与 DPI（用户会改缩放：曾为 100%，2026-12-25 起为 150% / DPI 144，不得默认 100%）**：做任何 Win32 窗口尺寸、控件布局、字体、鼠标坐标或截图前，**先探测当前系统/窗口 DPI**（GetDpiForWindow / GetDpiForSystem），严禁硬编码 scale = 1.0。
  - **App 与外部测试脚本双方都要声明 DPI awareness**：App 端用 SetProcessDpiAwarenessContext(PER_MONITOR_AWARE_V2)；外部 Python / PowerShell / C# 截图或取坐标脚本第一行同样必须设 DPI awareness（否则在 150% 下外部 GetClientRect 返回被系统虚拟化缩小后的假尺寸，截出左上角残缺图被误判成 App 排版 bug）。
  - **DIP 与物理像素严格分层**：布局与字号用 DIP（D2D 目标 DPI 设为窗口 DPI）；CreateWindowExW / SetWindowPos / 原生 EDIT/BUTTON 尺寸与 WM_LBUTTONDOWN 的 lparam 用物理像素；跨层处显式乘/除 dpi/96。窗口外框与客户区换算用 AdjustWindowRectExForDpi。
  - **GDI 字体随 DPI 重建**：CreateFontW 的 HFONT 绑定创建时的 DPI，窗口 DPI 设置或 WM_DPICHANGED 后必须重建并下发给所有原生子控件，禁止把 96 DPI 字体用在 150% 控件上。
- **异常排查先看执行路径证据再看像素**：截图/UI 出现「空白 / 没变 / 不对」时，**第一步先读 trace/日志确认程序当前在哪个 Screen、打开了哪个 book_id、返回了什么**（曾把「继续读」打开的最后导入条漫误判成小说空白），不要在错误的测试场景上对着像素猜 bug。

## 8. 开工四问与收工自检

**动手前问四句**：① 这属于现行路线的哪个 M 子项、是否过了它的前置 Gate？② 漫画 50% 和小说 50% 在这件事里各是什么位置？③ 这个细节是通用模板还是有自己的构形，边角会不会割裂？④ 我是不是又在往原型脚手架里堆东西？

**收工前逐项勾**：
- [ ] 符合 §1（不赶进程要达到完美、50/50、自己设计细节、不割裂）；没有复活已作废方案。
- [ ] 没有把新功能堆进 `PrototypeApp.kt` 脚手架，业务真源在 Rust DB 而非 `remember`。
- [ ] 构建与测试真跑过；UI 有含中帧/反向/边界证据；未做与未过的在 `docs/v2/roadmap.md` / `README.md` 写明。
- [ ] `git diff --check` 通过、全仓 md 链接 0 坏、旧历史留档文件未删、`git status` 干净。
- [ ] 提交信息以 `M<x>` 里程碑编号开头；若改过本文件，已写明自我进化理由。
