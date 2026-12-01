# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-11-18

## 战线

| 战线 | 状态 | 边界 / 重启条件 | 验收证据 |
|---|---|---|---|
| **S 线：服务端远 chunk** | **closed** | 不再加功能；只修回归 | `/farlands wide load|read|send|unload`；生成即落 sidecar（25 个）；重载经调度器 hash 一致 `ec9f558c63300cd1` |
| **C-debug：宽 chunk 调试可视化** | **closed**（用户实机确认） | 明确为调试渲染，非 vanilla 方块渲染；不承诺可走 | 用户机：线框盒 + 地表红面，画面正常、相机在 2^44 级坐标、服务器不卡；headless：`[GIZMO] match=true`、点云/面 2049 一致、方块查询 36864/0 |
| **C-real：vanilla 渲染 + 可走** | **closed（≤67,108,863 方块）** | 超出该范围需 W 系列（宽键/长坐标载荷） | **真实客户端 60M 实测通过**：地形渲染、拆/放方块、门两半联动、红石、生物攻击、掉落物物理与拾取全部正常。关键修复：`SectionPosPatch` 误注释、删除越权 `LevelSetBlockMixin`、禁用会破坏渲染的 `BoundingBoxPatch`、远域方块更新直发、实体攻击/拾取回退、世界边界在远域视为界内。默认指纹 `topY=62 floor=8936c275d063 surf=b9216bad2029 biome=4bf4e2ea5526` 未变 |
| **W：ChunkPos 2048b / SectionPos 2560b** | **paused** | 边界：停止全局 long 化；重启条件：用户重新立项 | 身份层已有；运行时键仍 64-bit（ChunkPos referrers 260、SectionPos 172、BlockPos 1646）。W0 结论：真正的天花板是 BlockPos 打包 long，不是 ChunkPos.pack（后者本就 32+32） |
| **F3/UI（26.4 风格调试屏 + 配置/设置页）** | **closed** | 只修回归 | 双栏分组架构、中文化、侧车/书签/F3+C/生成器栏、分组开关、缩放/分行/CPU-GPU；设置分常规/调试屏幕；字体计划已移除（用户自备资源包） |\n| **Y-C2（远 Y 生成）** | **paused** | 边界：CWG 前 Y 保持 320；重启条件：CWG 立项 | Y-C1 存储/band 已验 |
| **CWG 噪声** | **paused**（用户明确后置） | 重启条件：用户下令 | 无 |
| **pre118 / post118 噪声** | **not started** | 未立项 | 无 |
| **UI（G2 移植）** | **paused** | 边界：仅编译验证；客户端可启动但未逐屏点验 | `TitleScreenMixin` 等 |
| **滑动原点 int 移植** | **paused** | 边界：房主 tick、列票据与存档双写已接入；重启条件：本机 JDK 25 运行 `:mod:compileJava` 并取得结果 | 两个独立 JDK 测试通过；已核对 26.3 缓存 JAR 的相关 int ABI 和 mixin 注册 |
| **B1：帧传输** | **paused** | 边界：仅 FrameChange / FrameAck 和日志。重启条件：用户运行 `:mod:compileJava` 并安排游戏内收发验收 | 26.3 缓存 JAR 的 codec 与处理入口已用 javap 核对，变更 Java 源文件通过 JDK 25 javac 编译。实机预期：同 section 无发送；首次建立帧及 X/Y/Z 原点变化每次各广播一次；客户端逐包记录并回 ACK；错序只告警，写包失败只记录 |
| **滑动原点坐标框架** | **closed** | 独立坐标转换已验收；玩家位置接入另轮立项 | JDK 21 编译并运行 `LocalFrameTest` 通过，覆盖 10,027 组方块坐标、负坐标对齐、int/long 越界及原点切换；`MovingOriginTest` 通过 |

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
