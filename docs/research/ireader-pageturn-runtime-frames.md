# iReader 8.7.5.2「仿真翻页」MuMu 运行时逐帧测量

> 采集：2026-12-24 23:05–23:25（UTC+8）· MuMu 安卓模拟器（adb `127.0.0.1:16384`，Android 15，1080×1920，480dpi，1dp=3px）
> 包：`com.chaozh.iReaderFree` v8.7.5.2（`com.zhangyue.ReadComponent.ReadModule.ui.Activity_BookBrowser_TXT`）。未改 app 源码、未提交 git。证据在 `docs/research/ireader-pageturn-runtime/`（下文 markdown 链接相对 `docs/research/`）。
> 相关：[静态分析](ireader-pageturn-static-analysis.md)（`BookEffectMode` → 仿真=1） · 四张用户截图（699×1298，sha256 前缀 2e139eb1 / 9f895980 / bc930a22 / c7f9f61c）

## 0. 结论速览（实现可直接引用的数字）

1. **横向拖拽时折线是严格竖直的直线**：714 条「两页同为空白」的行上，折线 x 的拟合斜率 dx/dy = 0.0000，最大残差 ≤1px（f006/f012/f018/f024 四帧均如此）。折线左侧的旧页**完全不变形**（空白行亮度恒 244）。→ iReader 仿真**不是**我们 `PageCurlWaveRenderer` 那种整页 64×48 正弦波网格。
2. 折线向右是五层结构（f018，t=266.7ms，空白行 y=1000；背景亮度 L=244，旧页字墨 L≈54）：**旧页前脸**（x<256，未变形）→ **折痕暗线 24px**（x=256–279，L 单调降到 133–145，暗 46–54%，随后瞬间回 244）→ **背面平台 126px**（x=280–405，背景 244，镜像旧页字墨 L≈183 → ≈30% 不透明度）→ **阴影槽 258px**（x=406–663，最低 L=154，暗 37%，谷底在带宽 58% 处）→ **新页**（x≥664，阴影直接叠在新页上）。
3. **背面平台宽度随拖拽进度增长**：无平台（f002–f006）→ 24px@83ms → 52@167 → 84@234 → 126@267 → 169@300 → 213@334 → **242@367ms**。拖拽段 **x_fold ≈ x_touch − 56px**（约 70ms 后稳定，±3px），拖拽速度 2.57px/ms 与 `input swipe` 线性速度一致；开头 3 帧滞后（998→934→901→879…）。
4. **时间**（60fps screenrecord）：f002→f032 有画面变化（t=0→**500.2ms**），f033（**517.9ms**）已无折痕/阴影。手势是 350ms 线性 swipe。约 t=350–367ms 抬手后，**折线从 x=25 瞬间跳到 x=264（+239px，向后）**，再用 **133ms**（f025→f032）走完；收尾段**没有背面平台**，折痕也变浅（Lmin 208–209，阴影 171px 起再缩小）。→ 松手不是从当前状态平滑 finish，而是重播了一套较轻的收尾绘制。
5. 斜向/角落拖的折线是**曲线狗耳**（不是直线）：turn2 f035 的 x(y) 为 (895,150)→(108,1600) 再回卷到 (293,1800)；上段斜率 −0.40、中段 −0.84，底部 108→293 反向。角度随进度：f034 平均 −28°（离竖直）→ f035 −23.6° → f036 −16.4° → f037 近 0°。
6. **背面内容是旧页 1:1 水平翻转**：对 f018 / f024 做文本 mask 的尺度感知互相关，最佳 **scale=1.0、dy=0**（远高于其它尺度）；最佳平移给出等效镜像轴 x≈479（f018）/ x≈563（f024）——**不在折痕处**（折痕在 258 / 25），而在页面中部附近。→ 实现上就是「整幅旧页 fliplr 后平移，再裁到可见条带」，不是绕折痕做物理反射，也不是垂直翻转（flipud / rot180 相关性为负）。字墨约 30% 不透明。
7. 四张用户截图（699×1298 窗口）全部被这次三次采集覆盖：**ref1 = 右上角狗耳（turn3 f028）**；**ref2/ref3 = 右下角狗耳早/中期（turn2 f034 / f035）**；**ref4 = 接近全高的大折面（turn1 f012–f018）**。形态同款：镜像背面 + 渐层阴影 + 细折痕。

