# 26.3 移植账本（G1 产品线）

> 版本 1.0.0（权威：仓库根目录 VERSION）

## 0. 需求基线（INF32768，2026-09-29 回收）

| # | 问题 | 答复（原意） |
|---|---|---|
| 1 | 真实坐标要求 | 沿用现有实现 |
| 2 | 精度开关标准 | **全链条**恢复 26.3 前的 double 语义（柏林噪声采样 → 最外层密度值存储），使边境之地延伸如 26.3 前；可直接参考 26.3 前原版代码 |
| 3 | 期限 | 无期限，能快就快 |
| 4 | 辅助功能 | 能保留的都建议保留 |
| 5 | 已知限制 | 相比 26.2 无新限制；已知距离现象参考英文 Wiki「Java 版距离现象」页 |
| 6 | 坐标标准 | 对方维护一份**噪声溢出位置表**：`docs/external/INF32768-noise-overflow-list.txt`（外部记录；R10：仅作特定条件下的参照，不作优劣判断） |

## 1. 环境接入（已完成）

- MC **26.3**（2026-09-15 正式版）client jar **无混淆**（11383 类）；Fabric loader 0.19.5；构建可达 `compileJava`。
- 映射：26.3 版本 JSON **无 `client_mappings`**；`mappings.tiny` 改为**从 jar 现场生成的恒等映射**
  （class 级，intermediary/official/named 同列）；26.2 映射留档 `mappings-26.2.tiny`。
  26.2 映射在 26.3 必挂（实证：`GlobalSettingsUniform#update(...)` 失配）。

## 2. 26.3 地形重写形状（第一版账本）

- **密度**：`levelgen.densityfunction.*` 新架构——`DensitySampler` / `DensityFunctionCompiler` /
  `DensityBuffer(Arena/Pool)` / `DensityVolume` / `TilingMode` / `CachingDensitySampler` /
  `ScopedDensityBuffer` / `generator.*` / `op.*`；值类型 **float**
  （`DensitySampler.sampleValue(...):float`、`PerlinNoise.get(...):float`、`addToVolume(...,float)`）。
- **表面**：`SurfaceSystem`、`OreVeinifier` **取消** → `levelgen/material/*` 规则集。
- **含水层**：`Aquifer` 变**接口**（`computeSubstance(int,int,int,double)` + `shouldScheduleFluidUpdate()`；
  `createDisabled(FluidPicker)`；嵌套 `Config/FluidPicker/FluidStatus/NoiseBasedAquifer`）。
- **其他**：`ChunkStatusTasks`/`ChunkGenerationTask` 新状态流水线；`NoiseSpawnFinder`/`SpawnTargetPoint`
  新刷怪搜索；`RandomSupport$Seed128bit`；`Column`/`Column$Line/Range/Ray`。
- **客户端**：`GpuBuffer` → `com.mojang.renderpearl.api.buffers.GpuBuffer`；`GlobalSettingsUniform` 仍在，
  但 `update(...)` 签名改变。

## 3. 失配全清单（实测：`Scanned 11383 classes, patched 27`，PATCH_REVISION 29）

### 3.1 补丁侧 — 9 个补丁整体失配（SKIP + 实测原因）

| 补丁 | 26.3 实测原因 | 26.2 任务 |
|---|---|---|
| NoiseChunkPatch | `NoiseChunk#forChunk` 不存在 | 宽采样 origin 挂钩 |
| OreFeaturePatch | `OreFeature: place/doPlace` 签名变 | 矿脉长坐标 |
| HeightmapPlacementPatch | `HeightmapPlacement#getPositions(...)` 不存在 | 放置器宽化 |
| PlacementModifierWidePatch | `placement method not found` | 放置器宽化 |
| CarverWidePatch | `WorldCarver#carveEllipsoid` 不存在 | 雕刻器宽列 |
| NaturalSpawnerWidePatch | `NaturalSpawner#spawnMobsForChunkGeneration` 不存在 | 刷怪窗宽化 |
| FeatureOriginWidePatch | `UnderwaterMagmaFeature#place` 不存在 | 特征 origin 宽化 |
| MonsterRoomFeaturePatch | `MonsterRoomFeature#place` 不存在 | 刷怪房箱子位 |
| BlockPosPatch | `BlockPos#<init>(Vec3i)` 不存在 | 容器宽化 |

### 3.2 部分命中（"patched" 与 "SKIP" 并存 → 命中部分未必正确，必须逐项复验）

`NaturalSpawnerWidePatch(2)`、`CarverWidePatch(3)`、`PlacementModifierWidePatch(2)`、`BlockPosPatch(1)`

### 3.3 存活命中（27 类，仍需 oracle 复验）

CarverWide(3)、StructureWide(4)、ChunkPos(2)、NaturalSpawnerWide(2)、PlacementModifierWide(2)、
SectionPos(1)、BoundingBox(1)、AquiferContext(1)、AabbClip(1)、BlockCollisions(1)、BulkSectionAccess(1)、
ViewArea(1)、SectionOcclusionGraph(1)、ClientChunkCache(1)、ClientChunkCacheStorage(1)、Wgr(1)、
DebugEntryPosition(1)、Vec3iWide(1)

### 3.4 mod 侧 — 12 文件编译失败 / 缺符号

| 符号族 | 现状 | 去向 |
|---|---|---|
| `DensityFunction`（`getValue(double,double,double)` ×16 等） | 不存在 | `levelgen.densityfunction.*` 新架构 |
| `SurfaceSystem`、`OreVeinifier` | 取消 | `levelgen/material/*` |
| `GpuBuffer` | 移动 | `com.mojang.renderpearl.api.buffers.GpuBuffer` |
| `NoiseChunk#preliminarySurfaceLevel()` / `router()` | 签名变 | 新 API |
| `Aquifer.create(NoiseChunk,ChunkPos,NoiseRouter,...)` | 签名变 | 接口 `createDisabled` 等 |

报错文件：`DensityFunctionsEndIslandMixin`、`FunctionContextMixin`、`GeodeFeatureRealCoordsMixin`、
`NoiseChunkMixin`、`OreVeinifierRealRandomMixin`、`SurfaceRulesContext1NoiseMixin`、
`SurfaceRulesContext2NoiseMixin`、`SurfaceSystemRealCoordsMixin`、`EndIslandMath`、`F3Helper`、
`GsuHelper`、`RealContext`

## 4. 工期粗估（R8 轮次口径；无期限/尽快）

| 工作包 | 内容 | 轮次 |
|---|---|---|
| P1 账本深挖 | 新管线坐标/精度路径 + 9 个失配补丁的新目标定位 | 2–4 |
| P2 重挂点+适配 | 补丁重写/复验 + mod 12 文件适配 + 正常坐标 oracle | 10–20 |
| P3 精度开关 | 全链 double 恢复（核心交付；先探明新架构挂点） | 4–8 |
| P4 验收记录 | oracle + 远域探针 + 噪声溢出表抽点 + 双模式记录 | 3–5 |
| **合计** | | **≈ 19–37 轮 ≈ 3–8 工作日（粗估，随 P1 细化）** |

风险最大项：**P3**（新架构是否保留 double 通路，P1 必须先探明）。

## 5. 证据

- 扫描日志：`C:\Users\EASON\AppData\Local\Temp\opencode\g1263-scan.log`（未入库）
- 26.3 client jar：`C:\Users\EASON\AppData\Local\Temp\opencode\g3intake\26.3-client.jar`

## 6. 完整性事件：外部写入（2026-09-29 19:54:37/38）

**事件**：2026-09-29 19:54:37–19:54:38，本仓库 3 个文件被**本机 opencode 之外的进程**写入：
1. `patcher-core/src/main/java/com/farlands/g2/patch/FarLandsPatcher.java`（`PATCH_REVISION 29`、补丁容错/skip 报告）；
2. `patcher-core/src/main/java/com/farlands/g2/patch/GsuPatch.java`（目标缺失 → 跳过而非抛异常）；
3. `mod/build.gradle`（重新启用 jar 处理器；注释文本 "Fault-tolerant as of PATCH_REVISION 29…"）。
前两个文件的写入发生在根提交 `594841f`（19:53:20）**之后**，被提交 `aad80c2`（19:59:03 命名纠正）无意纳入。

**溯源结论（已穷尽本机可用手段）**：
- 全部 opencode 会话在写入窗口 [19:54:20, 19:56:20] 内 **0 条工具活动**（`opencode.db` 取证）；
- 本会话无对应 edit/write 记录；G1 侧无此框架（G1 `PATCH_REVISION=4`、`GsuPatch` 仍抛异常）；
- `.claude` 等已知工具窗口内无活动；两次写入间隔 1 秒，形态为脚本/工具批量写入；
- ⇒ **写入者未能确定**（非本机 opencode 会话）。请项目成员排查并行使用的其他工具/代理。

