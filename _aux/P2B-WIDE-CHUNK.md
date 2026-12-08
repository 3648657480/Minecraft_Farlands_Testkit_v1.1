# P2b 宽区块寻址（XZ）设计与切片

> 状态：设计 v0.1（2026-11-18），**未实现**。
> 前置：P2a 已给采样器注入每 chunk 原点；P2b 要解决"怎么在宽 X/Z 上真的加载/生成一个 chunk"。
> 纪律：不抄 G2；机制事实来自本机 26.3 jar（javap）。

## 0. 目标

在不使用 epoch / 局部域的前提下，能在宽 X/Z（int 之外）上调度、生成、读取一个 chunk，并对其地形做确定性验收。

非目标（本阶段不做）：客户端渲染、玩家可见的远域、完整存档兼容、ticket/距离系统的全量宽化。

## 1. 26.3 的事实（为什么不能只加个命令）

| 事实 | 证据 | 影响 |
|---|---|---|
| `ChunkMap` 的三张 holder 表是 `Long2ObjectLinkedOpenHashMap<ChunkHolder>` | `javap ChunkMap` | chunk 身份是 **packed long**，不是对象 |
| `ChunkPos.pack()` / `pack(int,int)` / `getX(long)` / `getZ(long)` 是 32+32 位打包 | `javap ChunkPos` | 宽坐标在 key 上直接别名；改 map 之前任何"宽 ChunkPos"都会被折叠 |
| `ServerChunkCache`/`ChunkSource` 的入口是 `getChunk(int,int)` | `javap ServerChunkCache`/`ChunkSource` | 上层 API 不传宽坐标 |
| ticket/distance 也以 long 打包为键（`DistanceManager`、`TicketStorage`） | 同上 | 只改 holder 表不够，调度会别名 |
| `WorldGenRegion` 构造需要 `StaticCache2D<GenerationChunkHolder>` + `ChunkStep` | `javap WorldGenRegion` | 没法"手工造一个 region 直接 buildTerrain"绕过 ChunkMap |

结论：**P2b 的核心是把 chunk 身份从 packed long 换成宽键**，不是加一个传送命令。G2 当年也是围绕这个做了一整套（我们不走它的实现）。

## 2. 方案比较

| 方案 | 做法 | 代价 | 结论 |
|---|---|---|---|
| A. 全量宽化 | holder 表/ticket/距离/存档/客户端全换宽键 | 数个里程碑，触及 26.3 新流水线 | 最终目标，但不能一口吃 |
| B. 服务端最小宽键（推荐先做） | 只在 opt-in 测试路径上：`ChunkMap` 加一张 `Map<WideChunkPos, ChunkHolder>` 与"宽调度"入口，生成/读取在内存完成；存档与客户端不动 | 中等；需要复制/旁路 `scheduleGenerationTask`、`getChunkRangeFuture` 的 key 路径 | **P2b-1** |
| C. 合成 ProtoChunk 直接 buildTerrain | 造 region 调 generator | `WorldGenRegion` 依赖 `GenerationChunkHolder`/`ChunkStep`，等于重写调度 | 不可行 |
| D. 采样器级验收（无 chunk） | 直接 `RandomState.getSampler(finalDensity).sampleValue` | 只能证明原点注入，不证明地形/存储 | 作为 P2b-0 的辅助 |

## 3. 切片

### P2b-0（可立即做，小）
- 在 testgen 里加 `-Dfarlands.testgen.densityprobe=<x>,<z>,<y>`：取 `RandomState` 的 `finalDensity` sampler，分别在"无原点 / 原点=宽坐标"下采样，打印值并断言：
  - 无原点 = 与 P2a 关闭时一致；
  - 有原点、且 |origin| 在 int 外时值不同；
  - 同输入两次一致（确定性）。
- 只验证采样链，不声称"远区块地形"。

### P2b-1a（已完成，2026-11-18）
- `ChunkMap` mixin 加 `@Unique Map<WideChunkPos, GenerationChunkHolder> farlands$wideHolders` + `WideHolderMap` duck 接口（put/get/count）；
- 证据（`-Dfarlands.testgen.wideholder=1`）：两个 chunk 的 **packed int 视图相同**（`aliasIntView=true`）但在宽键上不同（`distinctKeys=true`），各自 put/get 返回自己的 holder（`got1=true got2=true`），count=2；
- 默认 `(0,0)` 指纹不变。

