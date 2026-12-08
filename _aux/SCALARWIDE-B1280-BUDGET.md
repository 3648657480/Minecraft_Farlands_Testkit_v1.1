# scalarwide Binary1280 性能需求单

> 版本 1.2（2026-11-18）
> v1.1：`mulSmall` 按 4 路噪声 × 3 轴 = 11 次/sample 计（初版只算了 1 路）。
> v1.2：ScalarWide 2.0.2 破坏性分包——§9.1 数字改用 2.0.2 容器实测（≈1.48 ms），新增 §10 包名迁移与 vendor 清单。
> 适用：G1.1 远域地形生成的**采样坐标容器**（CWG / 香草密度链）
> 目标 JDK：25；线程模型：每 chunk 一个生成线程，互不共享
> 口径：**只约束远域路径**。近域（|坐标| < 2^53）继续走 double，不受本文件约束。

## 0. 一句话

Binary1280 只当"宽坐标容器"：每 octave 只允许 `×2^k`、取格点低 64 位、取小数高 53 位。
**1280×1280 的乘法/加法禁止进入热路径。**
50 ms/chunk 的目标下，宽容器总开销 ≤ 8 ms，即 387,100 次库调用平均 ≤ 20.7 ns/op。

## 1. 负载模型

| 项 | 值 | 说明 |
|---|---|---|
| 采样点 / chunk | **1,225** | 16×16×384，cell 4×8×4 → 5×5×49 个 cell 角点 |
| octave / sample | **56** | selector 8 + low 16 + high 16 + depth 16（CWG） |
| 单轴 octave / sample | **152** | 3×8 + 3×16 + 3×16 + 2×16（depth 无 Y 轴） |
| 角点 / sample | **448** | 56 × 8 |
| 角点 / chunk | 548,800 | 1,225 × 448 |

香草 26.3 是 40 octave，所有计数乘约 0.72；下表按 CWG 的保守值算。

## 2. 库调用计数（每 chunk）

| 调用 | 次数 | 说明 |
|---|---|---|
| `mulSmall`（1280 × 53/64 位） | **13,475** | 每 sample 11 次（4 路噪声：3+3+3+2 轴 × 频率） |
| `scalePow2`（×2^k） | **186,200** | 每 sample 152 次 |
| `floorLow64Frac`（融合） | **186,200** | 每 sample 152 次 |
| `sign` / `compare` | 1,225 | 只在 sample 边界 |
| **合计** | **387,100** | 8 ms → **平均 20.7 ns/op** |

如果 API 逼你拆成 `low64()` 和 `fracToDouble()` 两次调用，总数变成 **587,100**，单次目标从 20.7 ns 掉到 **13.6 ns**——这就是必须做融合接口的理由。

## 3. 预算与目标

50 ms/chunk 的估算切分：double 噪声核心 12 ms、宽容器 **8 ms**、spline/material/surface 20 ms、余量 10 ms。

| 调用 | 次数/chunk | 预算 | **目标 ns/op** | 红/软 |
|---|---|---|---|---|
| `mulSmall` | 13,475 | 2.0 ms | **148 ns** | 软（实测 74 ns，仍有余量；1 µs 也只多 3.4 ms） |
| `scalePow2` | 186,200 | 2.0 ms | **11 ns** | **硬**（遍历 limb 会到 20–40 ns） |
| `floorLow64Frac` | 186,200 | 3.5 ms | **19 ns** | **硬** |
| `sign` / `compare` | 1,225 | ~0 | **5 ns** | — |
| 每次调用分配 | 0 | 0 | **0 次** | **硬** |

三档预算（30 / 50 / 100 ms 每 chunk）：

| 调用 | 30 ms | **50 ms** | 100 ms |
|---|---|---|---|
| `mulSmall` | 93 ns | **148 ns** | 297 ns |
| `scalePow2` | 6.7 ns | **11 ns** | 21.5 ns |
| `floorLow64Frac` | 11.8 ns | **19 ns** | 37.6 ns |
| `sign/compare` | 3 ns | **5 ns** | 8 ns |

重算公式：

```
宽预算 W ≈ 0.16 × chunk 预算
目标 ns/op = 占比 × W × 1e6 / 每 chunk 次数
```

占比：`mulSmall` 25%、`scalePow2` 25%、`floorLow64Frac` 43.75%、余量 6.25%。

## 4. 反证：为什么全链必须禁止