**处置（复核后采纳）**：内容逐行复核（均为构建期行为：补丁跳过+报告、守卫、处理器重开；
正常坐标零影响），且已被 20:18 的 26.3 失配扫描**执行验证**（`Scanned 11383 classes, patched 27`）。
留存指纹：
- `FarLandsPatcher.java` SHA-256 `3F02908822C48A103ECFE22520A0AB010EBDC0E7001AB8DF4B0A5BEE50D542C0`
- `GsuPatch.java` SHA-256 `85630F595CEA6B9942A4CF990614ABD1A6DDDD8D59D410233AA2A751F3E6692D`
- 汇总 diff（含 mod/build.gradle 外部段）SHA-256
  `C9CD38F1537ED8605BC385264B3E8F7D1F22A8C2A6DDF995FD31BD8E4952F176`（temp，未入库）

## 7. P1 账本深挖：精度路径与补丁新目标（2026-09-29）

### 7.1 精度路径对照（P3 核心依据）

| 环节 | 26.2（前版：double 链） | 26.3（现版：float 链） |
|---|---|---|
| 密度接口 | `DensityFunction.compute(FunctionContext): double`、`fillArray(double[], …)` | `DensityFunction.compileSampler(CompileContext): DensitySampler`、`range()`、`domainAxes()` |
| 采样值 | double | `DensitySampler.sampleValue(…): float`、`sampleVolume(…)` |
| 值存储 | `double[]` | `DensityBuffer{ protected final float[] values }`（`set/get/addTo(int,float)`） |
| 采样域 | `NoiseChunk.forChunk(ChunkAccess, RandomState, …)`、`getInterpolatedDensity(): double` | `NoiseChunk(RandomState, Beardifier, NoiseGeneratorSettings, FluidPicker, Blender, DensityVolume)`；`DensityVolume{ int sizeX/Y/Z, int minBlockX/Y/Z, int stepBlockX/Y/Z }`（整块网格） |
| 噪声内核 | `PerlinNoise{ ImprovedNoise[] noiseLevels; DoubleList amplitudes; double lowestFreq*Factor }`（全 double 插值） | `PerlinNoise extends GradientNoise`：`get(double,double[,double]): float`、`sampleAndLerp(int,int,int,float,float,float,float): float`；`GradientNoise{ double offsetX/Y/Z; static double wrap(double); float gradDot(int,float,float,float) }` |
| 缩放 | — | `generator.NoiseFunction{ double xzScale; double yScale; DensityFunction shiftX/Y/Z }` → `compileSampler` |

**结论**：26.3 保留 **double 输入坐标**（`get(double…)`、`wrap(double)`、`xzScale/yScale`），
但**晶格索引 int、插值分数 float、返回值 float、密度缓冲 float**；前版为 `ImprovedNoise` 全 double
插值 + `compute():double` + `double[]`。⇒ **P3 = 把这条链恢复为 double**（可对照 26.2 的
`ImprovedNoise`/`PerlinNoise`/`DensityFunction` 实现；本机有 26.2 dev jar）。

### 7.2 9 个失配补丁的新目标（P2 用）

| 补丁 | 26.3 新目标 |
|---|---|
| NoiseChunkPatch | `NoiseBasedChunkGenerator.createNoiseChunk(ChunkAccess, StructureManager, Blender, RandomState, NoiseSettings)` 与 `private static chunkVolume(ChunkAccess, NoiseSettings): DensityVolume`（`forChunk` 已无） |
| OreFeaturePatch | `OreFeature.place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos): boolean`；`doPlace(WorldGenLevel, RandomSource, double×6, int×5): boolean` |
| HeightmapPlacementPatch | `HeightmapPlacement.modify(PlacementContext, RandomSource, BlockPos, Consumer<BlockPos>): void` |
| PlacementModifierWidePatch | `PlacementModifier.modify(PlacementContext, RandomSource, BlockPos, Consumer<BlockPos>): void` |
| CarverWidePatch | `WorldCarver.carveEllipsoid(ChunkPos, double×5, CarverOutput, CarveSkipChecker): void`；`carve(WorldGenerationContext, RandomSource, ChunkPos, ChunkPos, CarverOutput): boolean` |
| NaturalSpawnerWidePatch | `NaturalSpawner.spawnMobsForChunkGeneration(ServerLevelAccessor, BlockPos, ChunkPos, RandomSource): void`；`getTopNonCollidingPos(LevelReader, EntityType, int, int): BlockPos`（仍 int） |
| FeatureOriginWidePatch | `UnderwaterMagmaFeature.place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos): boolean` |
| MonsterRoomFeaturePatch | `MonsterRoomFeature.place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos): boolean` |
| BlockPosPatch | 构造仅 `BlockPos(int,int,int)`；`(Vec3i)` 已无（改用 `offset(Vec3i)` 等）；26.3 `BlockPos` 带 `PACKED_*`/`asLong()` 表示（需复核 Vec3i 字段宽度） |

### 7.3 mod 适配新 API 要点（P2 用）

- `Feature` 变**接口**：`place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos)`（无 `FeaturePlaceContext`）。
- 表面/雕刻：`MaterialRule.compile(MaterialRuleContext): RuleEvaluator`；`NoiseBasedChunkGenerator.buildSurface(…, MaterialRule)`、
  `generateCarvers(…, MaterialRule)`、`applyCarvingMask(…, CarvingMask$Filter)`、`buildTerrain(…)`、`doFill(NoiseChunk, ChunkAccess)`。
- `Aquifer` 接口：`computeSubstance(int,int,int,double)` + `shouldScheduleFluidUpdate()`；`NoiseBasedAquifer`
  保留同一 lattice 常量族（`X_RANGE…SAMPLE_OFFSET_X`、`FLOWING_UPDATE_SIMULARITY`）。
- `GlobalSettingsUniform.update(int,int,double,long,`**`float`**`,int,Vec3,boolean)`（26.2 第 5 参为 `DeltaTracker`）。
- `GpuBuffer` → `com.mojang.renderpearl.api.buffers.GpuBuffer`（接口：`size()/usage()/isClosed()/slice(long,long)`）。
- 刷怪新搜索：`NoiseSpawnFinder.findSpawnPosition(List<SpawnTargetPoint>, DensitySamplerSet)`。
- `ImprovedNoise` 在 26.3 `synth` 包中未见（待复核）——P3 若走"参考前版"需自带实现。

**风险提示**：`DensityVolume.minBlockX/Y/Z` 为 **int** ⇒ 远域真坐标在 26.3 新管线如何承载，
是 P2/P3 必须先量清的关键（大概率需在 `chunkVolume`/`createNoiseChunk` 处挂宽 origin）。

### 7.4 容器表示复核（P2 宽化对照）

- `Vec3i`：`private int x/y/z`（**仍 int**）；`BlockPos extends Vec3i`，另有 `PACKED_HORIZONTAL_LENGTH`/
  `PACKED_Y_LENGTH`/`PACKED_*_MASK`/`asLong()` 的打包 long 表示（用于序列化/索引，不是加宽存储）。
- `ChunkPos`：`private final int x/z` + `pack()/unpack(long)/getX(long)/getZ(long)`（打包 long）。
- ⇒ G2 的容器宽化（`Vec3iWidePatch`/`ChunkPosPatch`/`BlockPosPatch`）在 26.3 上**仍有对应结构**：
  扫描显示 `ChunkPosPatch: 2`、`Vec3iWidePatch: 1` 命中；`BlockPosPatch` 因 `(Vec3i)` 构造消失而失配（见 §7.2）。
- `SectionPos` 需按 `net.minecraft.core.SectionPos`（包路径）复核。
- **合成噪声栈**：26.3 `synth` 包为 `GradientNoise`/`NoiseStack(Perlin/SmearedPerlin)`/`SimplexNoise`/
  `NormalNoise`/`BlendedNoise`/`LegacyFbmInitializer`，**无 `ImprovedNoise`** ⇒ P3 若采用"参考前版"路线，
  需自带/移植 26.2 的 `ImprovedNoise` 全 double 实现。

## 9. P2（G1 基线）：26.3 移植进展与正常坐标 oracle（2026-09-29）

**基线纠正**：此前误以 G2（宽域/弃 epoch）为基线。已整体切换到 **G1 main（epoch 引擎）**；
G2 基线内容与 128 个残留文件已移除；26.3 接入物保留（恒等映射等）。提交 `2b1513c`。

**实测（G1 基线，26.3）**：
- 补丁集（wide+continuity+epoch=true）：`Scanned 11383 classes, patched 15`；
  SKIP 2：`GsuPatch`（`GlobalSettingsUniform#update` 签名变更）、`NoiseChunkPatch`（`NoiseChunk#forChunk` 不存在）。
  `ChunkPosEpochPatch` 等纪元补丁正常命中。
- 补丁框架：加入失配容错（SKIP 记录 + 报告），`PATCH_REVISION 4 -> 5`。
- mod 侧：B 线过时文件 12 项停用（见下清单）；epoch mixin 重挂点：
  `SpawnFinderEpochMixin` → `NoiseSpawnFinder.findSpawnPosition`；
  `PlayerSpawnFinderEpochMixin` 去除 `getSpawnPosInChunk`（26.3 已重写），保留 `findSpawn` 覆盖。
- 服务端冒烟（seed 12345，epoch=0）：`[FarLands-G1] EPOCH set to real (0.0,0.0)`、
  `setInitialSpawn skipped (epoch active, spawn = local origin)`；两坐标 `gen OK`。

**正常坐标 oracle（patched+mod+epoch vs vanilla 26.3，同种子）**：

