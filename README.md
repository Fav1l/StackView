# 栈View · StackView

> 一个 **flash、lite、低占用、好看、好用** 的原生小说阅读器。Windows 与 Android 双端，本地优先，支持导入开源阅读书源与独立的异次元图源轨。

**当前状态（2026-12-24）：刚完成从漫画阅读器到小说阅读器的重大转向。** 设计、源契约、品牌与核心模块已重评估；**还不是可用的小说阅读器**。Android 原型已上真机验证：继续读、换章、字号、本地 TXT 导入；Windows 原型已验证书架与正文阅读器。网络书源规则执行、EPUB/DOCX、SQLite 持久化尚未实现。

## 现在能看到的（原型，不是完成品）

- **Android 小说原型**：书脊式书架、继续读卡（章 + 位置）、正文阅读器（字号 3 档、上一章/下一章）、书源双轨页。**真实本地 TXT 导入**：系统文件选择器 → JNI → Rust（编码 / 章节切分）→ 书架与正文。魅族 17 实测通过。
- **Windows 小说原型**：新「页栈」主标、3 本小说书架、正文阅读器（滚轮 / 方向键 / 空格 / Esc 返回，左上可点返回）。
- **共享 Rust 内核**：两种书源/图源方言的解析、归一化、静态能力分级；TXT 编码识别、章节切分与字符偏移；26 项单测。
- **未做且不假装已做**：规则执行（CSS/XPath/JSONPath）、JS 沙箱、联网搜索/详情/目录、EPUB/DOCX、SQLite 持久化（当前进度在内存）、图源阅读器、主题/行距等排版设置。

![Android 小说书架（魅族 17）](docs/assets/stackview-android-library.png)

![Android 小说阅读器：第二章 旧信](docs/assets/stackview-android-reader.png)

![Android 本地 TXT 导入成功（3 章 · UTF-8）](docs/assets/stackview-android-imported.png)

![Android 书源双轨与能力报告](docs/assets/stackview-android-sources.png)

![Windows 小说阅读器](docs/assets/stackview-windows-reader.png)

更多证据：[Windows 书架](docs/assets/stackview-windows-library.png) · [Android 导入书阅读](docs/assets/stackview-android-import-reader.png) · [Android 改字号/滚动](docs/assets/stackview-android-reader-scrolled.png) · [Android 第三章](docs/assets/stackview-android-reader-chapter3.png) · [Android 返回后 67%](docs/assets/stackview-android-library-after.png) · [品牌板](docs/assets/stackview-brand-board.png)。

## 重新评估后的决定

完整决定见 [ADR-0002](docs/adr/0002-stackview-novel-pivot.md)。

- **名称与品牌**：栈View / StackView；第三轮选定 **01 页栈 PAGE STACK**（三张错位书页 + 纸白正文行 + 唯一朱红当前行 + 琥珀后页）。旧 D「破格」的漫画分格不再使用；E「页签」只作辅助。详见 [品牌身份](docs/brand/stackview-identity.md) 与 [品牌板](docs/assets/stackview-brand-board.png)。
- **保留**：Rust 共享内核 + Windows 原生 Win32/Direct2D/DirectWrite + Android Kotlin/Compose；暖纸/墨/朱的视觉底座；设计系统色彩与无障碍基础。
- **归档**：漫画版功能规范、体验宪章、源契约、第二轮品牌决定已加归档标记；不再按它们实现。旧漫画截图留在目录里仅作历史。
- **书源与图源分轨**：开源阅读/喵公子系 BookSource 是小说文本轨（`Text`）；**异次元是漫画平台，848 条是图源（`Image`），永不进入小说搜索**。两套 JSON 方言归一后共享 slot。
- **能力报告先于启用**：导入成功 ≠ 可联网。实证样本的静态审计：开源阅读 22 条（4 条声明式候选 / 17 条含脚本 / 1 条登录）；异次元 848 条（413 / 384 / 20 / 31 条规则不完整）。均为静态审计，**未联网实测**。

## 源生态实证（一句话版）

