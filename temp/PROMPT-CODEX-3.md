你在 `C:\Project-G1.1` 仓库里工作。用户已授权你**直接修改代码**（workspace-write）。请只改仓库内文件，不要安装到游戏目录、不要启动游戏、不要联网、不要改 `AGENTS.md` 与 `docs/STATUS.md`。

## 目标

让 Minecraft 26.3 在 `+2^31−1` 与 `+3e9` 方块处**不再 OOM、不再发出负坐标跨区请求**；默认世界（正常坐标）行为与指纹必须不变（`topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526`）。Y 轴保持 320，不要动。

## 当前状态（已落地，勿回退）

1. `SectionPos` 打包已从 28+28+8 改为 **29+29+6**（`widesrc-typed/src/net/minecraft/core/SectionPos.java`），探针验证 ±4.29e9 方块往返正确。
2. 构建期类型迁移（`tools/typed/TypedJarTransform.java`）已把 `Vec3i.getX/Y/Z`、`ChunkPos.x/z`、`ChunkPos.getMinBlockX/getMaxBlockX/getMinBlockZ/getMaxBlockZ` 迁移为 long；整 jar 3088 个调用点，桥接方法 `farlands$*Int` 自动生成。
3. `BiomeManager` 已有 `getBiome(long x, int y, long z)`（内部 `getBiomeFromZoomOrigin(long,long,long)`），`MaterialSystem.buildSurface` 已用 long 列坐标 + `setLongX/setLongZ` + long biome 查询。
4. mod 侧的 F3 调试屏已改用 `getChunkNow`（原同步 `getChunk` 导致 0.2 FPS）。
5. 构建链：`26.3-A FarLands.patched-prev.jar` → `tools/widesrc.ps1 -Compile -Jar <jar>` → `TypedJarTransform <in> <out>` → `tools/typedcomp.ps1 -CompileOnly -Jar <jar>`。源码在 `widesrc-typed/src`，改完必须能通过 typedcomp 编译。
6. mod jar 装载前必须过 `tools/typed/AdaptModJar`（把 `()I` 调用改 `()J`+`L2I`、句柄改桥），否则 `NoSuchMethodError`。

## 最近一次实机崩溃（证据）

```
[23:26:26] Caused by: java.lang.OutOfMemoryError: Java heap space
[23:26:26] Caused by: java.lang.IllegalStateException: Parent chunk missing
```

此前同一条链：

```
[WGR] out-of-region request chunk=(-134217728,2) center=(134217729,2) dist=268435457
  at WorldGenRegion.getChunk -> LevelReader.getNoiseBiome -> BiomeManager.getBiome
  -> MaterialSystem.buildSurface -> NoiseBasedChunkGenerator.buildSurface
```

即 `MaterialSystem` 的 biome 查询曾用 int 折返坐标，已改 long；但后续 qrt/密度路径仍会把坐标折返，导致跨区请求风暴 → OOM。

## 你要做的

按此顺序实现，每步都要能通过 `.\tools\typedcomp.ps1 -CompileOnly -Jar <临时 jar>` 编译：

1. **quart 换算**：`ChunkGenerator.java` 149/151、`NoiseBasedChunkGenerator.java` 405/406 改用 `Math.toIntExact(pos.getMinBlockX() >> 2)` 形式（当前是 `(int)` 强转），保证 3e9 处 quart 正确、且不引入 int 折返。
2. **原点传递**：`NoiseBasedChunkGenerator.createNoiseChunk` 读 long 原点；`NoiseChunk` 增加 `private final long minBlockX/minBlockZ` 字段与访问器，新构造重载保留旧构造委托；`DensityVolume` 构造处只在边界显式 `(int)`。
3. **阻断风暴**：在 `WorldGenRegion`/`ChunkMap`/`ServerChunkCache` 任一路径上，若目标 chunk 与中心距离超过视距+生成半径（明显是折返坐标），**不要**继续生成；记录一次带 block/quart/chunk 数值的日志并返回空/null，避免递归。注意默认世界不能因此改变行为。
4. 若你在实现中发现前述判断有误（例如某处必须改 long 而不是 toIntExact），以代码与编译结果为准，并在最终说明里指出。

## 交付

- 直接在工作区改文件；
- 最后给出：改动文件清单、每步验证命令与输出摘要、仍未经实机验证的点；
- 不要提交 git（我会统一 review diff 后提交）。
