# iReader 8.7.5.2「仿真翻页」运行时追加测量（Round 2）

> 2026-12-24 23:46–23:58（UTC+8）· MuMu 127.0.0.1:16384 · Android 15 · 1080×1920 / 480dpi · com.chaozh.iReaderFree 8.7.5.2
> 前篇：[ireader-pageturn-runtime-frames.md](ireader-pageturn-runtime-frames.md)。数据/图在 `docs/research/ireader-pageturn-runtime/`（下称 runtime/）。未改 app、未提交。

**重要过程**：开始时 MuMu 前台是 StackView（app.stackview.reader）；我只用 `monkey -p com.chaozh.iReaderFree` 切回 iReader，没有对 StackView 做任何点击。iReader 回到阅读页（0.01%）。本轮多次翻页后仍在阅读页。**不要用 >1.5s 的 `input swipe` 做阈值实验：2000ms 的 3 条被 iReader 长按选字弹菜单污染（r2-threshold.csv 的 valid 列标 INVALID_longpress），已作废。**

## 0. 速览（可抄进实现）

- **tap 右区（950,1000）自动翻页：总时长 ≈0.25s（249.5ms；首变 1.9881→末变 2.2376s）**，比 drag 的 0.5s 短一半；x(t) 是两段：0–83ms x 987→225（加速），83–100ms 复位 225→280，100–150ms 280→0（近线性，R²=0.968）；150–233ms 只有阴影淡出。→ 不要再用 420ms。
- **松手 finish 段（turn1，原数据复算）：x 264→0 用 66.7ms，近纯线性 R²=0.992**；之后 ~50ms 阴影渐散，到 517.9ms 干净。不是 cubic。建议 token：drag 跟手 + release 66.7ms 线性 (264→0) + 50ms 尾迹。
- **RELEASE THRESHOLD：400ms 线性横划从 (1000,1200) 到 end_x 50..950（D=50..950px，4.6%..88%W）全部 COMPLETE，无一 CANCEL** → 正常速度下没有「拖不够就回弹」的距离阈值（或阈值≤50px，已落进 tap 区）。唯一 CANCEL 是 **50ms 超快合成 swipe**：D≤200px 不翻（2 次），D≥300px 才翻（4 次）；80ms 200px 已翻 → 结果 = f(位移, 时长)，偏速度/采样，不是一个固定距离比。详见 §1。
- **ZONE**：从 x=1000 的 3 个 y 开始横划都是**笔直竖直折线**（middle、bottom 逐行 slope=0.0000；top 单列全高，非狗耳）。但起步折线 x 不同：middle 988 / top 881 / bottom 544 → zone 改变的是初始 anchor 几何（起始 D），不是曲线形态。狗耳（曲线）只在斜向角拖出现（前篇 turn2/turn3）。

## 1. RELEASE THRESHOLD（r2-threshold.csv，29 条）

方法：每次 `input swipe 1000 1200 <end_x> 1200 <dur>` → 等 1.0s → `screencap` 比较前后整屏 mean|ΔL|（>2=COMPLETE，<0.5=CANCEL），并人工抽检页面百分比。CSV 列：epoch,end_x,duration_ms,result,mean_abs_diff,valid。

**400ms，线性横划**（全部 COMPLETE）：

| end_x | 950 | 900 | 850 | 800 | 700 | 600 | 400 | 300 | 200 | 150 | 100 | 50 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 位移 D px | 50 | 100 | 150 | 200 | 300 | 400 | 600 | 700 | 800 | 850 | 900 | 950 |
| 结果 | C | C | C | C | C | C | C | C | C | C | C | C |

→ 12 个点全 COMPLETE（最浅 50px=4.6%W 也翻）；没有找到 cancel 边界。注意 < touch-slop 的小位移可能被当 tap（右区 tap 本就会翻，§2），无法与 drag 区分。

**时长扫描（固定 end_x=800，D=200px）**：50ms CANCEL；80ms COMPLETE；100/120/150/250/400/800ms COMPLETE；2000ms 无效（长按选字）。

**50ms 极快横划（位移扫描）**：end 900(D100) CANCEL，800(D200) CANCEL，700(D300) COMPLETE，600(D400) COMPLETE，500(D500) COMPLETE，200(D800) COMPLETE。→ 50ms 的边界在 D=200 与 300 之间（18.5–27.8%W）。

**结论**：正常时长（≥80ms）下 iReader 「任何被识别成横拖的手势松手后都完成」，没有可测的距离阈值/回弹（不是 18%，不是 W/10）。50ms 的 CANCEL 像是合成输入太快、触摸采样不足（其边界随位移变，且 80ms 同 D 即成功）；**不是产品意义的『松手阈值』**。若要实现：release 一律走完成动画即可；若必须「阈值」，唯一数字是这笔：<80ms 的极快手势在 ≤200px 不触发、≥300px 触发。

## 2. TAP TURN：时长 & 缓动（r2-tap-track.csv / r2-tap-track.png）

`input tap 950 1000`（右侧区域）→ 向前翻页；`screenrecord` 60fps，18 帧（n0=0, n1=1.9881s … n16=2.2210, n17=2.2376, n18=7.1379）。**t=0 = n1=1.9881（首个变化帧）；总时长到稳定 2.2376 = 249.5ms（到显著稳定 2.2210 = 232.9ms）**。逐帧 x_fold（472 条 old/new 都空白的行的 first-dark 中位数）：