| 坐标 | vanilla | mod(epoch=true) |
|---|---|---|
| (0,0) | `surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526` | **同左** |
| (62,62) | `surf=b9216bad2029 floor=8682357e5167 biome=bb77ccfc9cac` | **同左** |

（与 26.2 历史 oracle 值亦一致——R10：仅本条件下。）

**停用清单（P3 在新架构重做）**：`DensityFunctionsEndIslandMixin`、`FunctionContextMixin`、`NoiseChunkMixin`、
`OreVeinifierRealRandomMixin`、`SurfaceSystemRealCoordsMixin`、`SurfaceRulesContext1/2NoiseMixin`、
`SurfaceRulesVerticalGradientMixin`、`GeodeFeatureRealCoordsMixin`、`RealContext`、
`F3Helper`（density 探针段）、`GsuHelper`（renderpearl 段）。

**待办（P3）**：① 全链 double 恢复（§7.1）；② B 线在新架构重挂点（surface/material、densityfunction、
feature/placement）；③ 2 个 SKIP 补丁重挂点；④ 远域探针 + 溢出表抽点（P4）。

## 10. P3 设计：真实坐标重挂点 + 全链 double（实测证据，2026-09-29）

### 10.1 采样坐标挂点（B 线；实测字节码）

26.3 的噪声采样器为 `densityfunction.generator.NoiseFunction$Sampler` / `$ShiftedXzSampler` /
`$ShiftedXyzSampler`（由 `NoiseFunction.compileSampler` 按 shift 是否为零构造）。
`Sampler.sampleValue(SamplerContext, int, int, int): float` 的坐标段：

```
iload x → i2d → dmul(×xzScale)      // 绝对 int 块坐标 × double 缩放
iload y/z 同理
invokeinterface Noise.get:(DDD)F    // 返回 float
```

即：**坐标是 int（2^31 回绕）、缩放是 double、返回值 float，且没有任何真实(epoch)坐标注入点**。
这是"26.3 上边境之地消失"的直接原因——噪声根本看不到 epoch。

**B 线重挂点**：把 `i2d` 换成 `FarProjection.unwrapX/Z/Y(int)`（G1 既有助手，返回真实 double 块坐标），
即 `FunctionContextRealPatch` 在新架构上的等价物。挂点：三个 `$Sampler.sampleValue` +
各自 `sampleVolume` 的 `Noise.addToVolume(...,D,D,F)` 调用；`BlendedNoise.compileSampler` 的采样器同型（待查）。

### 10.2 全链 float 面（实测签名扫描；"改回 double"清单）

| 类 | float 点 |
|---|---|
| `synth.Noise`（接口） | `get(DD)F`、`get(DDD)F`、`addToVolume(...,F)` |
| `synth.PerlinNoise` | `get(DD)F`、`get(DDD)F`、`noiseWithDerivative(DDD[F)F`、`sampleAndLerp(IIIFFFF)F`、`sampleWithDerivative(IIIFFF[F)F`；`get` 内分数 `d2f` 收窄 |
| `synth.GradientNoise` | `gradDot(int,float,float,float):float` |
| `synth.SimplexNoise` | `get(DD)F`、`get(DDD)F` |
| `synth.NoiseStack` | `get(DDD)F`、`get(DD)F`、`addToVolume(...,F)` |
| `synth.NormalNoise` | 签名无 float（内部已是 double） |
| `densityfunction.DensityBuffer` | `float[] values`、`set/setRange/addTo(int,float)`、`get(int):float`、`fill(float)` |
| `densityfunction.DensitySampler` | `sampleValue(…):float` |
| `densityfunction.SamplerContext` | `sampleValueCached(…):float` |
| `densityfunction.DensitySamplerSet` | `sampleValue(DensityFunction,int,int,int):float` |

### 10.3 分阶段（每步可独立验证 + 开关）

- **阶段 1（B 线重挂点，现象恢复）**：§10.1 的采样器 `i2d → unwrap` 补丁（新补丁类，登记于 wide/continuity 之下）。
  验收：远域（大 epoch）出现距离现象、正常坐标 oracle 不变。
- **阶段 2（全链 double）**：§10.2 逐个 float→double（描述符 + 调用点 `F2D/D2F` 调整），
  并入同一开关 **`farlands.noise_double`**（默认 ON）。验收：数值探针对齐 26.2 的 double 链 + 现象阈值对比。
- 参照实现：26.2 dev jar 的 `ImprovedNoise`/`PerlinNoise`/`DensityFunction`。

**风险**：阶段 2 是描述符级全表改动，为本项目最大单块工程量；建议**先做阶段 1 + 远域探针**，
把"现象是否回来"钉死，再决定阶段 2 的精确范围。

## 11. P3 阶段 1 实施与验证（2026-09-29）

**补丁**：新增 `NoiseSamplerRealPatch` —— 把 26.3 采样器的 int→double 收窄点换成 `FarProjection.unwrapX/Z(int)`：
- `NoiseFunction$Sampler` / `$ShiftedXzSampler` / `$ShiftedXyzSampler` 的 `sampleValue`（`ILOAD x/z; I2D`）
- `PerlinNoise.addToVolume`（`DensityVolume.blockX/blockZ(I)I + I2D`，区块填充路径）

注册于 `createDefault()`，受 **`farlands.noise_double`** 开关控制（默认 **ON**；`-Dfarlands.noise_double=false`
关闭 → 回到 26.3 原生 float 链）；`PATCH_REVISION 6 -> 7`；
`Scanned 11383 classes, patched 20`（本补丁命中 5 类）。

**验证**：
- epoch=0：正常坐标 oracle **逐位不变**（`(0,0) floor=8936c275d063 biome=4bf4e2ea5526`；
  `(62,62) floor=8682357e5167 biome=bb77ccfc9cac`）✓
- epoch=1e9 / 2^53：指纹与原点**不同**（epoch 确实进入采样链：`(0,0)` 由 ocean 变为 forest/stony_shore，
  地板与群系随 epoch 变化），且无崩溃 ✓

**仪器教训（R8，重要）**：`k0` 与 `k0-1` 在 double 层**是同一个数**（`k0 = m·2^28`，该量级 ulp=2^28；
`BigInteger.doubleValue()` 把两者压成同一 double，bit 模式相同）。因此 `k0/k0-1` 的"1 ULP 边界"
**不能用配置/采样路径观测**；远域探针应使用**量级桶**（§8 的 2^53/2^54/2^55/2^56/2^63），
与 G1/§8 的记录口径一致。附带修正：`FarConfig` 的 JVM 覆盖白名单加入 `epoch_x/epoch_z`
（精确 BigInteger；`farlands.spawnset` 走 double、会舍入）。

**下一步（P4）**：在量级桶上抽样（每桶 1-2 点）看量化特征（对量化步长）并与 §8/G1 记录对照；
随后按需展开 P3 阶段 2（全链 double）。

## 12. P4 首批量级桶探针（2026-09-29）

参数：seed `12345`；epoch 经 `-Dfarlands.epoch_x=<BigInteger> -Dfarlands.epoch_z=0` 精确设置；
`-TestGen "0,0"`；`rowX(z8)` = 16 个 WORLD_SURFACE_WG 高度（G1 harness 既有仪器）。

| epoch | 群系 | rowX(z8)（16 值） | topY |
|---|---|---|---|
| 0（原点） | ocean | `62×16` | 62 |
| 2^53 | stony_shore | `62×16`（岸线平地，信号被掩） | 62 |
| 2^54 | old_growth_birch_forest | `93,94,95,96,99,100,101,102,103,103,113,114,115,114,114,116` | 103 |
| 2^55 | snowy_taiga | `79,78,78,77,73,78,80,80,81,87,93,98,101,101,104,101` | 81 |

**对照（关键，R8）**：epoch=2^54 + `farlands.noise_double=false` → **与原点逐位相同**
（`surf=b9216bad2029 floor=8936c275d063 biome=ocean`、row `62×16`）。⇒
1) `NoiseSamplerRealPatch` 是 epoch 进入**地形与群系**的唯一通道（关掉 = 完全看不见 epoch）；
2) 开关双向验证（ON=patched 20 / OFF=patched 15）。

**未复现**：§8 描述的"2 格成对 / 4 格步长"量化特征未出现在该 16 格行中（2^54/2^55 行为 1 格步进；
2^53 点位是岸线平地，无信号）。可能原因（待测）：cell 插值掩盖、现象需要阶段 2（float→double）
或 B 线 surface/material 挂点、或需游戏内观感判据。**下一批探针**：2^53 的陆地行、2^56/2^63、
`floorWG` 行，以及采样器**数值探针**（同坐标 ON/OFF 直接比数值）。

## 13. P4 第二批：区间统计仪器与初步数字（2026-09-29）

**仪器**：testgen 增加 `statsX(pair=…,meanAbsD=…)` —— n×n 区域全部 chunk 的 WORLD_SURFACE_WG
相邻列相等比例与平均步长（海洋/平地区域自动给出 `pair≈1.000` 的"无信号"标记）。
**附带修复**：`EntityFluidInteractionFarGuardMixin` 的注入描述符 —— 26.3 `update` 返回 `boolean`；
此前任何加载 `EntityFluidInteraction` 的运行（海洋/流体特征必触发）都会 Mixin apply 崩溃 → Watchdog。

