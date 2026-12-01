# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-12-01

## 战线

| 战线 | 状态 | 边界 / 重启条件 | 验收证据 |
|---|---|---|---|
| **S 线：服务端远 chunk** | **closed** | 不再加功能；只修回归 | `/farlands wide load|read|send|unload`；生成即落 sidecar（25 个）；重载经调度器 hash 一致 `ec9f558c63300cd1` |
| **C-debug：宽 chunk 调试可视化** | **closed**（用户实机确认） | 明确为调试渲染，非 vanilla 方块渲染；不承诺可走 | 用户机：线框盒 + 地表红面，画面正常、相机在 2^44 级坐标、服务器不卡；headless：`[GIZMO] match=true`、点云/面 2049 一致、方块查询 36864/0 |
| **C-real：vanilla 渲染 + 可走** | **closed（≤67,108,863 方块）** | 超出该范围需 W 系列（宽键/长坐标载荷） | **真实客户端 60M 实测通过**：地形渲染、拆/放方块、门两半联动、红石、生物攻击、掉落物物理与拾取全部正常。关键修复：`SectionPosPatch` 误注释、删除越权 `LevelSetBlockMixin`、禁用会破坏渲染的 `BoundingBoxPatch`、远域方块更新直发、实体攻击/拾取回退、世界边界在远域视为界内。默认指纹 `topY=62 floor=8936c275d063 surf=b9216bad2029 biome=4bf4e2ea5526` 未变 |
| **W：ChunkPos 2048b / SectionPos 2560b** | **paused** | 边界：停止全局 long 化；重启条件：用户重新立项 | 身份层已有；运行时键仍 64-bit（ChunkPos referrers 260、SectionPos 172、BlockPos 1646）。W0 结论：真正的天花板是 BlockPos 打包 long，不是 ChunkPos.pack（后者本就 32+32） |
| **F3/UI（26.4 风格调试屏 + 配置/设置页）** | **closed** | 只修回归 | 双栏分组架构、中文化、侧车/书签/F3+C/生成器栏、分组开关、缩放/分行/CPU-GPU；设置分常规/调试屏幕；字体计划已移除（用户自备资源包） |\n| **Y-C2（远 Y 生成）** | **paused** | 边界：CWG 前 Y 保持 320；重启条件：CWG 立项 | Y-C1 存储/band 已验 |
| **CWG 噪声** | **paused**（用户明确后置） | 重启条件：用户下令 | 无 |
| **pre118 / post118 噪声** | **not started** | 未立项 | 无 |
| **UI（G2 移植）** | **paused** | 边界：仅编译验证；客户端可启动但未逐屏点验 | `TitleScreenMixin` 等 |
| **滑动原点 int 移植** | **paused** | 边界：房主 tick、列票据与存档地址适配已接入；重启条件：本机 JDK 25 运行 `:mod:compileJava` 并取得结果 | 两个独立 JDK 测试通过；已核对 26.3 缓存 JAR 的相关 int ABI 和 mixin 注册 |
| **B1：帧传输** | **paused** | 边界：仅 FrameChange / FrameAck 和日志。重启条件：用户运行 `:mod:compileJava` 并安排游戏内收发验收 | 26.3 缓存 JAR 的 codec 与处理入口已用 javap 核对，变更 Java 源文件通过 JDK 25 javac 编译。实机预期：同 section 无发送；首次建立帧及 X/Y/Z 原点变化每次各广播一次；客户端逐包记录并回 ACK；错序只告警，写包失败只记录 |
| **B3a：服务端切帧** | **paused** | 边界：运行时帧仍为零。重启条件：存档地址边界验收，补齐 POI、嵌套存档坐标与其余生成阶段的非零帧坐标入参。 | 见 B3a · 04 和 05。静止门与迁移尚未接入。 |
| **B3a：存档地址边界** | **paused** | 边界：区块存档与持久票据地址已接入。重启条件：用户运行 `:mod:compileJava` 并安排游戏内存盘和重载验收 | JDK 25 独立编译、离线 Mixin 变换和存储探针通过。见 B3a · 05。 |
| **B3a：X/Z 地址适配** | **paused** | 边界：从服务端运行时帧取得 X/Z 偏移，当前使用零偏移帧；Y 偏移固定为 0。重启条件：用户运行 `:mod:compileJava` 并安排实机注入验收。 | 26.3 JAR ABI 与 JDK 25 独立编译通过。独立验证了正负偏移、int/long 越界、G2S2 键、worker 上下文和自检开关。 |
| **滑动原点坐标框架** | **closed** | 独立坐标转换已验收；玩家位置接入另轮立项 | JDK 21 编译并运行 `LocalFrameTest` 通过，覆盖 10,027 组方块坐标、负坐标对齐、int/long 越界及原点切换；`MovingOriginTest` 通过 |

