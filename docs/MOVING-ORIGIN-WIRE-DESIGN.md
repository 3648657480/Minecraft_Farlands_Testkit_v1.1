# 滑动原点 · 局部线协议设计（方案 B）

> 状态：设计稿，未实现。基线 `migration/moving-origin-int` / `00d4ca6`。
> 适用范围：单人（集成服务端 + 本地客户端）。多人不在本文范围。

## 1. 一句话

整个世界在**局部坐标系**里运行；绝对地址只在三处出现：存档键、生成输入、以及**帧切换**时刻。网络传输也走局部坐标，因此两端必须共享同一个"当前帧"，并按 epoch 原子切换。

## 2. 坐标模型

| 概念 | 定义 |
| --- | --- |
| 绝对地址（permanent） | `BigInteger` 的 section 坐标；一个 section = 16 方块；`block = section*16 + [0,15]` |
| 帧（frame） | `origin`：绝对 section 地址；`localBlock = absoluteBlock − origin*16` |
| 帧序号（epoch） | 单调递增的 `long`；每次 origin 变化 +1 |
| 局部坐标 | 方块 `int`（26 位可表达，局部恒在 ±几百内）、chunk `int`、section `int` |
| Y | 不参与水平偏移，保持现有高度域 |

不变量：

- **任何时刻**，两端对同一个物理方块使用同一个 `(epoch, local)`；
- `epoch` 不同则坐标不可比较，必须丢弃或换算；
- 绝对地址只允许出现在 `LocalFrame`、存档层、生成层。

## 3. 帧的生命周期

```
IDLE ──(玩家跨 section)──▶ PENDING_SWITCH ──(客户端 ack)──▶ ACTIVE(new epoch)
          ▲                        │
          └────(超时/校验失败)─────┘
```

- 服务端是唯一决策者：只有服务端能发起切换。
- 切换期间（`PENDING_SWITCH`）**冻结坐标相关输入**（玩家移动包、方块交互），避免"切换中又移动"。
- `ACTIVE` 后立即广播新 epoch 与玩家局部位置，客户端以该位置为准。

## 4. 包分类（需要带 epoch 的）

| 包 | 现有坐标字段 | B 方案 |
| --- | --- | --- |
| `ClientboundLevelChunkWithLightPacket` | `x,z:int` | 改为局部 chunk + epoch；客户端按 epoch 决定接收或丢弃 |
| `ClientboundMoveEntityPacket` / `RotateHead` | `VecDelta`（增量） | 增量基准必须随 epoch 重置；切帧时先发绝对局部位 |
| `ClientboundEntityPositionSyncPacket` | `PositionPath` | 同上 |
| `ClientboundTeleportEntityPacket` | `double x,y,z` | 局部坐标 + epoch |
| 方块事件 / 声音 / 粒子 | `BlockPos`（打包 long） | 局部 `BlockPos` + epoch；跨帧迟到包直接丢 |
| `ServerboundMovePlayerPacket` | `double x,y,z` | 局部坐标 + epoch；不匹配则丢弃并请求重同步 |
| 容器 / 物品 / 进度 | 无坐标 | 不改 |

> 具体包名与字段需在 26.3 字节码上逐个核对；上表是分类依据，不是最终签名。

## 5. 握手（自定义 payload）

```
S→C  FrameChange { epoch=next, origin(3×BigInteger), playerLocal(3×double), seq }
C→S  FrameAck     { epoch, seq }
S    收到 ack → 切为 ACTIVE，广播后续包
```

- 超时（例如 5 秒）未 ack：重发，最多 3 次；仍失败则断开并提示"坐标同步失败"。
- `seq` 防重放；重复 ack 幂等。
- 切换期间服务端继续 tick 世界，但**不发送**坐标包，避免半新半旧。

## 6. 服务端状态迁移（切帧时一次性完成）

必须一起改，缺一项就是错位：

