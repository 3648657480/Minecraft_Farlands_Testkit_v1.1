# 本轮任务清单（R13）— 暗圈快照瞄准地表（第六批）

> 第五轮 F9 快照已工作，但采样点选成了“最远 32 个区段”，实际全是高空空气段
> （`empty=true`、`y=2..9`，玩家 y≈88），无法代表画面里的暗圈位置。
> 汇总显示 `noMesh=32`，说明那批段只是**没编译**，不能解释“暗”。

## 目标

让快照打在**地表**上，并区分“没网格 / 有网格但光为 0 / 有网格且光正常”。

- [x] **1. 采样改为按列取地表段**
      取水平距离最远的 24 列（不按 section 距离排序）；
      每列用 `WORLD_SURFACE` 高度定位，取该高度所在 section；
      输出：`column=(x,z) surfaceY=… section=… hasMesh=… sky=… block=… dirty=…`

- [x] **2. 额外统计整圈**
      在玩家周围、视距边缘（距离 ≥ 视距−2 chunk）的**全部地表段**统计：
      - `surfaceSections` 总数；
      - `noMesh`（未编译）；
      - `darkMesh`（已编译但 sky 与 block 均为 0）；
      - `okMesh`（已编译且 sky>0）。
      输出 `[RingDump] survey surface=… noMesh=… darkMesh=… okMesh=…`

- [x] **3. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“暗圈地表快照 · 60”。

## 验收

- 按 F9 一次即输出上述两类信息；
- 若 `darkMesh≈0 且 noMesh>0`，说明暗圈其实是“没有网格的空白带”（渲染缺失），应从编译队列/距离裁剪查；
- 若 `darkMesh>0`，则确为光照写入问题，再查重键。

## 阻塞记录

（无）
