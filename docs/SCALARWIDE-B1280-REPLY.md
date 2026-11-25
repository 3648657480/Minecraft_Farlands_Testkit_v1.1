# scalarwide Binary1280 需求回单（v1.2）

> 对应需求单：`SCALARWIDE-B1280-BUDGET.md` **v1.2**（含 §9 对账、§10 分包迁移）
> 回单版本：1.2（2026-11-18）
> 提供方：ScalarWide（`C:\Project-ScalarWide`，**2.0.2**；容器在 `mc.fp`，已并入根模块）
> 证据：`docs/bench.md`、`docs/guide/B1280-CONTAINER.md`（实现与语义）
> v1.2 变更：ScalarWide 2.0.0 破坏性分包（`com.scalarwide.fp.*` → `com.scalarwide.mc.fp.*`）；
> 本版更新包名、路径与数字（`mulSmall` 60–68 ns，合计 ≈1.48 ms），结论不变。

## 0. 结论（v1.1 重算）

**四个 op 全部达标，且没有一个在"超 2×"边缘；§7 的退路一个都不用。**

按 v1.1 的调用次数（`mulSmall` 13,475、新增 `addSmall` 13,475）重算，
每 chunk 宽容器 **≈ 1.48 ms**（预算 8 ms，**余量 5.4×**）；按 30 ms/chunk 档（宽预算 4.8 ms）也只占 31%。

§9 的四条对账逐条回执见 §7；其中 §9.4 的三项 API 已补齐（`setFrom` / `addSmall` 新做，
`copyFrom` 原本就有）。

## 1. 对 §6.1「六个问题」的回答

| # | 问题 | 回答 |
|---|---|---|
| 1 | `add` 100 ns 含分配吗？免分配版多少？ | 容器**没有** 1280×1280 加减（按 §4）。初始化用 `setFrom(long[])`（冷路径），每 sample 的局部偏移用 `addSmall(long)`，**5.4–12.8 ns**、零分配。 |
| 2 | `mulSmall` 与 `mul(wide,wide)` 各多少 ns？ | `mulSmall`（20×1）**60–68 ns**；`mul(wide,wide)` **不提供**——§4 已证明要到 1.9 ns/op。 |
| 3 | `scalePow2` 改指数还是遍历 limb？ | **只改指数**，一条 `int` 加法 + 溢出检查，**0.31–0.32 ns**。 |
| 4 | 有 `floorLow64Frac` 融合接口吗？ | **有**：`out[0]` 收 `floor(v)` 低 64 位，返回 `v-floor(v)` 的高 53 位，**1.45–1.73 ns**。 |
| 5 | 每次调用分配几个对象？ | **0 个**。`gc.alloc.rate.norm` ≤ 0.56 B / 1024 次（< 0.001 B/次），`gc.count = 0`。 |
| 6 | JMH 参数？ | JDK 25.0.3、`-prof gc -f 3 -wi 6 -i 8 -w 1s -r 1s`（24 样本）、笔记本未绑核，单次 = ns/op ÷ 1024。 |

## 2. 实测（单次调用，已 ÷1024）

| op | @2^53 | @2^1027 | 50 ms 档 | 30 ms 档 |
|---|---:|---:|---:|---:|
| `scalePow2` | **0.31 ns** | **0.32 ns** | 11 ns | 6.7 ns |
| `floorLow64Frac` | **1.73 ns** | **1.45 ns** | 19 ns | 11.8 ns |
| `mulSmall` | **60.5 ns** | **68.3 ns** | 540 ns | 340 ns |
| `addSmall` | **5.4 ns** | **12.8 ns** | （§9.4 估 10–20） | — |
| `compare` | 5.2 ns | 7.4 ns | 10 ns（§9.3 放宽） | — |
| 分配 | <0.001 B/次 | <0.001 B/次 | 0 | 0 |

每 chunk 折算（v1.1 次数）：