## 1. 到达阅读页 & 模式确认

- 只用 MuMu：`adb -s 127.0.0.1:16384 …`（没有碰 `Z81QAEZ6222KH`）。当时模拟器停在 Lawnchair 桌面，不是 WelcomeActivity；直接 `monkey -p com.chaozh.iReaderFree -c android.intent.category.LAUNCHER 1` 后即进入 `Activity_BookBrowser_TXT` 阅读页（书：`仙逆 (校对版全本)`，书架/阅读页已是登录/游客可用状态，**不需要登录**）。
- 打开菜单：`input tap 540 960` → 截图里底栏右侧齿轮 → `input tap 946 1825` 进设置 → 点 `input tap 525 1700` 的「仿真翻页 ▸」→ 出现「选择翻页方式」卡片；**「仿真翻页」卡片有选中描边**（第一张，带左下卷起示意图）。剩余卡片：左右覆盖、上下滑动、无动效、…。证据：[crops/mode-selector-evidence.png](ireader-pageturn-runtime/crops/mode-selector-evidence.png)。
- ⚠ 没有 root：`su: inaccessible or not found`，`run-as` 也读不到 `shared_prefs`，所以**没能独立读到 `BookEffectMode=1` 的落盘值**；模式依据是 UI 选中态 + [静态分析](ireader-pageturn-static-analysis.md)「界面文字 仿真翻页 ↔ BookEffectMode=1」。
- 中途 3 次 BACK 退回了书架；`input tap 198 500` 点书封可重新进入阅读页（已确认）。

## 2. 采集方法（可复现）

```powershell
$adb = 'E:\tools\android-sdk\platform-tools\adb.exe'
# 8 秒后台录屏（1080x1920@60fps，位率 20M）；录屏期间用 input swipe 触发
& $adb -s 127.0.0.1:16384 shell screenrecord /sdcard/turn1.mp4 --time-limit 8 --bit-rate 20M --size 1080x1920 --verbose
Start-Sleep 2
& $adb -s 127.0.0.1:16384 shell input swipe 1000 1200 100 1200 350
& $adb -s 127.0.0.1:16384 pull /sdcard/turn1.mp4 turn1.mp4
# PTS：ffmpeg -hide_banner -i turn1.mp4 -vf showinfo -f null -   （从 stderr 取 n / pts_time）
# 解码：ffmpeg -v error -i turn1.mp4 -vsync 0 turn1-frames/f%03d.png
```

- 工具链：ffmpeg 9.0.2 在 `C:/Users/LP-WIN-NXUNE/AppData/Local/ApexToolkit/ffmpeg/bin/ffmpeg.exe`（该目录没有 ffprobe，所以 PTS 用 `showinfo` 取）；`pip install imageio-ffmpeg` 超时（120s）未成功，改用现成 ffmpeg。Pillow/numpy 用 DSH 自带 python。
- **screenrecord 是 VFR**：默认 60fps，只把有变化的帧写进 mp4。`turn1.mp4` 8 秒只记到 **34 帧**（其中 n0 在 PTS 0，n1=1.986567s 起才进入动画）；动画期间相邻帧间隔 16.5–16.9ms（均值 16.67ms），**未见丢帧**。
- 共三组手势（`-s 127.0.0.1:16384 shell input swipe …`）：
  - **turn1（主测量）**：`1000 1200 → 100 1200`，350ms，水平横划；34 帧 / 35 列 CSV。
  - **turn2**：`1040 1750 → 350 850`，500ms，右下角往左上；46 帧（2.1126s→2.8291s，**0.717s**）。
  - **turn3**：`1040 210 → 400 950`，400ms，右上角往左下；40 帧（2.1295s→2.7303s，**0.601s**）。