## B3a · 01：切帧前结构审计（`ac94ab6`）

- 完成条件：同段无切帧，三轴跨段时所有服务端坐标索引在同一 tick 切换。抽 3 个已加载列，以新原点逆算，须等于旧帧换算的绝对键。日志覆盖键迁移、实体平移、光照/POI/计划 tick 清理和自检，另记录 POI 与计划 tick 的清理数量。验收证据为 Gradle 编译和固定种子新世界的版本标记、切帧日志及服务端继续运行记录。本轮仅做静态审计。
- 共享状态：`javap -p -c` 核对本 worktree 的 Loom 26.3 JAR（`hash.452767092-v2`）。三张 ChunkMap 表是 `Long2ObjectLinkedOpenHashMap`，可按原迭代顺序重建。另有 `toDrop`、`chunkTypeCache`、`nextChunkSaveTime`、`chunksToEagerlySave`。Holder 的 `pos` 实际声明在 `GenerationChunkHolder`，且为 final。已完成的 chunk 另有独立的 `ChunkAccess.chunkPos`。
- 暂停依据：`ChunkMap.scheduleUnload` 在 `thenRunAsync` 前将旧键捕获进 Runnable，`lambda$scheduleUnload$0` 用旧键重排卸载或执行 `pendingUnloads.remove(long, Object)`。迁移 map 后回调会跳过原计划的卸载清理。生成任务也持有 final `pos` 和 `StaticCache2D`，调度队列持有按 long 键索引的 Runnable。
- 迁移方案的前置条件：先明确异步任务与其坐标域，再按 `localNew = localOld - delta` 同步重建列键与票据派生索引。票据的 active/deactivated 表、强制加载集合、距离传播状态以及玩家票据队列必须一致。`TicketStorage.packTickets()` 还需要在现有保存边界使用绝对键。实体需同步更新空间索引与追踪状态，方块坐标按 `-delta * 16` 移动。列键只含 X/Z，Y 轴还依赖 `LevelHeightAccessor.getSectionIndexFromSectionY` 的垂直索引语义。
- 目标日志 `[Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L ok=true/false`。本轮无切帧耗时数据。

## B3a · 02：卸载回调与切帧边界（`ac94ab6`，2026-12-01）