1. 玩家位置（`position`、`blockPosition`、`chunkPosition`、插值历史）；
2. 所有已加载实体（`Entity` 三份位置、包围盒、`TrackedEntity.lastSectionPos`）；
3. `ChunkMap` 的键：`updatingChunkMap`/`visibleChunkMap`/`ChunkHolder.pos`；
4. 票据（`TicketStorage`）与 `DistanceManager` 的键；
5. 光照（`LayerLightSectionStorage` 的 section 键）；
6. 计划 tick（`LevelTicks`）、方块实体、POI（若已加载）；
7. 结构/生成任务的 `ChunkPos`（未完成的任务必须带绝对地址，回来时换算）。

> 简化策略：第一版**只迁移玩家 + 已加载 chunk + 实体**，其余（光照/POI/计划 tick）在切换时直接清空并按新帧重建。清空比重映射简单、可验证。

## 7. 客户端状态迁移

1. `ClientChunkCache`：清空并只保留新帧内可见 chunk（或整体重建）；
2. 实体表：位置按 `localNew = localOld + originOld − originNew` 一次性改；
3. 渲染：`ViewArea`、`SectionOcclusionGraph`、`SectionRenderDispatcher` 全部重建；
4. 粒子/音效/字幕：丢弃旧帧实例；
5. 相机：以新帧局部坐标重建。

## 8. 存档

- 已有：每维度 `farlands-origin.txt` 保存 origin；
- 已有：`FarSectionStore` 以 `永久 chunk = origin + 局部 chunk` 为键；
- 新增/修正：**加载顺序必须是"先定 origin，再发 chunk"**，否则客户端不知道把 chunk 放哪；
- 存档记录 `epoch` 不必要（重启从 origin 重算即可），但 origin 必须与侧车同批落盘。

## 9. 失步与恢复

判据（任一成立即视为失步）：

- 客户端收到 epoch 不等于当前 epoch 的坐标包；
- 客户端本地位置与服务端权威位置差超过阈值（例如 8 格）；
- ack 超时。

恢复：客户端发 `ResyncRequest`，服务端回全量（origin、epoch、玩家位置、可见 chunk 列表），客户端清空缓存重建。**不做增量修补**。

## 10. 明确不做

- 生成器 ABI（密度栈仍是 int，绝对坐标的生成正确性另立战线）；
- 多人（同一世界两个以上玩家）；
- 旧存档迁移（新格式另立版本号）；
- CWG / 远 Y。

## 11. 验收矩阵

| 编号 | 场景 | 通过标准 |
| --- | --- | --- |
| W1 | 正常世界 | 地形指纹不变，帧不切换 |
| W2 | 单轴跨一段 | epoch +1，玩家局部坐标连续，不掉线 |
| W3 | 连续走 10 段 | 无累积误差，`local` 始终在 0..15 |
| W4 | 冷传送 1.2e9 | 一次切换完成，客户端只加载目标区 |
| W5 | 切换中放方块 | 要么在旧帧生效，要么被拒绝；不能半生效 |
| W6 | 存档重进 | 方块还在，origin 与侧车一致 |
| W7 | 人为丢 ack | 3 次重发后断开，不进入错位状态 |

## 12. 风险

1. **切换原子性**：这是 B 方案的核心难点；任何"先切一半"都会产生不可复现的错位。
2. **包时序**：旧 epoch 的包在切换后到达，必须靠 epoch 丢弃，不能依赖到达顺序。
3. **实体增量编码**：`VecDelta` 的基准在切帧时必须重置，否则实体位置会漂。
4. **性能**：每包多 8 字节 epoch + 每次切帧重建缓存；需要实测帧时间。
5. **调试成本**：错位类 bug 不会崩溃，必须靠日志（每帧切换打印 epoch/origin/玩家位置）定位。

## 13. 分阶段

- **B1**：payload 通道 + epoch/origin 广播，客户端只记录（不改坐标）。
- **B2**：客户端按 epoch 丢弃旧包，计数。
- **B3**：服务端切帧 + 客户端重建（玩家、chunk、实体）。
- **B4**：失步检测与全量重同步。
- **B5**：验收矩阵 W1–W7。

B3 之前，游戏行为与现在完全一致；B3 之后才是真正的局部协议。