### P2b-1b（未做）——真正宽调度
`ChunkGenerationTask.create` 的 bytecode 证明：
- 用 `pos.x()/z()`（**int 视图**）建 `StaticCache2D.create(x,z,radius,initializer)`；
- initializer 是 `getUpdatingChunkIfPresent(ChunkPos.pack(x,z))`（packed long）；
- `ChunkMap.getUpdatingChunkIfPresent(long)` / `getVisibleChunkIfPresent(long)` 都是 packed 键；
- `runGenerationTask` 用 `holder.getPos().pack()` 作为 dispatcher 的 key。

因此宽调度要么在 `ChunkMap` 上加"宽中心"层（ThreadLocal 宽中心 + 把 packed 查询重解释为宽坐标），要么复制 `ChunkGenerationTask` 的调度逻辑。前者更像 epoch 的局部技巧，后者工作量大；两条都需要先处理邻居/ticket/存档别名。**未验证任何远区块生成。**

### P2b-1b 实验记录（2026-11-18，失败）

- **假设**：手工构造 `StaticCache2D`（中心取宽 chunk 的 int 视图，cell 映射回宽坐标）+ `WorldGenRegion`，直接调 `NoiseBasedChunkGenerator.buildTerrain`，可绕过 `ChunkGenerationTask` 生成远区块。
- **预期**：`[WIDEGEN] chunk=… nonAir>0 hash=…`。
- **实际**：`CompletableFuture.join()` 永不返回，server watchdog 2 分钟后判死；堆栈 `MinecraftServer.runTestGen → CompletableFuture.join`，worldgen 线程无输出。
- **更正**：`buildTerrain` 的 executor 是 `Util.backgroundExecutor()`（ForkJoin），不是主线程；死锁原因未查明（线程 dump 里 ForkJoin worker 处于 idle，任务似乎未执行）。不能据此断定"直驱路径一定死"，但也不能算通。
- **结论**：`buildTerrain` 的 future 依赖真实调度器/holder futures，手工 holder 不会推进；`StaticCache2D`/`WorldGenRegion` 的 int 键是硬约束，复制调度无法绕过。要走 B，必须宽化这两个类型（P2b-1c），或接受"环绕 int 视图"的局部域（不采用：与 epoch 同类）。
- 探针代码已回滚，不留在仓库。

### P2b-2（存储）
- 宽 chunk 的落盘：自有的 sidecar（参考 Y-C1 的 `FarSectionStore` 思路，但按 chunk 而非 section 组织），主 NBT 不参与；
- 验收：write→reload→指纹一致。

### P2b-3（Tickets/距离/玩家/客户端）
- 另立设计；玩家可见的远域需要渲染层，不在本轮。

## 4. P2b-1 验收

| 检查 | 预期 |
|---|---|
| 默认（flag off） | `(0,0)` 指纹不变 |
| 宽 chunk (2^40,−2^40)，sample_wide on | 生成完成、无崩溃、指纹确定（两次一致） |
| 同一 chunk 关掉 sample_wide | 指纹不同（证明原点真的进了采样） |
| 与近原点同格式 chunk 对比 | 不要求相同（坐标不同），只要求"不是别名/不是空" |

## 5. 风险与注意

1. **持锁/线程**：`scheduleGenerationTask` 在 server thread 或 worker 上调用有锁约束；宽调度入口必须遵守现有调用点。
2. **邻居别名**：`getChunkRangeFuture` 会按半径拉邻居；邻居若仍走 packed long，会与近处 chunk 冲突或死等。P2b-1 只做单 chunk，邻居缺失要显式跳过并记录。
3. **ticket 不宽化**：没有 ticket 的 chunk 可能被卸载/不生成；P2b-1 用测试路径直接调度，不依赖 ticket。
4. **存档别名**：主 NBT 的 region 文件按 int 区键；P2b-1 禁止保存宽 chunk（或保存到 sidecar，P2b-2 再做）。
5. **客户端**：不看、不传、不渲染；避免触发客户端 chunk store 的 int 假设。
6. **性能**：`WideChunkPos` 的 hash/equals 比 long 贵；只用于 opt-in 测试路径，不进默认热路径。

## 6. 未决