- 逐帧解码后的**全页帧已删**（版权正文），只保留下列小裁剪、曲线/轮廓 CSV、亮度剖面 CSV 与测量图。全页帧 sha256 仅在此记录备查：f006 `0b8aada0…`、f012 `bc88f6dd…`、f018 `3146b0f8…`、f024 `8e5d7e1c…`、turn2 f035 `e21656f9…`、turn3 f028 `079db931…`。

## 3. 主测量：turn1 水平 350ms（f002 = t 0，PTS 1.986567s）

数据全量：**[fold-track-turn1.csv](ireader-pageturn-runtime/fold-track-turn1.csv)**（31 行，每帧在 y=1000 空白行量）；图：**[fold-track-turn1.png](ireader-pageturn-runtime/fold-track-turn1.png)**。

| 帧 | t_ms | x_fold | 折痕 min L | 背面平台宽 | 阴影宽 | 阴影 min L | 备注 |
|---|---:|---:|---:|---:|---:|---:|---|
| f002 | 0.0 | 998 | 104 | — | — | — | 刚开始，全在右缘外 |
| f006 | 66.6 | 825 | 123 | 0 | ~108* | ~158* | 无白平台，折痕后立刻阴影（*手量） |
| f012 | 166.8 | 515 | 132 | 52 | 207 | 156 | 平台长出来 |
| f016 | 233.5 | 342 | 133 | 84 | 258 | 156 | 阴影宽到顶 |
| f018 | 266.7 | 258 | 133 | 126 | 258 | 154 | 本文主示例 |
| f024 | 366.8 | 25 | 135 | 242 | 258 | 156 | 拖拽末端 |
| f025 | 383.7 | 264 | 208 | — | 171 | 156 | **松手：x 从 25 跳回 264，无平台** |
| f028 | 433.7 | 47 | 208 | — | 169 | 157 | 收尾段 |
| f029 | 450.4 | 0 | 178 | — | 130 | 156 | 折线出屏，只剩阴影 |
| f031 | 483.5 | 0 | 185 | — | 衰减 | 185 | 左缘阴影尾巴 |
| f032 | 500.2 | 0 | 225 | — | 衰减 | 225 | 最后一帧有残影 |

（f033 起无折痕无阴影；f033 PTS 2.504478s，即 t=517.9ms。f004–f024 的 crease_min 稳定 131–135，只有 f002–f003 因为右缘截断是 104/105。）

### 3.1 横向折线 = 直线（不是贝塞尔）

- 取「旧页 O=f001 与新页 N=f034 在同一行都为纯背景」的行，共 **714 行**（y∈[114,1833]）。这些行没有文字干扰，`first pixel <235` 就是折痕起点。
- f006: x(y) 恒 824–825，斜率 **−0.0001**，max|res|=1.0px；f012: 515，斜率 0.0000；f018: 258，0.0000；f024: 25，0.0000。→ **全高一条竖直直线**，无波纹、无弧度。
- 旧页前脸在 x<x_fold 内**没有任何扭曲/位移**：空白行 L 恒 244，文字边缘仍在原位（对比 f001）。也就是说没有整页 mesh 变形。

### 3.2 条带亮度剖面（f018, y=1000，x=240..700）

图：**[band-profile-turn1-f018.png](ireader-pageturn-runtime/band-profile-turn1-f018.png)**；3 个代表帧的 4px 采样：**[band-profiles.csv](ireader-pageturn-runtime/band-profiles.csv)**。

