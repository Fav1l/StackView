# 栈View StackView 路线图（漫画 + 小说）

> 更新：2026-12-24 23:55 · 状态：**漫画 + 小说双内容**（第五/六轮按用户反馈改回；旧 M0/M1 封面 UI 已回归书架视觉，但真实漫画阅读器仍未完成，不假装完成）。旧 ADR-0002 的小说-only 口径由本轮补丁修订（见 [ADR-0002](adr/0002-stackview-novel-pivot.md) 顶部）。
> 这不是交付承诺表；每一关的退出标准必须由实测证据满足。

## 已完成（历史 + 本轮转向基础）

- M0 技术路线：Rust 共享内核 + Win32/Direct2D/DirectWrite + Android Compose；双端可构建、真机可运行。
- 漫画 M1（已归档）：设计系统、24 图标、漫画功能规范、双端漫画原型；仅作历史。
- **转向交付（2026-12-24）**：
  - 平台品牌几经迭代：用户偏好旧 D 的抽象度后，以 D 为种子重做平台级 v2 **偏转 DEFLECT**；旧 Page Stack v1 归档备选。白/墨座/纸空位/45°朱菱/琥珀回声已接入 Android 与 Windows 原型及启动图标。
  - 小说体验宪章（30 秒读到第一段，一次点击回原句；章 + 字符偏移）、小说排版/阅读规范（五主题、版心、字号、HUD、无障碍）。
  - 双源契约 v2：开源阅读书源（Text）与异次元图源（Image）硬分轨；能力分级、安全、默认测试源策略。
  - Rust `sources`（22/22 + 848/848 解析归一化、静态能力报告）、`local_import`（TXT 编码/章节/字符偏移）；26 项测试。
  - Android 小说原型真机：书架、继续读→第二章、下一章、返回进度、系统文件选择器导入 TXT 并阅读、书源双轨页。
  - Windows 小说原型：新品牌、3 本小说书架、正文阅读器。
- **第二轮迭代（2026-12-24，参考掌阅）**：
  - Android 阅读设置：内置霞鹜文楷 Lite（OFL 1.1；+8.6MB debug APK）、文楷/宋/黑、字号 14–26、行距、段距、2 字缩进、5 主题、目录 sheet；桌面 Aa 设置改为真实面板。
  - [掌阅 iReader 参考拆解](product/ireader-reference-review.md)：Keep/Adapt/Defer/Drop；自动阅读、听书、仿真翻页、完整 23 项设置页明确 Defer/Drop。
  - 品牌候选板、四场景应用板、图标与 D2D 旋转主标；字体许可记录见 [LXGWWenKai-Lite.md](licenses/LXGWWenKai-Lite.md)。

- **第三轮迭代（2026-12-24，用户明确要求 · 沉浸式阅读）**：
  - Android：打开书即全屏分页（点中间呼出 chrome）；「全屏模式」「显示系统状态栏」（透明沉浸式状态栏）；5 种翻页效果（仿真 / 左右覆盖 / 上下滑动 / 无动效 / 平移，仿真为弧形裁切 + 阴影近似）；音量键翻页；OLED 纯黑夜间 / 护眼快捷与主题；进度 显示/隐藏 × 全书/本章 × 百分比/页码；修好单行 Text 忽略 lineHeight 的 1.8 行距问题；真机实测 26 号字第一章 2 页与 5 种转场中帧。
  - 文档：[沉浸式阅读记录](product/immersive-reading.md)；README 与 [掌阅参考拆解](product/ireader-reference-review.md) 已注明用户覆盖 Defer/Drop 的边界。
- **第四轮迭代（2026-12-24 晚，掌阅菜单 + 调研校准 + 长书）**：
  - 菜单：中心菜单（上一章—滑杆—下一章 + 目录/亮度/夜间/设置）；⋮ 添加书签/全文搜索；目录/笔记/书签三 tab；亮度遮罩+护眼；更多间距 5 滑杆；点击区改为远边切章/中心菜单/侧边翻页（边缘 clamp(10%,44–72dp)）。
  - 仿真翻页：移植 MIT GoogleCurl 网格波浪（AzukiReader-Next 5a09708b / PlayLikeCurl 915a5a33），见 `docs/licenses/PlayLikeCurl-MIT.txt`；legado GPL 源码只作规格。
  - 默认：依 [阅读工效学](research/reading-ergonomics.md) 改为段距 0.4em、标题 1.5em 随字号、段距随 sp、<360dp 16dp / 宽屏 32em 自适应；文楷默认是用户偏好，不称“更科学”。
  - 《仙逆》13.67MB / 2095 章实测：修 O(n²) 导入耗时（90s+→约 4s 内）、书名作者解析、搜索命中并跳到最后一章；内存 PSS 打开后约 155MB。
  - 文档：[沉浸式阅读 §10](product/immersive-reading.md) · [掌阅菜单拆解](product/ireader-menu-reference.md) · [阅读工效学](research/reading-ergonomics.md) · [翻页调研](research/page-turn-references.md)。

