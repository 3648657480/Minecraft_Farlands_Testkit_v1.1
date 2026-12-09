# 本轮任务清单（R13）— 切帧后为什么整片重发（第九批）

> 第八轮结论：切帧时网格全部保留（`sections=57624 kept=57624 recreated=0`），
> 但切帧后 5 秒仍有 `noMesh=315/591`、`compileQueue=35`、`darkMesh=28`。
> 结合此前 `[LightRing] recv` 每秒 200–300 个区块包 → 怀疑切帧后服务端把整片列重发。

## 目标

用计数回答：切帧后是否发生了整片重发；如果是，是哪一步造成的。

- [x] **1. 切帧后入队统计**
      以切帧 epoch 为界，统计其后 100 tick 内：
      - `markChunkPendingToSend` 调用次数（新增入队）；
      - `sendNextChunks` 实际发送的列数；
      - 与切帧时 `kept` 列数的比值。
      输出一行：`[Resend] epoch=N window=100 ticks enqueued=… sent=… kept=… ratio=…`

- [x] **2. 归因**
      若 `ratio` 接近 1：核对 `ChunkMap.updateChunkTracking` 的差集计算为何认为这些列“新进入视野”：
      - `ChunkTrackingView` 平移后，其 `center` 与 `viewDistance` 是否与新帧一致；
      - `ChunkMap` 里玩家 `ChunkTrackingView` 引用是否指向平移后的对象；
      - `isChunkTracked` 的判断在新旧键上是否一致。
      给出文件:行证据并修复。

- [x] **3. 验证**
      修复后 `[Resend]` 的 `ratio` 应接近 0（只有真正新进入视野的列）。

- [x] **4. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“切帧重发归因 · 63”。

## 验收

- 一次飞行即可：切帧后 `[Resend] ratio` 从接近 1 降到接近 0；
- 若 ratio 本就接近 0，则回到“网格为何缺失”，另查。

## 阻塞记录

（无）
