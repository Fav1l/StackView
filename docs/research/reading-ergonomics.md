# StackView 阅读工效学证据与默认排版参数建议

> 任务：task-15 · 2026-12-24 · 只读调研，不改产品规范或实现
> 范围：中文长文阅读正文、章标题、5 个阅读主题；对照 StackView Android 原型当前默认值。
> 基线：`PrototypeApp.kt` 的 `BookStyle()`（2026-12-24 当前版本）：LXGW WenKai Lite Regular / 400，18sp，行高 1.8×，段距 0.6em，缩进 2em（默认开），左右边距 24dp（分页），5 主题，章标题 27sp/36sp（固定）。

## 0. 一页结论

**这些默认值总体落在当前证据和排版规范给出的可接受区间内，但没有任何研究能证明存在唯一的“科学最优默认值”。** 目前能负责地说的是：默认值不违反证据指向的区间、关键项有可调范围、可读性由实测验收。当前 18sp / 1.8× / 2em 缩进 / 24dp / 400 字重均可保留；真正需要修的是下面几处。

| # | 建议 | 性质 | 依据 |
|---|---|---|---|
| 1 | **Android 18sp、Windows 18px 保持；不随屏宽自动改字号** | 保持 | 18sp@35–40cm≈0.47–0.41°；18px@60cm≈0.45°，两者视角几乎相等；均高于中文临界字号约 0.40°。二端用同一数值是合理的（§3、§9） |
| 2 | **行高 1.8× 保持**（1.6 / 1.8 / 2.0 覆盖） | 保持 | W3C CLREQ：中文行距常为字号 50%–100%，即行高 1.5–2.0×；超过 2.0× 并不增进阅读（§4） |
| 3 | **首行缩进 2em 保持；默认段距 0.6em → 0.4em** | 建议改（低风险） | CLREQ：中文书籍以 2em 首行缩进为标准，通常不再加段距；“有缩进”与“加段距”是两套替代做法。0.6em 没有任何实验依据，0.4em 减少空白、降低翻页负担（§5） |
| 4 | **手机左右边距 24dp 保持；<360dp 用 16dp** | 小改 | 24dp 在 360–414dp 屏上得 17–20 全角字，落在 CLREQ 的 17–40 字内；24dp 是当前实现值，应把规范中的 20dp 统一为 24dp（§2.3、§3.3、§9.2） |
| 5 | **宽屏/平板补 32em 默认版心、36em 硬上限** | 建议改 | 当前 Android 原型只用“宽度−边距”，没有 36em 上限：840dp 平板会排到约 44 字，超过 CLREQ 40 字上限。W3C 17–40 字、Microsoft 50–60 拉丁字母/行（≈25–30 全角字）；Dyson 认为每行字符数是关键变量。综合取 32em 为宽屏默认（30em 更保守），36em 为硬上限（§3.3） |
| 6 | **修 3 处实现/文档 bug**：段距 `dp` 改为 `sp`（200% 字体时应加倍）；章标题 27/36sp 改为字号相对值（1.5em，否则字号 26 时标题只比正文大 1sp）；统一边距/缩进/标题的文档值 | 必须改 | 当前与 `novel-typography.md` 的 2em 缩进、随 fontScale 缩放、1.35em 标题不一致（§2、§6） |
| 7 | **删掉“满足 WCAG 1.4.12 可调性”的说法，或补齐选项** | 文档修正 | 1.4.12 是 Web 用户样式覆盖测试（1.5× 行高、2× 段距、0.12em 字距、0.16em 词距）；现状最大段距 1.0em，且没有字距/词距选项。且该 SC 针对 markup 内容，不是原生 App 的默认值规定（§7） |
| 8 | **WenKai 继续默认（用户偏好），但不宣称更科学；400/600 保持** | 保持/措辞 | 无 WenKai 的对照阅读研究；衬线/无衬线在连续阅读速度上无差异。可用宋/黑作为选项（§6） |
| 9 | **默认纸白、深色仅作选项、不跟随系统；不宣称护眼绿防近视** | 保持/措辞 | 正极性（深字浅底）优势在小字号更大；屏幕蓝光与视网膜损伤无有意义关联；蓝光过滤镜片对眼疲劳“可能无差异”（§8） |
| 10 | 章标题 27/36sp 保留其视觉比例，但改为随字号变化；不要把 1.5em 固定写死成 27sp | 建议改 | 规范写 1.35em（=24.3sp），实现是 27sp；两者均可，选定一个并改为 em 相对值（§6） |

**可以对外说的科学表述**：“默认值按现有阅读工效学与中文排版规范选取，落在经验证/规范推荐的区间内，并可在 14–26sp、1.6–2.0× 范围内调节。” **不要说的**：“18sp 是最科学字号”“文楷更护眼/更科学”“深色护眼”“护眼绿防近视”。

## 1. 证据分级与边界

本报告同时区分“实证强度”和“规范约束力”，不把二者混成一句“研究表明”。

| 等级 | 含义 | 本报告中的例子 |
|---|---|---|
| **A｜强** | 系统综述/meta 分析、大样本对照；或直接约束我们的强制规范 | Cochrane 蓝光镜片 17 RCT 综述；WCAG（Web 规范，合规效力有范围） |
| **B｜中** | 单篇对照实验；有统计结果，但样本/字体/设备/任务有限，需外推 | Rello 2016（104 人，Arial，桌面）；Wang 2019（30 人，中文，RSVP）；Piepenbrock 2014；Arditi & Cho 2005 |
| **C｜弱** | 机制研究、工程测量、平台指南、观察数据；可作基线，不等于阅读效果证明 | Legge & Bigelow 综述（视光学机制）；OLED 功耗测量；Apple/Microsoft/GOV.UK 指南；StatCounter 2026-11 |
| **D｜规范/惯例** | 排版传统与行业规范建议，未做对照实验；是“应该遵循/偏离要有理由”，不是“效果已被证明” | W3C CLREQ 中文排版需求（Group Note Draft）；2em 首行缩进；17–40 字/行 |