| t_rel ms | 0 | 16.3 | 32.9 | 49.7 | 66.5 | 82.9 | 99.7 | 116.1 | 132.9 | 149.5 | 166.2 | 182.9 | 199.8 | 216.2 | 232.9 | 249.5 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| x_fold | 987 | 945 | 846 | 633 | 440 | 225 | **280** | 161 | 67 | 0 | 0 | 0 | 0 | – | – | – |

- 三段：**0→82.9ms x 987→225**：每帧差值 −42,−99,−213,−193,−215 → 加速（从静止）；**82.9→99.7ms 复位 225→280（+55）**；**99.7→149.5ms x 280→161→67→0**（48.8ms，u=[0,.329,.667,1], p=[0,.425,.761,1]），linear R²=0.968（优于 smoothstep .947 / quad_in .646）→ 近线性、略前快后慢。**149.5→232.9ms 只阴影淡出**（x 一直 0，帧差降到 .13）。
- 结构同 swipe 松手：也有一次 x 回跳（drag 的 25→264 @133ms；tap 的 225→280 @83ms），且回跳后没有背面平台（前篇 §3.3/§4 亦见）。**tap = 快版的两段式**，总 250ms（drag 总 518ms）。
- 拟合说明：只对干净下降段（99.7→149.5ms 4 点）做简单候选比较（linear .968 / smoothstep .947 / quad_out .943 / cubic_inout .844 / quad_in .646）；点数少，不声称更多。**时长 250ms 是最可信的 token**。

## 3. ZONE→ANCHOR 观测（r2zone-{top,middle,bottom}*）

三组 `input swipe 1000 <y> 200 <y> 350`，screenrecord 6s；y=300(top)/960(middle)/1700(bottom)。逐行边界用「首帧空白行上 first dark」求中位数并拟合：

| 起点 | 首达边界 x | 逐行 slope（中段） | 形态 | 备註 |
|---|---:|---|---|---|
| (1000,960) middle | 988 | 0.0000（834 blank rows） | 全高笔直竖线 | 与 round1 (1000,1200) 同：988→543→…→0，然后 218→0 复位段 |
| (1000,1700) bottom | 544 | 0.0000（833 rows） | 全高笔直竖线 | 起步 x 不是 988，而是 544 → **anchor 变了**；落到 0 后 f35+ 记录还出现第二段曲线 (-0.44 slope, f52–65)，原因未确认，别用 |
| (1000,300) top | 881（列暗度最小） | 未逐行回归（文字密） | 全高单列深带、非狗耳 | 881→577@f10→74@f24→23@f28 |

**结论**：同一 x=1000 的横向拖，三个 y 区都产生直竖线折线，不是狗耳。zone 的作用体现在初始 anchor 几何（首帧边界 x 988 / 881 / 544，即初始 D 不同）→ 说明锚点状态/起始 D 随区变（静态 §5.2 的 0..5 锚点）；**曲线狗耳只由斜向角拖触发**（前篇 turn2 右下、turn3 右上），不要把它当所有 zone 的默认。

## 4. EASING of release / finish（复算前篇 fold-track-turn1.csv，不重采）

turn1 松手后 f025→f029（t=383.7→450.4ms，**66.7ms**），x=264→203→132→47→0，u=[0,.249,.498,.75,1]，p=[0,.231,.5,.822,1]：
- **linear R²=0.992（最好）**；smoothstep .991、quad_out .827、quad_in .763 → **近纯线性**，可以 `x = 264*(1−u)` 实现（误差≤4px）。随后阴影 450→500ms 渐散（50ms），500.2ms 还有最后一帧残影，517.9ms 干净。
- 合计：release 66.7ms + fade 50ms = 133ms 的“收尾段”，再加前段 drag 0→383.7ms = 500ms 可见总时长。之前报告的 133ms 只说清 x 走完 264→0 + fade；**easing token 用 linear 66.7ms**。
- 与 tap：tap 用 250ms 总（其中 99.7→149.5 的 280→0 是 49.8ms 近线性）。**建议代码： tap turn 时长 250ms；drag release 用 66.7ms linear (264→0)+fade。**

## 5. 本轮文件（runtime/）
- `r2-threshold.csv`（29 条，valid 列已标 3 条 INVALID_longpress）；`r2-tap-track.csv`、`r2-tap-track.png`；`r2zone-{top,middle,bottom}-pts.csv`；`r2-tap-pts.csv`
- `crops/r2-tap-f005-mid.png`、`crops/r2-zone-top-f010-mid.png`、`crops/r2-zone-bottom-f020-mid.png`（小裁剪）
- scripts/r2_*.py（阈值驱动、tap track、zone 分析、assets）
- 说明：本轮所有全页帧/录屏/大截图已删（版权正文），只留上述裁剪/CSV/图。

## 6. 限制
- 阈值只在 x=1000→左侧的横划、y=1200；未测竖直方向、其它 zone/速度、fling（没有真正 fling，因为 completion 全部一样的 0.5s）。
- 50ms 边界只测了 6 个点（D 100,200,300,400,500,800），不是连续曲线。2000ms 长按污染已剔除；其余 ≥800ms 1 点只测 800ms 一次（D200 complete）。
- tap 只测 1 次（950,1000）；未测左区回退 tap。
- 时间精度 = 60fps 帧（±16.7ms）；PTS 来自 ffmpeg showinfo。
