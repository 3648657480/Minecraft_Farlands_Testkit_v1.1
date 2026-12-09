# 本轮任务清单（R13）— 黑圈是“无区块数据”还是“无网格”（第十一批）

> 第十轮结论：切帧后 `noMesh=425/591`，但自愈扫描 `marked=0`、`compileQueue=0`。
> 说明这些段不满足“已加载且非空”的命中条件 → 客户端很可能**没有这些列的数据**。
> 另：黑圈呈黑色而非天空色，与“缺块”直觉不符，需要区分。

## 目标

把“无数据”“有数据无网格”“有网格但黑”三者分开计数。

- [x] **1. 客户端数据存在性统计**
      `[RingAuto]` 增加字段：
      - `noChunk`：渲染窗口内、服务端认为应显示、但客户端 `ClientChunkCache` 无数据的列数；
      - `noMesh`（保留）：有数据但无编译结果；
      - `darkMesh`（保留）：有网格但 sky 与 block 均为 0；
      - `clientChunks`：客户端已加载列数。
      输出：`[RingAuto] t=… epoch=… surface=… noChunk=… noMesh=… darkMesh=… okMesh=… clientChunks=… compileQueue=…`

- [x] **2. 判定分支写进日志**
      每 50 tick 输出一次一行结论：
      ```
      [RingAuto] verdict noChunk>0? … noMesh>0? … darkMesh>0? … main=<chunk-load|mesh|light|none>
      ```
      规则：`noChunk` 占比最高 → `chunk-load`；否则 `noMesh` 最高 → `mesh`；否则 `darkMesh` → `light`；都低 → `none`。

- [x] **3. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“黑圈三分计数 · 65”。

## 验收

- 一次飞行即可得到 `main=` 结论，据此决定下一轮方向；
- 不引入任何行为改动，只加计数。

## 阻塞记录

（无）