- **第五轮迭代（2026-12-24 晚，用户反馈后）**：
  - 书架恢复旧 M1 漫画 UI 的封面网格（继续读带封面、在栈里 2 列大色块、Deflect 品牌保留）；不再用文字书脊列表。
  - 设置/亮度改内联底部面板（同位置切换，再点还原）；快捷设置仅留 A−/字号/A+/字体、行距 4 图标、5 色点、更多间距/更多背景、仿真翻页/更多设置；其他设置进全屏子页；`AnimatedVisibility`/`AnimatedContent` 过渡，底部 tab 加 140ms 淡切。
  - 护眼改为 SYSTEM_ALERT_WINDOW 全屏暖色悬浮滤镜：1000–6000K、蓝光 0–80%、背光 0–40%，默认 1500K/25%/5%，需授权、前台生效、后台移除；不再是“绿色主题”。
  - 文档：[沉浸式阅读 §12](product/immersive-reading.md)；新截图见 assets。

- **第六轮迭代（2026-12-24 晚，掌阅质感 + 跟手 + 平台同步）**：
  - 掌阅背景静态逆向：纸白 `#F6F5F3` + `#3A3938`（默认纯色，无 grain）；**四周纸页边缘质感**（左 31 列阴影 / 上下 17 行淡影 / 右 31 列叠页条纹，逐 hex）；UI 白 `#F7F7F7`、surface `#FCFCFC`、hairline `#E5E5E4`；对比度复算通过。
  - 翻页：**跟手拖动**（dragProgress；<18% 回弹、≥18% 完成）+ **跨章动画**（下一章首页/上一章末页）+ 新增 淡入淡出 / 3D 翻转 / 缩放 → **8 种**；章界不再是瞬间跳章。
  - Windows 部分对齐：白底 M1 封面书架、继续读、分页 chrome、目录/亮度/夜间/字号/键盘；未接 TXT/书签/搜索/护眼/子页/动画/持久化。
  - 产品定位改为 **漫画 + 小说**；真实漫画阅读器/图源加载仍是缺口（列回主线）。设计规范多份已同步（round5-design-sync §11 + round6 补丁）。

