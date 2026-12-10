# 精度采样战线（2026-12-10 开线）

> 目标：在任意绝对坐标（目标量级 1e307）上生成**连续、可复现**的地形。
> 前置已完成：绝对坐标全链路 `BigInteger`（提交 `945dbd4`、`73fc88c`、`1e4db61`），运行期局部坐标仍是 `int`。

## 1. 核心决定（待实现验证）

采样后端采用**格点哈希型噪声**：

```
cell   = floorDiv(absolute, cellSize)      // BigInteger
frac   = absolute − cell * cellSize        // 小量级，可用 BigDecimal 或 double
value  = interpolate(hash(cell + corner), frac)
```

- `hash(BigInteger cell)` 用格点坐标做整数混合（非 `long` 打包），任意量级无碰撞；
- `frac` 永远落在 `[0, cellSize)`，与绝对量级无关 → **滑动原点把性能问题消掉**的前提；
- 连续频率型噪声（`noise(freq × absolute)`）在 1e307 处没有分辨率，**不采用**。

## 2. 分层

| 区间 | 采样实现 | 用途 |
| --- | --- | --- |
| \|坐标\| ≤ 2^53 | 现有 double 路径（vanilla 密度链） | 近域逐位不变 |
| 2^53 < \|坐标\| | 本战线：格点哈希 + 小量分数 | 远域 |

两段在**重叠区必须一致**（容差：方块 ID 完全一致，密度 ≤4 ULP）。

## 3. 接口

```java
interface TerrainSampler {
    double density(BigInteger x, BigInteger y, BigInteger z);
    int surfaceY(BigInteger x, BigInteger z);          // 最高非空方块
    BlockState blockAt(BigInteger x, BigInteger y, BigInteger z);
}
```

- 由帧层提供绝对坐标（`FrameCoordinates.absolute*`）；
- 结果直接写入当前帧的局部区块（`ChunkAccess`），不经过任何绝对坐标的方块级容器。

## 4. 验收（先做最小一条）

**单列验证**，不接 Minecraft：

1. 取 `x = 10^307`、若干 `z`、`y` 扫描一段，输出密度与“地表高度”；
2. 要求：**不同 x 之间结果不同**（证明不是常量），且相邻坐标平滑（相邻列高度差 ≤ 若干格）；
3. 同一坐标两次运行结果完全一致（确定性）；
4. 记录单点耗时，估算每区块成本。

通过后再谈接入 `NoiseBasedChunkGenerator`。

## 5. 风险

- 格点哈希的**地形观感**（噪声频率、八度、插值曲线）需要调参，否则在近域与 double 路径不一致 → 重叠区会断崖；
- `BigInteger` 哈希与取模是主要开销，需要缓存“当前区块用到的格点”；
- 流体/含水层/表层规则都要同一套格点语义，缺一个就会接缝。