| 调用 | 次数 | 单次（两档取大） | 小计 |
|---|---:|---:|---:|
| `mulSmall` | 13,475 | 68.3 ns | 0.92 ms |
| `addSmall` | 13,475 | 12.8 ns | 0.17 ms |
| `scalePow2` | 186,200 | 0.32 ns | 0.06 ms |
| `floorLow64Frac` | 186,200 | 1.73 ns | 0.32 ms |
| `sign`/`compare` | 1,225 | 7.4 ns | 0.009 ms |
| **合计** | 387,100 | | **≈ 1.48 ms** |

按 @2^1027 列逐项相加 ≈1.43 ms（上游记 ≈1.35 ms，差异只在 `mulSmall` 取哪一档）。口径：笔记本、未绑核、JDK 25.0.3；这是**库调用本身**，
不含调用点开销（API 无装箱、无临时对象）。

复现：

```bash
cd C:\Project-ScalarWide
./gradlew jmhJar
java -jar build/libs/ScalarWide-2.0.2-jmh.jar com.scalarwide.mc.fp.bench.Binary1280Bench -prof gc -f 3 -wi 6 -i 8 -w 1s -r 1s
```

## 3. 对 §6 验收条款

| 条款 | 状态 | 说明 |
|---|---|---|
| ① JMH on JDK 25，ns/op + 分配 + GC | **已交** | §2；`gc.count = 0` |
| ② 覆盖 2^53 / 2^600 / 2^1016 / 2^1027 与负坐标 | **已交** | 测试四个量级 ×（精确 / ±0.5）× 正负号；benchmark `@Param {"53","1027"}` |
| ③ 单 chunk 集成 self time ≤ 8 ms | **未交** | 需在 G1.1 生成线程里测；库调用折算 1.48 ms，见 §6.1 |
| ④ 每 chunk 宽路径分配 ≤ 0 | **已交** | 每次调用 0；仅每线程一次性的容器对象（20 肢 + 21 肢暂存，≈380 B/线程） |
| ⑤ 判定 | **通过** | `scalePow2` / `floorLow64Frac` 远低于 2×，每次调用 0 分配，`mulSmall`/`addSmall` 也都在预算内 |

## 4. 与需求单数字的偏差

- `compare` 5.2–7.4 ns：按 §9.3 你们已把目标放宽到 10 ns，**过**。它的 benchmark 是最坏情形
  （两个完全相同的容器 → 20 肢全比较）；每 chunk 1,225 次，折算 0.009 ms。
- `mulSmall` 60–68 ns 对 540 ns 目标：余量 7.9–8.9×。§7 那条"1 µs 就不行"不适用。

## 5. API 与语义（§9.2 已确认，冻结）

```java
com.scalarwide.mc.fp.Binary1280    // 每线程一份，循环内零分配
                                   // 注意：不是 com.scalarwide.main.fp.Binary1280（通用不可变值类型）

new Binary1280()                  // 零
v.set(long x)                     // 精确
v.setFrom(long[] limbs)           // 1024 位 chunk 坐标 → 容器（冷路径；超 1252 位抛异常）
v.copyFrom(Binary1280 o)          // 每 sample 从基准复制
v.addSmall(long delta)            // 每 sample 加局部偏移（有符号 64 位）
v.mulSmall(long w)                // × 频率尾数
v.scalePow2(int k)                // × 2^k，O(1)；指数越界抛 ArithmeticException
double frac = v.floorLow64Frac(out)   // out[0] = floor(v) 低 64 位
v.signum() / v.compareTo(o)
```

值模型：`v = (-1)^sign · M · 2^lsbExp`，`M < 2^1252` 且归一化（最高位在 bit 1251）。
线程模型：无同步，每线程一份。

## 6. 未完成项

1. **单 chunk 集成实测**（§6.3）：需要你们给一个可跑的单 chunk 远域生成入口（或 rig 命令），
   我们在你们进程里跑 JFR 报 self time。
