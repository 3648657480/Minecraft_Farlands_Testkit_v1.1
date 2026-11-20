# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-11-18

## 战线

| 战线 | 状态 | 边界 / 重启条件 | 验收证据 |
|---|---|---|---|
| **S 线：服务端远 chunk** | **closed** | 不再加功能；只修回归 | `/farlands wide load|read|send|unload`；生成即落 sidecar（25 个）；重载经调度器 hash 一致 `ec9f558c63300cd1` |
| **C-debug：宽 chunk 调试可视化** | **closed**（用户实机确认） | 明确为调试渲染，非 vanilla 方块渲染；不承诺可走 | 用户机：线框盒 + 地表红面，画面正常、相机在 2^44 级坐标、服务器不卡；headless：`[GIZMO] match=true`、点云/面 2049 一致、方块查询 36864/0 |
| **C-real：vanilla 渲染 + 可走** | **paused** | 重启条件：用户说继续 | **已验证**：1e8 渲染/碰撞/行走 OK；`WorldBoundsPatch`（`ChunkPos.isValid` 33.55M→1.07e9）；`BlockPosPackingPatch`（打包 26→27 位，水平上限 33,554,431→67,108,863）修复 1e8 交互包坐标被钳到 2^25 的问题。**60M 实测新现象**：交互包坐标正确、目标 chunk loaded=true、服务端收到 `destroyBlock`，但被拆方块**几 tick 后自动恢复**；门拆半截仍半截，但对残留半截做一次状态更新（开关门）后它就消失。下一步：服务端在 destroyBlock 后立即与 N tick 后各打一次该位置方块状态 + chunk identity/isUnsaved，判定是写回滚还是客户端 chunk 重载覆盖 |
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