**实测**（seed 12345；5 区域 n=4；epoch=0 与 epoch=2^56）：

| 区域 | epoch=0（biome / stats） | epoch=2^56（biome / stats） |
|---|---|---|
| 0,0 | ocean / pair=1.000, meanAbsD=0.00 | grove / 0.602, 1.04 |
| 62,62 | frozen_ocean / 0.781, 0.55 | … / 0.538, 0.68 |
| 100,100 | … / 0.893, 0.16 | … / 0.846, 0.28 |
| 200,50 | … / 0.675, 0.44 | … / 0.806, 0.32 |
| 300,300 | ocean / 1.000, 0.00 | … / 1.000, 0.00 |

**局限（R8）**：epoch 改变群系（设计使然）→ 同坐标不同群系，pair 率不可直接对比；
需"同群系 / 大样本 / 分群系统计"或游戏内观感作为最终判据。
**现有硬证据**：epoch 确实进入噪声、地形与群系（对照 OFF = 与原点逐位相同，§12）；
量化特征的统计形式待更严格采样。

**大样本桶扫描（8 区域 × 4 桶，n=2；非海洋区相邻相等率）**：

| epoch | 非海洋 pair（样本） | 中位 |
|---|---|---|
| 0 | 0.917, 0.817, 0.592, 0.811, 0.970 | ~0.82 |
| 2^53 | 0.870, 0.469, 0.580, 0.906, 0.436, 0.748, 0.885, 0.490 | ~0.67 |
| 2^56 | 0.609, 0.565, 0.841, 0.930, 0.551, 0.592 | ~0.68 |
| 2^60 | 0.577, 0.622, 0.630, 0.570, 0.559, 0.993, 0.427 | ~0.63 |

**结论（本条件下）**：pair 率**不随 epoch 量级上升**（大桶甚至略低）——该统计量下未见距离量化特征。
群系差异仍是混淆项，但"趋势缺失"无法仅用混淆解释（量化若存在，大桶应系统性平台化）。
可选解释：cell 插值淡化、多噪声/样条混合、或现象需要尚未完成的部分
（**噪声值链 double（阶段 2）** 或 **B 线 surface/material 钩子**）。

**决策（R8：先测后改）**：先做**成本低、覆盖明确**的 P3-B（surface/material/feature 等 epoch 未覆盖钩子），
再重测；**阶段 2（描述符级大改）在收益获得证据前暂缓**。

## 14. 决定性参照测量：26.2-G1 vs 26.3 端口（2026-09-29）

方法：`git -C C:\\Project-G1 archive main`（**只读**）导出到临时目录，独立构建 26.2 G1（wide+continuity+epoch 补丁集），
与 26.3 端口在**同种子（12345）/ 同坐标 / 同 epoch** 下对比 WG 指纹。

**epoch=2^56（`farlands.spawnset=72057594037927936,100,0`）**：

| | (0,0) | (62,62) |
|---|---|---|
| **26.2-G1** | `surf=b9216bad2029 floor=58ca92e6ab2f biome=ocean` | `surf=b9216bad2029 floor=b0db188d96ba biome=cold_ocean` |
| **26.3 端口** | `surf=f17b3d07cb94 floor=db8dcd9a520e biome=grove` | `surf=f17b3d07cb94 … biome=fe71c74fed15` |

**结论**：远域行为**尚未忠实一致**（群系与地板均不同）。26.2 侧呈现"海洋/平板"退化（§8 意义上的远域形态），
26.3 端口则偏"正常地形"——差异点收敛到**远域采样链**（群系 climate 采样与/或密度值链精度）。
26.2 参照 = 26.3 端口的**保真基准**：差值就是剩余缺口清单的来源。
**下一步**：以该参照做 A/B，逐项定位分歧路径（优先群系 climate 采样：26.2 `FunctionContextRealPatch` 的
覆盖点 vs 26.3 `NoiseFunction$Sampler` 挂点）。

## 15. 参照 A/B @ epoch=1000：分歧是**结构性**的（2026-09-29）

同方法（26.2-G1 临时导出 vs 26.3 端口；seed 12345；`spawnset=1000,100,0`）：

| | (0,0) | (62,62) |
|---|---|---|
| 26.2-G1 | `floor=759b10a97e25 biome=bb77ccfc9cac` | `floor=5a7b9326771a biome=bb77ccfc9cac` |
| 26.3 端口 | `floor=0ca986a3ebbf biome=13652d50c995` | `floor=3e0b4a30c88d biome=fc3b659b6db2` |

**结论**：epoch=1000 处于 double 精确区（无任何指针精度效应）却已分歧 ⇒ 分歧是**采样路径/坐标语义**差异，
**不是精度**。候选假设：26.2 补丁点（`DensityFunctions$Noise/$ShiftedNoise`）吃的是**块坐标**，
而 26.3 的 `NoiseFunction$Sampler` 输入可能是 **quart/cell 坐标**——同样加 epoch、乘 scale 后位置不同。
**下一步（精确）**：给两侧 `FarProjection.unwrapX` 加"首批样本坐标日志"（debug 级），
跑同一 epoch 小值，逐条对比 `(输入 v → 输出)` 与调用点，定位语义差；再决定修挂点还是修公式。

**实测完成（同日）**：两侧日志显示 —— 公式**一致**（X: `v→v+1000`；Z: `v→v`，因 epoch_z=0），
且开头 12 条无 epoch 的调用逐条相同；但 **v 的集合/顺序不同**（26.2 有 Z 交错、v 序列不同）。
另全量扫描 `densityfunction/{generator,op}` 的 `*Sampler`：**除已覆盖的 3 个
`NoiseFunction$*Sampler` + `PerlinNoise.addToVolume` 外，无任何其他类做 int→double 坐标换算** ——
坐标覆盖是完整的。

**修正结论**：分歧根源是**两版采样几何（位置/缩放映射）结构性不同** —— 26.3 的重写把采样位置/scale
重新标定，在原点附近输出等价（逐位验证过），但**平移 epoch 后不再等价**。
⇒ **"与 26.2 远域逐位一致"仅靠注入 epoch 不可达**；要达到需移植 26.2 的整条采样几何（大工程）。
而需求原文是"边境之地能**延伸得像** 26.3 前那样远"（现象相似/阈值量级一致，非逐位相同）
——因此把"逐位一致"从验收标准降级为**调试参照**；验收按现象/阈值量级。

## 16. M3 首看部署（2026-09-29）

- **部署目标**：`D:\\Minecraft\\.minecraft\\versions\\26.3-Fabric 0.19.5`
  - pristine 备份 `26.3-Fabric 0.19.5.jar.bak`（41,483,720 B）；版本 jar 已替换为补丁版
    （patcher-cli 1.0.1：`Scanned 11383 classes, patched 20`，2 SKIP：`GsuPatch`/`NoiseChunkPatch`）；
  - mod：`mods\\farlands-g1-mod-1.0.1.jar`；`fabric-api-0.161.0+26.3.jar` 移入 `mods\\_disabled\\`（防混入冲突，可逆）。
- **客户端 mixin 段整体停用**（`farlands-client.mixins.json` 的 `client=[]`）：15 个渲染/客户端 mixin 尚未过 26.3
  一遍，且首看不依赖它们（epoch 世界客户端跑**本地坐标域**）；后续逐项移植 + 验证后回归。
- **观察流程（官方配置流程）**：新建世界 → 退出（生成 `<world>/farlands.properties`）→ 编辑 `epoch_x=<真实值>`
  （`epoch_z=0`）→ 重新进入（`createLevels` 时生效；出生点被强制 local `(0,100,0)` = 真实 `(epoch_x,100,0)`）。
- **判据（对照 §8）**：A = 出现阶梯/平板/瓷砖/同质（现象在）；B = "正常但不同"（现象未复现，与 P4 统计一致）；
  崩溃/卡死 = 补丁或客户端段问题（收集 `logs/latest.log`）。测试用独立世界，勿用主档。

**首看第一次实测（2026-09-29）**：启动 ✓、世界加载 ✓（625 chunk spawn、`EPOCH set to real (0.0,0.0)`）、
玩家进入后**客户端卡死**（区段缓冲一路撑到 1024，日志停摆；看门狗无 STUCK ⇒ **服务端未卡、客户端卡**）。
根因判断：**客户端段 jar 补丁（`ClientChunkCachePatch` 的线性回退扫描 / `ViewAreaPatch` 等）带着 26.2 假设
跑在 26.3 的客户端上，且配套客户端 mixin 未移植**——两边不一致。
**修复**：新增开关 **`farlands.client_patches`（26.3 默认 OFF）** 门住客户端 5 补丁
（ClientChunkCache / ClientChunkCacheStorage / ViewArea / DebugEntryPosition / SectionOcclusionGraph）；
`PATCH_REVISION 7 -> 8`；jar 重打（`patched 15`）。首看按"vanilla 客户端 + 服务端/epoch 补丁"运行。

## 17. M3 首看实测：§8 现象复现，仅"起点"移位（用户口述，2026-09-30）

- 用户报告：**此前记载的各量级现象在 26.3 上复现**（其余记载值貌似未变）；
  **唯一变化 = "边境之地起点"（条板墙/主地形改变 onset）位置移动**。