**四个边界，后文反复用到：**
- 多数实验用**短文章 + 阅读理解题 + 大学生**；对“连续读 30 分钟小说”的生态效度有限。
- 字号/行高的实验多针对**拉丁文字**（尤其 Arial）。汉字字面框为方形、无词间空格，不能直接套用拉丁的 x-height/行距阈值；所以 W3C CLREQ 与中文临界字号研究权重更高。
- 没有检索到针对**霞鹜文楷**的同行评审阅读实验；对文楷、宋、黑只能引用“衬线/无衬线无稳定差异”的间接证据。
- 没有一项研究检验“2026 年 440dpi OLED 手机上 18sp / 1.8× 的具体组合”。因此结论是**证据一致 + 可调 + 用户测试**，不是“已被实验证明最优”。
- 证据检索方式：`web_search` 本次返回 402 余额错误，改用 DOI、Europe PMC、OpenAlex、Crossref、W3C、平台文档与 StatCounter 直取；未做新的人体实验。

## 2. 当前实现与文档核对

### 2.1 实现里的实际默认（本次读码）

| 参数 | 当前实现 | 位置 |
|---|---|---|
| 字体族 | `fontFamily=0` → LXGW WenKai Lite Regular；可选宋/黑 | `PrototypeApp.kt` L96–L136 |
| 字号 | `fontSize = 18`（14–26） | L98、L1064 等 |
| 行高 | `lineHeight = 1.8f`，代码算 `(fontSize × 1.8).sp` = **32.4sp**（不是整 32sp） | L99、L577–L585 |
| 段距 | `paragraphSpacing = 0.6f`，`(fontSize × 0.6).dp` = 10.8dp | L100、L596–L597 |
| 首行缩进 | `indent = true`，`TextIndent(firstLine = 2em)` = 36sp | L101、L584 |
| 左右边距 | 24dp；上下 26/54dp；可调 16–40dp | L111–L113、L1670–L1674 |
| 字重 | 正文未设 weight → Compose 默认 400；章标题 SemiBold 600 | L577–L594 |
| 章标题 | 固定 27sp / 36sp（不随正文字号变化） | L588–L594 |
| 5 主题 | 纸白/暖黄/护眼绿/深灰/纯黑；默认 tone=0 纸白 | L102、L122–L128 |

> 注：调研期间 `PrototypeApp.kt` 仍在被并行修改（本轮已看到 `margin*`、`brightness` 字段并入 `BookStyle`）。以上是 2026-12-24 本次读取时的值；最终数字以合并后代码 + 验收测试为准。

### 2.2 规范 vs 实现 vs 本次建议（不一致清单）

| 项 | `novel-typography.md` / 任务描述 | 当前实现 | 本报告建议 |
|---|---|---|---|
| 左右边距 | §2.4 标准 20dp | **24dp**（且已做 16–40dp 滑杆） | **以 24dp 为准**、改文档；两者只差约 0.6 字/行，无需为 0.6 字返工 |
| 默认缩进 | §2.2 写默认 0；§6.3 写默认 2 字符 | **true = 2em** | 以 **2em** 为默认并改 §2.2；用户已按掌阅参考明确要求 |
| 章标题 | §3 `1.35em`（18sp 时 24.3sp），行高 1.4（≈34sp） | **固定 27sp/36sp**（18sp 的 1.5/2.0 倍） | 保留 27/36 的视觉比例，但改为 `1.5em` 相对字号（26sp 正文时标题应到 39sp） |
| 段距 | “用 em，随字号缩放；fontScale 叠加时同步缩放” | `.dp`，**不随 `fontScale` 缩放**；200% 时仍 10.8dp | 改 `.sp`：200% 时 0.4em 应为 14.4sp |
| 行高取整 | §2.2 / 表写 18→32（“四舍五入到整数”） | 32.4sp，未取整 | 不取整更好（避免基线漂移）；把规范表改成“32.4，显示约 32” |
| 版心上限 | 36em max / 40em hard-max，三档 30/36/40em | **未实现**：`pageWidthPx = width − 2×margin` | 补上限：宽屏默认 32em，hard 36em；见 §3.3 |
| 上下边距 | 分页 32 / 40dp | 26 / 54dp | 不在本次审查重点，但需设计系统负责人确认（与水平边距同样的 doc/code 漂移） |
| WCAG 1.4.12 | §9.1 “满足 WCAG 1.4.12 的可调性” | 段距最大 1.0em；无字距/词距选项 | 不能这样宣称；改措辞或补选项（见 §7） |

### 2.3 1080×2340 / 440dpi 真机的实际字数复算

440dpi ÷ 160 = 2.75；屏幕 = **392.7 × 850.9 dp**。左右 24dp 后正文宽 = 392.7 − 48 = **344.7dp**。按 1 个全角字 = 18sp（1em）：

- 满行：`344.7 / 18 = 19.15` → **约 19 个全角字**；
- 首行因 2em 缩进：`(344.7 − 36) / 18 = 17.15` → **约 17 个字**；
- 因此任务描述里的“17–18 字/行”≈ 首行/扣除标点的保守值；按正文全宽应是 **19 字**。这不是错，只是统计口径不同。
- 若按规范里写的 20dp 边距：满行约 19.6 字、首行约 17.6 字。

**不同宽度的自然字数（18sp，左右 24dp，未计入标点挤压与西文比例字，±1–2 字）：**

