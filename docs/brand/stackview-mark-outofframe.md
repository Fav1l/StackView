# 栈View / StackView 新标草稿：「出格 OUT OF FRAME」

> **后续（2026-12-24 23:50）：用户从 A–F 中选择了 A「破格 OFF-GRID」，本「出格 OUT OF FRAME」未被采用。** App 已换回 A；本文件保留为候选历史。

> 状态：**原创候选草稿（2026-12-24 22:50，lead）· 待用户最终确认，不是终稿**。
> 已替换 App 内旧「偏转 DEFLECT」与 Android 启动图标前景；旧平台标识文档与品牌板保留为历史。未使用掌阅（iReader）的 logo / 商标 / 素材。

## 为什么换

- 用户对白底 UI 里旧的「偏转 DEFLECT」提出质疑（黑方块 + 橙菱形，纸色空位在白底上几乎消失）。
- 用户原话：**“自己设计呗”**——不是复制掌阅的商标，而是自己设计一个能站在白底上的原创标。
- 旧「偏转」几何与品牌板仍在 [stackview-platform-identity.md](stackview-platform-identity.md) 作历史；本文件是当前 App 实际使用的标志。

## 概念

**「出格 OUT OF FRAME」**：一个墨线圆角框 = View / 视野；橙块从框里滑出、压住右下角 = 下一层；琥珀色回声落后一步。

- 不指代书、页、文字、漫画、音频或视频中的任何一种；可在漫画 + 小说双内容里通用。
- 比旧标更轻：框是线不是大黑块，白底上第一眼有「框 + 橙块」的记忆点，小尺寸也能读。
- 跟 iReader 的线性图标语言有气质上的接近（克制、无渐变、少色），但几何是原创的，不照抄其商标。

![出格 OUT OF FRAME 标（512px 预览）](../assets/stackview-mark-outofframe.png)

## 256 网格精确几何

| 构件 | x / y / 宽 / 高 | 圆角 | 颜色 |
|---|---|---|---|
| 墨线圆框（View） | 39 / 39 / 154 / 154，描边 17 | 37 | 墨 `#191C19` |
| 琥珀回声 | 119 / 119 / 78 / 78 | 19 | 琥珀 `#EBA24E` |
| 朱红主块 | 107 / 107 / 79 / 79 | 20 | 朱 `#D95C36` |

- 层序：墨框 → 琥珀回声 → 朱块（朱在上）；框线被橙块压住右下角。
- 图形边界约 x 30.5–197、y 30.5–197（含 17 描边外扩 8.5），在 256 网格内留白均匀。
- 深底变体：墨框改为 `#FBF8F2`；朱 / 琥珀不变。
- 无渐变、无阴影、无外发光；只有一个线框 + 两个实心圆角方块。

## 已接入

- **App 书架头**：`apps/android/app/src/main/kotlin/app/stackview/reader/ui/DeflectMark.kt` 里的 `StackViewMark()`（标题 38dp）。函数文件名仍是历史名，实现已是新标。
- **Android 自适应启动图标**：`apps/android/app/src/main/res/drawable/ic_launcher_foreground.xml`（深墨底 `#191C19`，纸白线框 + 橙块 + 琥珀）；`mipmap-anydpi-v26/ic_launcher*.xml` 引用同一前景，无需改。
- 画布缩放：108dp viewport，group translate 9.2 / scale 0.38；bound 24–84dp，落在 66dp 安全区内。
- **Windows 未同步**（仍为旧标），已列入本轮之后的 Windows 同步缺口；不称双端已换。

## 验收

- 白底 `#F7F7F7`：墨线框清楚，橙块 + 琥珀回声可辨；不依赖纸色空位。
- 截图：MuMu 1080×1920 书架（[stackview-android-library.png](../assets/stackview-android-library.png)）。
- 改动前旧标截图为历史文件（不在此复述）。

## 仍未定

- 用户尚未确认此标是否作为最终 logo；当前称「候选」。
- 未做商标近似检索；字标「栈View」仍是系统字形方向稿，非最终定制字形。
- 旧「偏转 DEFLECT」文档状态：由本文件在 2026-12-24 晚取代，保留为历史备选。