- 背景 L=244（两面相同，阅读主题米白）。旧页全黑字的最暗 L≈54（所以下文的「墨色比例」以 (244−L)/(244−54) 计）。
- 折痕（f018）：x=256 起 244→223→203→185→165→145→**133**（x≈277）→ x=280 直接 **244**。宽 24px，右侧是硬边。f012 同样：516:227 → 536:132 → 540:244。
- 背面平台（f018）：x=280–405，纯 L=244 底；镜像字最深 L≈183–186。→ 字墨 ≈ (244−183)/190 ≈ **0.32**。字不是齐平灰块，笔划边缘仍在（说明是 alpha 叠的位图，不是重新渲染的字）。
- 阴影（f018）：x=406–663，**258px**；从 244 开始，x=555 处最低 **L=154**（244→154 = 暗 36.9%），再回到 244。最低点距起点 149px ≈ 58%。剖面（f024，每 8px）：`243,241,237,235,232,230,227,224,221,217,214,210,208,204,199,190,183,175,168,161,156,161,168,175,181,188,195,202,208,215,221,228,234,241`（宽 258px，min 156）。
- 阴影宽度：f007 129 → f015 254 → **f016 起稳定 258**，f016–f024 一直 257–259。谷底位置也稳定在 58%。
- 阴影与新页关系：新页正文只在 x≥阴影起点才出现（x<shadow_start 看不到新页字），阴影叠在新页上 → 阴影起点 = 新页可见起点。

### 3.3 背面平台宽度 / 折痕位置 vs 时间（拿来拟合动画）

`fold-track-turn1.csv` 全量；下面摘录（t 相对 f002）：

```
t_ms:        83.4 100.1 116.8 133.4 149.9 166.8 183.4 200.1 216.9 233.5 250.2 266.7 283.6 300.1 317.0 333.8 350.4 366.8
x_fold:       737   684   643   600   556   515   471   427   386   342   301   258   214   173   126    83    71    25
plateau_px:    24    36    41    44    48    52    59    63    65    84   105   126   148   169   192   213   219   242
shadow_px:    129   142   157   173   191   207   221   237   254   258   257   258   258   257   257   259   258   258
```

- **跟手公式**：`input swipe` 从 1000 线性走到 100（2.571px/ms）。将 `x_fold(t)` 与 `x_touch(t)=1000−2.571·t` 比：t≥66ms 起 `x_fold ≈ x_touch − 56px`（166.8ms 预测 571−56=515 vs 实测 515；250.2ms 预测 357−56=301 vs 301；333.8ms 预测 142−56=86 vs 83）。头 3 帧滞后：t=0 差 2px、16.8ms 差 23px、33.4 差 13px、50 差 −8px（已追平）、66.6 差 −4px，然后稳定 −56±3。→ 可理解为 **finger 位 = 折痕前缘（≈平台末端/阴影起点）附近**，折痕在其左侧 56px；前 50ms 有一次短促的跟随弹簧/阈值。
- **速度**：拖拽段 d(x_fold)/dt ≈ −2.57px/ms（= 输入速度）；f007→f024 平均 (~(737−25)/(366.8−83.4)) = −2.51 px/ms。
- 完全 60fps：t=0→500.2ms，之后 17.7ms 到干净（f033）。总可见 0.5s（不是固定 420ms）。
- **松手段**：t=350.4 时 x=71；t=366.8 时 25；t=383.7 时 264（骤回 239px）；然后 264→203→132→47→0（t=383.7→450.4，**66.7ms** 走完 264px，≈3.96px/ms）；阴影从 171→169→130 然后尾迹到 500ms。等于「抬手后的 finish 动画把折痕重置到 ~264 再扫完」，并在整个收尾段不画白色背面平台（折痕 min 208，比拖拽时的 133 浅）。**复刻时必须把「拖拽 / 松手 finish」当两套状态**，不能直接对 x_fold 做连续插值。

### 3.4 背面是旧页 1:1 水平镜像（不是局部反射）