| 全链操作 | 次数/chunk | 要在 8 ms 内完成 → 目标 |
|---|---|---|
| `mul`（1280×1280） | 4.25 M | **1.9 ns/op** |
| `add/sub`（1280×1280） | 3.70 M | **2.2 ns/op** |

20 个 limb 的 schoolbook 乘法约 400 次 word-mult，最好也在 100 ns 量级——**差 50 倍以上**。
所以结论不是"1280 慢"，而是"1280×1280 不能出现在热路径"。容器式（指数缩放 + 融合提取 + 64 位哈希 + double 插值）才落在预算内。

## 5. 实现约束

1. **零分配**：禁止每 op 新建对象；禁止 `BigInteger`、`String`、装箱进入热路径。
2. `scalePow2` 只改指数（O(1) 指数加减），**不得遍历 limb**。
3. `floorLow64Frac` 按指数定位，读 1–2 个 limb + 一次移位，融合返回"整数部分低 64 位 + 小数部分 double"。
4. `mulSmall` 走 20×1 word-mult，不要先转成 1280×1280。
5. `add/sub` 只允许出现在 per-chunk 初始化（`chunkKey×16 + local`），不进每 octave 循环。
6. 近域不得调用任何 Binary1280 路径（性能与逐位一致性都要求）。

## 6. 验收（sw 必须交这些）

1. **JMH on JDK 25**：每个 op 报 ns/op，含分配与 GC 影响；预热 ≥ 3 轮，样本 ≥ 1e6。
2. 操作数覆盖 2^53、2^600、2^1016、2^1027 附近，以及负坐标。
3. **单 chunk 集成**：远域生成 1 chunk，AsyncProfiler / JFR 的 Binary1280 self time ≤ **8 ms**。
4. **分配率**：每 chunk 宽路径分配 ≤ 0（JFR allocation 或 ThreadMXBean 统计）。
5. 判定：`scalePow2` / `floorLow64Frac` 超 2× 或每次调用有分配 → **不达标**；`mulSmall` 超 2× 可接受，但要在报告里注明。

### 6.1 先问这六个问题（施压清单）

1. 你们说的 add 100 ns 含分配吗？免分配版本是多少？
2. `mulSmall` 和 `mul(wide,wide)` 的实测 ns 各是多少？
3. `scalePow2` 是改指数，还是遍历 limb？
4. 有没有 `floorLow64Frac` 这种融合接口？没有的话，两次调用各多少 ns？
5. 每次调用分配几个对象、多少字节？
6. JMH 参数（JDK、预热、样本量、是否含 GC）是什么？

## 7. 不达标的退路

| 情况 | 退路 |
|---|---|
| `scalePow2` / `floorLow64Frac` 做不到 | 改定点 Int1152（窗口提取 O(1)），或把身份降到 512 位配 Binary640 |
| 只有 `mulSmall` 超 2× | 可保留（13,475 次 × 148 ns ≈ 2 ms，仍在 8 ms 内；涨到 1 µs 就不行） |
| 整体超 2× | 按 100 ms/chunk 预算重算（见 §3），或先只对远域做离线预生成 |

## 8. 适用范围与免责

- 数字是 CWG 56 octave、1,225 采样点的**保守估算**；香草 40 octave 时乘 0.72。
- 近域 double 路径不变；本文件只约束远域。
- 采样格、世界高度、octave 数一变，按 §3 公式重算。
- 本文的 50 ms/chunk 是设计目标，不是实测值；实测后以实测为准并更新本文件。

## 9. 与 sw 回单（`C:\Project-ScalarWide\docs\guide\B1280-CONTAINER.md`）的对账

### 9.1 数要重算一处

回单 §2 的 0.69 ms 用的是 v1.0 的 `mulSmall = 3,675`；按 v1.1 的 13,475 次重算（数字取 2.0.2 容器实测）：

| 调用 | 次数 | 单次（@2^1027 列） | 小计 |
|---|---:|---:|---:|
| `mulSmall` | 13,475 | 68.3 ns | 0.92 ms |
| `addSmall` | 13,475 | 12.8 ns | 0.17 ms |
| `scalePow2` | 186,200 | 0.32 ns | 0.06 ms |
| `floorLow64Frac` | 186,200 | 1.73 ns | 0.32 ms |
| `sign`/`compare` | 1,225 | 7.4 ns | 0.01 ms |
| **合计** | 387,100 | | **≈ 1.48 ms** |