| 逻辑宽度 | 内容宽（dp） | 满行全角字 | 2em 缩进后首行 | 结论 |
|---|---|---|---|---|
| 320dp（小屏） | 272 | 15.1 | 13.1 | 低于 CLREQ 17 字下沿 → 建议 16dp 边距（16.0/14.0） |
| 360dp | 312 | 17.3 | 15.3 | 下限可接受；CLREQ 17–40 的边缘 |
| 392.7dp（题设机） | 344.7 | 19.1 | 17.1 | 合适 |
| 414dp | 366 | 20.3 | 18.3 | 合适 |
| 600dp + 32dp 边距 | 536 | 29.8 | 27.8 | 低于 32em 上限，自然 30 字 |
| 840dp + 32dp 边距 | 776 | 43.1 | 41.1 | **超 CLREQ 40 字上限** → 必须用版心上限 |
| 1280/1536/1920px Windows（32em 默认） | 576 | 32.0 | 30.0 | 建议的新默认；硬上限 36em=648px |

## 3. 字号

### 3.1 证据

- **Rello, Pielot & Marcos (CHI 2016)** [B]：104 名被试，桌面 Wikipedia，眼动 + 阅读理解；Arial；字号 10–26 pt；行距因子 0.8–1.8。结果：随字号增大，平均注视时长显著改善（可读性提高）；**18 与 26 pt 的阅读理解正确数显著更多**；作者结论是文字密集网站应使用 **18 或更大**字号，并采用默认行距。注意：这是桌面/拉丁文/Wikipedia 的任务，不是手机中文长篇小说；不能把 “18pt” 等同于我们的 18sp。
- **Legge & Bigelow (2011) 视觉科学综述** [C]：在约 40cm 阅读距离、以 x-height 0.2°–2°（约 1.4–14mm）为“流畅阅读字号区间”；低于临界字号阅读速度会下降。该区间按拉丁 x-height 定义，汉字是方形字面，不能直接换算，但说明 14sp 附近在 40cm 已偏小、18sp 是较稳妥的默认。
- **Wang, Lin & Guo (2019)** [B-]：30 名正常视力中国大学生，RSVP；**中文临界字号 24.2 ± 2.8 arcmin**，大于英文 20.7 ± 1.0 arcmin；临界视力储备约 3.4 倍。24.2 arcmin ≈ **0.403°**；18sp 在 40cm ≈ 24.6 arcmin、35cm ≈ 28.1 arcmin、30cm ≈ 32.7 arcmin；**14sp 在 40cm 只有约 19.1 arcmin，低于中文临界值**。
- **平台基线** [C]：Apple HIG 规定 iOS/iPadOS 默认字号 17pt、最小 11pt；GOV.UK 新版 type scale 正文 `govuk-body` **19px/25px**（大屏、小屏相同），小号 16/20；Windows 11 type ramp 有 Text 14/20、Text 18/24、Display 20/28 等，并规定最小 14px Semibold / 12px Regular。18sp 不是“过大”，正好在阅读型默认的合理带上。

### 3.2 视觉角度复算（说明为什么 Android 18sp ≈ Windows 18px）

视觉角度 = 2·atan(物理尺寸 / 2·观看距离)；sp 用 1/160 英寸，CSS px 用 1/96 英寸，故相同数字下 Windows px 物理上更大，但桌面观看距离也更远。

| 场景 | 字号物理尺寸 | 距离 | 视角 | 对比 |
|---|---|---|---|---|
| Android 18sp @30cm | 2.86mm | 30cm | **0.55°** | ≈ 纸书五号 10.5pt @40cm（0.53°） |
| Android 18sp @35cm | 2.86mm | 35cm | **0.47°** | 推荐手机握持距离 |
| Android 18sp @40cm | 2.86mm | 40cm | **0.41°** | 刚过中文临界 0.403° |
| Windows 18px @60cm | 4.76mm | 60cm | **0.45°** | 与 Android 18sp@35cm 几乎相等 |
| Windows 18px @50cm | 4.76mm | 50cm | **0.55°** | 近距桌面显示器 |
| Rello 18pt @60cm | 6.35mm | 60cm | 0.61° | 其 18pt 比我们的 18px 大；不能数字对等 |
| Android 14sp @40cm | 2.22mm | 40cm | 0.32° ≈ 19.1′ | **低于**中文临界 24.2′ |

**结论：Android 18sp 与 Windows 18px 是同一视觉角度量级；Windows 不必因屏幕更宽而默认更大字号。** 若把 Rello 的 18pt 当作下限，桌面对应约 24 CSS px；但他们的任务是短时 Wikipedia 阅读，而我们的 Windows 是长时间书籍阅读，**18px 在 60cm 仍有 0.45°、27.3′，高于中文临界**——保留 18 是合理的折中；可把 20–22 留给用户。

### 3.3 行长与版心：为什么建议 32em 默认、36em 上限

- **W3C CLREQ §7.1.1.5** [D]：中国书籍正文“多数每行 17–40 个全角字”；报纸期刊偏短、书籍偏长；行长应为字号整数倍，便于网格对齐与标点挤压。
- **Dyson (2004) 的综述** [B]：梳理屏幕上的行长、栏数、窗口大小与行距，指出“每行字符数（characters per line）是考察行长时的关键变量”，并强调现有研究任务/方法差异大、需要更多研究。它没有给出一个跨任务通用的“最优字数”，因此不能用单一数字压所有屏幕。
- **Microsoft Windows HIG** [C]：文本保持 50–60 letters/line，最少 20、最多 60。按“1 个全角汉字 ≈ 2 个拉丁字母宽”折算约 25–30 个汉字；这是 Windows UI 的官方指导，不是中文小说实验。
- **对我们的约束**：W3C 17–40 字与 Microsoft 25–30 字在 **25–30 个全角字**重叠；手机自然宽度给出 17–24 字（360–414dp），已经在这一带。宽屏若沿用 36em 会到约 72 个拉丁字符宽、40em 到约 80 个，偏长；**建议宽屏默认 30–32em（本报告取 32em），硬上限 36em**。当前 Android 原型 `pageWidthPx = 最大宽 − 2×边距` 没有版心限制：840dp 平板 + 24dp 边距会到约 44 字，超过 W3C 40 字上限，**必须补版心 clamp**（见 §2.3、§9.2）。
- **验收**：1080×2340/440dpi 19.1 字；360dp 17.3 字；414dp 20.3 字；600dp（32dp 边距）29.8 字；840dp 与所有 Windows 宽屏 ≤36em（默认 32em），列居中；任何宽度都不出现单行 >40 全角字。