- 视觉：「会 都 纹 皱 的 …」从右往左读；对照旧页该行「…脸上的皱纹都会」。放大图：[crops/ghost-zoom-f018.png](ireader-pageturn-runtime/crops/ghost-zoom-f018.png)，同区旧页：[crops/oldpage-same-region-f001.png](ireader-pageturn-runtime/crops/oldpage-same-region-f001.png)。
- 定量（`match_ghost_scale.py`）：高反差文本 mask 对「fliplr(旧页)」在 s∈{0.4…1.1} 做 FFT 互相关；f018 和 f024 的峰值都落在 **s=1.0、dy=0**。最佳水平平移换算出的镜像轴：f018 x≈**479**；f024 x≈**563**。折痕分别是 258 / 25 → **镜像轴不是折痕，也不是固定 x=540**，会随进度漂移（可理解为背面层整体等比镜像后，随卷动平移）。0.9×/1.1× 的峰值只有 1.0× 的 65%/73% → 1:1 明确。
- 不是垂直镜像：flipud / rot180 相关系数为负（−0.047/−0.046），fliplr 峰值 0.27（未归一化尺度）；同坐标直接 corr 低是因为平移，做了平移搜索后峰值很强。
- 对角线（turn2/turn3）的背面字是「斜着/倒着」的，与沿对角折轴的反射一致；**具体矩阵没解**（时间不够），别写死。

## 4. 斜向/角落：狗耳是**曲线**（turn2 主例）

- turn2 从右下角 (1040,1750) 拖到 (350,850)，500ms。**整个拖拽期都在跟手（但变化很慢）**：相对旧页的 mean|Δ| 从 f002 的 1.18 缓升到 f030 的 5.75；松手前后（t_rel≈434→500ms）跳到 19→31，f035 后快速收尾，f045（t_rel≈717ms）回到新页 0。
- turn2 f035（PTS 2.662678s，t_rel≈550ms）折痕轮廓（x(y)，650 行全量见 **[crease-contour-turn2-f035.csv](ireader-pageturn-runtime/crease-contour-turn2-f035.csv)**；图 **[diagonal-crease-contour-turn2-f035.png](ireader-pageturn-runtime/diagonal-crease-contour-turn2-f035.png)**）：

| y | 150 | 250 | 400 | 500 | 650 | 750 | 1000 | 1100 | 1250 | 1350 | 1600 | 1700 | 1750 | 1800 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| x | 895 | 860 | 805 | 765 | 713 | 676 | 536 | 452 | 326 | 242 | 108 | 228 | 285 | 293 |

- 轮廓**整体从右上往左下弯**：上段 dx/dy≈−0.40（y150→750）；中段 750→1350 约 −0.84；到 y≈1600 的 x=108 后**反向**，y1700→1800 x=228→293，这是右下角翻起来的狗耳（corner lift/回卷）。→ 不是单直线，也不是我们 wave 的列曲线。做拟合可以用这张 650 点轮廓的归一化副本（x/1080, y/1920）。
- 角度随进度变化：f034 线性拟合 −28.2°（离竖直）、f035 −23.6°、f036 −16.4°、f037 −1.4°、f038 −4.9°、f039 −0.9° → 起手更斜、收尾转正。之后 f040 起已完成（screenrecord 到新页静止）。f034–f036 线性拟合的 med|res|=1.7–4.3px，正是因为曲线；所以这些角度只作趋势。
- turn3（右上角 (1040,210)→(400,950)，400ms）：变化从 f002 2.1295s 到 f038 2.7303s（0.601s）；f027–f036 加速，f038 完成。形态 = 右上狗耳（f028：出现在顶部 y≈20–640，x≈300–860 的卷曲角）。
- 三种手势都能起卷（水平中段、右下角、右上角）。未测：从左侧/左下（前进方向的其它角）、退页方向（prev）、横屏双页（静态分析说仿真会 toast 拒绝）。

## 5. 四张用户截图 = 哪几个状态

附件原图 699×1298（含窗口 chrome），约 ×0.647 的窗口缩放；下面位移换算回 1080×1920 应÷0.647（如 258px→~167px、24px→~16px）。没有做像素级差异（书内容/字体/进度不同），只做**形态对照**：