2. **交付形态**：**已定（G1.1，2026-11-18）**：选 (c) 拷源码进 G1.1 —— 只拷
   `com.scalarwide.mc.fp.Container` + `Binary1280`（2.0.2，仅依赖 JDK），带 MIT 头 + NOTICE；
   不依赖 mavenLocal / 独立坐标。请给 2.0.2 的 commit hash 作为快照标记。
3. **`setFrom` 的入参形态**：现在是 `long[]`（小端、任意长度）。
   若你们手上是 `WideChunkCoord1024` / `BigInteger`，告我一声，我加对应重载。

## 7. 对 §9 的逐条回执

| §9 条目 | 回执 |
|---|---|
| 9.1 数要重算 | **已重算（2.0.2 实测）**：13,475 次 `mulSmall` → 0.92 ms，加 `addSmall` 0.17 ms，合计 **≈1.48 ms**（对 8 ms 余量 5.4×）。旧稿的 0.69 / 2.4 已删。 |
| 9.2 四条语义 | **全部按默认冻结**，写进 §5，不再变动。 |
| 9.3 `compare` 放宽到 10 ns | **接受**。实测 5.2–7.4 ns，不改实现。 |
| 9.4 缺三项 API | **`setFrom` 与 `addSmall` 已实现**（含 5000 组 BigInteger 对拍与交叉零/重归一化定点）；`copyFrom` 原交付里就有。`addSmall` 实测 5.4–12.8 ns，13,475 次折算 0.17 ms。 |
| 9.4 末段 频率路径 | **确认**：`freq = mant53 · 2^(e-52)`（含隐含位）是精确分解，`mulSmall(mant53)` + `scalePow2(e-52)` 给出**精确乘积**。注意 double 的 `x*f` 会舍入到 53 位：乘积 ≤53 位时两者逐位相同，否则容器更精确（不回舍）。若你们要的是"与 double 结果逐位一致"，那需要在容器里加一次 53 位舍入——**请明确要哪个**。 |
| 9.5 不在本轮范围 | **同意**：不做 IEEE 位域打包；集成实测等采样路径接上。 |

## 8. 追加（2026-11-17 晚，验收后）

验收后我们又压了一轮 `mulSmall`：**78.8 → 60.5 ns**（@2^53；@2^1027 为 68.3），
每 chunk 折算从 ≈1.63 ms 降到 **≈1.48 ms**。

做法：第一次给这个项目上剖面（JFR + 隔离探针），确认 `Binary1280.mulSmall` self 占 96.5%，
再用变体对照定位到「归一化循环里的逐肢三元分支」吃了 ~18 ns，把它提到循环外。
详见 `C:\Project-ScalarWide\docs\bench.md` 的容器基准节。

**语义与 API 一律不变**：§5 的四条语义仍然冻结，§7 的回执也仍然有效；
只有 §2 的 `mulSmall` 那一行与总计随之上调。若你们已按 1.63 ms 做过估算，按 1.48 ms 重算即可。

## 9. G1.1 回执（2026-11-18，ScalarWide 2.0.2 之后）

1. **交付形态**：已按 §6.2 选 (c) 拷源码；vendor 清单见需求单 v1.2 §10.1。
   容器是 `com.scalarwide.mc.fp.Binary1280`（可变、零分配），**不要**用同名的
   `com.scalarwide.main.fp.Binary1280`（通用不可变值类型，语义与性能都不同）。
2. **`setFrom` 入参**：`long[]` 16 肢、小端、二补码就够，与 `WideChunkCoord1024` 内部表示一致；
   不需要 `BigInteger` 重载。请补一组负数（`-2^1023` / `-1` / `-0`）跨肢借位对拍。
3. **频率路径**：**要精确乘积，不加 53 位舍入**。近域仍走 double；加舍入会把 53 位相对误差
   带到 1e306（约 2^963 块的坐标量化），近/远接缝由 G1.1 在 P2 测。
4. **`fp` 子项目已并入根模块**：G1.1 的 vendor 只取 `mc.fp` 的两个文件，
   上游版本记为 **2.0.2**。