## 4. 行高

- **W3C CLREQ §7.1.1.4 / §6.4** [D]：中文版心的行距（line gap = 行高 − 字身）**常见为字号的 50%–100%**；短行或小字号可更小；行距一般不超过字号，“增加行距超过字号并不会提升阅读体验”。换算：**行高 1.5–2.0×**。
- **Rello 2016** [B]：Arial 桌面，行距 0.8–1.8；只有边际效果，两端（0.8、1.8）会损害可读性，建议用默认行距。其“1.8 上限受损”是拉丁、桌面、Wikipedia 的情形；与 CLREQ 中文 1.5–2.0 并不直接冲突。对中文长文，CLREQ 的规范证据应优先；并且 1.8 只是 80% 行距，正好在推荐区间中段。
- 当前 1.8×（18sp→32.4sp）→ 行距 80%，区间 1.6×（60%）–2.0×（100%）完整覆盖 CLREQ。**保留 1.8，不改。** 不要写死 px 行高；行高必须随 `fontScale` 缩放（当前代码用 sp，正确）。
- 操作建议：`lineHeight` 存无单位倍数；用 18×1.8=32.4sp，不要四舍五入成 32sp，避免不同字号下基线比例漂移；验收时允许 ±0.1sp 的舍入。

## 5. 段距与首行缩进

**W3C CLREQ §6.2.1.1（first-line indents）** [D]：
- “中文出版品上，段首缩排以**两个汉字**的空间为标准”；杂志多栏、每栏字少时可能 1em；“几乎所有的书籍与杂志”都对所有段落首行缩进。
- “中文书籍原则上**段落之间不额外加空**”，段与段之间的空白与行内一致；若插空行，通常表示节/章结束。“无缩进而加段距”是另一套替代方式；**两者选一，不要同时用空行**。

**含义：** 我们目前的“2em 缩进 + 0.6em 段距”是两套分隔信号的叠加。中文传统是 2em 缩进且不加段距；网络小说段落短、屏幕阅读需要快速定位，适度段距有产品合理性，但 **0.6em 没有实验证据支持**。

**建议：**
1. 保留 2em 缩进（用户明确要的掌阅式中文书籍观感；也符合 CLREQ 标准）。
2. **把默认段距从 0.6em 降到 0.4em**；0.6em 可作为“适中”/“宽松”档，1.0em 保留为宽松。理由：在保留缩进的前提下，段距主要影响翻页量与“段落碎裂感”；0.4em（18sp 时 7.2dp）足以分隔短段，又比 0.6em 更接近中文书籍。
3. 在 1.0em 档必须保证不出现“空行 + 缩进 + 大段距”三重分隔；源文本的连续空行仍归一为 `scene.break`，不额外增加空行。
4. 如果只允许改一处：段距 0.6→0.4em。若产品不接受改默认值，则至少把当前 0.6em 标为“产品折中（低证据）”，不要写成“研究表明最佳”。

**证据强度：低 (D)，无对照实验。** 没有检索到比较“中文手机阅读 0 / 0.4 / 0.6em 段距”的可信实验；这是规范 + 设计判断。

## 6. 字体家族、字重与标题

### 6.1 衬线 vs 无衬线

- **Arditi & Cho (2005)** [B]：字号阈值 + RSVP + 连续阅读。5% serif 只在字号阈值上略更易读，但很大部分可由衬线带来的平均字间距增加解释；**RSVP 与连续阅读速度没有衬线效应**；作者结论：只在“小字或远距”时可能有极小的可读性收益，但“在仅有无衬线差异的字体之间，没有可读性差异”。
- **Richardson (2022)** 的开放获取 Springer 专著系统梳理了纸面与屏幕的 serif/sans 文献；本次只取到摘要（摘要说明其覆盖面，未取到全文结论），故**不据此下任何方向性结论**；如需进一步论证可读全文。
- 中文字体方面：没有检索到“霞鹜文楷 vs 宋体 vs 黑体”的同行评审阅读速度/理解实验。W3C CLREQ 对标题的观察性描述是“常用黑体或宋体加粗，楷体也有使用”，这是排版惯例，**不是可读性排名**。

**结论：** 文楷是用户偏好与品牌气质，可继续做默认；**不能声称它更科学/更护眼**。如果未来要做 A/B，优先比较“文楷 vs 宋 vs 黑”的连续阅读速度、理解、疲劳与偏好，再谈替换默认。要确保：①文楷缺字时有系统 fallback（豆腐块为 0）；②文楷的细笔画在小字或低亮度下不占优（Apple HIG 也提醒细字重需更大字号）；③不把楷体用于 HUD/面板。

### 6.2 字重

- Microsoft Windows HIG [C]：**大部分文字用 Regular，标题用 Semibold**；type ramp 的最小值是 14px Semibold / 12px Regular；Windows 11 用 Semibold 取代 Bold，斜体因可读性被排除。Apple HIG 也提示薄字重会降低可读性。
- 没有中文大字重的对照阅读实验。**建议保持正文 400、标题 600，不引入 300 等细字重；深色主题下尤其不要细。** 若文楷 Lite 只有 Regular，600 的合成粗体只用于标题且应标注；不要做正文强调的合成粗体，正文强调用 600/引号/下划线以外的方法需谨慎（当前规范用 600 或引号，可保留）。

