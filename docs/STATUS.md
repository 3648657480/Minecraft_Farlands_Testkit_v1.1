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
| **W：ChunkPos 2048b / SectionPos 2560b** | **paused**（2026-12-01，交 GPT 做架构改造） | 边界：远域未闭环，不宣称可玩。当前实测：2^31−1 可进、有碰撞、F3 坐标正确，但客户端不渲染（已加载恒 637）且实体阴影卡渲染线程（守卫未验证）。重启条件：读 `docs/HANDOFF-FULL.md`；基线 tag `pre-arch-migration-20261201`，产物备份 `C:\Project-G1.1_artifacts\20261201-pre-arch\` | SectionPos 29+29+6（±4.29e9 方块）；ChunkPos 块坐标 getter→long（3088 调用点）；BiomeManager/MaterialSystem/MaterialRuleContext 已用 long 列坐标；密度栈 344 调用点已测绘；2048/2560 与 W2 共存方案见 `docs/REVIEW-2048-2560-EN.md` |
| **26.3 远区块客户端链路** | **paused** | 边界：仅加观测，远区块可见与可交互仍待证。重启条件：本机 Gradle 通过后，用同一固定种子的新世界和同一启动参数，在 x=2^31−1、z=0 采集 v2 标记、目标列收包和查询、渲染图/编译、光照日志，优先判断查询断点。 | 用户实机 v1：邻列 (134217728,0) received/accept，服务端 loaded=+197、pending=0；玩家列是 (134217727,0)。本轮 26.3 字节码确认读取边界短路、图的 section 解码、编译的邻列缓存/光照启用门槛及 AABB 端点的 int 加法；探针的实机输出待验。 |
| **单人滑动原点** | **paused** | 列加载通过 `-Dfarlands.movingOrigin.loadColumns=true` 启用，仅用于未开放局域网的单人房主所在维度。重启条件：本机 Gradle 编译通过后，在固定种子的新世界验证冷传送、静止时队列清空、`maxTickNs` 及默认地形指纹。 | 上轮实机首次 2109/0、沿轴跨段 197/197。本轮 JDK 25 对纯净及打补丁的 26.3 JAR 类型检查通过。替身验证首次 197 列、每 tick 最多 8 张票、整列 section 完成、冷跳撤票、600 tick 超时清理和静止无日志。完整 Gradle 构建与实机耗时待验。 |
| **B：局部方块读取边界** | **paused**（2026-12-01） | 首轮仅接显式局部 X/Z 的服务端方块读入口与 G2S2 快照键。Y 沿用现有高度域。重启条件：用户机 `:mod:compileJava` 通过，再按固定种子和坐标采集 `[RebaseProbe v1]` 并核对落盘键。 | JDK 25 对缓存的两份 26.3 JAR 类型检查通过。离线验证同一列跨原点得到相同永久键和路径，负坐标与超 int 偏移保持完整。全量 Gradle 与实机待验。 |
| **滑动原点保存接线** | **paused** | 边界：原点恢复与保存侧双写；原版存档为准。重启条件：用户运行 Gradle 编译后，在测试存档验证按维度重启恢复、相同永久键重复保存只打一条成功日志、侧车写失败后原版仍可保存和读回。 | 已用 javap 核对 26.3 签名和调用顺序；JDK 25 对纯净、补丁版 26.3 JAR 的改动类型检查通过（Java 21 目标）；离线验证缺档归零及正负 BigInteger 原点往返。Gradle 和 Mixin 实机验收待验证。 |
| **滑动原点存储层** | **closed** | 独立 sidecar 与永久地址换算。游戏读写接线待另行立项 | JDK 25 直编（`--release 21`）；G2S2 正负 1024 位边界的文件名与 G2 算法一致，逐字节回读；拒绝不匹配文件头和越界（含 ±10^309 原值）；G2S1 fixture 逐字节回读 |
| **F3/UI（26.4 风格调试屏 + 配置/设置页）** | **closed** | 只修回归 | 双栏分组架构、中文化、侧车/书签/F3+C/生成器栏、分组开关、缩放/分行/CPU-GPU；设置分常规/调试屏幕；字体计划已移除（用户自备资源包） |\n| **Y-C2（远 Y 生成）** | **paused** | 边界：CWG 前 Y 保持 320；重启条件：CWG 立项 | Y-C1 存储/band 已验 |
| **CWG 噪声** | **paused**（用户明确后置） | 重启条件：用户下令 | 无 |
| **pre118 / post118 噪声** | **not started** | 未立项 | 无 |
| **UI（G2 移植）** | **paused** | 边界：仅编译验证；客户端可启动但未逐屏点验 | `TitleScreenMixin` 等 |

## 探针/调试件清单（非交付物）

| 件 | 开关 | 状态 |
|---|---|---|
| `WideChunkProbeMixin`（widechunk 生成/重载） | `-Dfarlands.testgen.widechunk` | 测试用 |
| `WideChunkDebugRenderer`（盒/点云/面） | `-Dfarlands.testgen.widegizmo/wideblocks/widefaces` | 测试用 |
| `ClientDemoMixin`（相机远视） | `-Dfarlands.testgen.clientdemo` | 测试用（C-debug 验收入口） |
| B 线服务端局部方块读取 | `-Dfarlands.rebase.probe=true` | 每维度记录一次已加载的非零原点查询，仅作验收探针 |
| 26.3 客户端收包、方块查询、渲染图/编译和光照探针 | 默认开，`-Dfarlands.testgen.clientChunkProbe=false` 关闭 | 测试用，仅记录有限样本 |
| `ClientScreenshotProbeMixin` | `-Dfarlands.testgen.screenshot` | 测试用（本机环境不可用） |
| 各类 testgen 探针 | `-Dfarlands.testgen.*` | 测试用 |

## 不允许的事

- 在 C-real/W 决策未定时开新战线；
- 把调试渲染说成"可玩"；
- 以"代码存在/大概能跑"关闭战线。