- 本轮定义与预期：以同一个 `ChunkHolder` 对象为删除条件。旧键仍匹配时移除该对象；旧键被另一对象占用且原对象已换键时只移除原对象；原对象已离表时返回 `false`。重排卸载仍经原保存 future。验收证据为 26.3 JAR 的调用点及描述符、JDK 25 编译、上述分支的独立检查。完整 B3a 仍按 01 的三轴与实机验收条件。
- 共享状态与注入点：`javap -p -c ChunkMap` 中 `pendingUnloads` 共五处引用。构造器初始化，`updateChunkScheduling` 按 long 键取回，`processUnloads` 按 long 键入表，`hasWork` 判空，`lambda$scheduleUnload$0(ChunkHolder, CompletableFuture, long)` 条件删除。只替换最后一处的 `Long2ObjectLinkedOpenHashMap.remove(JLjava/lang/Object;)Z`。回调重排仅把捕获的 long 传给下一次回调；回调后续的光照清理和保存冷却键从 `ChunkAccess.getPos()` 取得。
- 静止门待接入 `ServerLevel.tick(BooleanSupplier)` 开头：`pendingUnloads`、`unloadQueue`、`pendingGenerationTasks`、`activeChunkWrites`，以及生成调度器、holder 生成引用和保存 future 都需排空。任一在途则本 tick 保持旧帧、推迟数加一，下 tick 重算。原版 `ChunkMap.hasWork()` 也检查已加载的 `updatingChunkMap`，不能直接用作静止门。
- 列键与 holder：三表按迭代顺序以 `oldKey - (dx,dz)` 重建，并同步处理 `toDrop`、保存索引与 `ServerChunkCache` 快取。选用 `@Shadow @Final @Mutable` 更新 `GenerationChunkHolder.pos`，保留 holder 对象及其 future、监听器引用。阻塞在独立的 `ChunkAccess.chunkPos`：`ChunkMap.save` 从 `ChunkAccess.getPos()` 取 region 写键，`SerializableChunkData.copyOf` 从同一 getter 取快照列，`write` 写为 `xPos/zPos`；读取也以传入坐标选 region。只重键会分离查找键与 chunk 身份，一起改 getter 会把局部地址传给写盘。
- 距离与票据：`DistanceManager` 的 `playersPerChunk`、`ticketsToRelease`，以及加载/模拟/自然生成传播与 `PlayerTicketTracker.queueLevels` 要同帧迁移。票据需要重键 active/deactivated 与强制列集合；`TicketStorage.packTickets` 经 `forEachTicket` 直接将两张 live 表的键 `ChunkPos.unpack` 后交给 CODEC。持久票据要有独立的绝对坐标读写边界。
- 实体与垂直索引：`Entity.setPosRaw` 同步更新三份位置并调用 `EntityInLevelCallback.onMove`，`setPos` 另重算包围盒；批处理需要让 `PersistentEntitySectionManager` 的空间段、`chunkVisibility` 和 `chunkLoadStatuses` 同步，再平移 `TrackedEntity.lastSectionPos`。Y 向还需局部高度视图，因 `LevelChunk.getBlockState` 调用 `getSectionIndex`，`LevelHeightAccessor.getSectionIndexFromSectionY` 用 `sectionY - getMinSectionY()` 取数组下标。
- 清理与自检待接入：先排空 `ThreadedLevelLightEngine` 的 `lightTasks` 和调度器，再清光照并按段计数。POI 清理需处理 `SectionStorage.pendingLoads` 与脏列；计划 tick 清内容并计数，按新列重新注册 `LevelTicks` 容器。切帧后抽最多 3 个已加载列，检查新旧帧还原后的绝对键，失败携带 epoch、origin、玩家局部坐标和采样键。目标日志 `[Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L deferred=K ok=true/false`，另记 POI 和计划 tick 清理数。
- 最小替代方案：运行时索引走局部坐标，保留现有格式，以显式边界转换将读写、票据快照及生成输入继续映射到绝对坐标，并为 Y 提供局部高度视图。生成输入同样共享 chunk 身份，`NoiseBasedChunkGenerator.buildSurface` 直接调用 `ChunkAccess.getPos()`。在允许这些坐标适配前，切帧保持暂停。
- 本轮结果：JDK 25 以 `--release 21 -proc:none` 对新增 mixin 独立编译通过。临时检查用 fastutil 实表验证三种对象身份分支，通过后移除；`javap` 核对目标唯一、注入描述符与注册项吻合。未运行 Gradle 或启动游戏。

## B3a · 03：X/Z 地址适配（2026-12-01）

- 共享状态：`MovingOriginTickMixin` 当前更新的是窗口跟踪原点，供列票据、`farlands-origin.txt` 与 B1 广播使用；现有列键仍是全局 int。旧 G2 写盘先减后加窗口原点，磁盘永久键等于快照列。运行时坐标帧从零开始，本轮保持零偏移。
- 预期：`copyOf` 的 G2 侧车使用绝对键，快照仍供原版写盘；生成 worker 捕获绝对输入并在原局部 chunk 写回；独立检查覆盖非零偏移和越界，不启动游戏。
- 26.3 Loom JAR（`hash.452767092-v2`）的 `javap -p -s -c` 签名为 `static SerializableChunkData copyOf(ServerLevel, ChunkAccess)` 和 `ChunkGenerationTask scheduleGenerationTask(ChunkStatus, ChunkPos)`。前者唯一调用 `ChunkAccess.getPos()` 取得快照列，RETURN 将单独换算的绝对键交给 G2 侧车。后者将局部位置传给 `ChunkGenerationTask.create` 构造局部 holder 缓存。生成适配点选在 `NoiseBasedChunkGenerator.buildTerrain` 唯一的 `CompletableFuture.supplyAsync(Supplier, Executor)` 调用，worker 执行时使用捕获的地址和原 `ChunkAccess`。
- 验收：JDK 25 `javac --release 21 -proc:none` 独立编译 163 个 Java 源文件。临时探针验证含负数的两轴往返和越界，确认默认和显式 `true` 各输出 `[Frame] adapter ok n=1000`、`n=2000`，`false` 跳过往返，越界仍抛带数值异常。合成快照列 `(-7,9)` 在零偏移帧写入同名永久列，在原点 `(5000000000,-4000000000)` 写入 `(4999999993,-3999999991)`，读回 Y 仍为 `-3`。worker 上下文检查、`LocalFrameTest`、`MovingOriginTest` 和 `StoreRoundtripTest` 通过。Gradle 与游戏内注入验收待跑。
- 切帧前剩余边界：侧车读回/原版 region 策略及持久票据；静止门和同 tick 的运行时帧、chunk/holder 身份与列票据索引迁移；地表、carver、结构与特征等生成输入各自的绝对坐标接入。非零帧的实际地形采样还须确认运行 JAR 启用了 `WideSamplerPatch`（`-Dfarlands.sample_wide=true`），并核对其覆盖范围。B4 处理局部 Y 高度视图。