### 6.3 章标题 27sp / 36sp

- 27/36 与 18sp 正文 = 1.5× / 2.0×，行高比 1.33；视觉上合适，也解释了为什么规范写 1.35em、实现是 27（1.5em）时没人觉得错。
- 但实现里的 `27.sp` / `36.sp` **是固定值**：用户调正文 26sp 时章标题仍是 27sp，层级几乎消失；这不符合“em 随字号”的规范。**建议：章标题 `1.5em`、行高 `2.0em`（18sp→27/36），随字号与 fontScale 同步；保留 600。** 同时把规范 §3 的 1.35em 改成 1.5em（或反过来改实现到 24.3sp，二选一，别继续不一致）。

## 7. WCAG 的正确引用（重要，避免错误合规宣称）

- **WCAG 2.2 AA 成功准则 1.4.3** [规范]：普通文字 4.5:1，大字（18pt 非粗体或 14pt 粗体）3:1。**AAA 1.4.6**：普通文字 7:1，大字 4.5:1。WCAG 2.2 没有规定“最小字号”；只规定可放大（1.4.4 到 200%）等。
- **1.4.12 Text Spacing（AA）** 原文 [规范]：在支持这些文字样式属性的 markup 内容中，用户设置以下样式而不丢失内容/功能：**行高至少 1.5×字号；段后距至少 2×字号；字距至少 0.12×字号；词距至少 0.16×字号**。这是“用户覆盖测试”，**不是给设计师的默认值推荐**，也只适用于 Web/markup 内容。
- 因此：
  - 当前 `max 段距=1.0em`、字号/行距可调，**不能写成“满足 WCAG 1.4.12 的可调性”**；若针对 Web 版必须宣称，需补段距 ≥2em、字距 0.12em、词距 0.16em 的用户覆盖能力，并做 1.4.12 测试；或删去该说法，改为“提供字号、行距、段距、缩进、版心调节”。
  - 5 主题对比度实算：正文 fg/bg 最低 11.34:1（暖黄）、最高 14.59:1（纯黑），全部超过 AAA 7:1；次级文字/tertiary/accentText 最低 4.81:1，过 AA 4.5:1。WCAG 2.2 AA/AAA 均可宣称（需保留复算脚本和固定色值）。
  - 200% fontScale（Android）满足 1.4.4 的精神，但它是原生 App，不适用 WCAG 的合规判定；对外说“支持系统 200% 字体”即可。引用 Android 14+ 官方非线性字体缩放：`https://developer.android.com/about/versions/14/changes/font-scaling`（本机网络不可直连，仅作背景链接，未逐字核验）。

### 7.1 对比度复算（本次重算）

| 主题 | `fg` on `bg` | 复算 | 结论 |
|---|---|---|---|
| 纸白 | `#1F211D` on `#F4F0E7` | **14.27:1** | AAA |
| 暖黄 | `#33291A` on `#F3E4C3` | **11.34:1** | AAA |
| 护眼绿 | `#1E2A1C` on `#D9E6CF` | **11.52:1** | AAA |
| 深灰 | `#E6E2D8` on `#1E211E` | **12.57:1** | AAA |
| 纯黑 | `#DAD7CE` on `#000000` | **14.59:1** | AAA |

（用 WCAG 2.x 相对亮度公式复算，与 `novel-typography.md` §5.2 的数值一致；其余角色对比度沿用该表，未重新逐项复核。）

## 8. 深色、OLED 与“护眼”说法

- **正极性优势**：Piepenbrock, Mayr & Buchner (2014) [B]：校对任务、8/10/12/14pt（0.22°–0.34°）；**深字浅底（正极性）优于浅字深底，且优势随字号变小而线性增大**；结论：小字号尤其应避免负极性。Piepenbrock 等 (2013) [B] 的标题也报告“对年轻和年长成人均有利”。这直接支持：**默认纸白、浅色底，深色只作为选项**；深色下不要把字号设得过小（当前最小 14sp，可保留，但深色不推荐默认 14sp）。
- **屏幕蓝光与眼疲劳**：AAO《Digital Devices and Your Eyes》（2026-10-23）[C]：**没有证据表明屏幕蓝光会损害视网膜/导致黄斑变性**；“Digital eye discomfort is not caused by blue light”；不适与使用方式/过度用眼有关；建议夜间可开 night/dark mode 以降低亮度、睡前 1–2 小时少用屏。
- **蓝光镜片**：Cochrane 系统综述（Singh et al., 2023；17 RCT）[A]：蓝光过滤镜片**可能不会减轻**使用电脑相关眼疲劳（低确定性）；对最佳矫正视力“probably little or no effect”（中等确定性）；睡眠质量证据很不确定。→ 不要把“抗蓝光”当卖点，也不必给阅读器加蓝光滤镜。
- **OLED 省电**：Dash & Hu (MobiSys 2021) [C] 的标题与摘要：提出逐帧 OLED 功耗模型，并对若干流行 Android App 做了“首个 dark mode 节电测量”；结论方向是纯黑/暗色可省电，但幅度高度依赖屏幕亮度、内容 APL、器件。**省电不等于护眼**；本次未取得全文，故不引用具体百分比。纯黑 `#000000` 主题保留合理，但默认不要改成纯黑。
- **“护眼绿”主题**：没有高质量证据表明绿色底能减轻眼疲劳或预防近视（AAO 已指出屏幕蓝光/眼疲劳并无此因果）；它顶多是一种用户偏好/低亮度选择。建议：**文案不宣称防近视/护眼功效**；如有必要改名为“草绿/浅绿”，或在主题说明里加“仅视觉偏好，不具医疗功效”。
- 深色主题具体：`纯黑` 的 `#DAD7CE` 不是纯白，14.59:1；比纯白更不刺眼，方向正确。没有证据要求深色必须 #121212 或必须纯黑；保持 5 主题即可，**不做自动跟随系统**（避免夜间误切），默认 `paper`。

