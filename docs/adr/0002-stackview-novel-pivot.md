# ADR-0002：栈View / StackView 小说优先转向与双轨源适配

> **第六轮/双内容修订（2026-12-24 晚）**：本 ADR 记录的是转向当时的小说-only 决定，后续已被用户反馈覆盖：现在产品定位是**漫画 + 小说**（旧 M1 封面 UI 已回归书架；真实漫画阅读器仍未完成）。默认阅读主题/UI 白/内页边缘以 [round5-design-sync.md](../product/round5-design-sync.md) §11 与 [ireader-background-static-analysis.md](../research/ireader-background-static-analysis.md) 为准；翻页为 8 种 + 跟手 + 跨章动画，见 [immersive-reading.md](../product/immersive-reading.md) §13。

- 状态：**已接受**（2026-12-24，用户直接决定）
- 修订：[ADR-0001](0001-native-dual-platform.md) 的产品定位、命名与源模型；**保留**其 Rust 共享内核 + Win32/Direct2D/DirectWrite + Android Kotlin/Compose 的技术路线。
- 输入：用户重大改变（更名栈View / StackView；小说阅读；本地导入；适配开源阅读/喵公子书源与异次元图源；轻悦时光可研究）；[源格式实证研究](../research/source-format-study.md)；[双源契约 v2](../research/source-contract-v2.md)；[小说体验宪章](../product/novel-experience-charter.md)；[小说排版规范](../product/novel-typography.md)；[新品牌](../brand/stackview-platform-identity.md)。
- **二次修订（2026-12-24）**：用户偏好旧 D 的抽象度 → 平台级 v2 **偏转 DEFLECT** 取代 Page Stack v1；参考掌阅 iReader → 内置霞鹜文楷 Lite、默认 2 字缩进、5 阅读主题、字号 14–26、行距/段距/缩进、目录 sheet。[掌阅参考拆解](../product/ireader-reference-review.md) · [字体许可](../licenses/LXGWWenKai-Lite.md)。
- 取代/归档：漫画版 `functional-spec.md`、`experience-charter.md`、`brand-direction.md`、`source-contract.md` 与旧 D「破格」标识。`design-system.md`、`components.md`、`icon-system.md` 仅部分保留。

## 1. 背景

上一轮 M1 是「漫栈 MangaStack」漫画阅读器的设计与原型：Windows 书架/漫画阅读器 + Android 书架/漫画占位页 + 漫画功能规范。用户随后给出重大改变：名称改为 **栈View / StackView**，适配**小说阅读**，新增**本地导入**，并要求适配开源阅读（含喵公子版）与异次元那种书源/图源，轻悦时光可能同源需要评估。

用户还特别纠正：**异次元是漫画平台**。实证也证明：开源阅读 22 条演示源全是文本；异次元 848 条是图源（`bookSourceType` 以「漫画」为主）。所以这不是简单给现有漫画模型加“小说开关”，而是内容类型与源生态的重新划分。

## 2. 决定

### 2.1 产品与品牌

- 产品名 **栈View / StackView**；定位为 **Windows + Android 的低占用原生小说阅读器**。主线：打开书 → 文字阅读 → 一次点击回到原句。
- 新品牌（二轮修订）选定平台级 **01 偏转 DEFLECT**：墨色方座 + 纸色空位 + 一枚滑出并顺时针转 45° 的朱红方块 + 琥珀回声；不绑书/页/文字/音频/视频。它从旧 D「破格」的空位/滑出/叠层演化而来，D 不再「作废」而是种子。第三轮 **页栈 PAGE STACK** 与 E「页签」归档为历史备选。详见 [stackview-platform-identity.md](../brand/stackview-platform-identity.md)。
- 保留视觉底座：暖纸 / 墨 / 朱、克制平涂；保留 `design_tokens.rs` 的颜色与无障碍基础。小说正文排版是新增权威：[novel-typography.md](../product/novel-typography.md)。
- 仓库目录仍是 `E:\MangaStack`（历史路径，不强制改文件夹）；产品、Cargo 包、JNI 符号与 Android applicationId 已改为 StackView：`app.stackview.reader`，二进制 `StackView.exe`，JNI 库 `libstackview_core.so`。

