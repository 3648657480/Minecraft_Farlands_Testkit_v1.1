# 本轮任务清单（R13）— 切帧顿感与暗圈：第一批

> 依据：`docs/HANDOFF-PERFORMANCE-2026-12-08.txt` 第五节第 1 条。
> 规则：全部勾完才交付；只在“需要人类决策或被外部阻塞”时停。
> 工作树：`C:\Project-G1.1\build\moving-origin-perf`，分支 `codex/perf-full-stack-trial`。

## 目标

用**有界来源采样**回答一个具体问题：切帧后那批区块包，是**迁移后的旧积压集中发送**，还是**已保留列被重新入队**？

不要在本轮改行为。本轮只加观测；改行为要等数据。

- [x] **1. 采样埋点（PlayerChunkSenderLoadStatsMixin）**
      在 `markChunkPendingToSend` 处统计每 tick 入队数；用一个每帧递增的 epoch 与
      `FrameSwitch` 对齐。采样必须**有界**：每 64 次最多取 1 次调用栈来源（`StackWalker`），
      禁止每次入队都抓栈。输出靠 `-Dfarlands.perf.senderSample=true` 开启，默认关。

- [x] **2. 切帧前后积压快照（FrameSwitch）**
      在切帧事务提交前后各取一次 `PlayerChunkSender.pendingChunks` 大小，记录：
      `[SwitchCorr] epoch=N before=<n> after=<m> added=<k> kept=<j> dropped=<d>`
      其中 `kept` 用客户端重键保留列数，`dropped` 用同一 tick 内的丢弃计数。

- [x] **3. 逐 tick 增量（MovingOriginTickMixin）**
      每 tick 记录待发队列的增量；仅在增量 > 0 且距上次输出 ≥ 20 tick 时打印
      `[SwitchCorr] tick epoch=N pending=<n> enqueued=<k> sent=<s>`，避免刷屏。

- [x] **4. 静态审计：谁在切帧后重新入队**
      阅读 `FrameSwitch.updateTrackingCenter`、`ServerChunkCacheFrameTicketsMixin`、
      `ChunkMapFrameStorageMixin` 与 `PlayerChunkSender`，列出所有会调用
      `markChunkPendingToSend` 的路径，并标注哪些会在切帧后被触发。给出文件:行与调用链。

- [x] **5. 构建 + 安装 + 提交**
      `:mod:build` 成功；覆盖安装到 `26.3-A FarLands`；中文提交；
      在 `docs/STATUS.md` 追加一条 “切帧来源采样 · 55”，写清实验条件、开启方式与预期数据。

## 验收（本轮不要求实机）

- 代码在默认配置下零日志、零性能影响；
- 开启 `-Dfarlands.perf.senderSample=true` 后能产出上面三类日志；
- 静态审计给出“切帧后重新入队”的候选路径清单（有或无，都要有证据）。

## 静态审计结果

检查了仓库调用点、26.3 合并 JAR 中对发送器方法的字节码引用，以及实例 fork 的 `ChunkMap` 行号。唯一直接调用点为 `ChunkMap.java:859` → `PlayerChunkSender.java:44`，后者对 `pendingChunks` 执行集合插入。上游有两类路径。

1. **追踪范围新增列**。切帧事务先平移旧追踪视图和积压（`FrameSwitch.java:458–464`），随后发送帧标记并调用 `FrameSwitch.updateTrackingCenter`（`MovingOriginTickMixin.java:351–353` → `FrameSwitch.java:231–235`）。`ChunkMap.java:1133–1136` 的中心与视距相同时直接返回。否则 `applyChunkTrackingView` → `ChunkTrackingView.difference` → 新进视图回调（`ChunkMap.java:1150–1151`）→ `getChunkToSend` 查到可发列后入队（`ChunkMap.java:852–859`）。普通移动、每 tick 追踪检查、视距设置以及加入追踪也会走该路径（`ChunkMap.java:1126、1219、842、1076`）；离开追踪应用空视图（`ChunkMap.java:1083`），走移除方向。视图交集不会由此差分重新入队。
2. **区块变为可发**。`ChunkHolder.updateFutures` 跨入 ticking（`ChunkHolder.java:303–307`）→ `ChunkMap.prepareTickingChunk`（`ChunkMap.java:708–718`）→ send-sync 已完成时立即回调，否则完成后回调 → `onChunkReadyToSend` 对仍在追踪视图中的玩家入队（`ChunkMap.java:725–728、859`）。切帧同 tick 或后续 tick 若出现该就绪事件，可入队视图交集内的列。事务本身重键 holder 与票据索引，未直接触发就绪回调。`ServerChunkCacheFrameTicketsMixin.java:120–127` 的 tick 尾轮询可能推进原版工作，`158–169` 的票据存储绑定无入队调用。`ChunkMapFrameStorageMixin.java:72–96` 提供读盘与升级结果，`108–148` 记录就绪阶段，最终仍取决于原版就绪回调。

已有积压由 `sendNextChunks` 直接消费（`MinecraftServer.java:1143`）。客户端重键丢列可请求补发（`ClientFrameSwitch.java:152–164`），可选批量补发也走 `FrameSwitch.ChunkResends`（`FrameSwitch.java:310–315、401–402`）。两种补发都直接调用连接发送区块包，绕过待发集合和发送器计数。仅凭两个总数相同无法识别同一批列。

## 验收证据

- JDK 25 构建通过，已覆盖安装，构建件与安装件 SHA-256 同为 `8FD92F4D4A8C90EB93EF943388FC52AAC86F7416F9A6C343FD9572660BF4CB70`。
- 隔离 Fabric 冒烟使用同一构建件。默认关时零 `SwitchCorr`；开启时实际发送器 128 次标记产出 2 条来源样本，并验证了合成切帧汇总和 tick 增量。实机切帧和暗圈取证留到下轮。

## 阻塞记录

（无）