1. 宽 holder 表的 key：`WideChunkPos` 对象（正确、慢）还是 64 位 hash + 碰撞校验（快、复杂）？建议对象。
2. P2b-1 是否允许"邻居不完整"的地形（结构/特征跳过）？建议允许，并在日志逐 chunk 记录。
3. 存档放 P2b-2 还是直接做"宽 region 文件"（文件名用宽坐标哈希）？

## 7. B1c 影响面评估（只读，2026-11-18）

### 7.0 手工 harness 实验记录（2026-11-18，放弃）

目标：不接真实调度器，用 `StaticCache2D` + `WorldGenRegion` + 自带 holder 驱动 `buildTerrain`，拿远区块地形证据。共 11 轮，每修一处就暴露下一处管线要求：

| 轮 | 现象 | 结论 |
|---|---|---|
| 1 | 空 holder → `Requested chunk unavailable` | region 构造时就用 `getChunkIfPresentUnchecked` 建 cache，不能返回空 |
| 2 | 宽 `ChunkPos` 的 long 字段让 `getChessboardDistance` 算成 2^40 → 全部判 null | region 数学要求 int 位置；宽坐标不能直接进 region |
| 3 | 改用 int pos (0,0) + 显式发布远原点 | 密度采样能进远坐标（P2a 生效路径） |
| 4 | FULL step 的 `directDependencies` 只有 1 项（`0=spawn`） | FULL step 的 region 本来就不服务邻居 |
| 5 | 表面构建按 block 外扩采样 → 邻居请求；回退到中心 chunk 后继续 | region 的邻居语义不可绕 |
| 6 | `Asking for biomes before we have biomes` | 手工 chunk 没走 BIOMES step |
| 7 | 补 `createBiomes().join()` 后仍报同一错 | 表面/生物群系 step 的绑定关系不是"先 createBiomes 再 buildTerrain"就能复刻 |

**结论**：手工 harness 等于重写 chunk-status 管线（holder futures、step 依赖、biomes 顺序、region 语义），不是捷径。**T-only 也必须接真实调度器**，而真实调度器要宽化 `ChunkMap` 的 packed 键与 ticket（P2b-1b 已证）。因此 P2b 是**多里程碑工程**，不是一两轮能验收的切片。

**建议**：把 P2b 标为 blocked（需要一次专门的"宽化 ChunkMap/ticket/cache"项目），先做不依赖它的 Y-C2 或 P2c；或者明确立项做全量宽化。实验代码已回滚。

对 26.3 jar 做了常量池反查（按类名字符串统计 referrers）：

| 类型 | referrers | 性质 |
|---|---|---|
| `StaticCache2D` | 13 | 管线内部（task/holder/step/region），public API 但 private 构造 |
| `WorldGenRegion` | 11 | generator/status task/blending/structure 少量入口 |
| `GenerationChunkHolder` | 10 | 管线核心 |
| `ChunkStep` | 12 | 管线核心 |
| `ChunkGenerationTask` | 5 | 调度器 |

结论：**管线本身很小**（约 13 个类），宽化不是"改整个游戏"，但 `WorldGenRegion` 是 int 视图的闸门。

### 7.1 int 假设清单

`StaticCache2D`：
- `minX/minZ/sizeX/sizeZ` int；`get(int,int)`/`contains(int,int)` 用 int 索引。
- 但 cell 内容可以是任意 T；**索引只需要与调用方的 int 视图一致**。若所有调用方都用"中心 int 视图 + 偏移"，cache 本身可零改动（这是 P2b-1c 的关键判断）。

`WorldGenRegion`：
- `getChunk(int,int)`、`getChunk(int,int,ChunkStatus,boolean)`：int chunk 坐标 → 必须改成"中心宽坐标 + 偏移"解析；
- `getBlockState(BlockPos)`/`getFluidState`/`getBlockEntity`/`destroyBlock`/`findBlocksIn`/`ensureCanWrite`/`isWithinWriteZone`：BlockPos 是 int 绝对坐标 → 必须把 BlockPos 解释为"区域局部（以中心 int 视图为原点）"，再映射回宽 chunk；
- `getUncachedNoiseBiome(int,int,int)`：quart 坐标 int → 生物群系采样会别名（P2c 之前接受）。

### 7.2 两类工作量