| 生态 | 样本 | 结论 |
|---|---|---|
| 开源阅读 BookSource | 22 条，全部 Text | 嵌套 rule 结构；17 条含 `@js:`/`java.*`；只有 4 条纯声明式候选 |
| 异次元图源 | 848 条（Base64→zlib 后 JSON） | 扁平 rule 结构；**漫画图源**；413 条声明式候选；不能当小说书源 |
| 轻悦时光 qysg | README / 仓库 | `async function search/info/chapter/content` 的 JS + WebView 引擎，**不与 BookSource 同源**，首版不承诺兼容 |
| 喵公子版 | 公开早期 fork 的 `BookSource.ets` | 同一 BookSource 基线 + `jsLib/loginCheckJs/ruleReview` 等扩展；主仓已闭源只发 HAP |
| 开源阅读官方 | github.com/gedoor/legado | 仓库仅剩 2026-05-27 侵权公告；不能作为代码来源 |

证据与复现：[源格式实证研究](docs/research/source-format-study.md) · [统计输出](docs/research/source-probe-output.txt) · [样本说明](docs/samples/README.md) · [双源契约 v2](docs/research/source-contract-v2.md)。

## 快速验证

```powershell
# 共享内核：26 项单测
cargo test -p stackview-core

# 用本地下载的演示样本复跑源审计（见 docs/samples/README.md）
cargo run -p stackview-core --example source_probe -- docs/samples/yuedu-shuyuan.json docs/samples/yiciyuan-74.json

# Windows 原型 Release
cargo build --release -p stackview-windows
.\target\release\StackView.exe

# Android（JDK17 + Android SDK；JNI 见下）
cd apps/android
.\gradlew.bat :app:assembleDebug
```

Android JNI 交叉编译（需要 NDK；本机 NDK 30.0.16248370）：

```powershell
$env:ANDROID_NDK_HOME = "<SDK>\ndk\30.0.16248370"
cargo ndk -t arm64-v8a -t x86_64 -P 24 -o apps/android/app/src/main/jniLibs build --release -p stackview-jni
```

## 文档地图

- [ADR-0002：小说转向与双轨源](docs/adr/0002-stackview-novel-pivot.md) · [ADR-0001 技术栈（仍有效）](docs/adr/0001-native-dual-platform.md)
- [源格式实证研究](docs/research/source-format-study.md) · [双源契约 v2](docs/research/source-contract-v2.md)
- [小说体验宪章](docs/product/novel-experience-charter.md) · [小说排版与阅读视觉规范](docs/product/novel-typography.md)
- [StackView 品牌身份](docs/brand/stackview-identity.md) · [品牌板 PNG](docs/assets/stackview-brand-board.png)
- [路线图](docs/roadmap.md)
- 归档（漫画版，仅历史）：`functional-spec.md`、`experience-charter.md`、`brand-direction.md`、`source-contract.md`、旧品牌 A–E。

## 仓库结构

```text
apps/windows/           Rust + Win32 / Direct2D / DirectWrite；当前小说阅读器原型
apps/android/           Kotlin + Jetpack Compose；当前小说原型 + 真 TXT 导入
crates/stackview-core/  共享内核：sources（双方言解析/归一化/能力报告）、local_import（TXT）、design_tokens、library_model、legacy image_transform
crates/stackview-jni/   Android 薄 JNI 桥（appId / coreVersion / importTxt）
docs/                   ADR、研究、产品、品牌、截图
tools/                  开发/取证脚本（source_probe、截图、图标生成；不进入发布物）
```

## 产品硬约束（继续生效）

1. **小说优先，文字本位**：不做漫画封面墙/双页/图片预读；源失败不清书架、不丢进度。
2. **书源 / 图源分轨**：Image 永不进入小说搜索与书架数据流；不把 848 条图源默认启用。
3. **原生无 WebView**：Win32/Direct2D/DirectWrite 与 Compose；规则执行如做 JS，只能沙箱内，不允许宿主逃逸。
4. **不虚报兼容**：静态候选不是在线可用；每个源需能力报告 + `live_tested` 结果；不绕过登录/付费/DRM/验证码。
5. **版权**：不分发受版权保护的书籍正文/图片；不整包分发第三方源清单；本地导入只处理用户自己的文件。
6. **低占用要继续量**：Windows M0 空闲 115.6MB 未达 80MB；改版没有改变这个事实。

---

内部开发阶段，尚未选择开源许可证；依赖各自遵循其许可证。
