# iReader 仿真翻页 · native 深度逆向（mode 1）

> 任务：在上一轮 [ireader-pageturn-static-analysis.md](ireader-pageturn-static-analysis.md) 的基础上继续扎进 libUiControl.so 的仿真翻页对象。
> 日期：2026-12-24（第二轮） · 只做静态分析；未改 app 代码、未 commit、未碰真机/MuMu。
> 输入：C:/Users/LP-WIN-NXUNE/Downloads/掌阅.apk 的 lib/arm64-v8a/libUiControl.so（4,878,384 B，已 strip）。
> 证据标签：**[D]** = 反汇编地址/指令；**[R]** = .rodata 数值；**[I]** = 推断；**[U]** = 仍未解。
>
> **第三轮后续**：zone→anchor 全表、阴影 alpha 数组、动画时长公式见 [ireader-pageturn-native-deep2.md](ireader-pageturn-native-deep2.md)。

## 0. 结论先行（本轮新增的硬货）

**仿真翻页不是“贝塞尔弧线+渐变”，而是一张按页大小细分的网格，用 Canvas.drawBitmapMesh 逐顶点做“圆柱卷页”变形；阴影是沿折线旋转的渐变层（不是 blur）。** 关键公式与参数已从 native 里还原，可以照此 clean-room 重写：

- **折线** L 由两个端点 (0x11c,0x120)-(0x124,0x128) 定义；构造时先算**卷心点** A = anchor + ((D+πR)/(2D))·(touch−anchor)，再按两式得到端点（§5.4，[D] 0x10ed94–0x10eefc）。
- **半径 R** 直接由拖动距离 D 得：R = clamp(D/π, W/10, W/5)（横屏/双页时上界 W/7），并受若干状态分支修正（§5.4，[D] 0x10ed38–0x10ed90；W=页宽）。
- **逐顶点变形**（0x10cbd4，96 条指令）：设 t 为顶点到折线的垂直距离，s 为 q 的符号（与参考点 this+0x114 同侧才变形）：
  - 不变：s·q ≤ 0；
  - t ≤ πR：d′ = R·sin(t/R)（**圆柱投影**）；
  - t > πR：d′ = πR − t（翻到背面，线性折回）；
  - 方向沿“顶点→垂足”原方向（等价于以垂足为原点乘 scale=d′/t）；状态码 1/2/3 按 t 与 πR、πR/2 分界。
- **网格**：meshW = round((W + 2·mx)/mx)，meshH = round((H + 2·my)/my)；顶点数 (meshW+1)(meshH+1)，用 drawBitmapMesh(bitmap, meshW, meshH, verts, 0, null, 0, null)。步长 mx/my 由 0x10aed8 在初值 ±5 里挑（能整除优先，否则取整误差最小）[D] 0x10aab0–0x10abac。网格带 +2 格“出血边”。
- **两次 mesh 绘制**：第一张 bitmap 来自 mesh 对象 +0x58，第二次用 +0x60 的**第二张 bitmap** 同网格再画一次；这是翻起页背面的实现路径（[D] 0x10da4c–0x10dae8）。
- **阴影**：atan2(y2−y1,x2−x1) 转成**度**（×180/π，[R] 0x3c4cc0/0x3c4cc8）后旋转一个**渐变四边形 shader**；在折线垂直方向延伸 **±1.5R**，按状态选 this+0x208 或 this+0x210 两套 paint/shader 之一（[D] 0x10e358–0x10e490）。
- **触摸选点**：0x10ea50 把触摸点钳制进页面 rect 后存到 this+0x10c/0x110（调试标签 **"a"**）；按区域码 0x1d8 → 锚点状态 0x21c → 从 rect 四个锚点（左上、左边中点、上边中点、中心）取 this+0x114/0x118（标签 **"f"**）→ 调 0x150（即 idx42）重算几何。

**仍没拿到**：时间轴上的动画时长/缓动函数、松手后的速度阈值、阴影渐变的颜色/alpha 数值、0x110108 把区域码映射成 0..5 锚点状态的完整规则、颜色级常量。本轮没有伪造成数字。

## 1. 本轮工具与覆盖面

- 工具链：Python 3.12 + capstone 5.0.7（AArch64 线性反汇编）+ pyelftools。对整个 .text 做了一次线性扫描：**577,664 条指令**。
- 没有可用反编译器（本地无 Ghidra/IDA/BinaryNinja；jadx 只解 Java 也用不上）。所有结论来自逐函数 capstone 反汇编与手工数据流；因此保留了每个地址可供复核。
- 新增脚本（都在 E:/tools/scratch/ireader-pageturn/）：vtdiff.py（五模式 vtable 对比）、vtclass.py（48 个虚函数分类）、dumpwarp.py（逐顶点变形）、dump42.py（几何重算）、dumpmesh.py / dumpmeshi.py / dumpgrid.py（网格 / drawBitmapMesh）、dumpshadow.py（阴影）、rodata.py；旧脚本 deep.py 提供 ELF 读/反汇编助手。