### 2.2 双轨源模型（硬约束）

- `ContentKind::Text`：开源阅读 / 兼容 BookSource 的**小说书源**。`ContentKind::Image`：异次元的**漫画图源**。两条轨独立管理、独立计数、独立缓存；**Image 永不进入小说搜索、书架或续读**。
- 异次元数据即使 `bookSourceType` 出现 0 等混杂，也因来源平台为漫画而统一归入 Image；原始声明保留在 `declared_type`。
- 一个归一化形状，两组方言输入：Legado 嵌套 `ruleSearch/ruleToc/ruleContent`；Yiciyuan 扁平 `ruleSearchUrl/ruleChapterList/ruleBookContent`。归一化到共享 slot（示例：`search.url`、`search.list`、`toc.list`、`content.content`）。
- 第一版承诺：**解析 + 导入 + 归一化 + 静态能力报告**。规则执行先做声明式子集（URL 模板、CSS/XPath/JSONPath、正则替换）；当前**尚未实现**。JS 只能进入有超时/限额/无宿主逃逸的沙箱（引擎候选后续选型，不采用 WebView）。`java.*` 仅白名单 API；WebView 登录、验证码、付费/DRM 绕过明确不支持。
- 轻悦时光 qysg 是 **JS 函数 + WebView** 生态，按实证不是 BookSource 同源；第一版不承诺兼容，也不为它引入 WebView。喵公子版：以 BookSource 基线对待；其 `jsLib / loginCheckJs / coverDecodeJs / ruleReview / exploreScreen` 等扩展先保留/识别，不宣称已支持。
- 默认演示源策略（详见源契约 §5）：用户给的演示源可一键安装为测试源包；**不做全量默认启用**。只允许经哈希白名单审核的少量文本源默认试验；848 条图源默认全禁用，整个图源轨不进入小说搜索。

### 2.3 本地导入

- 本地导入是独立于网络的路径：本地书不依赖账号、书源、网络。第一版只实现 **TXT**；EPUB/DOCX 是路线，未实现。
- Rust 核心完成字节→文本→章节：BOM 检测；严格 UTF-8；UTF-16LE/BE；无效 UTF-8 时用 chardetng 统计检测（常见 GBK/GB18030），失败可见；换行归一化；中文/英文标题切章；无标题则全文一章并提示；保留“卷首”；输出字节与字符偏移。
- 流程：Android 系统文件选择器（`OpenDocument`，`text/plain`）→ Kotlin 读取 bytes → 薄 JNI `importTxt` → Rust 返回 `TxtImport` JSON → Compose 只渲染 DTO。原文件不动；不申请存储权限。
- 原型限制：导入书与进度都在内存，无 SQLite 持久化；不提供章节预览/确认页；导入后自动成为继续读。下一轮补持久化、预览/取消、EPUB/DOCX 等。

### 2.4 阅读与进度

- 阅读单位从「页索引/图片」改为**章 + 字符偏移**（排版规范）；原型先用 **章 + scroll 位置 + 章内比例**，是过渡实现，未完成 charOffset 续读。
- Android 原型：书脊列表（非封面墙）、继续读卡、滚动正文、字号 3 档、上一章/下一章、回书架后的章节/比例更新；Windows 原型：同品牌、正文阅读器与滚动；**Windows 尚无续读进度持久化与章节定位**。
- 进度不存 SQLite，杀进程即失（两端都如此）；只把已验证的交互与文字阅读作为本轮原型证据。

### 2.5 保留的技术决定（ADR-0001）

- Rust 共享核心 + Windows Win32/Direct2D/DirectWrite + Android Kotlin/Jetpack Compose；无 WebView/Electron/JVM 客户端。
- 规则执行、网络、重试、限流、缓存应留在 Rust；UI 不解析上游数据。本轮 Kotlin 只渲染 Rust 已产出的 `TxtImport` DTO；源解析目前只有探针程序，不接 UI 网络。
- `image_transform` v7 是漫画时代的遗留验证模块，不在小说主链路；保留于 core，不删除历史证据；图源阅读器如果重启，再评估其去留。
- 旧的 80MB 内存在 Windows 115.6MB 未达标的缺口仍成立，不因改版而宣称达标。