## 9. 2026 屏幕与宽度差异

### 9.1 2026-11 真实分布（StatCounter，[C] 观察数据）

**移动（按浏览器 CSS 分辨率）前六**：414×896 **12.29%**、360×800 **9.19%**、384×832 **6.61%**、390×844 **5.00%**、393×873 **3.91%**、360×780 **3.03%**（合计约 40.0%）。→ 主流逻辑宽度仍为 **360–414dp**；360dp 是必须通过的最窄主战场，不能只按题设 392.7dp 调参。

**桌面前六**：1920×1080 **32.21%**、1536×864 **8.89%**、1366×768 **7.16%**、1280×720 **4.56%**、1280×1200 **4.43%**、2560×1600 **3.67%**。1536×864 = 1920×1080 @125% 的等效像素；→ Windows 主要用 1280–1920 的有效宽度，**缩放不是异常**，不要把 1920 当固定画布。

题设 1080×2340 / 440dpi → 392.7×850.9dp；和移动端 393×873 档几乎一致（3.91%），是 2026 常见的 1.5K/1080p 级别 OLED 逻辑尺寸。

### 9.2 宽度只应对“边距/版心”生效，不应自动改字号

理由：视角由字号 × 距离决定；同一人在手机上用 18sp（35cm）≈ Windows 18px（60cm）。若随宽自动放大，会导致桌面默认过长、旋转/Win 窗口缩放时文字跳动，且破坏用户已调好的字号。因此：**字号只由用户设置 + 系统 fontScale 决定；宽度只影响边距/版心。**

建议宽度策略（合并到 `novel.measure.*`）：

| 逻辑宽度 | 左右边距 | 版心 | 预期字数（18sp） |
|---|---|---|---|
| < 360dp（含 320dp） | 16dp | 自适应 | 约 16–18（320dp 仍略低，接受） |
| 360–599dp | 24dp（默认） | 自适应，无固定上限 | 17–24 |
| 600–839dp | 32dp | `min(可用宽, 32em)` | 28–32 |
| ≥ 840dp | ≥ 32dp，居中 | 32em 默认；**36em 硬上限** | 32–36 |
| Windows < 720px 窗口 | 24px | 自适应 | 17–24 |
| Windows ≥ 720px | 48px 或居中余量 | **32em 默认，36em 上限** | 30–36 |

**为什么 32em 默认而不是 36em**：36em = 36 个全角字 ≈ 72 个拉丁字符宽，已超过 Microsoft 对 Windows 文本“50–60 字母/行，不超过 60”的指导；32 个全角字 ≈ 64 个拉丁字符，也略高于 60 但已比 36em 保守，且仍落在 W3C CLREQ 17–40 字内。若要严格贴合 Microsoft 的 50–60 字母，桌面默认可取 30em；本报告把 32em 作为宽屏默认、36em 作为硬上限。**手机不受影响**（屏宽已小于 32em）。若不想新增 32em，可将“标准”从 36 调到 32、把 36 作为“宽松”，40em 删除或只作极端上限。

## 10. 具体默认值与验收标准

### 10.1 建议的默认值快照

| 参数 | Android | Windows | 说明 |
|---|---|---|---|
| 字体 | LXGW WenKai Lite Regular | 文楷（资源可用后）/ 系统宋体回退 | 用户偏好，不宣称科学最优 |
| 正文字号 / 字重 | **18sp / 400** | **18px / 400** | 不随屏宽自动变 |
| 行高 | **1.8×**（32.4sp） | **1.8×**（32.4px） | 1.6/1.8/2.0 三档 |
| 首行缩进 | **2em**（默认开） | **2em** | 只作用于正文段落 |
| 段距 | **0.4em**（建议由 0.6 改） | **0.4em** | 0.6 留作宽松之一；另行增 0 可选 |
| 手机左右边距 | **24dp**；<360dp 16dp | — | 把文档 20dp 改回 24dp |
| Windows/平板版心 | ≥600dp：32em 默认 / 36em 上限 | 32em 默认 / 36em 上限 | 当前 Android 原型未实现，需补 |
| Windows 左右边距 | — | 48px；窗口窄时按 24px | 共享 `novel.margin.*` |
| 章标题 | **1.5em / 2.0em 行高 / 600**（18sp→27/36） | 同左 | 改相对值，不固定 27sp/36sp |
| 默认主题 | 纸白 | 纸白 | 不自动深色 |
| 对比度 | 5 主题全部 fg/bg ≥11.34:1 | 同左 | AAA；最低 tertiary 4.81:1 仍过 AA |

### 10.2 必须修 / 建议改 / 保持

**必须修（否则规范自相矛盾或实证口径错误）：**
1. `paragraphGapDp` → 用 `sp`：`(fontSize * paragraphSpacing).sp`。200% fontScale 验收：36sp 正文时 0.4em 段距 = 14.4sp（不是 10.8dp）。
2. 章标题与字号解耦：`fontSize = style.fontSize * 1.5`、`lineHeight = style.fontSize * 2.0`（或规范统一为 1.35em；二选一）；当前 27/36 固定，字号放大时层级塌缩。
3. 文档口径统一：左右 24dp（标准档）、默认缩进 2em、章标题 1.5em / 行高 2.0em、行高 32.4sp 不四舍五入；把 `novel-typography.md` §2.2 的“默认不缩进”删改（与 §6.3 和实现冲突）。
4. 删掉“满足 WCAG 1.4.12 的可调性”或补用户覆盖能力。
5. 在 Android 原型补 `min(可用宽, 36em)` 硬上限（建议默认 32em）；840dp 平板不卡上限会自然排 44 字，超过 CLREQ 40 字。