## 2. 仿真对象（mode 1）总览

工厂 0xf7250 对 mode=1 → operator new(0x230) → ctor **0x10cdc8**；ctor 第一件事是 bl 0x115030（基类），随后把 vtable 指针写 [this] = 0x4963d8（[D] 0x10cdf0–0x10ce00；adrp 0x496000 + 0x3c8 + 0x10）。typeinfo 已被抹掉（vtable[-2]、[-1] 都是 0），没有原类名。

这个 vtable 有 **48 个非零槽**（0x4963d8..0x496558，之后两格 0，再接下一个类的 vtable）。对比其它四个模式：none 33 槽、cover 37 槽、vert 33 槽、trans 34 槽（vtdiff.py，读到 0 为止；cover 后几槽读到相邻 rodata，不作数）。**仿真独有的尾部槽 idx33–47** 是 mode-1 的真实现。

## 3. 仿真对象字段图（[D] 构造 0x10cdc8 + 各方法读法）

偏移为相对 this；float 成对的是 PointF / RectF。**推断字段名**仅为方便阅读。

| 偏移 | 类型/大小 | 证据与含义 |
|---|---|---|
| 0x00 | ptr | vtable = 0x4963d8 |
| 0x08 | ptr | ctx；0xe2d94/0xe2f34/0xe3694/0xe373c/0xe4640 等布尔/数值取自它（推断：阅读器上下文） |
| 0x20 | int | 构造清 0；0x10f 内使用（[U]） |
| 0x24 | int | 某状态（0、4 时跳过绘制；[D] 0x10e4f0） |
| 0x28 | float | 区域宽/角宽：idx33 用 left + 0.5 * this[0x28] 分列（[D] 0x10e77c–0x10e798） |
| 0x64 | int | 值为 2 时走特殊分支（idx34/33） |
| **0x68..0x77** | **RectF** | left, top, right, bottom — 页面矩形；0xd6900=RectF ctor、0xd6970=centerX()、0xd69b4=centerY()（[D]）。构造用它和屏幕尺寸填 |
| 0x78..0x87 | RectF | 内缩 2px 的第二个矩形（ctor 0x10cfb0–0x10cfdc，fadd -2.0） |
| 0xf4..0x1b8 | 25×PointF | 由 0xd6790 逐个清零；计算出的几何点（见 §5–§7）。0xf4/0xf8=中位点；0xfc/0x104 等为圆心/交点 |
| **0x10c/0x110** | PointF | **触摸点**（钳制后）。调试标签 **"a"**（[D] 0x10de14–0x10de1c）；初值 (-1,-1) |
| **0x114/0x118** | PointF | **锚点**（按区域状态从 rect 取）。标签 **"f"**（[D] 0x10de30）；也是卷曲的参考点（warp 用它决定变形侧） |
| **0x11c,0x120 / 0x124,0x128** | 2×PointF | **折线端点** P1=(x1,y1)、P2=(x2,y2)。见 §5.4 公式 |
| 0x12c..0x1b8 | PointF | 卷曲/镜像/交点的派生点；由 idx42 用 0x10cbd4（同一个圆柱映射）算出（全部地址可查，未逐一命名） |
| 0x194/0x198 | PointF | 最近一次触摸点 / 镜像点 |
| **0x19c** | int | 最近一次 0x10cbd4 状态；draw 以 !=2 决定是否画 idx40 层 |
| 0x1c0/0x1c8 | ptr | 0x8e204 两次创建的对象（推断：paint/bitmap 资源；未展开） |
| **0x1d0 / 0x1d4** | int | 页宽 / 页高 px（构造时调虚拟 getter 得到） |
| **0x1d8** | int | 触摸区域码，**idx33 的返回值**（0..5 区域，**6=页面外**） |
| **0x1dc / 0x1e0** | float | R 下界 W/10 / 上界 W/5 或 W/7（[D] 0x10ec58–0x10ec88；被拖动距离修正见 §5.4） |
| 0x1e8,0x1f0,0x1f8,0x200 | ptr | 传给 mesh 初始化 0x10b944 的 4 个资源（bitmap/paint，[U] 各自名称） |
| **0x208 / 0x210** | ptr | 两个 **阴影 paint/shader** 对象；idx41 根据锚点状态选择（bitmask 0x31 → 0x210，否则 0x208） |
| 0x218 | bool | 拖动/确定态标志：影响 setTouch 的钳制与 R 的分支 |
| **0x21c** | int | 锚点状态 0..5（由 idx43 从区域码算出）；idx35 用它取锚点 |
| **0x220** | ptr | mesh 对象（0xa8 字节，0x10fc0c 里 new 并 0x10aad8 初始化）；null 时 draw 先建 |
| **0x228** | float | **R**（卷曲半径）；ctor 清 0，idx42 写 |