## B3a · 04：X/Z 真切帧的范围审计（2026-12-01）

- 定义与验收证据：单人、和平、该 level 只有房主一个实体，Y 偏移为 0。有非玩家实体或有效的旧帧任务时，保留旧帧、累计推迟次数，下一 tick 重试，连续第 101 次推迟告警一次。满足静止门时，在同一 tick 完成迁移并发布新帧；抽 3 个已加载列，逐轴验证新键加 delta 等于旧键。验收需 Gradle 编译和固定种子新世界中的版本标记、推迟日志、切帧日志及继续运行记录。本轮核对 26.3 Loom JAR（`hash.452767092-v2`），只取得静态证据。
- 静止门依据：在 `ServerLevel.tick` 开头按 level 全域保守检查 `ChunkMap.pendingUnloads`、`unloadQueue`、`pendingGenerationTasks` 均为空，`activeChunkWrites.get() == 0`，`worldgenTaskDispatcher.hasWork() == false`。再检查 holder 的 `task`、`generationRefCount`、`generationSaveSyncFuture` 和 `getSaveSyncFuture()`，覆盖已出队、仍等 future 的工作。另需检查光照队列、POI 读写及实体加载；`getAllEntities()` 经 `LevelEntityGetterAdapter` 只读可见实体，房主唯一性须查实体管理器的 `sectionStorage`，并核对 `chunkLoadStatuses` 的 `PENDING` 状态与 `loadingInbox`。
- 同 tick 顺序：以旧帧换算房主的绝对位置，算出候选 origin 与 X/Z delta。静止门通过后，依次平移房主的三份位置和包围盒、更新空间段与追踪基准；重键 `updatingChunkMap`、`visibleChunkMap`、`pendingUnloads` 及 holder/chunk 身份，并更新列缓存和保存索引；重键 `playersPerChunk`、距离传播、`ticketsToRelease`、`tickets`、`deactivatedTickets` 与强制加载派生集合；清理并计数光照、POI 和方块/流体计划 tick，重新注册 tick 容器。前三个位置字段可从 `Entity.setPosRaw` 核对，该方法还会立即调用 `levelCallback.onMove`。计划中的 final 实例字段替换使用 `@Shadow @Final @Mutable`，包括 `GenerationChunkHolder.pos` 和 `ChunkAccess.chunkPos`。本轮无 final 字段修改。
- 暂停依据：`ChunkMap.save` 从 `ChunkAccess.getPos()` 取写入键，`SerializableChunkData.copyOf` 从同一 getter 取快照坐标并经 `write` 写为 `xPos/zPos`。`ChunkMap.scheduleChunkLoad → readChunk` 直接把请求键交给 region，`RegionFileStorage` 用该键定位文件和槽。例：原点 X 增加 1 后，绝对列 `(10,4)` 的局部键为 `(9,4)`。现有读写会访问原先绝对列 `(9,4)` 的槽。只在写端保留绝对键也无法让读端命中。B3a · 03 的侧车写入仅转换了侧车键。`TicketStorage.packTickets` 同样直接序列化两张票据表中持久票据的键，`fromPacked` 原样打包。
- 其他待闭合边界：`MaterialSystem.buildSurface` 从 `ChunkAccess.getPos()` 取区块起始 X/Z 供生物群系和材料规则使用，当前绝对坐标适配位于 `buildTerrain` 的 worker。`ThreadedLevelLightEngine.updateChunkStatus` 经 dispatcher 入队，须明确光照清理与重建的同步边界。POI 须处理 `SectionStorage.pendingLoads`、`dirtyChunks` 及写盘坐标。`LevelChunkTicks.removeIf` 只遍历运行队列，清理计数还须包含 `pendingTicks`。
- 目标日志 `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C tickets=K lightCleared=L poiCleared=P ticksCleared=X deferred=D ok=true/false`。计时覆盖静止门、迁移和三列自检；失败异常需包含 epoch、delta、新旧键及逆算值。
- B3b 接续条件：B3a 补齐服务端坐标边界后，客户端在 epoch 边界应用原点与房主位置，再切换 chunk 缓存和渲染状态，完成后回 ACK。用一次 X 或 Z 跨段验收，并核对旧帧移动包与待发 chunk 的处理。

