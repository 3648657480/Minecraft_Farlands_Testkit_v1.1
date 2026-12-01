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
| **滑动原点 int 移植** | **paused** | 边界：房主 tick、列票据与存档双写已接入；重启条件：本机 JDK 25 运行 `:mod:compileJava` 并取得结果 | 两个独立 JDK 测试通过；已核对 26.3 缓存 JAR 的相关 int ABI 和 mixin 注册 |
| **B1：帧传输** | **paused** | 边界：仅 FrameChange / FrameAck 和日志。重启条件：用户运行 `:mod:compileJava` 并安排游戏内收发验收 | 26.3 缓存 JAR 的 codec 与处理入口已用 javap 核对，变更 Java 源文件通过 JDK 25 javac 编译。实机预期：同 section 无发送；首次建立帧及 X/Y/Z 原点变化每次各广播一次；客户端逐包记录并回 ACK；错序只告警，写包失败只记录 |
| **B3a：服务端切帧** | **paused** | 边界：卸载回调、X/Z 侧车写入和地形 worker 边界已接入；待实现静止门与运行时迁移。重启条件：安排 X/Z 实际切帧并处理 03 的剩余边界。局部 Y 高度视图归 B4。 | 26.3 JAR 注入点、JDK 25 独立编译与卸载身份三分支检查通过；Gradle 与实机验收待跑。 |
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