## 4. 仿真独有虚函数（idx33–47）与角色

idx = vtable 偏移/8。证据为各函数自身反汇编；"[I]" 为从调用约定/调用点推的角色。

| idx | 地址 | 看到的事 | 角色 |
|---|---|---|---|
| 33 | 0x10e6d4 | 输入 s0=x,s1=y；先判是否在页 rect 外 → 返回 6；再按 e2d94() 的不同用 left + 0.5*this[0x28] 或 right/3 分列、顶部再加 height/3 分行，csel 出 0..5 | **getZone(x,y): 触摸区域码**（6=外）。有 0xe2d94() 分支的两套分区（推断：单页/双页或纵/横） |
| 34 | 0x10e83c | 输入 w1；用 0x3c4cd0 的双 double **±1.925** 乘 rect 边，得到 center ± 1.925*边；按 w1（0/3 时取 top 或 bottom） | **屏外锚点/角点** PointF（center ± 1.925H）；[I] 给拉伸/超界卷页用 |
| 35 | 0x10e97c | 输入 w1=0..5，返回 (s0,s1)：0→(left,top)；1/2→(left,centerY)；3→(centerX,top)；4/5→(centerX,centerY)（[D] 0x10e9ac–0x10ea40 + 0xd6970/d69b4） | **anchorForState(state)**，总共 4 个不同锚点；说明锚点只取**左上/左边中/上边中/中心**，未直接覆盖右下——其镜像/旋转由别处处理 [I] |
| 36 | 0x10d7c8 | 见 §6：组装 warp 参数 → 调 0x10cbd4 逐顶点 → **drawBitmapMesh**；canvas save/restore、clipRect | **drawMesh(canvas, flag)**（主绘制） |
| 37 | 0x10d790 | 空函数（仅栈检查） | no-op |
| 38 | 0x10dd20 | canvas.save；[arg2]->0xa0() 得到一个对象，然后 canvas->0x90(object, 0, this[0x6c])；restore | stage-2 的辅助绘制（[I] 背面/第二层） |
| 39 | 0x10ddd0 | w1=-0xff0100 绿色；跳过 save 后先画 "a"(0x61)、"f"(0x66)、"p"(0x70) 等字符并标点 0x10c/0x114/0x16c；之后一组 line/path | **调试覆盖层**（把 a/f/p 各点画出来）；不在主 draw 路径中（dispatcher 只调 36/40/41/38） |
| 40 | 0x10e0e8 | 大函数，含 save/若干 canvas 调用/读 0x160 等；dispatcher 在 mesh 后、阴影前调它 | **阶段一附加绘制层**（[U] 精确语义；旧轮把它当 onDraw 是低估） |
| 41 | 0x10e304 | §7：atan2→度；this+0x208/0x210 取 paint；±1.5R 渐变；canvas->0xd8/0x88 画；restore | **阴影绘制** |
| 42 | 0x10ebb8 | 884 条指令；核心几何重算（w1=1 或 0 两遍），写 0xf4..0x1b8、0x11c..0x128、0x194..0x198、0x1dc/0x1e0、0x228；末了递归调自身(w1=0) | **recalcGeometry(flag)** = 本轮主角 |
| 43 | 0x110108 | 读 region(0x1d8)、0x60、0x1d8、0x1dc 等；用两张 int 表 0x3c4d20 / 0x3c4d60（依 e2d94）选值；写 0x21c | **zone → anchor state**；表已 dump（§5.3），语义 [U] |
| 44/45/46 | 0x110204 / 0x110270 / 0x1102dc | 三者几乎一样：ldr x0,[this+8]; bl e2d94; bl 0x115b20 | 三个“取辅助对象”的包装（[U]） |
| 47 | 0x1104d4 | 返回 [this+0x68] 的 float | rect.left getter（或“当前基准 x”） |