- 解读（R10：本条件结论）：起点属 §8.1 的"浮动层"（种子/epoch/管线均相关），26.3 的采样几何与 26.2
  不同（§15）⇒ 起点移位属预期；各量级量化档位（种子无关的"固定层"）保持一致。
- 与 P4 headless 统计（pair 率未见趋势）不矛盾：该统计量（高度相邻相等率）受群系构成混淆，
  与**可视结构**不等价 —— 目视判据优先。
- **M3 目视判据（除起点位）＝ A（现象在）通过。**
- 待补：26.3 条件下的**新起点实测值**（量级/坐标/判定标准；可用 §8.2 二分 + F3 `ULP` 行，或用户已观测值无头复验）。

### 17.1 无头起点扫描（2026-09-30，判据同 G1 的 k0：柱冻结）

- **判据定义**：柱 (0,0) 的 `floor/surfWG/biome` 与"已冻态"（`floor=2849a05adc61`,
  `surfWG=62`, `biome=4bf4e2ea5526`）全同，且对 epoch 改变不变（跨多个值同态）。
- 梯子（每档一个世界，`-TestGen 0,0`，settle 30s，epoch_x 精确覆盖）：
  - 2^60 / 2^64 / 2^68 / 2^69：**未冻**（各档 floor/biome 均不同，有陆地档）；
  - **2^70：未冻**（`floor=5f18ca622f7e biome=bb77ccfc9cac`）；
  - **2^70+2^60：已冻**；2^71 / 2^72 / 2^76 / 2^80 / 1.5e24..2.4e24：**已冻**（同一常数）。
- ⇒ **26.3 基准起点 bracket = `(2^70, 2^70+2^60]` = (1.180591620717411303424e21, 1.181744542222018150400e21]**。
- 对照 26.2-G1 记录 `k0 = 1.808764368955220493860864e24`（见 §8）：**新起点近 ~1500 倍（≈10.5 bit）**。
- 解释：26.3 新采样几何（§15）下，位置 double 的塌缩（采样位置随 far 量级退化为常数场）更早发生；
  用户见闻"起点变近、旧值已在起始区内"与本实测一致（R10：本条件结论，非对旧记录的否定）。
- **与需求#2（"让边境之地像 26.3 之前那样远"）的差距 = 待修项**：后续"全链 double / 注入点改造"
  的工作基准 = 同一把尺子把起点推回 1.8e24 量级（修完用本判据对比）。

### 17.2 判定基准与修复方向（INF32768 反馈，2026-09-30）

- 原版 26.3（未开启调试/特殊选项）**不会生成边境之地** ⇒ 不存在"26.3 侧的参照行为"；
  移植版的目标行为 = **对齐 26.2（G1）**。
- 因此 §17.1 的"起点提前"不是 26.3 行为问题，而是**本移植实现的问题（待修）**。
- INF32768 建议的修复路径：**直接与源码对比**（26.2/参照实现 vs 26.3 管线，找差异并消除）。
- **状态：用户/INF32768 侧进行多轮讨论，讨论后继续；在此之前本移植不推进新改动。**

### 17.3 三情况框架与讨论要点（2026-09-30，讨论中）

- ~~证据：原版 26.3 jar …无任何原生"边境之地"开关（**已作废**：扫描方法错误——读的是压缩 jar 的
  原始字节，zip 内 .class 为 deflate 压缩，字符串不可见；教训记入 §17.4）~~。修正后：原版 26.3
  **确有**原生调试旗标（`-DMC_DEBUG_ENABLE_FARLANDS` 等，见 §17.4）。
- 三情况（修正后）：
  - ① **26.3 + 原生调试旗标**（§17.4/§17.5）：官方"Like"模式——跳过折返 → 2^70 起全塌成同一常数（≠历史机制）。
  - ①' **26.3 + 本 mod（无旗标）**（§17.1）：现象表在 ✓；"冻结起点" ~1.18e21。
  - ② 26.3 原版：无边境之地（折返挡着）⇒ **非参照**。
  - ③ **26.2(G1) 记录**（判定基准）：机制 = 折返"误舍入"（`FARLANDS-MECHANISM.md` §1），onset k0 = 1.808764368955220493860864e24。
- 讨论问题（待多轮讨论后定）：
  1. 用户实机所见（§8 现象复现、"起点变近"）是在**旗标开还是关**下？（决定所见属于①还是①'）
  2. 对齐口径：①' 需不需要把"起点/机制"对齐到 ③（折返误舍入 @k0）？还是接受现象级相似？
  3. 改动边界：仅**注入点改造**（小）vs **按 26.2 引擎送坐标方式重建**（大）——允许到哪一步？

### 17.4 原版证据修正：26.3 原生"边境之地"调试路径存在（2026-09-30）

- 方法教训（R8）：读**压缩 jar 原始字节**搜字符串 = 无效（只能命中文件名）。正确：逐条目解压扫描
  （本次 27085 个 .class/.json/.properties/.txt 条目）。
- 命中（26.3-client.jar = 部署 .jar.bak，41483720B）：
  - `SharedConstants`：`MC_DEBUG_*` 旗标系统（`DEBUG_ENABLED` 主开关；`ENABLE_FARLANDS` 等）；
  - `SystemReport`：打印全部 `-DMC_DEBUG_*`（"Debug Flags"）——可用于运行时核验；
  - **`synth/GradientNoise.wrap`**：`DEBUG_ENABLE_FARLANDS` → **直接 `return x`（跳过折返）**；
  - `Aquifer$NoiseBasedAquifer` / `NoiseBasedChunkGenerator` / `FlowingFluid`：关流体生成/扩散旗标。
- 可信源对比（Vineflower；26.2 用 `26.2-Fabric 0.19.3.jar`，26.3 用原版 jar）：
  - 26.2：`PerlinNoise.wrap(x) = x - Mth.lfloor(x/3.3554432E7+0.5)*3.3554432E7`（无旗标；即机制文档 §1 的"误舍入"载体）；
  - 26.3：挪到 `GradientNoise.wrap`，同公式 + `|x|<2^24` 快速路径（惰性相同）+ **旗标跳过折返**；
    调用点：`PerlinNoise`/`SmearedPerlinNoise` 的标量与 volume 路径（`wrap(volume.blockX(...)*scale)`）。
- ⇒ 本移植注入点（`NoiseSamplerRealPatch`：`blockX→unwrapX`）在 `wrap(...)` **上游**：注入的真实坐标
  仍经过 26.3 折返（A/B 见 §17.5）。

### 17.5 旗标 A/B：折返开关改变远域状态（2026-09-30）

- 条件：`-DMC_DEBUG_ENABLED=true -DMC_DEBUG_ENABLE_FARLANDS=true`（服务器 JVM；`mod/build.gradle`
  已允许 `MC_DEBUG_*` 透传）；同 §17.1 判据（柱冻结；`-TestGen 0,0`；settle 30；种子 12345）。
- 结果（同档对照）：

| epoch_x | 无旗标（§17.1） | 有旗标（本次） |
|---|---|---|
| 2^70 | 未冻 (floor=5f18ca622f7e biome=bb77ccfc9cac) | **冻** (floor=80168488800e biome=86c09cb8d688) |
| 2^70+2^60 | 冻 (2849a05adc61 / 4bf4e2ea5526) | 冻 (80168488800e / 86c09cb8d688) |
| 2^80 | 冻 (2849a05adc61) | 冻 (80168488800e) |
| k0=1.8088e24 | 冻 (2849a05adc61) | 冻 (80168488800e) |

- 结论：① 旗标**作用于本移植的路径**（折返在注入坐标的下游 ✓，预期命中）；② 旗标模式 = 更早/更强的
  塌缩（2^70 起同一常数），**不是** 26.2 记录机制；③ "26.3+旗标"的官方 Like 模式与"26.2 误舍入机制"
  是**两种不同模式**——对齐目标需要讨论确认（§17.3 问题 2）。

### 17.6 方向决定（用户/INF32768，2026-09-30）——三状态隔离 + 机制对齐

- 用户澄清：三种状态的**区别仅在地形生成器等关键部分**；**原版也能到无限坐标**（所以 A 若在远域
  出现边境之地 = 我方需要排查的问题）。⇒ B 的"如何到达远域"不构成问题。
- 用户答复：
  1. **A/B/C 三状态都要"可切换并交付"**（B 也进交付，不是单纯实验室态）；
  2. 同上；
  3. **C 的对齐口径 = 代码行为对齐 / 机制对齐**（复刻 26.2 的折返误舍入机制，而非仅现象/量级）。
- 状态定义（最终）：
  - **A**：原版 26.3（干净 jar、无 mod、无参数）；
  - **B**：原版 26.3 + `-DMC_DEBUG_ENABLED -DMC_DEBUG_ENABLE_FARLANDS
    -DMC_DEBUG_DISABLE_LIQUID_SPREADING -DMC_DEBUG_DISABLE_FLUID_GENERATION`；
  - **C**：fork jar + 本 mod（无参数），目标 = 机制对齐 26.2。
- 落地：`tools\make-abc.ps1`（从 C 复制生成 A/B，永不改 C）+ `docs/THREE-STATES.md`（交付说明、
  切换、隔离规则、验收清单）。A↔C 正常坐标逐位一致（oracle 回归）；B 不与 C 混用。
