# 本轮任务清单（R13）— 暗圈成因探针（第二批）

> 依据：`docs/HANDOFF-PERFORMANCE-2026-12-08.txt` 第五节第 2 条与“暗圈”一段。
> 规则：全部勾完才交付；只在需要人类决策或被外部阻塞时停。
> 上一轮结论：切帧时 `pendingChunks` 为空（before=0/after=0），入队平滑、来源是
> `ChunkMap.markChunkPendingToSend:859`，**不存在切帧后全量重新入队**。本轮转向暗圈。

## 目标

用最少的埋点回答：**加载前沿的新区块，是不是“先到方块数据、后到光照”**，从而出现跟随前沿移动的一格宽暗圈。

- [x] **1. 客户端收包探针**
      在客户端处理 `ClientboundLevelChunkWithLightPacket` 的入口加统计（默认关闭，
      `-Dfarlands.perf.lightRing=true` 开启）：
      - 每包记录：区块列、天空光掩码是否为空、方块光掩码是否为空、包字节数；
      - 每秒汇总一行：
        `[LightRing] recv=N noSky=M noBlock=K bytesMin=… bytesMax=…`
      - 有界：只计数 + 每秒一次日志，不逐包打印。

- [x] **2. 切帧时刻的光照迁移计数**
      在 `ClientFrameSwitch` 应用帧时记录：保留列数、光照段迁移成功/失败数，
      输出 `[LightRing] switch kept=N lightSections=… missing=…`。

- [x] **3. 前沿无光采样（有界）**
      每 20 tick，在玩家周围取“已加载但距中心最远的 16 列”，各取中心点的
      `getBrightness(BlockAndTintGetter.SKY)`；输出：
      `[LightRing] front tick=T edge=N skyMin=… skyMax=…`
      只读，不改任何方块或光照。

- [x] **4. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“光照前沿探针 · 56”。

## 验收

- 默认关闭时零日志、零额外开销；
- 开启后三类日志都能出现；
- 若一轮飞行里 `noSky` 长期为 0 而暗圈仍存在，说明不是“光照缺失”，下一轮改查网格重建与光照坐标。

## 验收证据

- JDK 25 执行 `gradlew.bat :mod:build` 成功，覆盖安装至 `26.3-A FarLands/mods`。构建件和安装件 SHA-256 同为 `D4C9C980D8B2E28AAA54A360D4675C14B7394DCD20CBD029B6ED446D2460A1FB`。
- 26.3 隔离单人客户端两组均正常保存退出。默认关闭组无 `LightRing` 日志。开启组 16 个收包窗口共 356 包，全部 `noSky=0`，所有包字节数均成功统计，32 次前沿采样各取 16 列。两次切帧均保留 241 列，可见光照段分别迁移 6532、6602，均 `missing=0`。这是探针冒烟数据，暗圈的飞行样本待采集。

## 阻塞记录

（无）