非虚函数入口：
- **0x10ea50 = setTouch(x=s0, y=s1)**（[D] 0x10ea50–0x10ebb0）：存 0x10c/0x110 → 钳到 rect → 调 idx43 得状态 0x21c → 调 idx35 得锚点存 0x114/0x118 → 若 state∈{1,4} 把锚点 y 设 centerY → 调 idx42(w1=1) 重算。**这就是“手指按下/移动 → 选角”的入口**。
- **0x10e4c0 = 分阶段绘制 dispatcher**（非 vtable）：见 §6.3。
- 0x10fc0c = buildMesh：new 0xa8 → 0x10aad8 → 把 this+0x1e8/0x1f0/0x1f8/0x200 四个资源 0x10b944 绑到 mesh → 存 0x220。

## 5. 触摸 → 锚点 → 几何：从手指到折线

### 5.1 setTouch 0x10ea50（[D] 0x10ea50–0x10ebb0）

```text
setTouch(x, y):
  this[0x10c]=x; this[0x110]=y
  if !this[0x218] or !e2d94():               // 仅当 0x218 为真且 e2d94 为真才跳过钳制
      x = clamp(x, rect.left, rect.right)
      y = clamp(y, rect.top, rect.bottom)
  state = this.vt[idx43]()                    // 由 region(0x1d8) 等求锚点状态
  this[0x21c] = state
  (ax,ay) = this.vt[idx35](state)              // anchorForState
  this[0x114]=ax; this[0x118]=ay
  if state in {1,4}: this[0x110]=rect.centerY  // 从 0x10eb54–0x10eb74
  this.vt[idx42](1)                            // recalcGeometry(1)
```

### 5.2 getZone idx33（0x10e6d4）

- 先做矩形外判断：x < something（0xe373c() 取的值）或 x < ?、y < ? → **return 6**。其中 0xd6970 读 [x0]+[x0+8] 后 fadd → **centerX**；0xd69b4 读 [x0+4]+[x0+0xc] → **centerY**。所以 idx33 里的 centerX/centerY 是**中线分界**；上/下边界用的是 [0x6c]、[0x70] 等。**结论：6 = 点落在 page rect 之外**。
- 之后按 e2d94()：
  - 真：竖向用 left + 0.5*this[0x28] 分两列；y 用 centerY（加某偏移）分出上/下 → 返回 **{0,2,3,5}** 四个区域；
  - 假：竖向用 right/3 与 2*right/3 分三列、y 用 top + bottom/3 / top + 2*bottom/3 分两行 → 返回 **0..5** 六个区域。
- 这两套分区说明“单页/双页”或“横/竖”两种布局下的触区不同；具体哪个状态对应哪个角**未做图形化验证**——**它是分区不是距离比较**（没有求 4 个角的距离再取最近）。不要把“最近角”当已证明。

### 5.3 anchor state → anchor point（idx43, idx35）

0x110108（idx43）从 0x1d8(区域) + 0x60 等取表 0x3c4d20（e2d94 真时）或 0x3c4d60（假时），写回 0x21c。表是 int32：

```text
0x3c4d20: 0,5,2,0, 5,2,0,0, 3,5,5,3, 5,5,0,0
0x3c4d60: 3,4,5,3, 4,5,0,0, ...
```

本轮未把“region→state”的完整查表关系走通；只确认 **idx35 的 0..5 → 坐标**（[D] 0x10e9ac–0x10ea40）：

| state | anchor |
|---|---|
| 0 | (rect.left, rect.top) |
| 1,2 | (rect.left, rect.centerY) |
| 3 | (rect.centerX, rect.top) |
| 4,5 | (rect.centerX, rect.centerY) |

→ 仿真只在这**四个基准点**（左上/左中/上中/中心）中锚定；右/下侧的镜像对称由别处（0xe2d94/0xe2f34 标志相关的分支）处理。**没有看到“取四角最近”的欧氏距离比较**。

### 5.4 recalcGeometry idx42（0x10ebb8，884 条）：R 与折线

入口：idx42(flag)。**flag 位 0=1**：走“跟手/拖动”主分支；**flag=0**：走另一分支（阈值/回弹/自动收尾，[I]）。末尾（0x10f93c）会再 `this.vt[idx42](0)` 递归一遍。

A. **拖动距离**：D = hypot(touch.x−anchor.x, touch.y−anchor.y)（[D] 0x10ec00–0x10ec24；s8）。

B. **半径界**：
- lo = pageWidth/10（[D] 0x10ec38–0x10ec5c）。
- hi = pageWidth/5 或 /7（由 0xe4640() 的 bit0：真→7，假→5；[D] 0x10ec64–0x10ec84）。
- 若 e2d94() 真：lo = lo²/D，hi = hi²/D（[D] 0x10ec94–0x10ecdc）——**距离相关阈值**。