## 3. 本轮已落地的代码与证据

| 范围 | 内容 | 验证 |
|---|---|---|
| 核心 | `sources.rs`：两方言识别、归一化、`ContentKind`、脚本/登录/不完整能力分级；`parse_source_payload` 支持 JSON 与 Base64(zlib) | 26 项单测通过（含原 11 项）；真实样本 22/22 Text、848/848 Image |
| 核心 | `local_import.rs`：UTF-8/BOM/UTF-16/GBK 检测、换行、章节切分、字符偏移 | 7 项导入测试 |
| 核心 | `library_model.rs` 从 MangaRef/page_index 改为 BookRef / BookSummary / ReadingPosition{chapter_index,char_offset} | 2 项模型测试；不再沿用页索引 |
| 探针 | `examples/source_probe.rs` 输出可复跑统计 | [source-probe-output.txt](../research/source-probe-output.txt)；Declarative 4 / NeedsScript 17 / Login 1；图源 413 / 384 / 20 / 31 |
| Android | 改名到 `app.stackview.reader`；新主标与启动图标；小说书架/阅读器/书源分轨页；真实 TXT 导入 | 魅族 17 真机：安装、冷启、继续读→第二章、Aa 字号、下一章→第三章、返回→67%、系统选择器导入 `stackview-import-test.txt` 3 章/UTF-8、打开导入书 |
| Windows | 改名；新「偏转 DEFLECT」主标（D2D 旋转）；3 本书架；正文阅读器；修正抓取脚本坐标（`y<<16`）并验证进入阅读器 | `StackView.exe` Release 构建；`stackview-windows-library.png` / `stackview-windows-reader.png` 1800×1200 |
| 文档 | 新品牌、体验宪章、排版规范、双源契约、实证研究、本 ADR；旧漫画文档加归档标记 | 旧文档不再具权威性 |

**不宣称已完成**：联网书源规则执行、JS 沙箱、搜索/详情/目录真实抓取、EPUB/DOCX、SQLite/持久化、图源阅读器、主题/行高/边距/亮度、Windows 键盘导航完善与续读、任何在线兼容率。

## 4. 后果与风险

- 旧 M1 规范与原型不再代表当前产品；README 不再用旧漫画截图作为主图，旧 PNG 保留为历史。
- 来源生态的法律风险高：开源阅读官方仓库已因侵权公告清空。我们只做技术上合法的用户导入与本地书；不内置受版权保护内容、不绕过付费/登录/验证码/DRM；默认测试源必须遵守白名单策略，且用户自担来源合法性。
- 兼容承诺要按能力报告说话：导入成功只代表规则结构可解析，不代表可联网使用。`live_tested=false` 在源契约中明确要求。
- `StackView` 是 Android 常见类名、通用技术词，品牌显著性未做商标检索；字标目前是系统字形方向稿，正式发布前需定制字形/授权。
- 真实样本的来源时效与反爬会变化；“22/848 条”是 2026-12-24 快照，不是永久清单。

## 5. 下一步（按优先级）

1. SQLite 持久化：书架、ChapterPosition（章 + charOffset）、历史、书源状态；重启仍能回到原句。
2. 声明式规则执行器（URL 模板 → CSS/XPath/JSONPath → 正则替换 → 错误分类），先跑 4 条开源阅读候选并记录 live 结果；不要把候选写成已通。
3. Android/Windows 同步真正的章节+字符偏移恢复；Windows 键盘/拖放/字号/目录。
4. EPUB/DOCX 导入（只读容器解析；复杂样式降级并明示）；导入预览与取消。
5. 源管理 UI 接真实导入文件与能力报告；JS 沙箱单独立项；图源轨另立阅读器里程碑。
