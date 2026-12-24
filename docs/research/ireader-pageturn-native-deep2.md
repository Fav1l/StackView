# iReader 仿真翻页 · native 深度第二轮（zone→anchor、阴影 alpha、动画时长）

> 第三轮（2026-12-24）。接 [ireader-pageturn-native-deep.md](ireader-pageturn-native-deep.md) 与 [ireader-pageturn-runtime-frames.md](ireader-pageturn-runtime-frames.md)。
> 证据：[D]=反汇编：[R]=rodata；[I]=推断；[U]=未解。只读静态；未改代码、未碰 MuMu/真机。

## 0. 本轮结论速览

1. **zone→anchor 全表已解**（§1）：idx43 按 4 个条件分支查四张表（0x3c4d20/40/60/80），再经过 e2f34 的 (state+3)%6 旋转。纯静态可得，见 §1.4 矩阵。
2. **阴影 alpha 算出**（§2）：不是纯色 alpha，是 5-stop ALPHA 数组：4 个 0x3c4cf0 double [0,0,0.33,0.66] + 尾项 50.0；alpha=round(2/π·v·100·s8)（s8=[ctx+0x18]+0xe4）。颜色 = 主题背景色字段 [ctx+0x18]+0xd8 的 RGB（不是黑），ARGB=(alpha<<24)|RGB。两套 shader 用同一算法（w0=0→0x210，w0=4→0x208）。
3. **动画时长公式找到**（§3）：0x10f988(idx27) 读 [this+0xe0] = setPageTurnAnimationTime 的字段，算 **duration = max(|dx|/pageWidth×350ms, 1.5×[0xe0])**（[R]0x3c4ca8=350.0）。另有 0x113ab8 的 **sqrt(-2d/a)** 匀加速模型（[R]0x3c4dd0）。[0xe0] 构造器未初始化（=0） → 默认走 |dx|/W×350。
4. **把静态几何和运行时对不上**：按我上轮 A/P1/P2 式 + 本轮 state→anchor 的代入（横拖中段 → A=0 zone4 → state4 → anchor=center）会得到一条过 touch 的斜线，而运行时量到的是 x=touch−56 的竖直线。→ **上一轮的折线端点公式/锚点语义还没有和实测闭环**，不能拿它当已验证成功；本轮只把「查表/字段」做实（§1.5 诚实说明）。运行时数值（§4）作最终实测优先。

## 1. zone→anchor 完整解码（本轮目标 1）

### 1.1 idx43 = 0x110108 全文伪代码 [D]

```text
u = this[0x60]                       // int：见 §1.2
zone = this[0x1d8]                    // idx33 给的 0..6；6=页外
A = e2d94()                           // == ([ctx+0x28] == 1)
if A:
  if u == 1: w = (zone<6) ? T40[zone] : 5
  else:      w = (zone<6) ? T20[zone] : 5
else:
  if u == 1: w = 4
  else:      w = (zone<6) ? T60[zone] : 4
if e2f34():                             // bool [ctx+0x18]+0x60
  w = (w<=5) ? T80[w] : 4
return w                                // -> this[0x21c] anchor state
```

- e2d94 = [ctx+0x28] == 1（[D] 0xe2d94，两指令）；e2f34 = [ctx+0x18]+0x60 !=0（0xe2f34）；e4640 = [ctx+0x18]+0xe8 !=0（0xe4640）。**没有字段名**（strip 了），只能给出条件表达式。
- **四张表（int32，0x3c4d20 起）**：
  - T20 = 0x3c4d20 = **[0,5,2,0,5,2]**（zone0..5）
  - T40 = 0x3c4d40 = **[3,5,5,3,5,5]**
  - T60 = 0x3c4d60 = **[3,4,5,3,4,5]**
  - T80 = 0x3c4d80 = **[3,4,5,0,1,2]**（= (state+3)%6，即 0↔3 1↔4 2↔5）
- **注意**：A=1 时 T40/T20 用的是 zone 0..5 的索引，但 idx33 在 A=1 下只返回 {0,2,3,5}（§1.3）。

### 1.2 this+0x60 是什么

