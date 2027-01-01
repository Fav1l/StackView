# StackView V2 · 本地路线与门禁

> 只本地 Git 提交；旧 `main` 保持在 `a0ecdfb` 与归档远程 `archive` 不动。每阶段通过 Gate 后提交并打本地 tag，绝不 push。

## V2-0 基线与真源
- orphan `next` 根提交（含上一轮 P0）；`archive` remote 禁用推送。
- 新文档 `docs/v2/*`；旧 roadmap 归档到 `docs/archive/roadmap-pre-v2.md`，`docs/roadmap.md` 仅作指针。
- Gate：docs 链接 0 坏；旧分支/远程未变。

## V2-A 设计系统与组件
- 单一 token 源生成 Compose/Rust；对比度测试；`ui/theme/Theme.kt` 接入 tokens；`ui/kit` 组件；图标统一；feature 层 0 裸色/裸字号。
- Gate：生成一致性脚本、单测、构建、lint、411dp 预览截图。

## V2-B Android 壳层与发现/书架/我的
- 三主页面重做；删除所有“建设中”假入口；首页 LazyColumn；状态体系；来源/笔记/我的接真实数据；双轨文案与行为对齐。
- Gate：AVD 流程、空/错/离线截图、UIA 标签/48dp、冷启动 skipped frames ≤8、首页滚动 janky <5%。

## V2-C 阅读器
- 共享 ReaderChrome；文本控件重排 + 选区手柄/工具条；TOC 搜索；漫画 chrome/目录；PTQ/跨章/长条回归。
- Gate：PTQ 跨章中帧、选区拖动中帧、字体 100/150/200% 截图、TalkBack 主路径、翻页 p95 ≤16.7ms。

## V2-D Windows 对齐
- tokens/壳层/书架/双阅读器与 Android 同语言；`Screen::Discovery` 真正接入在线双轨；UIA/键盘全路径。
- 性能：峰值 WS ≤100MB、空闲 ≤70MB、长条漫滚动 p95 ≤16.7ms；自测 20/20+；100/150/200% DPI 截图。

## V2-E 固化
- 证据与自检脚本、README/AGENTS/CHANGELOG 同步、APK 与 Windows release 本地构建；所有验证命令实跑并记录。未过项诚实列在 README。

## 明确不做
不改 GitHub、不 push、不换包名/品牌、不绕过登录付费 DRM、不做云同步/听书/自动翻页、不新增未经实测的数据源。
