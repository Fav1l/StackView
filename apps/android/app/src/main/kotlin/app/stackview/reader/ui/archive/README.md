# ui/archive · 历史留档

此目录是**留档不接 UI** 的历史卷页 renderer（AGENTS §2.7「留档与退役的区别」）：

- `PageCurlWave.kt` — MIT GoogleCurl 正弦波（M1 mode 0 旧引擎，已被 `feature/reader/text/PtqPageTurn.kt` 全量移植替代）
- `PageCurlCylinder.kt` — 圆柱 drawBitmapMesh 卷页（按掌阅 native 公式逆向复刻，历史探索）
- `PageCurlBezier.kt` — 贝塞尔卷页（历史候选）

包名已从 `ui.prototype` 改为 `ui.archive` 以退出主源码路径；这些文件不参与任何 UI 路径，
仅作为设计溯源留档。许可见 [docs/licenses/](../../../../../../../../../../../docs/licenses/)。