- **第七轮迭代（2026-12-24 22:20–22:55，Android 阅读面对齐；工作区未提交）**：
  - 「更多背景」= 字体 19 + 背景 19 **两个独立色盘**（APK `custom_color_font_array` / `custom_color_bg_array`，不是 14 / 28）；选背景且未选字色时自动取最高对比内置字色；实时「字/底对比度 x : 1」+ 3 / 4.5 阈值提示；恢复纸白；快捷预设 / 夜间会清自选；上传背景图 / 取色器未做。
  - 快捷 5 预设改为 **纸白 `#F6F5F3` / 羊皮纸（纹理）/ 米灰 `#E6DED5` / 护眼绿 `#CCDBBF` / 夜墨 `#393435`**；旧 暖黄 / 青绿 / 深灰 / 纯黑 退出快捷面板；纯黑仍可经更多背景 `#000000`；夜间 = 纸白 ↔ 夜墨。**羊皮纸不是平色**：自生成 1080×2340 grain（`drawable-nodpi/reader_paper_grain.jpg`，实测 mean≈231.7 / 215.7 / 182.1，σ≈4.8 / 4.5 / 4.8；未用 iReader paper.jpg），用于正文 + 仿真离屏；只有默认纸白是纯色无 grain。
  - 书边效果 `showPageEdges` 默认开、更多设置可关；`ReaderPaperEdges` 由实测 RGB 换算 α 自适应当前浅底；chrome 收起时向上 / 下延伸 safe inset 全幅贴边（MuMu 1080×1920：y=0 `#DFDEDC`…y=18 `#F6F5F3`；关后 y=0 / x=0 `#F6F5F3`；状态栏开仍 y=0 `#DFDEDC`）。
  - 翻页主列表回到掌阅五选：仿真 / 左右覆盖 / 上下滑动 / 无动效 / 平移（上轮额外 3 个隐藏不可达）；「选择翻页方式」改**底部 overlay**（48dp 头、69dp 横滑卡、66×88 自绘缩略图、未选 α0.4 / 选中 1.0、无额外边框，360dp 第 5 张裁出可滑）。iReader 五模式是 native `libUiControl.so`；**420 / 280ms、18% 跟手、MIT 仿真、上下仍为页滑**都是我们自己的，不是掌阅值；iReader 上下滑动可能是连续纵向滚动（中置信），仍是差距。
  - 阅读 chrome 200ms（顶栏 200ms decelerate / 底栏整块 200ms）；内部换 panel 300ms（`fadeIn(initialAlpha=0.3)` + `animateContentSize` 高度近似）；顶栏 48dp icon-only；新原创 `ReaderGlyphs`（Menu/Sun/Moon/Gear/ChevronDown）；logo 用户选定 **A「破格 OFF-GRID」**（`StackViewMark` 改回旧 D `mark-d` 几何，app header + launcher 深底变体；Windows `draw_brand_mark` 也换 A）。
  - **未做（下一轮 P0）**：app 壳层对齐——设置页仍是构建日志（→「我的」30sp 头 + 16sp 平铺行）、书源仍是研究卡（→真实管理列表 + 双轨分段）、书架头 5 层 / 旧「长篇小说阅读器」副标、底栏灰胶囊 + 字形图标（→24dp 两态 / 第三 tab「我的」/ ≥48dp）、空书架 `books.first()` crash。见 [app 壳层对齐报告](research/ireader-app-surface-alignment.md)。**Windows 仍第六轮、本轮未改；漫画阅读器仍未完成**。
  - 文档：[round5-design-sync §12](product/round5-design-sync.md) · [immersive-reading §14](product/immersive-reading.md) · [翻页静态分析](research/ireader-pageturn-static-analysis.md) · [菜单动效静态分析](research/ireader-ui-motion-static-analysis.md) · [背景/19+19 §9](research/ireader-background-static-analysis.md)。
- **第八轮迭代（2026-12-24 23:20–23:55，Android 仿真翻页重构 + Logo 选项；工作区未提交）**：
  - **mode 0 换引擎**：旧 MIT `PageCurlWaveRenderer`（64×48 正弦波）不再走 UI 路径（文件 / 许可保留历史）；新 `PageCurlCylinderRenderer`（`PageCurlCylinder.kt`）接管。口径是 **iReader-style cylindrical curl built from recovered native formulas + runtime measurements**，不是 complete port、不是 pixel-identical。其他 4 个模式不变；额外 3 种仍隐藏。
  - **静态证据**：iReader mode 1 vtable `0x4963d8`，`Canvas.drawBitmapMesh` 圆柱网格；顶点映射 `0x10cbd4`；`R=clamp(D/π, W/10, W/5)`、卷心 A、折线端点 P1/P2、子分网格 + 两 bitmap、旋转线性渐变 `±1.5R`（非 blur / 非 GL）。**运行时 60fps（MuMu 1080×1920，350ms 水平 swipe）**：折线严格竖直、`x_fold≈x_touch−56px`、旧页左侧逐像素不变、24px 折痕、30% 镜像旧页 ghost、平台 0→242px、258px 不对称阴影槽（最低约 37% 暗、58% 谷底）；松手重置 fold 后 133ms 收尾（无平台、折痕更浅）；斜向 / 右上 / 右下是弯曲狗耳。
  - **我们实现**：forward 水平拖动（`|totalY|<0.30|totalX|`）用实测竖直折线（fold=touchX−56、24px crease、opaque strip + 30% flipped ghost、258px shadow stops `0/.44/.58/1`、peak α.36、新页从 shadow start 可见；plateau/shadow 查运行时表）；斜向 / 角落 / 点击用 clean-room 圆柱网格（right/left 锚点、top/bottom 由 drag-start Y、合成 path `dx=1.05W·p, dy=0.70H·p`、A / P1 / P2 → `R·sin(t/R)` / `πR−t` → `drawBitmapMesh`、±1.5R gradient）；backward 水平走 cylinder（未实测 prev）。
  - **app 实测（MuMu 1080×1920）**：水平 1600ms 中帧 fold≈500、折痕 500–523、平台≈62px、阴影≈186px、阴影最低 L≈163 vs 背景 246、旧页左侧不变；斜向右上 p≈0.5 出现弯曲狗耳 + 翻起 backface 文字 + 折痕阴影；p≈0.3 仅阴影（还没顶点越过 πR）——**p 控制几何阶段**。不是与 iReader 的像素对账。
  - **未解 / 不能声称**：iReader 动画时钟 / 时长 / 缓动 / release 阈值未知；420 / 280ms、≥18%、`anchorTop` 取 drag-start Y、斜向合成 path、松手继续 progress、backward 路径、阴影颜色都是我们自己的近似。iReader 松手会重置并丢 plateau；zone→anchor 表未完全解；无 pixel equality / complete port 声明。
  - **Logo 已定（23:50 用户选 A）**：**A「破格 OFF-GRID」**（旧 D）为最终采用；B 偏转 / C 出格 / D 叠扇 / E 缺口 / F 叠圆归档。已换 Android 顶栏 + 启动图标 + Windows 标；[选项板](brand/stackview-logo-options.md) · [图](assets/stackview-logo-options.png)。Windows 其余仍第六轮。
  - **范围**：本轮只改 mode 0；Windows 仍第六轮；app 壳层 P0 仍下一轮；README / 截图由 lead。文档：[round5-design-sync §13](product/round5-design-sync.md) · [immersive-reading §15](product/immersive-reading.md) · [native deep](research/ireader-pageturn-native-deep.md) · [runtime frames](research/ireader-pageturn-runtime-frames.md)。