| 用户图 sha 前缀 | 观察到的形态 | 本次采集的对应帧 |
|---|---|---|
| `2e139eb1…` | 右上角大卷边（狗耳），背面斜倒的镜像字，右侧宽阴影 | turn3 `f028`（PTS 2.562889s）→ [crops/turn3-f028-topcorner.png](ireader-pageturn-runtime/crops/turn3-f028-topcorner.png) |
| `9f895980…` | 右下角小三角狗耳早期 | turn2 `f034`（2.645967s）→ 形态同 turn2 f035 更早；[crops/turn2-f035-corner.png](ireader-pageturn-runtime/crops/turn2-f035-corner.png) 是稍晚 |
| `bc930a22…` | 右下角中等狗耳、背面字 | turn2 `f035`（2.662678s）→ [crops/turn2-f035-corner.png](ireader-pageturn-runtime/crops/turn2-f035-corner.png) |
| `c7f9f61c…` | 接近全高的大折面、折痕微斜、宽背面带 | turn1 `f012`–`f018`（2.153–2.253s）→ [crops/turn1-f018-fold.png](ireader-pageturn-runtime/crops/turn1-f018-fold.png) |

结论：用户四张不是另一种效果，正是 **iReader 原生仿真** 在「角落拖 / 中段横拖」不同阶段的快照；我们当前 MIT wave 之所以看着不像，是几何/图层根本不同（见下）。

## 6. 与当前 MIT PageCurlWave 的差距（代码在 `apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PageCurlWave.kt`）