C. **R**（[D] 0x10ed38–0x10ed90）：
```text
if D < π*lo:   R = lo
else:          R = min(D/π, hi)
```
之后做 s1 = D − 0.5·(D − Rπ) → k = s1/D = (D+πR)/(2D)，并用它构造卷心点（下一行）。
另外两条备选路径（[D] 0x10eff8、0x10f938）会在 0x218 标志或 flag=0 时用别式/候选 csel 再定 R：[U] 的细节，但可确定**所有分支最终仍写 0x228**。

D. **卷心点 A**（写在 0x16c/0x170；[D] 0x10ed94–0x10edf4）：
```text
A = anchor + k·(touch − anchor),     k = (D + πR)/(2D)
  = midpoint + (πR/(2D))·(touch − anchor)
```
（[D] 0x10edbc–0x10ede0 的乘加实现。）

E. **折线端点**（写 0x11c..0x128；[D] 0x10ee8c–0x10eefc）：
```text
P1 = ( A.x − (anchor.y−A.y)² / (anchor.x−A.x),  anchor.y )
P2 = ( anchor.x,  A.y − (anchor.x−A.x)² / (anchor.y−A.y) )
```
当分母为 0（纯水平/竖直拖）→ 走 0x10ee00 / 0x10efb0 分支，用 midpoint/centerY 与常量表兜底（避免除 0）。这一步是**精确从指令写出**的（不是几何直觉猜的）；是否等价于“过 A 作 AT 的垂线”未经数值验证，但可直接照上面两式实现。

F. 同函数还会用 0x10cbd4 把 0x114、0x15c、0x17c、0x1a8 等点映射到 0x10c/0x12c/0x134/… 等 20+ 派生点，供折痕/背面的阴影与轮廓使用；这些是几何输出的“附属点”，本轮未逐一命名。

### 5.5 逐顶点变形 0x10cbd4（核心公式，96 条）

签名：warp(S, inPoint*, outXY*, outState*)。S 是 idx36 在栈上拼的 struct（不是 this），字段如下。

