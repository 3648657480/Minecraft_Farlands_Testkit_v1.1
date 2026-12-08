我们在继续 W2。上一轮你给的方案已部分落地，现在卡在具体迁移点上，需要**决策 + 代码级改动清单**，不要再给原则性建议。

## 已落地并验证

1. `SectionPos` 打包从 28+28+8 改为 **29+29+6**（X 占 bit35-63，Z 占 bit6-34，Y 占 bit0-5）。纯算术探针验证 ±4.29e9 方块、Y∈[-32,31] 往返无损。
2. 构建期类型迁移工具新增 4 个 Spec：`ChunkPos.getMinBlockX/getMaxBlockX/getMinBlockZ/getMaxBlockZ` → `()J`（实现为 `xLong()<<4 (+15)`），整 jar 11383 类、callSites 从 2989 升到 3098，桥接方法自动生成。
3. 重建链：patched-prev.jar → widesrc 覆盖 → 类型迁移（成功）→ 源码覆盖编译（**失败**）。

## 当前 16 个编译错误（都是新 long getter 赋给 int）

```
ServerLevel.java:507  int minX = chunkPos.getMinBlockX();
ServerLevel.java:508  int minZ = chunkPos.getMinBlockZ();
ServerLevel.java:553  int minX = chunkPos.getMinBlockX();
ServerLevel.java:554  int minZ = chunkPos.getMinBlockZ();
ChunkGenerator.java:149  QuartPos.fromBlock(pos.getMinBlockX()),
ChunkGenerator.java:151  QuartPos.fromBlock(pos.getMinBlockZ()),
ChunkGenerator.java:466  int targetBlockX = chunkPos.getMinBlockX();
ChunkGenerator.java:467  int targetBlockZ = chunkPos.getMinBlockZ();
ChunkGenerator.java:649  int targetBlockX = chunkPos.getMinBlockX();
ChunkGenerator.java:650  int targetBlockZ = chunkPos.getMinBlockZ();
MaterialSystem.java:98  int minBlockX = chunkPos.getMinBlockX();
MaterialSystem.java:99  int minBlockZ = chunkPos.getMinBlockZ();
NoiseBasedChunkGenerator.java:114  new DensityVolume(16, h, 16, pos.getMinBlockX(), minY, pos.getMinBlockZ())
NoiseBasedChunkGenerator.java:405  QuartPos.fromBlock(sourcePos.getMinBlockX())
NoiseBasedChunkGenerator.java:406  QuartPos.fromBlock(sourcePos.getMinBlockZ())
NoiseBasedChunkGenerator.java:603  random.setDecorationSeed(seed, center.getMinBlockX(), center.getMinBlockZ())
```

## 实机证据（2^31−1 处）

```
[WGR] out-of-region request chunk=(-134217728,2) center=(134217729,2) dist=268435457
  at WorldGenRegion.getChunk -> LevelReader.getNoiseBiome -> BiomeManager.getBiome
  -> MaterialSystem.buildSurface -> NoiseBasedChunkGenerator.buildSurface
```

即 `MaterialSystem.buildSurface` 里 `minBlockX = chunkPos.getMinBlockX()`（int）在边界变成 `Integer.MIN_VALUE`，随后 `/16` 得到 `-134217728`，跨区请求风暴 → OOM → emergencySave 死锁。

`MaterialSystem.buildSurface` 的循环体是：

```java
int minBlockX = chunkPos.getMinBlockX();
for (int x = 0; x < 16; x++) {
   int blockX = minBlockX + x;
   ...
   Holder<Biome> surfaceBiome = biomeManager.getBiome(blockPos.set(blockX, startingHeight, blockZ));
```

`BiomeManager.getBiome(BlockPos)` 内部 `(int)pos.getX()`，`DensityFunction.sampleValue(int,int,int)` 全是 int。

## 我要你回答的

1. 这 16 处，哪些必须现在改 long，哪些用 `(int)` 保持旧语义？给出逐行判定和理由（不要“建议评估”）。
2. 在**不改 `DensityFunction`/`SamplerContext`/`DensityVolume` ABI** 的前提下，让 `MaterialSystem.buildSurface` 与 `NoiseBasedChunkGenerator.createNoiseChunk` 在 3e9 处拿到正确绝对坐标的最小改动是什么？请给出具体方法签名、字段类型、以及 int→long 的边界点。
3. `BiomeManager.getBiome` 这一层的 int API 是否必须加 long 重载？如果必须，重载的签名和内部 quart 计算怎么写才能保证安全域逐位一致？
4. 给一个可执行的顺序：先改哪个文件、编译验证点是什么、实机验收预期是什么。

仓库在 `C:\Project-G1.1`，你可以只读查看 `widesrc-typed/src/...` 里的现有源码。