- **第九轮补记（2026-12-24 晚，Android mode 0 数值；工作区未提交）**：
  - **tap 250ms**（实测 249.5ms 总 / 232.9ms 稳；两段式最后一段近 linear R²=.968）→ 用 250ms token；`requestTurn` mode0 420→**250ms** `LinearEasing`。**release 133ms LinearEasing**：x 264→0 66.7ms 线性 R²=.992 + ~50ms 阴影淡出；finish 260→**133ms**。
  - **取消 18% 阈值**：400ms 横拖 1000→end_x 50..950 全 COMPLETE（无固定距离阈值）；只有 50ms 极快 D≤200 cancel、80ms D=200 complete（时间 / 采样效应）→ mode0 `complete` 恒 true；其他模式不变。
  - **zone→anchor 全表已解**：T20 `[0,5,2,0,5,2]` / T40 `[3,5,5,3,5,5]` / T60 `[3,4,5,3,4,5]` / T80 `[3,4,5,0,1,2]`（=(state+3)%6）；idx33 2×2 / 3×2；anchor 0→(left,top)、1,2→(left,centerY)、3→(centerX,top)、4,5→(centerX,centerY)。**代入 P1/P2 得斜线 vs runtime 竖线 x=touch−56 → 几何 / anchor 语义未闭环，不得称 validated**。
  - **阴影**：静态 alpha `[0,0,0.33,0.66]+50` → s8=1 `[0,0,21,42,50]/255`；颜色 = 主题背景 RGB（不是黑）；s8 未知 → 用 runtime band profile stops；代码已改 theme bg RGB alpha stops。
  - 文档：[round5-design-sync §13.7](product/round5-design-sync.md) · [immersive-reading §15.8](product/immersive-reading.md) · [native deep2](research/ireader-pageturn-native-deep2.md) · [runtime frames2](research/ireader-pageturn-runtime-frames2.md)。覆盖前轮「时长 / 阈值未知、420ms、≥18%」说法。
**已明确未完成**：联网规则执行、JS 沙箱、EPUB/DOCX、SQLite/持久化、**真实漫画阅读器/图源加载**、笔记/划线、更多背景上传图 / 自定义取色器（19+19 已接入）、自动阅读/听书、真正的 charOffset 续读、**app 壳层对齐（我的 / 书源 / 底栏 / 空书架）**、**Logo 已选 A「破格」**；见 ADR-0002 §3。

## N1 — 可用的本地小说闭环（当前优先级最高）

目标：不联网也能把一本自己的小说读完，且重启还在原句。