**建议改（低风险，有证据/规范支持）：**
6. 默认段距 0.6 → 0.4em；保留 2em 缩进（用户偏好 + CLREQ）。
7. 新增 <360dp 自动 16dp 左右边距（保护 320dp 屏的字数不要跌到 15 以下）。
8. “护眼绿”不宣称医疗功效；改名或加“非医疗用途”的脚注。

**保持：** 18sp/18px 字号、1.8× 行高、400/600 字重、默认纸白、5 主题、24dp 手机边距、24/26/54 的上下边距暂不动（另请设计负责人核对）。

**如果用户只接受“最小改动”：** 至少做 1–4；设计默认值可维持现状。把本报告 §4–§8 当作“依据与限制”，别把 0.6em 或 36em 说成“被实验证明最优”。

### 10.3 验收标准（可执行）

| ID | 验收项 | 通过条件 |
|---|---|---|
| AC-1 | 默认值快照 | 新装/恢复默认：Android 18sp、1.8、0.4em、2em、24dp、400、纸白；Windows 18px、1.8、0.4em、2em、32em（≤36em）、48px；标题 1.5em/2.0em、600。 |
| AC-2 | 题设真机字数 | 1080×2340/440dpi、24dp 边距：满行 ≈19.1 全角字，首行 ≈17.1；实际渲染（含标点）19±1 / 17±1；无横向滚动、无裁切。 |
| AC-3 | 360dp 最窄主战场 | 360×800 CSS 宽、24dp：满行 17.3、首行 15.3，仍在 17–40 内（首行 -2em 可接受）；<360dp 自动 16dp；320dp 不得横向滚动或 <14 字。 |
| AC-4 | 行长上限 | 任意 Android 宽度（含 840dp 平板）及 Windows 1280/1536/1920：正文视觉列宽 ≤36em，默认 ≤32em（Windows/平板）；实际每行 ≤40 全角字；宽屏时列居中。 |
| AC-5 | fontScale 200% | 系统 fontScale=2.0：正文 36sp、行高 64.8sp、缩进 72sp、段距 14.4sp（0.4em）；标题 54sp/72sp；无横向滚动、不清屏、不丢锚点；HUD 可滚。 |
| AC-6 | 0.4em 段距 | 默认段距视觉 ≈7.2dp @18sp；不出现空行；scene.break 仍替代连续空行；开/关缩进时只改变首行缩进。 |
| AC-7 | 标题层级 | 字号 14/18/26 时标题均按 1.5em 等比（21/27/39sp），不与正文字号同级；章标题与后文 ≥2 行同页。 |
| AC-8 | 对比度回归 | 5 主题 fg/bg ≥7:1（复算 14.27/11.34/11.52/12.57/14.59）；tertiary/accentText ≥4.5:1；调整亮度至最暗后正文仍 ≥4.5:1；新增主题必须重算。 |
| AC-9 | 深色/护眼文案 | 无“护眼/防近视/更科学/抗蓝光”等未经证实的功效宣称；默认纸白、深色只由用户选择、无自动跟随；深色下正文不小于 18sp 默认、不启用细字重。 |
| AC-10 | 宽度不改变字号 | 旋转、Windows 窗口缩放 50%→100%、分屏：字号设置不变；只重排；字符锚点（chapter+offset）不跳。 |
| AC-11 | 无障碍 | 200% fontScale 下所有设置/阅读控件可达、无裁切；标题为 heading；字号/主题/行距控件有语义；保持与 `novel-typography.md` §9 的 200% 组合测试。 |
| AC-12 | 文档一致 | grep 不得再出现“标准边距 20dp”“默认缩进 0”“1.35em 标题”“满足 WCAG 1.4.12”与其他口径矛盾；设计与实现同版本。 |

### 10.4 需要补做的用户测试（证明“好读”，不是证明“科学”）

- 建议 16–30 名中文长期读者，被试内、拉丁方平衡；条件：文楷/宋/黑 × 行距 1.6/1.8/2.0 × 段距 0/0.4/0.6，另加 360dp / 393dp 两种宽度代表屏。
- 测量：15–20 分钟连续阅读速度、5 题理解、主观偏好/疲劳（NASA-TLX 或 7 点疲劳量表）、换行/孤字出现率；如可用眼动联合测注视时长（Rello 的指标）。
- 先验证假设：文楷 vs 宋/黑在连续阅读上无显著差；段距 0.4 是否在某些读者优于 0.6；宽屏 32em 是否优于 36em。显著结果才作为下一版默认值依据。

## 11. 来源与访问说明

核心论文/综述（DOI 可解析；本次通过 Europe PMC / OpenAlex / Crossref 取得摘要与元数据）：