- 仿真类 0x10a000–0x110600 范围里唯一读点在 idx43（ldr w9,[x19,#0x60]），无直接写点（非 stack 写全表没找到仿真内的）。
- 由值只用于 ==1 的分支、并整体换一张映射表 → 判 [I] **方向/侧别 flag**（疑 forward/back 或左页/右页；未验）。
- 构造器 0x10cdc8 未写它 → 来自基类/外部。**取值未知**，故 §1.4 矩阵把两种都列出。

### 1.3 idx33 的 zone 几何（本轮补齐；上轮只有毛病）

0x10e6d4（[D] 0x10e6d4–0x10e838）先用 e373c()(x 下界)、centerX、rect.top、centerY 四个边界把输入点筛成页内（否则 return 6）。界限来自 0xd6970=centerX, 0xd69b4=centerY、[0x6c]=top；e373c 是 [ctx+0x28]==1 或 [ctx+0x18]+0x60 !=0 ? [ctx+0x10]->getWidth... : 0 之类的 margin（未定名）。

**A = e2d94() 真（2×2；只返回 4 个码）**：
- x<centerX 且 y<centerY → **0**；x<centerX 且 y≥centerY → **2**；
- x≥centerX 且 y<centerY → **3**；x≥centerX 且 y≥centerY → **5**。
（分列 x 用 left + 0.5·this[0x28]，[0x28]=pageWidth → centerX；分行用 centerY。）
**A 假（3 行×2 列，6 区）**：
- 左列（x<centerX）上→**0**、中→**1**、下→**2**；
- 右列（x≥centerX）上→**3**、中→**4**、下→**5**。
（三行阈值：top + bottom/3, top+2bottom/3；[0x74]=bottom。）
→ **A 很可能是「双页/跨页」开关**（真时只 2×2 四区，假时 2×3 六区）；[I]，字段名未证。

### 1.4 zone→anchorState→anchorPoint 全表（本轮答案）

anchor 由 idx35 0x10e97c（[D] 0x10e9ac–0x10ea40）：
**0→(left,top)；1,2→(left,centerY)；3→(centerX,top)；4,5→(centerX,centerY)**。
另 setTouch 0x10eb54 对 state∈{1,4} 再 anchor.y=centerY——按 idx35 两者本就 centerY，**是幂等赋值（无额外效果）**。

**默认（e2f34=假）**，按数组列（最可靠）：
- A=0, [0x60]=0 → state 序列 **[3,4,5,3,4,5]**（zone0..5） → anchor: (cx,top),(cx,cy),(cx,cy),(cx,top),(cx,cy),(cx,cy)
- A=0, [0x60]=1 → **[4,4,4,4,4,4]** → 全部 (cx,cy)
- A=1, [0x60]=0 → **[0,5,2,0,5,2]** → (left,top),(cx,cy),(left,cy),(left,top),(cx,cy),(left,cy)
- A=1, [0x60]=1 → **[3,5,5,3,5,5]** → (cx,top),(cx,cy),(cx,cy),(cx,top),(cx,cy),(cx,cy)

**e2f34=真时**：先得上面 state，然后 state = T80[state] = (state+3)%6（T80=[3,4,5,0,1,2]）。举例：A=0/[0x60]=0 的 [3,4,5,3,4,5] → **[0,1,2,0,1,2]**；A=1/[0x60]=0 的 [0,5,2,0,5,2] → **[3,2,5,3,2,5]**。
**e2d94 的影响**：不只分区（§1.3），还改 R 的界（lo²/D、hi²/D）和是否画第二 bitmap（上轮已写）。

### 1.5 与运行时口径的冲突（必须说）

把 A=0 的常规情形代入：运行时 turn1 起手 touch≈(1000,1200) → 右上列中区 → zone4 → [0x60]=0 时 state4 → anchor=**center(540,960)**。上轮公式 → D=521, R=166, k=1 → A=touch；P1=(451,960), P2=(540,1016) 的线过 touch 且斜。**但实测折线是 x=258 的竖直线、x=touch−56。**
→ 所以 **上轮的折线端点 P1/P2 公式或“anchor 用 0x114”的假设仍没有闭环**。可能：setTouch 之后另有第二段变换；0x114 不是最终卷心；或 P1/P2 是 c 的某种互补线。**我不编一个解释**：本轮只交付已验证的查表/字段/值；几何仍以运行时实测为准。

## 2. 阴影 paint/shader 的颜色、alpha（本轮目标 2）

### 2.1 两个 shader 就在 0x10d01c（init）里造，0x210 先、0x208 后

[D] 0x10d1ec–0x10d658：调用 e44b8() 取 w23（**色基**），e44f8() 取 w21；e4578() 取 s8（一个 float 缩放）。
- 0xe44b8= [ctx+0x18]+0xd8 的 int **w23** → w28=w23&0xFFFFFF（RGB）。**阴影色不是黑，是主题背景色/底色同 RGB → 画“变暗”靠 alpha。**
- 0xe44f8=[ctx+0x18]+0xdc int w21（另一色，未用在本 shader？用于后一组）。
- 0xe4578=[ctx+0x18]+0xe4 **float s8**（alpha 总倍率；未直接读到值）。
- 循环：for i in 0,8,16,24 (0x20): v=double[0x3c4cf0+i]; alpha=trunc(2/π·v·100·s8); color=(alpha<<24)|w28; push（0x10d1f0–0x10d324）；循环后再压一个 alpha=trunc(s8×50.0)（0x10d32c–0x10d344；[R]0x3c4038=50.0）。
- [R] 0x3c4cb0=π(double), 0x3c4cb8=100.0；数组 0x3c4cf0 的 doubles = **[0.0, 0.0, 0.33, 0.66]**（4 个，循环 4 次）.
- 于是 **5 个 alpha（s8=1）**：trunc(2/π·100·v) → v=0→0,0→0,0.33→21,0.66→42，尾 50 → **[0,0,21,42,50]**（0..255）。换算 0..1: 0,0,0.082,0.165,0.196（≤19.6%，不是 37%）。若实测暗 37% 则 s8≈1.9（或两次叠加）；**s8 实际值不知道 → 这是唯一未定**。
- 接着 similar 用同一数组（w0=4）造 0x208；0xbc248 是 “new 0x20 对象（shader 包装）并 set 颜色数组”的 helper（[D]0xbc248）。两条 shader 都由 0x10d4d0–0x10d614 存回 [this+0x210] / [this+0x208]。

### 2.2 哪个 state 用哪条 / 几何 ±1.5R

idx41（0x10e304）[D] 0x10e3b0–0x10e41c：state in {0,4,5}（bitmask 0x31）→ **0x210**；否则 → **0x208**。
当 state∈{0,4,5}：矩形下界 y1 + 1.5R（0x10e3e0..0x10e3f8）；否则上界 y1−1.5R（0x10e400..0x10e418）。随后 paint.setShader + rotate θdeg + canvas draw。**±1.5R = 渐变矩形的长度，无 blur。**
（上轮已说：θ=atan2(y2−y1,x2−x1) 的度；shader set 前 0x20(θdeg, …)。）

### 2.3 与运行时剖面

运行时阴影（258px）是双斜面的「谷底 58%、暗 37%」——不是我读到的 5-stop 线性 alpha（那只有 19.6%）；很可能 s8≈1.9 或 shader 内另有乘。**静态给的是公式+数组；绝对 alpha 请以运行时剖面填 stops。**
**可直接用的静态色**：背景色 RGB + alpha ramp 倍数需按实测乘 1.9。

## 3. 动画时钟 / 时长 / 缓动（本轮目标 3）

### 3.1 谁读 [effect+0xe0]

- 0xe0 是**仿真对象自己的字段**（controller+0x280 == 当前 effect，见 0xf7324）。
- 唯一字段读：0x116330: ldr w1,[x19,#0xe0]（在 0x116258 函数；读后 ldr x8,[x8,#0xd8]→ blr x8）。**vtable 0xd8 = idx27 = 0x10f988**（就是“开始动画”）。
- 写它的只有 0x116d68（setPageTurnAnimationTime JNI）→ 仍然**没有 Java 调用者**；**构造器 0x10cdc8 也没有初始化 0xe0**（无 store） → 对象 memory 通常 zero。**默认 [0xe0]=0（假设 new 清零）** → 见 3.2 公式第一项占主导。
- 0x116258 先判 [0x24]==2，... 然后 w1=[0xe0], call vt[0xd8]。它叫 startAnimation。

### 3.2 时长公式 idx27 = 0x10f988 [D]

```text
w20 = w1 = [0xe0]                       // ms（默认0）
s9=[0x194], s8=[0x198]                  // 起始点（上次）
call vt[0x158] -> w0; vt[0x110](w0) -> (s0,s1)   // 目标点
dx=trunc(s0−s9); dy=trunc(s1−s8)
if dx==0 && dy==0: -> 直接完（0x24=0，vt[0x40]）
else:
  1.5·w20 = d3
  s1 = |dx| / [0x28] * 350.0 ;          // [0x28]=pageWidth; [R]0x3c4ca8=350.0
  dur = max(s1, 1.5·w20)
  call 0x113a04(this+0x30, startX, startY, dx, dy, dur)
```
→ **默认（w20=0）: dur = |dx|/pageWidth × 350ms**（即 1080 宽、横拖 900px → 292ms）。
**另一个动画 init 0x113ab8**：sqrt(-2·d/a) 匀加速模型（读 record[0x40] 加速度 [R]0x3c4dd0）用于 fling/快速抛（unclear）。**easing：没有独立插值的证据**；0x113a04 只把 start/end/startTime(0x88bfc)/duration 写入 x/y 两个 record。未见贝塞尔/多项式缓动；可能线性。**未找到读 record 做 linear 插值的 tick 函数**（[U]）。
**0x1129ac 的速度衰减曲线**：有常数 0.5→0.75→1.0→1.5 分段/阈值（0x51,0x42,0x38,0x29,0x1a）、反复 w12=w8*1000 / w10 * … 循环 0x95… → 是 fling/速度平滑函数，不是固定时长缓动。

### 3.3 flag 0x218 与 idx42 的 flag

- 0x218：setTouch 前 strb wzr,[0x218]→0；idx27 尾部 mov w8,#1; strb w8,[0x218]→1 → **“动画中”标志**。
- idx42 的 w1 参数（不是 0x218）：setTouch 调 idx42(1)；idx27 结束时 0x10f948 调 vt[0x150](`w1=0`) → **w1=1“拖动/抬起前”，w1=0“落定/复用”**。上轮把二者混写 “flag=0 松手路径” 仅方向对；未找到专门的阈值常量。
- **松手阈值**：没有“触发 turn 的位移/速度阈值”常量（除了 idx33 的 zone 门；很可能任何分区的抬起即生效）；**没有直接证据**。运行时实测的“松手重置→133ms 收尾”属**另一条 finish 路径**（未在静态找到入口）。

### 3.4 建议的实证 fallback（runtime）

- 总时长：屏幕实测一帧到扫完约 **500ms**（含 350ms 手势）；收尾 **133ms**、266→0 用 67ms，无平台、折痕 Lmin≈208（0.85×bg）、阴影171→0。
- 跟手：x_fold≈x_touch−56px(18.7dp) 66ms 后稳定；前 50ms 用一个 ~50ms follow spring。
- 阈值：直接用实测（抬手位置 x<...）或保留自研 18%；不要称掌阅阈值。
- 阴影：用 band profile 的归一化采样做 5-stop LinearGradient（起点 243→44% 199→58% 156→100% 241）即可。
- 若采纳用户放的“贝塞尔也可以”：用上轮 §5.5 的圆柱公式（静态）当仿真的数学；它更像物理，不必强求与实测逐像素闭环。

## 4. 可信度 / 未解（本轮）

| 结论 | 来源 | 置信 |
|---|---|---|
| idx43 四表+四分支全表 | 0x110108 逐条；tables 0x3c4d20.. | **高**（纯读） |
| zone idx33 几何（A 2×2 / 3×2）| 0x10e6d4..0x10e838 逐条 | **高** |
| state→anchor idx35 表 + setTouch 幂等 | 0x10e97c，0x10eb54 | **高** |
| e2d94=[ctx+0x28]==1；e2f34=[+0x18]+0x60；e4640=[+0x18]+0xe8 | 三函数逐条 | **高（表达式）**，语义名 **未证** |
| 阴影 alpha 数组[0,0,0.33,0.66]+50.0、公式 2/π·v·100·s8 | 0x10d1ec–0x10d344；0x3c4cf0 | **高** |
| 阴影 RGB=ctx+0x18+0xd8 &0xffffff；s8=ctx+0x18+0xe4 | 0xe44b8/0xe4578 | **高** |
| state→0x210/0x208：bitmask 0x31；±1.5R | idx41 | **高** |
| duration=max(abs(dx)/W×350,1.5×[0xe0]) | idx27 0x10f988；0x3c4ca8 | **高** |
| [0xe0] 默认 0（ctor 未初始化） | 构造无 store | **中**（new 是否清零未知） |
| sqrt 加速度 init 0x113ab8 | 0x113ab8 | **高**（存在）；调用者未找到 |
| 与 runtime 的竖线 x=touch−56 闭环 | 上式代入不匹配 | **矛盾未解**（见 §1.5） |
| 读时间做 linear 插值的 tick | 未定位 | **未解** |

## 5. 本轮新增文件（scratch）

idx43.py（idx43 全表）、zonecombos.py（矩阵生成）、idx33full.py（zone 几何+e373c）、shadowinit/shadowctor/alphaarr/shconst.py（阴影 init/alpha）；animfn.py（0x116258）、animidx27.py（时长）、anim2.py（0x113ab8）等。
