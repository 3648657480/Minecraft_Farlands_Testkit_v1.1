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

## 6. 待确认（完整性）

- 补丁容错框架（`PATCH_REVISION 29`、`GsuPatch` 守卫、处理器重开）出现在 bootstrap 提交
  （`594841f`）中，**非本会话作者所写**；若为项目成员/代理所作，请确认后按基线沿用；否则需要溯源。
