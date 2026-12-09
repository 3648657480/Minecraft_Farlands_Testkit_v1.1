# 本轮任务清单（R13）— ViewArea 键一致性（第十二批）

> 第十一轮判定：`verdict=mesh`。`noChunk=0`、`noMesh=1167/1981`、`darkMesh=0`、
> `compileQueue=0`。区块数据在，但大量地表段**没有网格且不在待编队列**。
> 第八轮又说网格全部保留（`kept=57624`）——两者矛盾，怀疑 `ViewArea` 键与段实际位置不一致，
> 导致这些段既不被编译也不被绘制。

## 目标

验证并修复切帧后 `ViewArea` 的键/槽一致性。

- [x] **1. 一致性审计**
      切帧完成后立即遍历 `ViewArea` 的渲染段存储：
      - 统计段总数 `sections`；
      - 对每个段，计算其**应由坐标推出的槽位键**，与实际存储的 `sectionNode` 比较；
      - 统计 `mismatched`（键不一致）、`outside`（键在视图外）、`nullSlots`（空槽）。
      输出 `[ShiftAudit] sections=… mismatched=… outside=… nullSlots=… epoch=…`

- [x] **2. 缺网格段的视图归属**
      在 `[RingAuto]` 采样里对每个“无网格地表段”补一个字段 `inView`（是否能在 `ViewArea` 中找到），
      汇总输出：`[RingAuto] meshless inView=… notInView=…`

- [x] **3. 修复**
      若 `mismatched>0`：修正平移逻辑，使每段的存储键与其坐标一致；
      若 `notInView>0`：查这些列为何没进视图（视图中心、视距、列加载状态）。

- [x] **4. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“ViewArea 一致性 · 66”。

## 验收

- 切帧后 `mismatched` 与 `notInView` 都应为 0；
- 若两者都为 0 而 `noMesh` 仍高，说明段在视图内但调度器不收，转查标脏入队链路。

## 阻塞记录

（无）