| S 偏移 | 来源（idx36 里 [D] 0x10d828–0x10d954） | 含义 |
|---|---|---|
| 0x00,0x04 | (m, 1) | 折线法向 n（未归一化） |
| 0x08 | −c | 常数项：q = m·x + y − c |
| 0x14 | **R**（this[0x228]） | 半径 |
| 0x18 | **1/R**（fdiv 1,R） | 角频率 ω |
| 0x1c | π | （在映射里未直接用到） |
| 0x28..0x38 | 由 m 推出的 5 个系数 | 投影到折线的 2×2 形式 |
| 0x3c | sqrt(m²+1) = 法向长度 | 把 q 变成真距离 |
| 0x40 | **πR**（R×π） | 半周阈值 |
| 0x48 | q(anchor P=0x114) | **符号/参考侧**（[D] 0x10d934 str s1,[sp,#0x70]） |

算法（[D] 0x10cc08–0x10cd24）：
```text
q    = S[0]·p.x + S[1]·p.y + S[2]
if q · S[0x48] <= 0:  out=p; state=0; return          // 不变形
t    = |q| / |n|                                       // 到折线的垂直距离
foot = 折线上的垂足 = p − q·n/|n|²
if t > πR:   scale = (πR − t) / t ;   state=1
else:        scale = R·sin(t/R) / t ; state = (t > πR/2 ? 3 : 2)
out = foot + (p − foot)·scale
```
等价写法（更好实现）：令 u=(p−foot)/t，d′ = t·scale，则 out=foot+d′·u。
- d′(t)=R·sin(t/R)（0≤t≤πR），d′(t)=πR−t（t>πR）。这就是**圆柱侧面投影 + 背面折回**：θ=t/R 时横向= R sinθ；转过 π 后回到 πR−t。
- 当 t→0，R·sin(t/R)/t→1，连续；t=πR 时 d′=0；t=πR+ε 时 d′=−ε（负值即翻到法线另一侧）。**没有任何贝塞尔控制点**。
- state 1/2/3 被下游用于选阴影/是否画 idx40 层（[D] idx36/idx42 读 0x19c 与 2 比较）。
- 折线的 |n| 与 S[0x3c] 的精确对应可从 [D] 0x10d8c0–0x10d900 读出（sqrt(m²+1)）。

## 6. 网格与 drawBitmapMesh

### 6.1 mesh 对象（0xa8 字节）

0x10aad8(mesh, pageW, pageH, ctx, topInset)（[D] 0x10aad8–0x10ae90）：
- vtable 0x4963b8（0x496000+0x3a8+0x10）；存 pageW,pageH 到 +0x38/+0x3c；
- 0x10aed8(W, step0, 5) 与 0x10aed8(H, step0, 5) 得 mx,my → 存 +0x40/+0x44；
- **meshW = round((W + 2mx)/mx) = round(W/mx)+2**（[D] 0x10ab70–0x10aba4）；meshH = round((H+2my)/my)；存 **+0x48/+0x4c**；
- 网格顶点数：(meshW+1)(meshH+1)（add w11,w9,#1; mul）；另一数组 (2*meshW+2)(meshH+1) 个 float（每个顶点 x,y）；存 +8/+0x10（两端指针）；
- 顶点对页边做外扩（meshW 的 +2 就是两边各留约一格）。

**步长求解 0x10aed8(长度, 初值, 5)**（[D] 0x10aed8–0x10b184）：在 [初值−5, 初值+5] 的整步长中，优先取能整除长度的；否则对每个候选算 |(len/step 四舍五入 + 2)| 误差，取最小者。初值来自 ctx+0x18 对象的 +0xe0 整数字段（0xe4538，[D] 0xe4538–0xe4570）——**该字段是 UI 密度/网格步长的语义未完全确认**；若它是 density（～400）→ 典型 meshW≈5, meshH≈8–10。

### 6.2 idx36 drawMesh（0x10d7c8）

1. if (!canvas) return；canvas->vtable[0x128]（save）、canvas->0x110(pageRect)（clipRect）。
2. 在栈上组装 S（§5.5）：从 this+0x11c..0x128 算 m,c,|n|；R=this[0x228]；1/R、πR；并把 q(anchor=0x114) 写 S[0x48]。
3. 若 this[0x220]==0，先 0x10fc0c 建 mesh。
4. 双重循环 row=0..meshH−1?、col=0..meshW?（按 +0x48/+0x4c）；对每个源格点 (x,y) 调 0x10cbd4(S, &src,&outX,&outY,&state)，把 outX,outY 写进顶点 float 数组；**按 mesh+0x98（0..3 方向）把网格转 90°/翻转**（[D] 0x10d994–0x10da3c）。
5. canvas->0xa8(...) 传 9 个参数 → 就是 **drawBitmapMesh(bitmap=[mesh+0x58], meshW=[mesh+0x48], meshH=[mesh+0x4c], verts=[mesh+8], vertOffset=0, colors=null, colorOffset=0, paint=null)**（[D] 0x10da4c–0x10da7c；x1=[x8+0x58]）。
6. 若 e2d94() 且 this[0x19c]!=2：再调 0x10db30(this) 得到 Paint 之类的 x1；canvas->0x118（saveLayer/paint）然后 **第二次 drawBitmapMesh([mesh+0x60], …)**（[D] 0x10da80–0x10dae8）。第二张 bitmap 就是背面/翻起页。
7. canvas->0x130（restore）。

**没有 GL/Shader 纹理、没有顶点颜色**：全部是 Android Canvas.drawBitmapMesh 的 2D 网格。

### 6.3 分阶段绘制 dispatcher 0x10e4c0（非 vtable）

drawStage(this, canvas, stage)：
```text
if this[0x24] in {0,4} or region[0x1d8]==6: return stage==0
if stage==2:  this.vt[0x130](canvas)                // idx38
              return
<x2 = this.vt[0x160]()>                              // idx44 的结果
this.vt[0x120](canvas, x2)                            // idx36: drawMesh
if this[0x19c] != 2: this.vt[0x140](canvas)            // idx40: 阶段一附加层
this.vt[0x148](canvas)                               // idx41: 阴影
```
（[D] 0x10e4ec–0x10e5ac）。**绘制顺序 evidence：网格(36) → 条件附加层(40) → 阴影(41)；stage 2 只画(38)。** 0x10e0e8(idx40) 的语义本轮没完全定名。

## 7. 阴影：旋转的渐变，不是模糊

idx41 0x10e304（[D]）：
1. canvas.save；clipRect(page rect)。
2. θ = atan2(y2−y1, x2−x1)（0x73290），θdeg = θ × 180.0 / π（[D] 0x10e358–0x10e3a0；[R] 0x3c4cc0=180.0(double)，0x3c4cc8=π）。
3. 依锚点状态选两套 paint/shader：state in {0,4,5}（(1<<state)&0x31 != 0）→ 用 this+0x210，否则 this+0x208（[D] 0x10e3b0–0x10e41c）。
4. 用 R 算渐变矩形的两端：paint.setShader(...)；先在 shader 上 0x8（reset），再 0x20(θdeg, y1 ± 1.5R, …)，随后 canvas->0xd8/0x88（drawPaint / drawRect）；最后 canvas->0x130(restore)。（[D] 0x10e420–0x10e490）
5. 具体 gradient 颜色/alpha、linear/radial 类型在 this+0x208/0x210 对象里（[U]）。**只有渐变层与 ±1.5R 的长度；没看到 blur/半径参数**。

其它已 dump 的浮点常量（[R]）：
- 0x3c4cc0 = double 180.0；0x3c4cc8 = double π；
- 0x3c4cd0/0x3c4cd8 = double **±1.925**（idx34 的屏外锚点：center ±1.925·边）；
- 0x3c4d00 = double **1.665 / 1.79**（另一组角点）；0x3c4d10 = double 1.875；
- 0x3c4d20、0x3c4d60 的 int 表（§5.3）；
- 0x3c4ca4 = π；0x3c4ca0 = FLT_MAX（斜率比较的哨兵值）；0x3c4cb0 = 2.0, 2.142699, 3.390625, 3.6015625…（[U] 用途，见 rodata.py）。

## 8. 时间/动画/阈值：知道什么、不知道什么

- **动画时长**：UICore.setPageTurnAnimationTime（JNI 0xc11a0）→ 0xfb634 → 把 int 存到 [控制器+0x280]->+0xe0（0x116d68）。上一轮已确认 **Java 侧没有任何调用者**。本轮没找到读这个 +0xe0 的完整 tick 循环（0x116d68 只写；要找到读还得追 +0x280 对象的类）。
- **没有** ValueAnimator/Scroller/interpolator 的 native 符号/字符串（对 libUiControl 全字符串搜 duration/velocity/scroller/interpol/animator 只命中 WebP/JPEG 及无关）；动画是 native 自己 computeScroll/postInvalidate 驱动 → 时间是 nativeComputeScroll→…→同一 idx42 重算。**时长与缓动函数仍未恢复**。
- **已知的阈值/常数**（可复现）：lo = W/10，hi = W/5 或 W/7；R = clamp(D/π, lo, hi)；πR 是半周阈值；t>πR/2 是 state 2/3 分界；±1.5R 阴影长度；±1.925 屏外锚点；1.665/1.79/1.875 等。
- 0x218 标志、flag=0 的另一条 idx42 分支（阈值 csel）显然是“松手/回弹/到角”时的路径（[I]），其精确语义仍需看调用者；**“松手判定阈值”没有直接证据**（上一轮 Java 层的 0.18 是本项目自己的值，不是掌阅的）。

## 9. clean-room 复刻规格（照此可写出一个“像”的仿真）

**状态**：touch: PointF, anchor: PointF, R: float, touched: bool, state: int。

```text
1) 触摸按在页面 rect 内：zone = getZone(x,y)（§5.2；按你的 UI 可简化为四角/四边/中间 6 区）；
   state = mapZoneToState(zone)（简化：选最近的角/边，别宣称是掌阅原表）；
   anchor = anchorForState(state)（左上 / 左边中 / 上边中 / 中心）；
   touch = clamp(x,y,pageRect);
   D = |touch − anchor|;
   lo = W/10; hi = W/5 (横屏/双页: W/7);
   R = D < π·lo ? lo : min(D/π, hi);
   k = (D + πR)/(2D);
   A = anchor + k·(touch − anchor);
   P1 = (A.x − (anchor.y−A.y)²/(anchor.x−A.x), anchor.y);
   P2 = (anchor.x, A.y − (anchor.x−A.x)²/(anchor.y−A.y));   // 分母 0 用退化分支
   line = (P1,P2)  -> m=(y1−y2)/(x1−x2); c=y1−m·x1; |n|=√(m²+1);
2) 每帧对网格的每个源格点 (x,y)：
   q = m·x + y − c;  if (q·qAnchor <= 0) keep;
   t = |q|/|n|; foot = projection on line;
   d′ = t <= πR ? R·sin(t/R) : πR − t;
   out = foot + (d′/t)·(p − foot);
   // 网格尺寸 = round(W/mx)+2 × round(H/my)+2，mx≈density 量级（掌阅如此）；
   // 用 Canvas.drawBitmapMesh 一次画前页；背面用同一顶点数组再画一张（镜面/背面图）
3) 阴影：θ=atan2(y2−y1,x2−x1)（度）；在折线法向两侧各伸出 1.5R，沿折线方向旋转一张 linear gradient；
   state∈{0,4,5} 用一套 shader，其余用另一套；没有 blur。
4) 松手：用 flag=0 的 recalcGeometry（按 D 或阈值生成 R/折线），或用你自己的 18%/速度阈值；原实现细节[U]。
```

**最小可行替代**：如果不想复刻整套 20+ 派生点，只保留（1）R 公式、（2）圆柱映射、（3）mesh 尺寸、（4）±1.5R 渐变，就能得到接近的“纸被卷起”手感。折线端点用上面 P1/P2 的两式即可。

对照我们当前 mode 0 的 PageCurlWaveRenderer：它不是网格，也没有圆柱 R·sin(t/R)、没有背面第二 bitmap、阴影应是简单渐变——这解释了为什么“看起来不像”。建议：
- 以本报告的 §5.5/§6 替换 mode 0 的数学；几何 progress 不再用 0..1，而是 touch 距离 → R → 折线（跟手）。
- 网格取 mx≈16–24dp（掌阅是 ctx+0xe0 的量级，可能是 density；自己选可接受的顶点数），meshW≈W/mx+2；一次 drawBitmapMesh 前页，再叠背面。
- 阴影用旋转 linear gradient（法向 ±1.5R），不要用高模糊。
- 保持我们现有的 420ms 收尾但改为**按剩余角距/速度**决定；不要抄 0.18 当掌阅。

## 10. 可信度 / 未解清单

| 结论 | 证据 | 置信 |
|---|---|---|
| mode 1 vtable=0x4963d8，48 槽，idx33–47 独有 | ctor 0x10ce00 + 读表；vtdiff | **高** |
| 字段 0x68 rect、0x10c touch、0x114 anchor、0x11c.. 折线、0x228 R | 构造/多处读写 | **高** |
| 0x10cbd4 圆柱映射公式、state 1/2/3 | 96 条完整反汇编 | **高** |
| R 与 lo/hi、π 的关系 | 0x10ed38–0x10ed90 + rodata π | **高**（e2d94 分支的调整也读出） |
| 折线端点 P1/P2 公式 | 0x10ee8c–0x10eefc 逐条 | **高**（直接转写；退化分支未列全） |
| 网格尺寸 round(W/mx)+2 | 0x10ab70–0x10aba4 | **高** |
| 网格步长初值来自 ctx+0x18+0xe0 | 0xe4538 | **高**（语义[U]，量级可能 density） |
| drawBitmapMesh + 两张 bitmap | 0x10da4c–0x10dae8 | **高** |
| 阴影 = 旋转渐变、±1.5R、两套 paint | idx41 0x10e358–0x10e490 | **高**（颜色/alpha 未取） |
| 触摸 6 区 + 外区 6 | idx33 | **高** |
| 精确的 zone→state→anchor 角映射 | idx43 只到表；表未完全走通 | **中/低** |
| 松手后的 flag=0 路径细节 | 只看到分支地址 | **低** |
| 时长/缓动/速度阈值 | 未找到读 time 的代码 | **未解** |
| this+0x208/0x210 的 gradient 颜色/alpha | 对象内容没展开 | **未解** |

### 10.1 仍未知（诚实）

- 动画时钟：+0x280 对象的完整类/字段；setPageTurnAnimationTime 无 Java 调用 → 默认值是多少不知道。
- 阴影颜色与 alpha（0x208/0x210 对象）与折痕渐变的具体 stops。
- 0x110108(zone→state) 的完整查表（字段 0x60 等状态参与）；本轮没走完。
- 0x218 的两个分支（拖 vs 松）的精确触发点（调用者未追）。
- 松手阈值：本报告没有给出“翻或不翻”的阈值数字。

## 11. 复现（脚本均在 E:/tools/scratch/ireader-pageturn/）

```powershell
# 依赖：pip install capstone pyelftools
python vtdiff.py        # 5 类 vtable 地址/长度/尾部槽
python vtclass.py       # 48 个仿真实例虚函数的调用特征
python dumpwarp.py      # 0x10cbd4 圆柱映射（96 条）
python dump42.py        # idx42 0x10ebb8..0x10f988（884 条）
python dumpmesh.py      # 0x10fc0c 建 mesh + 0x10ea50 setTouch
python dumpmeshi.py     # 0x10aad8 mesh 初始化（网格数公式）
python dumpgrid.py / dumpgrid2.py   # 0x10aed8 步长求解
python dumpshadow.py    # idx41 阴影 + rodata 0x3c4cc0..0x3c4d70
python rodata.py        # 0x3c4ca0/π 等常量
python labels.py        # idx39 调试标签；idx38
# deep.py = ELF/反汇编 helper（由 n4/n5/n7 等积累而来）
```

> 本报告不含可复制的大段掌阅反编译代码；公式为从汇编读出后重写的独立表达。未改 app 代码、未提交、未用真机/MuMu。
