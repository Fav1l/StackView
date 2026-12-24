# 霞鹜文楷 轻便版（LXGW WenKai Lite）· 字体许可与来源

> 记录日期：2026-12-24 · 用途：StackView / 栈View Android 原型内置正文字体

## 来源

- 上游仓库：<https://github.com/lxgw/LxgwWenKai-Lite>
- 克隆提交：`58ce34f64a3a10713ca43401eba1b65a22bc09e4`（2026-12-20 18:49:54 +0800）
- 文件：`fonts/TTF/LXGWWenKaiLite-Regular.ttf`（完整版：<https://github.com/lxgw/LxgwWenKai>；作者为与 Klee One 合并的西文字体见 LXGW Bright，本项目未使用）
- 下载方式：官方 raw 文件，未修改、未裁剪、未改名；完整字节长度 **13,949,472 B**。
- SHA-256：`f799a538a3355877e597a0ae04050e897932c9ae7689eb9227c2953c5dd549ea`
- 授权：**SIL Open Font License 1.1**（OFL 1.1）；源自 FONTWORKS Klee One 衍生。

## 许可文件

- 完整 OFL 全文：[LXGWWenKai-Lite-OFL.txt](LXGWWenKai-Lite-OFL.txt)
- APK 内副本：`apps/android/app/src/main/assets/licenses/LXGWWenKai-Lite-OFL.txt`
- Android 字体资源：`apps/android/app/src/main/res/font/lxgw_wenkai_lite_regular.ttf`

## OFL 约束（摘要，不替代原文）

- 可以自由传播、安装、嵌入 App 与再分发；**再分发时必须附带 OFL.txt 全文**。
- 不得单独出售字体文件。
- 保留字体名称为「霞鹜」「霞鶩」「落霞孤鹜」「落霞孤鶩」「LXGW」；未经作者书面授权，衍生字体不得使用这些名称，也不得以作者名义宣传。
- 本项目仅原样嵌入使用，未制作衍生字体。若以后需要裁剪 / 字符子集 / 改字形，须先处理保留名称与授权要求，不能直接改名发布。

## 体量与决策

- Android Debug APK：加入字体前约 18.42 MB → 加入后约 27.05 MB（AAPT 压缩后的实际安装包差约 +8.6 MB；TTF 原文件 13.95 MB）。
- 这是为了回应用户偏好「喜欢掌阅所示的开源字体霞鹜文楷」做出的取舍；仍保留系统宋/黑切换。如果之后更看重安装包体积，可将它改为用户按需下载的可选字体包（尚未实现）。
- 目前 Windows 原型还未内嵌文楷（DirectWrite 自定义字体集合接入待做），Windows 仍走系统字体；不把 Android 已内置说成双端已内置。

## 引用

- 霞鹜文楷主仓：<https://github.com/lxgw/LxgwWenKai>
- 轻便版仓库：<https://github.com/lxgw/LxgwWenKai-Lite>
- OFL 1.1：<https://openfontlicense.org/open-font-license-official-text/>