对 8 ms 预算仍有 **5.4× 余量**，结论不变。旧稿里"0.69 ms 与 2.4 ms 打架"已在回单 v1.2 删除，只保留 1.48 ms 一个数。

### 9.2 四条语义：全部按回单默认确认

| 项 | 确认 | 理由 |
|---|---|---|
| 负数取数学 floor | ✅ 要 floor，不要截断 | 噪声参考实现就是 `floor`（CWG：`x>0?(int)x:(int)x-1`；香草 `Mth.floor`），frac 必须落在 [0,1) |
| 小数 53 位截断、不舍入 | ✅ 接受 | 远域没有 double 参考；确定性优先。近域走 double，不经过容器 |
| `mulSmall` 超 1252 位丢低位 | ✅ 接受 | 实际最大 `2^1027 × 171.1 ≈ 2^1034.4`，乘 53 位尾数后约 2^1088，远不到 1252 |
| 指数溢出抛异常 | ✅ 接受 | 失败要响，不能静默回绕 |

### 9.3 `compare` 超目标：不阻塞

`compare` 5.83 ns vs 目标 5 ns（1.16×）可以放过：它每 chunk 只有 1,225 次，折算 0.01 ms；把目标放宽到 **10 ns** 即可，不进红线。

### 9.4 API 还缺三项（G1.1 集成必需）

回单只给了 `set(long)`，但 G1.1 的坐标是"宽 chunk 键 ×16 + 局部偏移"：

1. **`setFrom(wide chunk coord)`**：把 1024 位 chunk X/Z 精确装进容器（冷路径，每 chunk 每轴一次）。`set(long)` 装不下 1024 位。
2. **`addSmall(long delta)`**：每 sample 加局部偏移 0–15（每 sample 11 次，约 13,475 次/chunk，按 10–20 ns 折算 ≈ 0.15–0.27 ms，仍在预算内）。
3. **`copyFrom(Binary1280)`**（或 `setFromBase`）：每 sample 从 chunk 基准复制，避免重新构造。

频率的乘法路径也请确认：`mulSmall((long)(freq 的 53 位尾数))` + `scalePow2(freq 的二进制指数 − 52)`，与 double 常量逐位一致。

### 9.5 不在本轮范围

- IEEE 位域打包：不需要，`floorLow64Frac`/`scalePow2` 走内部表示即可。
- 单 chunk 集成实测（回单 §6.1）：等 G1.1 的采样路径接上后，在生成线程里用 JFR 测，验收线仍是 8 ms。

## 10. ScalarWide 2.0.2 重新分包（2026-11-18）

ScalarWide 升到 **2.0.2**，包名全部重构（破坏性）。对 G1.1 的影响只有"从哪拿、叫什么"：

| 用途 | 1.0.x 旧位置 | 2.0.2 新位置 | 备注 |
|---|---|---|---|
| 采样容器 | `com.scalarwide.fp.Binary1280`（`fp/` 子项目） | **`com.scalarwide.mc.fp.Binary1280`**（+ 基类 `com.scalarwide.mc.fp.Container`） | 可变 scratch、零分配；**不要**误用同名的 `com.scalarwide.main.fp.Binary1280`（通用不可变值类型，语义/性能都不同） |
| 2560 键 | `com.scalarwide.mc.WideSectionKey2560` 等 | **`com.scalarwide.mc.integer.WideSectionKey2560`** 等 | 4 个类仍是自包含（只 import `BigInteger`/`Arrays`） |
| 文档 | `docs/B1280-CONTAINER.md` | `docs/guide/B1280-CONTAINER.md` | §9 引用已更新 |

### 10.1 vendor 清单（G1.1 侧，源码拷入、MIT 头 + NOTICE）

| 阶段 | 文件 | 目标包 | 依赖 |
|---|---|---|---|
| M1（身份） | `WideSectionKey2560` / `WideChunkPos` / `WideChunkCoord1024` / `WideSectionCoord512` | `com.scalarwide.mc.integer` | 无（仅 JDK） |
| P2（采样） | `Container` / `Binary1280` | `com.scalarwide.mc.fp` | 无（仅 JDK） |

- 只 vendor 这两个子集，**不**拷 `main.fp` / `main.integer` 的通用类型；
- 2.0.2 的 `Binary1280.java` 约 54 KB + `Container.java` 约 15 KB，均无第三方依赖；
- 记住上游版本号（当前 **2.0.2**），升级时整文件替换并跑上游 `mc.fp.Binary1280Test`（8 例）。