## B3a · 05：存档地址边界（2026-12-01）

- 完成条件：两轴按绝对列决定后端，包含 ±2^27；原版文件名和槽均使用绝对列。超界完整 NBT 只写侧车，缺文件走空块路径。持久票据按帧往返，live 表保持局部。自检以落盘字节为准，每 100 次成功写入打印累计计数。
- 预期证据：26.3 Loom JAR（hash.452767092-v2）的 javap 调用点与签名，JDK 25 独立编译，临时数据验证非零帧的近域、边界外侧车、缺文件和字节不一致。Gradle 由用户运行，本轮不启动游戏。
- 共享状态：原版 IOWorker 按 region 键合并排队写入，读入口可从待写缓存返回。自检必须在实际写入后直接读槽；旧 G2S2 只有 section，独立的 G1S1 侧车供远 Y 窗口使用。运行时帧为零，跟踪窗口原点不用于这里换算。
- 字节码入口：`ChunkMap.scheduleChunkLoad(ChunkPos): CompletableFuture<ChunkAccess>` 在偏移 2 调用 `readChunk(ChunkPos): CompletableFuture<Optional<CompoundTag>>`；`isExistingChunkFull` 也在偏移 31 调用该入口。`ChunkMap.save(ChunkAccess): boolean` 在偏移 149 调用 `write(ChunkPos, Supplier): CompletableFuture<Void>`。文件名取自 `ChunkPos.getRegionX/Z`（右移 5），`RegionFile.getOffsetIndex` 用两个 `getRegionLocalX/Z`（低 5 位）计算槽号。
- 票据：`ServerChunkCache.<init>` 在偏移 144 绑定本维度的 `TicketStorage` 保存类型。编码先用 `packTickets(): List` 获取快照，再转换绝对列；读取先换算回局部列，再调用 `fromPacked(List): TicketStorage`。int 域保留原版 `chunk_pos` int 数组，超出 int 时以 `{x: long, z: long}` 表示。普通保存与 flush 都在调用线程编码快照，普通保存的文件写入异步，原版调用没有静止门。
- 结果：JDK 25 独立编译 171 个 Java 源文件；八个目标类的离线 Mixin 变换和 `fromPacked` 静态桥验证通过。临时数据从局部 `(9,4)` 命中绝对 `(32,-1)` 对应的 `r.1.-1.mca` 槽 992；远域 `(5000000009,-3999999996)` 反复替换一个 `.g2c` 文件，缺失返回空，全部 NBT 元数据和 Y 往返正确。验证了两轴阈值、字节不匹配报错、旧 G2S1/G2S2 section 容器测试和 int/long 持久票据往返。默认自检实测 `[Frame] storage ok n=100 written=100 region=50 sidecar=50`，显式 `false` 无该日志。
- 范围与后续：普通列的 G2 双写已移除。G1S1 仍负责既有远 Y 窗口。完整区块读取使用 `.g2c`，既有 `.g2s` 缺少恢复完整区块所需的状态和元数据，未作迁移。只转换区块列键和 NBT 顶层 `xPos/zPos`，块实体、计划 tick、结构等嵌套坐标的跨帧重定位留在切帧前置工作中。Gradle 和游戏内验收待跑。

## 探针/调试件清单（非交付物）

| 件 | 开关 | 状态 |
|---|---|---|
| `WideChunkProbeMixin`（widechunk 生成/重载） | `-Dfarlands.testgen.widechunk` | 测试用 |
| `WideChunkDebugRenderer`（盒/点云/面） | `-Dfarlands.testgen.widegizmo/wideblocks/widefaces` | 测试用 |
| `ClientDemoMixin`（相机远视） | `-Dfarlands.testgen.clientdemo` | 测试用（C-debug 验收入口） |
| `ClientScreenshotProbeMixin` | `-Dfarlands.testgen.screenshot` | 测试用（本机环境不可用） |
| 各类 testgen 探针 | `-Dfarlands.testgen.*` | 测试用 |

## 不允许的事

- 在 C-real/W 决策未定时开新战线；
- 把调试渲染说成"可玩"；
- 以"代码存在/大概能跑"关闭战线。
