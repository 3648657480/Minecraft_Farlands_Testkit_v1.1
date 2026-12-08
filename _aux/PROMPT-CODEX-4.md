继续修 `C:\Project-G1.1`。用户已授权你直接改代码。不要安装到游戏目录、不要启动游戏、不要联网、不要改 `AGENTS.md`/`docs/STATUS.md`。

## 最新崩溃（已装 jar 实测）

```
java.lang.ArrayIndexOutOfBoundsException: Index 268435573 out of bounds for length 459
  at Aquifer$NoiseBasedAquifer.computeSubstance(Aquifer.java:299)
  at NoiseBasedChunkGenerator.doFill(NoiseBasedChunkGenerator.java:533)
  at NoiseBasedChunkGenerator.lambda$buildTerrain$0(NoiseBasedChunkGenerator.java:445)
```

## 已做的改动（不要回退）

- `SectionPos` 29+29+6；`ChunkPos` 的 getMin/MaxBlockX/Z 已是 long。
- `BiomeManager.getBiome(long,int,long)`；`MaterialSystem` 用 long 列坐标；`MaterialRuleContext` 保存 `blockXLong/blockZLong` 并在 `getBiome()` 里用 `setLongX/Y/Z`。
- `Aquifer` 构造函数已改为 long 计算网格并把 `gridSizeX/Y/Z` 限制在 1..64（之前 int 回绕会分配 1.34 亿数组）。
- `NoiseChunk` 已有 long 原点字段与构造重载。

## 现在的矛盾

`Aquifer` 的缓存网格是按 `volume`（`DensityVolume`，int 原点，在远域已折返）建立的，且被限幅到 1；而 `computeSubstance` 用**真实 block 坐标**算 index → 越界。

## 你要做的

1. 读 `widesrc-typed/src/net/minecraft/world/level/levelgen/Aquifer.java` 的构造函数与 `computeSubstance`、`indexOfBlock`、`blockX/blockZ` 相关方法。
2. 给出并实现一个**索引与网格同源**的方案：index 必须由 `block - minBlock` 相对量计算，或网格必须覆盖请求的坐标；不允许再出现“网格限幅但索引用绝对坐标”的组合。
3. 如果结论是“在 int 原点体积下无法正确索引远域坐标”，就实现**明确的失败路径**：在 `NoiseBasedChunkGenerator.createNoiseChunk`（或 `doFill` 入口）检测到体积原点与真实原点不一致时，抛出带坐标的明确异常并让上层记录一次、停止该 chunk 的生成，而不是递归/OOM/AIOOBE。两条路选一条，说明理由。
4. 默认世界（|block| < 2^31−16）行为必须逐位不变；改完用 `.\tools\typedcomp.ps1 -CompileOnly -Jar <临时 jar>` 验证编译；不要安装。

## 交付

改动文件清单、每步编译证据、你的选择理由、仍未经实机验证的点。不要提交 git。