- C 对齐工作的下一步（机制级）：用样点日志/坐标对比定位"~1.18e21 提前塌缩"与 26.2 送坐标方式的
  分叉点（`FARLANDS-MECHANISM.md` §1/§4-A 为机制基准；§15 为已知几何差异），再按源码对比修正注入链。

### 17.7 三状态改为"配置切换"并落地（2026-09-30）

- 用户修正要求：三状态用 **`farlands.properties`（世界生成页）或 JVM 参数**控制，**不分版本**。
- 实现（单版本，全部经 `FarConfig`）：
  - 新键 **`mode = vanilla | native | aligned`**（默认 `aligned`；非法值 `POLICY VIOLATION` halt）；
    `-Dfarlands.mode=` JVM 覆盖；创建世界"地形"页加下拉框；`WorldDraft` 键表已加。
  - `vanilla`（A）：`FarProjection.setEpoch` 在 vanilla 模式恒 no-op ⇒ epoch 休眠、钩子恒等。
  - `native`（B）：新 mixin `GradientNoiseNativeMixin`（`wrap` HEAD：native → `return x`）
    + `FlowingFluidNativeMixin` / `AquiferFluidNativeMixin` / `NoiseBasedChunkGeneratorFluidNativeMixin`
    （3 方法 4 点：native → 关流体，否则原值）。注册于 `farlands-world.mixins.json`（defaultRequire=1）。
    = 官方四旗标的配置版；与真旗标不混用。
  - `aligned`（C）：现引擎（对齐工作继续）。
- 版本目录方案废弃：`26.3-B 原生调试` 目录删除；`26.3-A 原版` 暂留为"纯原版对照"（验证后删）；
  脚本改名 `tools/make-vanilla-control.ps1`（只造对照目录）。
- 验证（无头，2026-09-30，seed 12345、(0,0)、settle 30）：
  - `mode=native` @2^70（epoch_x=1180591620717411303424）→ `topY=-65 floor=24f0da917e3a biome=86c09cb8d688`；
  - **真·四旗标参照**（同 epoch）→ **逐位一致**（同上）⇒ B 仿真忠实（wrap 跳过 + 关流体 3 方法 4 点）✓；
  - `mode=vanilla` + epoch_x=2^70 → 与**原点 oracle 一致**（`floor=8936c275d063 biome=4bf4e2ea5526`）
    ⇒ epoch 门控生效 ✓；
  - `aligned` + epoch=0 → 原点 oracle 不变 ⇒ 回归无损 ✓。

### 17.8 判据矩阵化 + 旗标/模式冲突 halt（2026-09-30）

- 用户指出：26.3 开调试旗标后地形可能**呈条纹状**，单点取点判断会失效 ⇒ **上矩阵**。
  - 落地：无头指纹新增 `mat=`（该区块 16×16 `WORLD_SURFACE_WG` 高度的 base-36 浮雕；min..max 归一、
    行主序、256 字符单行；绝对数值仍在 `wgHash`）。判据口径改为 **`wgHash` + `mat` + `rowX/rowZ` +
    `statsX`**；**不以单点 topY/floor 下结论**。
  - 首见：C2（native@2^70）的 `mat` = 全 `0`（均匀浮雕）——与"冻成一片"的既有结论一致。
- 用户第二点（模式 vs 官方 JVM 旗标）：**决定 = 冲突 halt（fail-fast）**。
  - 实现：`FarConfig.load()` 中，`SharedConstants.DEBUG_ENABLE_FARLANDS`（含主开关）为真且世界
    `mode≠native` → `POLICY VIOLATION` + 修复指引（去旗标 或 改 mode=native）；`mode=native` + 旗标 =
    放行（debug≥1 记一行）。
  - 理由：静默覆盖会产生无法归因的数据（R8/R9）。
  - 验证：
    - C1（旗标 + mode=aligned）→ `POLICY VIOLATION: official JVM flags are ON ... mode='aligned'...` ✓（无生成）
    - C2（旗标 + mode=native @2^70）→ 放行且与 `ref4f70` 逐位一致（`topY=-65 floor=24f0da917e3a
      biome=86c09cb8d688`），`mat` 字段在位（256 字符）✓

### 17.9 A 态保真缺口：传送边界检查（2026-09-30，已修）

- 发现（用户指出）：`/tp` 在本安装里能"去" 2^53 —— 直接原因 = 本项目自带的
  `TeleportCommandMixin`（原 `alwaysTrue`）把 26.3 的 `Level.isInSpawnableBounds` 守卫**无条件**
  改成 true。
- 26.3 原版对照（可信源）：`TeleportCommand.performTeleport`：`BlockPos.containing(x,y,z)`（int 饱和）
  → `!Level.isInSpawnableBounds` ⇒ `commands.teleport.invalidPosition`（>±3e7 直接拒绝）；方块域 int、
  区块域 `ChunkPos(int,int)`、边界 ±2.9999984e7 ⇒ 原版 `/tp 9e15` **不可能到达**。
- 该 mixin 的用途：epoch 世界局部窗口 ±2^26 sections（≈±1.07G 格）远超原版 30M 边界，必须放行局部
  远传送。
- **处置修正（用户纠正，见 §17.10）**：epoch/relocation/传送放行 = **三态共用的"到达远域"基础设施**，
  不能按 mode 关闭（否则 A 态也到不了远处）。传送放行恢复为无条件；A 态的真正区别 = **地形注入关闭**。
- 保留的教训：**A 态保真审计**（把其余无条件 patch/mixin 逐个过一遍，确认与预期差异面一致）仍列入待办。

### 17.10 三态语义修正（用户纠正）——epoch/realtp 三态共用；A = 关闭地形注入（2026-09-30）

- 用户纠正：**A/B/C 三态都要 epoch 和 `/realtp`**（"能到达无限坐标"的共用基础设施）；三者的区别
  **仅在地形生成器等关键部分**。初版的"vanilla 模式禁 epoch / 禁传送放行"是错的，已撤销
  （`setEpoch` 门控、`TeleportCommandMixin` 门控、`/realtp` 提示均还原）。
- 修正后的 A 实现 = 两处**地形**门控（`FarProjection`）：
  - `unwrapX/Z`：vanilla → `(double) v`（真实坐标不注入噪声；同时覆盖 B 线 sampler 注入与
    `FunctionContextRealPatch`/`NoiseChunkRealCoordsMixin` 两条路径）；
  - `epochSeedOffset`：vanilla → `0`（车雕/地物/结构/装饰种子 = 原版）。
  - 其余（epoch、重定位、`/realtp`、宽域补丁、传送放行、F3 显示）= 三态共用。
- 语义：A 态 `/realtp` 去远处看到 = **普通地形**（无边境现象）；"A 出现边境现象 = 注入泄漏 bug"。
- 验证（无头，seed 12345、(0,0)、settle 30）：
  - `mode=vanilla` + epoch=2^70（epoch 激活、注入关）→ 原点值（`floor=8936c275d063
    biome=4bf4e2ea5526`）⇒ 远处=普通地形 ✓
  - `mode=native` @2^70 → 不变（`topY=-65 floor=24f0da917e3a biome=86c09cb8d688`）✓
  - `aligned` @epoch=0 → 不变（原点值）✓

### 17.11 创建世界"三个页面"（FarLands 页签）重新挂载（2026-09-30）

- 用户指出：G1 的 3 个创建世界页签没搬过来。核查：3 个页签类（`FarLandsWorldTab` 主 /
  `FarLandsTerrainTab` 地形 / `FarLandsTestTab` 测试）与 `CreateWorldScreenMixin`（挂页签 + 创建时写
  `farlands.properties`）都在仓库里、内容与 G1 一致；缺的只是**"客户端整体停用"（`8ab8a39`）之后
  没有重新启用**（`9287940` 只恢复了两个 relocate mixin）。
- 26.3 目标核验（字节码）：`CreateWorldScreen.init()` 内 `MenuTabBar$Builder.addTabs(Tab[])` **恰好 1 处**
  ✓；`createNewWorldDirectory(Minecraft,String,Path)` 存在 ✓。
  （`MinecraftUnlockWarnMixin` 仍暂不启用：解锁实验室启动警告、与页签无关、默认 no-op。）
- 启用：`farlands-client.mixins.json` 的 client 数组加入 `CreateWorldScreenMixin`；构建 + 部署。
- 实测（用户）：创建世界界面应见 3 个页签（主/地形/测试）；"地形"页含 `mode` 下拉框；建完世界后
  `farlands.properties` 应含所选值。

### 17.12 native（官方 Like）语义实测：≥~2.9M 起固态地形=全空（2026-09-30）

- 触发：用户实机 native 测试（`/realtp` 到 k0/2^56/2^63）报告"地形完全不加载"。日志（`logs/latest.log`）
  证明：三次重定位均成功（archive、625 区块加载 ~4s、玩家登入、无异常）⇒ **到达没问题，区块内容是空**。