- SQLite（WAL）持久化：书架、ChapterPosition（章 + charOffset）、历史、书源状态、导入元数据。
- Android 与 Windows 都用「章 + 字符偏移」恢复；改字号、换窗口、换章、杀进程后仍回同一句。
- 本地 TXT 导入预览：标题、编码、章数、章节列表；失败/按全文导入的降级提示；取消不留半本书。
- Android 用 SAF 的系统选择器；Windows 文件对话框 + 拖放；TXT 原文件绝不移动/删除。
- 排版设置：字体/字号/行距/段距/缩进/五主题已在 Android 原型落地（当前只在内存）；继续补版心、亮度、按书记住 + 全局默认、无障碍重排。
- 目录与搜索目录（长列表虚拟化）；书签（与目录合并为两 tab）；上一章/下一章。

**退出标准**：关掉进程再开，Android/Windows 都能一键回到同一句；1MB TXT 导入不冻结 UI；不丢书架/进度；核心测试覆盖 charOffset 边界。

## N2 — 声明式书源的在线闭环

- Rust 规则执行器：URL 模板（含 `{{key}}`/`{{page}}`）→ CSS / XPath / JSONPath 选择 → 字段后处理 → 正则替换；统一错误分类（网络/解析/空/不支持）。
- 先在 4 条开源阅读声明式候选与部分图源候选上跑真实请求，记录 `live_tested` 结果；失败就降级为能力报告，不伪装成功。
- 书源管理：导入 JSON、能力报告、逐项搜索/详情/目录/正文、启用前确认、重复去重、默认停用；**图源拒绝进小说轨**并指向图源管理。
- 搜索/详情/目录/正文完整链路 + 部分失败、超时、重试、取消；源限速、`no-store`/缓存分清；隐私。

**退出标准**：至少一条公开测试源经授权后完成 搜索→详情→目录→正文→持久进度 的实测闭环；错误与不支持项可见；不存在 848 条自动启用。

## N3 — 生态扩展与体验成型

- JS 沙箱（超时、内存限额、网络白名单、无宿主逃逸）；`java.*` 白名单 API；喵公子扩展字段的逐项支持决定。
- EPUB / DOCX 导入（只读容器解析、复杂样式降级并明示、DRM/空文本明确失败）。
- 书源发现/筛选/健康度？只做与阅读有关的；图源轨独立阅读器（漫画）另立里程碑，不与小说搜索混。
- 排版与阅读体验全家桶：亮度、主题、分页/滚动、单手可达、键盘快捷键；无障碍 200% / 高对比度。
- 导入导出用户数据（不含版权内容）。

## N4 — 压测、优化与发布

- Release 内存/启动/滚动/导入耗时实测；Windows 115.6MB 基线拆分到目标；Android PSS。
- 200% 缩放、读屏（TalkBack/Narrator）、IME/输入法、长目录、10 万字一章/1MB+ 文件边界。
- 法务与验收：版权政策、来源白名单、隐私；回收临时原型数据。

## 明确不做（当前）

多源聚合的“自动换源”假成功、WebView 登录/验证码绕过、付费/DRM 绕过、分发受版权保护内容、云端账号同步、社交/评论、发现榜单/推荐流、iOS/Web 客户端、把异次元图源混进小说搜索。

## 参考

[ADR-0002](adr/0002-stackview-novel-pivot.md) · [小说体验宪章](product/novel-experience-charter.md) · [小说排版规范](product/novel-typography.md) · [源格式研究](research/source-format-study.md) · [双源契约 v2](research/source-contract-v2.md)


- **第十轮（2026-12-25 凌晨）**：用户改选贝塞尔；mode0 换 `PageCurlBezierRenderer`（clean-room legado 式），旧 cylinder 留档；PTQFlipper 源码核对（Compose 贝塞尔+mesh）。


- **第十一轮（2026-12-25 凌晨）**：全部移植 PTQFlipper（MIT）——5 文件整库入 app，mode0 走 PtqMode0Reader，含 6 shadow path/bitmapMesh/状态机。

- **第十二轮（2026-12-25 早晨）**：PTQ mode0 章界同动画——`PtqMode0Reader` 引入虚拟邻章页表（上一章末页 / 本章 / 下一章首页），末页前翻与首页后翻先走 PTQ 卷页再切章，音量键与章界边缘点击一致；MuMu 录屏验证前向 11 个 distinct 帧、边缘点击 8 个 distinct 帧。新增根目录 `AGENTS.md` 归档用户产品理念与硬约束。
