# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-11-18

## 战线

| 战线 | 状态 | 边界 / 重启条件 | 验收证据 |
|---|---|---|---|
| **S 线：服务端远 chunk** | **closed** | 不再加功能；只修回归 | `/farlands wide load|read|send|unload`；生成即落 sidecar（25 个）；重载经调度器 hash 一致 `ec9f558c63300cd1` |
| **C-debug：宽 chunk 调试可视化** | **closed**（用户实机确认） | 明确为调试渲染，非 vanilla 方块渲染；不承诺可走 | 用户机：线框盒 + 地表红面，画面正常、相机在 2^44 级坐标、服务器不卡；headless：`[GIZMO] match=true`、点云/面 2049 一致、方块查询 36864/0 |
| **C-real：vanilla 渲染 + 可走** | **in progress** | 边界：先 ±1e9（SectionPos 27 位上限 ±1,073,741,808 方块）；超界需 W | **进展**：1e8 渲染/碰撞/行走/破坏/放置/使用 OK（`WorldBoundsPatch` 修复 `ChunkPos.isValid` 33.55M 世界边界）。**未解**：① 邻居更新在远坐标失效（headless 可复现：chunk 6,250,000 拆支撑火把不灭，chunk 0 正常）→ 门/高草/床只剩半截；② 实体攻击无效（鱼可见不可打）；③ 玩家侧渲染缺失。下一步：探 `updateNeighborsAt(BlockPos,Block)`/`updateNeighbourShapes`/`LevelChunkSection` 在远坐标的行为，及实体交互路径 |
| **W：ChunkPos 2048b / SectionPos 2560b** | **not started** | 前置：C-real 的范围决定；W1=ChunkMap/ticket 宽键 | 身份层已有（`WideChunkPos`、`WideSectionKey2560`、equals/hash）；运行时键仍 64-bit（ChunkPos referrers 260、SectionPos 172、BlockPos 1646） |
| **Y-C2（远 Y 生成）** | **paused** | 边界：CWG 前 Y 保持 320；重启条件：CWG 立项 | Y-C1 存储/band 已验 |
| **CWG 噪声** | **paused**（用户明确后置） | 重启条件：用户下令 | 无 |
| **pre118 / post118 噪声** | **not started** | 未立项 | 无 |
| **UI（G2 移植）** | **paused** | 边界：仅编译验证；客户端可启动但未逐屏点验 | `TitleScreenMixin` 等 |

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