- 无头复现（seed 12345、区块 (0,0)、settle 30；判据=指纹 `sections=0`/全 air/`mat` 均匀）：
  | epoch | native | 对照 |
  |---|---|---|
  | 0.2M / 1M / 2.0M / 2.1M / 2.5M / 2.8M | 正常（sections 8-11） | — |
  | **2.9M / 2.95M / 3M / 4M / 8M / 16M / 2^24 / 2^25 / 2^30..2^63 / k0** | **空（sections=0）** | aligned @2^35/2^45/16.772M/40M = 正常 |
  ⇒ **native 起点 bracket = (2.8M, 2.9M]**（首档空=2.9M；待细测；本采样点）。
- **三重证明"空=官方语义，非本引擎/补丁问题"**：
  1. epoch 注入路径（上述阶梯）；
  2. **纯原版路径**：`mode=native` + epoch=0 + 本地远区块（TestGen `1048576,0` / `1500000,0`）→ 空；
     同位置**无旗标**（vanilla 折叠）= 正常（topY=107）；
  3. **无补丁 jar + 真·四旗标**（`-Dfarlands.patch=false` + 4 旗标 + mode=native，epoch=0，`1048576,0`）→ 空；
  另：§17.5 已验证 native ≡ 真旗标（bit-exact），§17.10 回归一致。
- 与既有认知的关系：折返（`wrap`）="防远守卫"；**去守卫（旗标）后，噪声在 |x|≈2.9M+ 的固态地形直接塌成
  全空气**——"边境之地-Like"在本构建下的形态=空/无地形（至少本种子、本采样点如此；4×4 区域一致）。
  **aligned（本引擎）不受影响**（同坐标正常/有现象）。
- 已修正：`IN-GAME-TESTS.md` 1b 预期（native 远处=空，非"条纹"）；`THREE-STATES.md` B 行描述。
- **"条纹"说法作废（2026-09-30 用户澄清：系其自行查得、非实测）**；本构建的旗标形态以实测为准：
  ≥~2.87M = 空（+结构残存）。结论口径：**官方旗标 = "拆除防护后的塌陷"（空），并非编年史意义的
  边境之地现象**；编年史/项目目标的那套现象来自**折返自身的失效**（正常防护路径，起点 k0≈1.808e24），
  属 aligned 引擎（起点偏差 = 待修主任务）。
- 追加（2026-09-30 晚）：起点收窄到 **(2,800,000 正常, 2,870,000 空]**（chunk (1,0) 同为空，非单点）；
  用户实机报的 **4,194,304（2^22）** 亦空（与其观察一致；"只剩下结构在生成"与机制一致——我们的指纹
  在特征阶段前置测量，地形阶段=全空气而结构阶段照常）。
- **归因闭环（2026-09-30 深夜）**：用户"A（纯原版）在 4,194,304 没地形"之谜已破——A 的 **PCL 每版本
  高级 JVM 参数**里带着四旗标（证据：`26.3-A 原版\PCL\Setup.ini` 的 `VersionAdvanceJvm:-DMC_DEBUG_ENABLED
  -DMC_DEBUG_ENABLE_FARLANDS -DMC_DEBUG_DISABLE_LIQUID_SPREADING -DMC_DEBUG_DISABLE_FLUID_GENERATION`）
  ⇒ 该次"原版"实测 = **原版 + 官方旗标** ⇒ 2.87M 起全空与其一致 ✓。A 的 jar 本身未动（SHA256 与
  `.jar.bak` 完全一致、mods 为空、json 无旗标）。
- **纯原版复核（vanilla-rig，无旗标）**：2,867,200 / 4,194,304 / 16,777,216 / 24,000,000 一带
  **全部正常地形**（topY 75~126、行数据有起伏；4×4 区域同）⇒ "4194304 没地形" = **旗标效果**，
  非原版问题、非 A 被改、非本引擎问题。
- 处置：已清空 A 配置的 `VersionAdvanceJvm`（恢复"纯原版对照"语义）；用户可复测（应见地形）。

### 17.13 修复：/realtp 第一次落地偏移（用户实机发现；2026-09-30）

- 现象（用户）：`/realtp <真实坐标>` **第一次会偏**，第二次及以后才准（之后稳定）。
- 机制（根因）：重定位后重新进世界时，`PlayerListMixin` 的"落地重置"把玩家放到 **local 原点
  (0.5,100,0.5)**（= 新 epoch 的坐标网格点、Y 强制 100）；而 `newEpoch = floorTo16(目标)` ⇒ 第一次
  落地 = 目标向下取整到 16 + Y=100。第二次调用时目标已在窗口内 → 走**精确直传** → 到位 ✓。
- 修复：
  - `FarRelocate.pendingLocalTarget`（double[3]）：/realtp 重定位分支存"真实目标 − 新 epoch"的残差
    与 Y（`RealTpCommandMixin`）；
  - `PlayerListMixin` 落地时优先消费该目标（精确落点），无则维持原 local-spawn 重置；
  - 重定位失败路径清除该目标（`MinecraftClientRelocateMixin` catch）。
- 状态：已构建部署；**待用户实机复核**（第一次应精确落在请求点）。
- 关联：G1-26.2 同源代码（`PlayerListMixin`/`RealTpCommandMixin` 同源）⇒ 该 bug **很可能也存在**
  （与用户判断一致）。G1 仓库为已发布只读，如需在 G1 线修复需另行安排。

### 17.14 主突变缺失的根因（重大）与第一层修复：26.2 折返的 long 饱和（2026-09-30 深夜）

- 对照实验（把 26.2-G1 参照复制到临时目录重建并跑同值同判据；seed 12345、(0,0)、settle 30）：

| epoch | 26.2-G1 参照 | 26.3 端口（修复前） | 判定 |
|---|---|---|---|
| 2^70 | `floor=5f18ca622f7e biome=bb77ccfc9cac` | 相同 | ✅ |
| 2^70+2^60 | `floor=2849a05adc61 biome=4bf4e2ea5526` | 相同 | ✅ |
| **k0** | **`topY=252`（平板，`sections=20`，`floor=eacd91eacca7`）** | **`topY=62`（死平）** | ❌ 分歧 |
| 2^53 | `floor=ff85a1dbe565 biome=4bf4e2ea5526` | `floor=fdf674449188 biome=13652d50c995` | ❌ 细节不同 |

- 结论：**"起点提前"的表述不准确**——1.18e21 起的"冻"两引擎相同（共同行为）；**真正的分歧 = k0 主突变未发生**
  （且 2^53 等结构化档的数值细节本就不同）。
- **根因（教科书级）**：26.2 折返用 `Mth.lfloor`（`(long)` 转换，**在 q=2^63 处饱和**）；26.3 重构改为
  `Math.floor`（double，不饱和）。**k0 = 2^88 / 171.103（171.103 = 限噪 xzScale 684.412 × 频率 2^-2）
  正是第一处 q 撞上 2^63 的坐标**——饱和使折返输出从 0 跳到 +2^25 = 主突变。⇒ 与 26.2 记录 k0 完全吻合。
- **第一层修复**：新 mixin `GradientNoiseLegacyFoldMixin`——aligned 时折返替换为 26.2 公式
  `x - (long)Math.floor(x/2^25+0.5)*2^25`（vanilla 保持 26.3 折返；native 仍然跳过）。已构建部署。
- 验证（无头）：k0 → **不再是死平**（`floor=80168488800e floorWG=-65`，事件发生 ✓）；2^70 / 2^70+2^60 不变 ✓；
  2^53 不变（符合预期——该档无饱和）。
- **尚差第二层（待办，单变量推进）**：k0 形态尚未到 26.2 的 252——两引擎在结构化档数值本就不同（biome/floor 皆异），
  疑因坐标乘算**顺序/舍入**差异（如主流：26.2 `(blockX*684.412)/80` vs 26.3 `blockX*(684.412/80)`）叠加可能的
  采样点阵差异（§15）。对齐后 k0 形态应完全一致。

### 17.15 注入覆盖审计（起步，2026-09-30 深夜）

- 方法：对比两仓库 mixin/patch 清单 + 26.3 jar 类名核对。
- **G1 有、26.3 缺的注入点（9 个）**：`SurfaceSystemRealCoordsMixin`、`SurfaceRulesContext1NoiseMixin`、
  `SurfaceRulesContext2NoiseMixin`、`SurfaceRulesVerticalGradientMixin`、`DensityFunctionsEndIslandMixin`、
  `GeodeFeatureRealCoordsMixin`、`OreVeinifierRealRandomMixin`、`NoiseChunkMixin`、`FunctionContextMixin`。
- 26.3 目标类现状（jar 核对）：
  - `SurfaceSystem`/`SurfaceRules` **已不存在**——26.3 重写为 `world/level/levelgen/material/`
    （`MaterialRuleContext`、`MaterialRules`、`material/rule/*`：`RuleEvaluator`/`BandlandsRule`/`OreVeinRule`…）
    ⇒ 旧 mixin 不能直搬，需重新定位注入点（即 P3-B 遗留的"surface/material hooks TBD"）。
  - `EndIsland` → `densityfunction/generator/EndIslandFunction$Sampler`；`GeodeFeature`/`IcebergFeature` 类名在。
- 下一步：逐项映射 26.3 对应调用点并补注入（单变量；每项对照 26.2-G1 指纹），先做 material 家族。

### 17.16 注入覆盖审计·第一步：material 家族移植（2026-09-30/10-01）