| 维度 | iReader 8.7.5.2 实测 | 我们 `PageCurlWaveRenderer`（[L22](../../apps/android/app/src/main/kotlin/app/stackview/reader/ui/prototype/PageCurlWave.kt#L22)） |
|---|---|---|
| 形变对象 | **仅折线右侧的折带**；旧页前脸逐像素不动（714 行斜率 0） | 整页 64×48 `drawBitmapMesh`，`depth=a*(sin(π/0.60*(u−t))+1.1)`，列弯曲+透视（L56–70） |
| 折线 | 横拖=全高竖直直线；角拖=曲线狗耳（CSV） | 没有折线概念，只有正弦列 `columnX` |
| 振幅 | 无 | `0.08·2.25 = 0.18W` 的正弦振幅（`peakAmplitude` L23/76） |
| 背面 | **旧页 1:1 水平翻转、~30% 墨色的镜像字**，占一条可见平台（0→242px） | **没有 backface**（只 `drawBitmapMesh(sheet)`） |
| 折痕 | 24px 渐变暗线，Lmin 132–145（暗 46–54%） | 没有 crease 线，只有 `brightness=255−z*90` 列亮度 |
| 阴影 | **258px 双斜面槽**，min L=154–156（36–37% 暗），谷底 58%，渐层叠在**新页**上 | 22dp `LinearGradient` 黑 alpha ≤0.25，从 `edge` 向右，宽度只有 66px@3x（L106–109） |
| 新页 | 折线（阴影起点）一出现就是**未变形的新页**，旧页前脸未变形 | 只画旧 sheet 的 mesh；新页由外部渲染 |
| 时间 | 60fps 实测：拖拽跟手（x_fold=touch−56），松手重置再 133ms 收尾；总 500ms | 由外部 `progress` 0..1 驱动；无「拖拽 / 松手」两态 |
| 触发 | 任何方向/角：中段横拖=直线；右下/右上=狗耳曲线 | 按 progress 给的全局波 |

**口径建议**：在文档/对比里当前 0 号「仿真翻页」改称「MIT PageCurl wave（approximation）」或按下面重写成 iReader 的 folded-sheet + backface，不要声称与掌阅一致。

## 7. 如果要 iReader 级仿真：建议的绘制顺序与参数（1080×1920，1dp=3px）

从后到前：**新页位图**（整张）→ **旧页前脸**（`0..x_fold`，未变形）→ **背面镜像条带**（可见范围从折痕后到阴影起点；旧页 `fliplr` 1:1 后平移，墨色 ≈30% 不透明）→ **折痕暗线**（24px=8dp，向折线方向渐变到 L≈0.54×bg，折线处硬切）→ **阴影**（258px=86dp，双斜面，min 0.63×bg，谷底 58% 处，叠在新页上）。

- 横拖：`x_fold(t) = clamp(x_touch(t) − 56, 0, W)`（56px=18.7dp）；实测 66ms 后 ±3px。前 50ms 可用一个 ~50ms 的 follow spring 复现滞后。
- 折痕线宽 24px=8dp；阴影 258px=86dp；背面平台宽度按 §3.3 表（0→242px 随进度；或者近似：`plateau ≈ 242 * smoothstep(progress)` 无实测曲线，建议直接用表）。
- 阴影剖面与平台/折痕的数值都已有 CSV，可直接把归一化采样做成 `LinearGradient` stops（f024 那条：起点 243 → 44% 处 199 → 58% 处 156 → 100% 处 241）。
- 松手（当拖到接近完成）：**重置**为 `x_fold≈264`，用 ~133ms 的快速扫完（266→0 用 67ms），新一段**不要画背面平台**，折痕浅（Lmin≈208，0.85×bg），阴影从 171px 缩到 0；阴影尾迹到 500ms。
- 角拖：需要 **曲线狗耳**（不能拿直线糊）；可用 turn2 f035 的 650 点轮廓归一化模板；还需按拖拽方向旋转/镜像（未解解析式）。最低限度的「像」：横拖用竖直线+狗耳角（右下/右上各一）；纯水平中段可以不做狗耳。
- 反面：我们现有 `PageCurlWave` 的 64×48/18%幅/22dp/25% alpha 整套数字都跟 iReader 无关，别当实测规格引用。

## 8. 证据清单（本目录）

- 图：`fold-track-turn1.png`（x_fold & 带宽 vs 时间）；`band-profile-turn1-f018.png`（f018 的亮度剖面 + 五层标注）；`diagonal-crease-contour-turn2-f035.png`（狗耳 x(y) 轮廓）。
- 小裁剪（全页帧已删）：`crops/turn1-f012-fold.png`、`crops/turn1-f018-fold.png`、`crops/turn1-f024-fold.png`、`crops/turn1-f012-band-profile.png`、`crops/turn1-f024-band-profile.png`、`crops/turn2-f035-corner.png`、`crops/turn3-f028-topcorner.png`、`crops/ghost-zoom-f018.png`、`crops/oldpage-same-region-f001.png`、`crops/mode-selector-evidence.png`。
- 数据：`fold-track-turn1.csv`（31 帧 x_fold/折痕/平台/阴影）；`band-profiles.csv`（f012/f018/f024 y=1000 的 4px 亮度采样）；`crease-contour-turn2-f035.csv`（650 行 x(y)）；`turn1-pts.csv`/`turn2-pts.csv`/`turn3-pts.csv`（ffmpeg showinfo 原始 PTS）。
- 脚本：`final_metrics.py`（→ fold-track CSV）、`make_charts.py`（三图）、`verify_mirror.py` / `match_ghost_scale.py`（镜像验证）、`analyze_bands.py`（斜率/条带）等，均在 `ireader-pageturn-runtime/scripts/`（依赖已删的全页帧，复现需按 §2 重新解码）。

## 9. 限制与未解决

- 无 root → 未能直接读 `BookEffectMode`；模式由 UI 选中态 + 静态分析确认。
- 单一本书、单一主题/字号（默认米白背景 L=244）；绝对 L 值与像素尺寸依赖主题/字号/dpi，**比例**可迁移。
- 60fps 采样 ±16.7ms；`input swipe` 的按键时间与录屏 PTS 起点有 ≤1 帧误差；松手时刻（350–367ms）是由 x 跳变反推的，不是事件时间戳。
- 斜向折线只有 f035 一帧（plus f034/36 大致）的轮廓；没有做参数化造型（狗耳贝塞尔控制点）拟合；对角场景下的**背面反射矩阵**没解（只视觉确认斜倒镜像）。未测 prev 方向、横屏、不同字号/主题、快速 fling（<200ms）。
- 用户 4 图没有像素 diff（内容/版式不同），只做形态阶段对照。