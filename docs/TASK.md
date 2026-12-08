# 本轮任务清单（R13）— 暗圈：stale mesh 修复（第三批）

> 前两轮结论：
> 1. 切帧时 `pendingChunks` 为空，入队平滑，不存在全量重新入队；
> 2. 光照数据完好：`noSky=0`、切帧 `missing=0`、前沿 `skyMin=15`；
> 3. **实机确认：看到暗圈时按 `F3+A` 立刻消失 → 网格里烘的是旧光（stale mesh）**。

## 目标

让“光照到达/切帧重键”之后，受影响的渲染段被标记为 dirty 并重编，且**不允许**退化成全量重编（那是我们刚消掉的整体重载）。

- [x] **1. 查清脏标记链路**
      核对 26.3 客户端：
      - `LightUpdatePacket` 应用后由谁调用 `LevelRenderer.setSectionDirty` / `ClientLevel.setSectionDirtyWithNeighbors`；
      - 我们切帧时 `ClientFrameSwitch` 重键区块、重键光照，是否有任何一步**吞掉了**脏标记或跳过了通知；
      - `SectionRenderDispatcher` 的待编队列在切帧后是否被清空/错位（我们平移了 origin）。
      给出文件:行与调用链，先下结论再改。

- [x] **2. 修复（只标脏，不全量）**
      按根因二选一：
      - **A**：切帧重键后，对“光照段确实变化”的列，调用原版标脏入口（只标这些段）；
      - **B**：光照更新到达时，确保标脏不被跳过（恢复被吞的通知）。
      若 A/B 都需要，写明各自覆盖的场景。

- [x] **3. 预算**
      标脏导致的重编必须走原版队列；若一次切帧标记超过 256 段，按 64 段/帧摊还，禁止单帧全量。

- [x] **4. 日志**
      `[LightRing] dirty epoch=N marked=… sections=… budget=…`（默认开，每次切帧一行）。

- [x] **5. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“暗圈 stale mesh · 57”。

## 1. 调用链结论

- 26.3-A 安装 fork 行号取自 `javap -c -p -l` 的 LineNumberTable。独立光照包在 `ClientPacketListener.java:2396–2400` 入队，`applyLightData:2404–2416` 传 `scheduleRebuild=true`，`readSectionList:2554–2557` 排队光层后调用 `ClientLevel.setSectionDirtyWithNeighbors:815`。合包在同文件 :908–913 传 false，经 `enableChunkLight:940–948` 为整列及相邻列预先标脏。
- `LayerLightSectionStorage.java:183–189` 在真正替换排队光层时只加 `changedSections`。`swapSectionMap:285–297` 发布可见快照，随后只为 `sectionsAffectedByLightUpdates` 中的键调用 `ClientChunkCache.onLightUpdate:172`。因此已存储段的排队光层替换没有发布后的通知。26.3 的标脏入口在 `LevelExtractor.java:587–620`，再到 `SectionUpdateTracker.java:20–22`。`LevelRenderer.java:926–932` 消费提取结果并按原版优先级同步或异步编译。
- 本轮开工时 `ClientFrameSwitch.java:143–151,288–331` 在旧坐标排空任务和运行光照，再直接平移光照缓存键。`FrameSwitch.java:524–551` 保留 DataLayer 实例并平移待通知集合。等价平移没有需要重烘的光照差异。原 `ClientRenderShift.java:88–126` 持写锁先迁移脏标记、取消旧坐标任务、把未完成编译按新键重新标脏，再清旧队列和旋转渲染环。原版 `SectionRenderDispatcher.java:184` 确实清队列，常规切帧有补登记路径。
- 选 B，补上实际发布后的标脏，覆盖飞行中新到的光层及切帧前排空时发布的光层。用户的 F3+A 观察确认网格旧光，静态调用链确认上述通知缺口，具体飞行是否完全恢复留给同路线验收。

## 2–4. 实现与日志

- `ClientQueuedLightMixin` 只跟踪客户端实际替换、亮度有差异的天空光和方块光段。等值压缩表示与逐字节表示也按相同光值处理。光照快照发布后、渲染提取前，`LightMeshDirty` 对同段及一段邻域内仍已加载、在视区且非空的地形段去重，调用原版 `LevelExtractor.setSectionDirty`。涵盖独立光照包和区块光照合包，也涵盖切帧前排空时发布的光层。
- 常规切帧平移未消费输入与待标记键，远传送或既有渲染重置丢弃旧批次。每个渲染帧只消费一次。待处理段不超过 256 时一次消费，超过后每帧至多消费 64 段直至队列清空。新增路径只写原版脏状态。
- 日志默认开启，每次成功切帧一条。格式为 `[LightRing] dirty epoch=N marked=M sections=S budget=B sectionsBefore=S0 candidates=C pending=P switches=K revision=light-mesh-dirty-v1`。`marked` 是该渲染帧的实际补标数，`sectionsBefore/sections` 是切帧前和提取前的渲染环段数，`candidates/pending` 是本帧消费前后的候选数。若同一渲染帧内接收多个切帧，逐 epoch 打印，同帧共享预算和补标统计，`switches` 为同帧切帧数。

## 验收

- 默认情况下不出现全量重编（对比切帧前后 `sections` 数）；
- 实机复测：同样路线飞行，暗圈是否消失（用户一次验收）。

## 验收证据

- JDK 25 执行 `gradlew.bat :mod:build` 成功。已覆盖安装至 `D:/Minecraft/.minecraft/versions/26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`。构建、安装和两次隔离客户端加载件的 SHA-256 均为 `03B8553E2D5126D5078B04C126EB38DAB876774C0337C501EA9467492CEFDB1F`。旧件备份为 `farlands-g1-mod-1.0.3.jar.before-57`。
- 两次隔离图形客户端使用 26.3-A fork、种子 1729、视距 6/模拟距离 5 的独立新世界，各有两个成功切帧并保存退出。四个样本均命中 `light-mesh-dirty-v1`，`sectionsBefore=4056 sections=4056 marked=0`，现有 render shift 报 `rebuilt=0`。受控探针确认不同光层实际发布且命中待标记集合、相同光层略过、重复键去重、连续坐标平移正确。256 段一次消费，257 段的每次消费后余量为 193、129、65、1、0。
- 原路线图形验收由用户一次完成。启动目标实例后沿同路线跨帧，以运行标记、同 epoch 的 `dirty` / `render shift` 行及实际画面核对暗圈是否消失。若复现，先记坐标和时间，再按 F3+A 复核。

## 阻塞记录

- 已解除。目标实例运行时锁住旧 JAR，随后自行结束窗口并记录三个维度的保存，文件解锁后完成覆盖。无剩余交付阻塞。