- 26.3 重写后的注入点定位（对照 26.2 旧点）：
  - `SurfaceRules$Context$1/$2` → **`MaterialRuleContext$1/$2.getAsDouble`**（`Noise.get(DDD)F`；用 `unwrapX/Z`）
    → 新 mixin `MaterialRuleContextNoise2dMixin` / `MaterialRuleContextNoise3dMixin`；
  - `SurfaceRules$VerticalGradientConditionSource` → **`VerticalGradientCondition$1.compute`** 的
    `PositionalRandomFactory.at(III)` → `FarRandom.at` → `VerticalGradientConditionMixin`；
  - `SurfaceSystem` → **`MaterialSystem`**（9 个 `Noise` 字段；scale 0.2/0.75/1.28/1.17/1.0）
    → `MaterialSystemRealCoordsMixin`（5 方法、9 处 redirect）。
- 验证：
  - epoch=0 回归：原点指纹不变（`floor=8936c275d063 biome=4bf4e2ea5526`）✓；
  - **生效性**：诊断标记（`-Dfarlands.diag.material=true`）实测
    `material real-coords active: epochX=9.007199254740992E15 first x=-32.0 -> 9.00719925474096E15` ✓；
  - 指纹口径提示：现有指纹（高度图）是**材料阶段之前**的指标——m53/mk0/m70c 与移植前一致属预期；
    材料效果以标记 + 实机视觉为准（后续可加"表层方块"摘要字段）。
- 相关发现：G1 侧也未注入"群系/气候"生成（唯一 Climate 混入是出生点搜索 `SpawnFinderEpochMixin`）
  ⇒ 2^53 的群系差异（我们 `13652d50c995` vs G1 `4bf4e2ea5526`）另有来源，列入后续审计。
- 下一步候选（可观察差异优先）：(a) 群系/气候子系统；(b) `BlendedNoise` **主流缩放顺序**
  （26.2 `(blockX*684.412)/80` vs 26.3 `blockX*(684.412/80)`；需 patcher + wrapper 同时覆盖
  `sampleValue` 与 `addToVolume` 两条路径）。

### 17.17 注入覆盖审计·收尾三小项：End 岛屿 / 晶洞 / 矿脉（2026-10-01）

- 26.3 对应点与移植：
  - End 岛屿：`DensityFunctions$EndIslandDensityFunction.compute` → **`EndIslandFunction$Sampler.sampleValue`**
    （`blockX/8` int 除法 → 真实坐标经 `EndIslandMath.heightValue`，与 26.2 同法）→ `EndIslandFunctionSamplerMixin`；
  - 晶洞：`GeodeFeature.place` 的噪声调用（26.3 为 `Noise.get(DDD)F`）→ `GeodeFeatureRealCoordsMixin`；
  - 矿脉：`OreVeinifier.lambda$create$0` → **`OreVeinRule.lambda$compile$1`** 的 `PositionalRandomFactory.at(III)`
    → `OreVeinRuleRealRandomMixin`（FarRandom）。
- 验证：构建通过（mixin 全部应用）；epoch=0 原点指纹不变 ✓；2^53 无崩、指纹不变（三项均不在该口径内，属预期）。
- 9 项缺失清单状态：material 家族 4 ✓、End/晶洞/矿脉 3 ✓；剩 2 项为 26.2 结构件
  （`NoiseChunkMixin` ≈ 26.3 已有 `NoiseChunkRealCoordsMixin`；`FunctionContextMixin` ≈ 26.3 机制不同）——待确认等价覆盖。
- 下一步（可观察差异主线）：**`BlendedNoise` 主流缩放顺序对齐**——预期同时解决 2^53 的 floor/biome 差异
  与 k0 形态（方案：patcher 改 `compileSampler` + 26.2 式采样器/包装，覆盖 sampleValue 与 addToVolume 两径）。

### 17.18 26.2 式采样器（`FarBlendedSampler`）第一版（2026-10-01）

- 实现：`BlendedNoise262Mixin` 包装 `BlendedNoise.compileSampler`（`FbmSet` 记忆化，避免二次消费随机源），
  epoch 路径委托到 `FarBlendedSampler`——逐格复刻 26.2 `compute`：主流 `(blockX*684.412)/80`、限噪
  `blockX*684.412`、`1/pow` 权重、层内折叠（`GradientNoiseLegacyFoldMixin` 已对齐）、`clampedLerp/512/128`。
  正常世界 / vanilla / native / epoch=0 → 原 26.3 采样器（快路径，逐位不变）。
- 结果（seed 12345、(0,0)、settle 30）：
  - epoch0 原点：**不变** ✓；2^70+2^60：`2849a05adc61` **不变** ✓（与 G1 一致保持）；
  - **2^53：`fdf674449188` → `bbedb73195a8`**（模拟器生效、数值变化——但 G1 = `ff85a1dbe565`，尚未对齐）；
  - k0：仍 `80168488800e`（≠ G1 `topY=252 floor=eacd91eacca7 sections=20`）。
- 残余差异候选（下一步）：
  1) 26.3 管线为 **float** 存储 vs 26.2 的 double——可能限制"逐位复刻"的上限（需评估可达目标）；
  2) **群系/气候路径疑似被过度注入**（G1@2^53 群系=其原点群系〔local〕；我们=另一值）——查明并决定是否收窄注入以对齐 G1；
  3) k0=252 的缺口另有成分（密度图其余节点/耦合），需逐节点对照。

### 17.19 主线深挖（2026-10-02 凌晨）：模拟器结构验证 + 1e5 分歧定位（非混合节点过度注入）

- 里程碑：**epoch=1 下模拟器与 G1 逐位一致**（`floor=540eea27c9ea` 两边相同）⇒ 26.2 式采样器的
  乘除顺序/1-pow 权重/层配对/fudge 参数**结构完全正确**；大数差异非结构错误。
- 诊断工具（已入码，默认关）：`-Dfarlands.diag.fold`（折返输入日志；26.3 与 26.2 参照件同款仪器）、
  `-Dfarlands.diag.no262`（禁模拟器，回原 26.3 链）。
- 1e5 分叉定位：
  - `no262` 测试：禁用模拟器结果**不变**（且都 ≠ G1）⇒ **差异不在 BlendedNoise 路径**；
  - 折返日志：G1 前 3000 条全部=限制流家族 [1.6,1.75]e7（19 唯一）；我们混入更多节点（91 唯一）；
  - **关键隔离**：锯齿家族 [1.85,1.95]e7 —— **G1 折返 0 次，我们 1434 次**；[1.4,1.6]e8 —— 两边都 0。
  ⇒ 假设（与全部证据一致）：**G1(26.2) 对"非混合噪声节点"（锯齿等）使用局部坐标（未注入）**，
    而我们的 `NoiseSamplerRealPatch` 注入**所有** `NoiseFunction$Sampler`（含这些节点）⇒ **过度注入**。
- **修复方向（下一步）**：对齐注入范围——jar 注入点改用独立辅助 `FarProjection.samplerX/Z`
  （aligned → 返回局部；其他模式 → 真实），BlendedNoise 的真实坐标由模拟器负责、材料/结构等保持真实；
  patcher 改 `NoiseSamplerRealPatch` 调用 `samplerX/Z` 并重打补丁 jar。预期：1e5 对齐后，再验 2^53/k0。

### 17.20 决胜定位：残余差异 = 26.3 管线的 float 精度（≈1e-7/值）——逐位复刻不可达

- 执行：samplerX/Z 范围修复（PATCH_REVISION 9→10，已重打 jar + 部署）。
  结果：**1e5 / 2^53 的群系回到 G1 值**（`4bf4e2ea5526`）✓（过度注入=群系差异根因确认）；
  但 floor 哈希仍不同（1e5：`41e2f35d3186` vs G1 `d992d66b397a`；2^53：`d29bd539212e` vs `ff85a1dbe565`）。
  `no262`@1e5 = 原点指纹（further 确认：范围修复后，aligned 的**唯一真实坐标通道 = 模拟器** ✓）。
- 格点级仪器（两边在 (100000±16, 64, ±16) 记录 BlendedNoise 输出；G1 经其 `RealCoords` 取真实坐标）：
  **81 个唯一格点全部"接近但不等"**——例：(100016,64,0)：G1 `0.15458849283386022` vs 我们
  `0.15458859614500398`（相对差 ~7e-7 = **单精度 epsilon 量级**）⇒ **残余 = 26.3 噪声管线以 float
  计算/存储**（`SmearedPerlinNoise.get():float` / `NoiseStack.get():float` / DensityBuffer float）
  **vs 26.2 全 double**。
- 推论：
  1. **在 26.3 管线上逐位复刻 26.2 地形不可达**（每值差 ~1e-7；被极远处的折返 ±2^25 敏感性放大
     → 高度/哈希/群系细节必然分叉）；
  2. 对齐目标应为**宏观/机制级**：机制（折返、long 饱和、k0 触发结构）✓、注入范围（samplerX/Z）✓、
     现象与顺序一致；精确指纹/起点桶位/群系细节属**固有版本精度差**；
  3. k0 表型差异（我们=流体海 vs G1=252）亦源于 post-jump 下游的 float/double 差。
- **待外部确认（INF32768）**：验收口径是否接受"机制对齐 + 现象级相似"？（逐位一致不可达，附本组实测。）