1. Rello, L., Pielot, M., & Marcos, M.-C. (2016). Make It Big! The Effect of Font Size and Line Spacing on Online Readability. CHI ’16, 3637–3648. https://doi.org/10.1145/2858036.2858204
2. Legge, G. E., & Bigelow, C. A. (2011). Does print size matter for reading? A review of findings from vision science and typography. Journal of Vision, 11(5):8. https://doi.org/10.1167/11.5.8
3. Wang, C. X., Lin, N., & Guo, Y. X. (2019). Visual requirement for Chinese reading with normal vision. Brain and Behavior, 9(4), e01216. https://doi.org/10.1002/brb3.1216
4. Dyson, M. C. (2004). How physical text layout affects reading from screen. Behaviour & Information Technology, 23(6), 377–393. https://doi.org/10.1080/01449290410001715714
5. Dyson, M. C., & Haselgrove, M. (2001). The influence of reading speed and line length on the effectiveness of reading from screen. International Journal of Human-Computer Studies, 54(4), 585–612. https://doi.org/10.1006/ijhc.2001.0458 （本次未取到全文/摘要，不作具体结论引用）
6. Arditi, A., & Cho, J. (2005). Serifs and font legibility. Vision Research, 45(23), 2926–2933. https://doi.org/10.1016/j.visres.2005.06.013
7. Richardson, J. T. E. (2022). The Legibility of Serif and Sans Serif Typefaces: Reading from Paper and Reading from Screens. Springer Briefs in Education. https://doi.org/10.1007/978-3-030-90984-0 （OA 专著；本次只取到摘要，未取得全文）
8. Piepenbrock, C., Mayr, S., & Buchner, A. (2014). Positive display polarity is particularly advantageous for small character sizes: Implications for display design. Human Factors, 56(5), 942–951. https://doi.org/10.1177/0018720813515509
9. Piepenbrock, C., Mayr, S., Mund, I., & Buchner, A. (2013). Positive display polarity is advantageous for both younger and older adults. Ergonomics, 56(7), 1116–1124. https://doi.org/10.1080/00140139.2013.790485
10. Singh, S., et al. (2023). Blue-light filtering spectacle lenses for visual performance, sleep, and macular health in adults. Cochrane Database of Systematic Reviews, 8, CD013244. https://doi.org/10.1002/14651858.CD013244.pub2 · PubMed: https://pubmed.ncbi.nlm.nih.gov/37593770/
11. Dash, P., & Hu, Y. C. (2021). How much battery does dark mode save? An accurate OLED display power profiler for modern smartphones. MobiSys ’21, 323–335. https://doi.org/10.1145/3458864.3467682

规范、平台与观察资料（本次已直取页面正文；特别注明者的除外）：

12. W3C. Requirements for Chinese Text Layout 中文排版需求. W3C Group Note Draft, 2026-11-04. https://www.w3.org/TR/clreq/
    - §6.2.1.1 First-line indents：https://www.w3.org/TR/clreq/#first_line_indents （2em 标准；1em 用于窄多栏；替代方式为无缩进+段距）
    - §7.1.1.4：line gap 50%–100%，不超过字号；https://www.w3.org/TR/clreq/#x7-1-1-4-procedure-for-defining-the-type-area
    - §7.1.1.5：多数书籍每行 17–40 字；行长应为字号整数倍；https://www.w3.org/TR/clreq/#x7-1-1-5-considerations-when-designing-the-type-area
    - §6.4 Baselines, line height：https://www.w3.org/TR/clreq/#h_baselines
13. W3C WCAG 2.2 Understanding 1.4.12 Text Spacing: https://www.w3.org/WAI/WCAG22/Understanding/text-spacing.html
14. W3C WCAG 2.2 Understanding 1.4.3 Contrast (Minimum): https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html
15. W3C WCAG 2.2 Understanding 1.4.6 Contrast (Enhanced): https://www.w3.org/WAI/WCAG22/Understanding/contrast-enhanced.html
16. W3C WCAG 2.2 Understanding 1.4.4 Resize Text: https://www.w3.org/WAI/WCAG22/Understanding/resize-text.html
17. Apple. Human Interface Guidelines — Typography: https://developer.apple.com/design/human-interface-guidelines/typography （iOS/iPadOS 默认 17pt、最小 11pt；macOS 13pt/10pt；薄字重需更大字号）
18. GOV.UK Design System. Type scale: https://design-system.service.gov.uk/styles/type-scale/ （正文 19px/25px；body-s 16/20；小屏正文仍 19px）
19. Microsoft Learn. Typography — Windows apps: https://learn.microsoft.com/en-us/windows/apps/design/style/typography （type ramp：12/16、14/20、18/24、20/28…；最小 14px Semibold / 12px Regular；多数 Regular、标题 Semibold；每行 50–60 letters，20–60 范围）
20. StatCounter Global Stats — Mobile Screen Resolution Stats Worldwide（2026-11）: https://gs.statcounter.com/screen-resolution-stats/mobile/worldwide
21. StatCounter Global Stats — Desktop Screen Resolution Stats Worldwide（2026-11）: https://gs.statcounter.com/screen-resolution-stats/desktop/worldwide
22. 国家市场监督管理总局 / 国家标准化管理委员会. GB 40070-2021《儿童青少年学习用品近视防控卫生要求》（强制性、现行；2021-02-20 发布，2022-03-01 实施）: https://std.samr.gov.cn/gb/search/gbDetailed?id=BBE32B661B7E8FC8E05397BE0A0AB906 · 全文入口: https://openstd.samr.gov.cn/bzgk/gb/newGbInfo?hcno=3F367939DB5EBBCE6FEF657173DB7618 （全文需浏览器 JS；本次只核读了标准元数据；该标准针对教科书等学习用品，**不能直接作为 App 默认字号的依据**）
23. American Academy of Ophthalmology. Digital Devices and Your Eyes. Published 2026-10-23. https://www.aao.org/eye-health/tips-prevention/digital-devices-your-eyes
24. Android Developers. Font scaling（Android 14+ 非线性字体缩放；本机网络未能直连，未逐字核验）: https://developer.android.com/about/versions/14/changes/font-scaling

仓库内对照：
- `docs/product/novel-typography.md` §1–§3、§5、§9–§10（当前规范，存在 §2.2 与 §6.3、§2.4 与实现不一致）
- `apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PrototypeApp.kt` L96–L114（BookStyle 默认）、L577–L597（body/title/paragraph gap）、L1669–L1674（分页 padding）。2026-12-24 读取；文件仍在并行演进。

**核查边界摘要**：W3C CLREQ 是 Group Note Draft（不是 W3C Recommendation）；WCAG 是 Web 标准，其测试不自动等于原生 App 合规；Springer 书与 ACM 论文页面本次返回 503/403，故只用了摘要；Machine-search 不可用，未做引用追溯的完整性保证。所有百分比/比率都来自本次抓取日 2026-12-24 可见页面。