**T-only（地形：noise+surface+carver，无 features/structures）**
- `WorldGenRegion` 的 10 个方法改为 offset-aware（中心宽坐标 + int 偏移），内部持有 `Map<WideChunkPos, ChunkAccess>` 替代 `cache.map(...)`；
- `GenerationChunkHolder` 的 futures 由真实调度器提供（不能再用空 holder），否则 `buildTerrain` 仍不推进；
- 预计：**中等**（1 个 mixin 类 + 调度器接入），可在数轮内验证"远 chunk 的地形段"。

**F（features/structures）**
- feature/carver 生成的 `BlockPos` 在放置阶段会跨出区域，落到 `ServerLevel` 的 int 世界坐标；
- `StructurePiece`/`BoundingBox`/`StructureManager` 大量以 int 绝对坐标保存；
- 要正确，等于把"世界坐标"整体宽化到 BlockPos 层——**大工程**（G2 当年也止步于部分）。
- 预计：**数周–数月**，且会与 26.3 的 feature 系统持续冲突。

### 7.3 建议

1. 先做 **T-only**，明确"远区块只有地形，没有树/矿/结构"，作为 P2b 的可验收里程碑；
2. F 单独立项，不阻塞 T-only；
3. 若 T-only 也要求真实 holder futures，则必须先把 `ChunkGenerationTask` 的 cache 初始化改成宽（这一步正好落在 `StaticCache2D` 的"cell 内容宽、索引 int"判断上）。

## 8. C（客户端）可行性探针（只读，2026-11-18）

目标：判断"玩家可看见/可走远 XZ"能否作为补丁级工作。

| 事实 | 位置 | 影响 |
|---|---|---|
| chunk 包坐标是 `int x, int z` | `ClientboundLevelChunkWithLightPacket` 字段 | 协议无法寻址宽 chunk，必须自定义载荷（客户端 mod 已有，可承载 long/宽坐标） |
| 客户端 chunk 存储按 **view center 相对 int** 索引 | `ClientChunkCache$Storage`（`viewCenterX/Z` int，数组索引） | 存储层要宽键或"区域窗口" |
| section 键是 22+20+22 位打包 long（x/z 各 22 bit，约 ±33.5M 方块） | `SectionPos.asLong`：`(x & 0x3FFFFF) << 42 | (z & 0x3FFFFF) << 20 | (y & 0xFFFFF)` | 超出即别名；渲染/遮挡/光源全用它 |
| `SectionPos` referrers **173** 个（含 client 渲染、光照、调试） | 常量池扫描 | 宽化面远大于服务端 |
| `SectionRenderDispatcher` 23、`ViewArea` 6、`LevelRenderer`/`SectionOcclusionGraph`/`Octree` | 扫描 | 渲染管线键也是 section 打包键 |
| 玩家 chunk 坐标、实体跟踪、传送包 | `ChunkPos` int 视图、`ServerPlayer` 跟踪 | 玩家在 2^31 chunk（2^35 方块）外需要 long 域 |

结论：C 不是"补一个 mixin"，而是**协议 + 客户端存储 + 渲染键 + 玩家/实体坐标**的联合工程，规模与 B 相当或更大。服务端 A+B 可以独立成立（预生成/命令/无头），但"玩家可玩"必须等 C。

因此路线应拆成：

- **S 线（服务端）**：A（已过）+ B2（调度器按需加载）+ 预生成/命令入口；玩家不可见。
- **C 线（客户端）**：协议自定义载荷、宽 section/chunk 键、渲染与遮挡、玩家坐标 long 化；独立立项。
- **可玩** = S 线 + C 线都完成；不存在单点捷径。

### 8.1 本机客户端环境结论（2026-11-18，已实测）

- 客户端能创建窗口（SDL/OpenGL 3.3，驱动 32.0.101.8132），随后在标题屏阶段原生崩溃；
- 二分：**空 client mixin 配置也会崩**（0xC0000409 stack buffer overrun；带 mixin 时常见 0xC0000005 access violation），崩溃时间窗 35–65 s 不等；
- 结论：**本机客户端环境不可用于视觉验收**，与 G2 UI mixin/本轮 C mixin 无关；视觉验证必须在有正常显示/GPU 会话的机器上做；
- 因此本地只做编译与数据面（headless）验证；`-Dfarlands.testgen.widegizmo=1` + 有效客户端会话是给用户机的验证入口。
