# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-12-08

> **说明**：本文件在 `main` 上记录的是已归档的旧战线。**当前活跃工作在
> `migration/moving-origin-int` 与 `codex/perf-full-stack-trial` 两个分支**，
> 各自的 `docs/STATUS.md` 才是那一线的最新台账。

## 当前未完成项（2026-12-08）

| 项 | 状态 | 说明 / 下一步 |
|---|---|---|
| **暗圈（加载前沿一格宽暗环）** | **in progress** | 探针已部署（`[LightRing]`）：`noSky=0`、切帧 `missing=0`、前沿 `skyMin=15` → 排除“光照数据缺失”，指向网格 stale。待验证：出现暗圈时按 `F3+A` 是否消失；若消失则在切帧/光照更新后把重键区块标记 dirty |
| **远距传送 ≤2 秒** | **未完成** | 现实现走“等旧帧清空”，受出生点票据与自动保存影响，20s 超时或被保存打断。方案 A（复用常规切帧事务、不等卸载）待实施；交接见 `docs/HANDOFF-FARTP-2026-12-03.md`（在 `migration/moving-origin-int`） |
| **Y 轴窗口（三轴无限）** | **未开始** | 用户 2026-12-02 决定保留该目标；当前 Y 偏移固定 0。排在 X/Z 验收之后 |
| **2^53 精度** | **未开始** | double 精度上限；需高精度采样与窄化点审计 |
| **多人 / 其他维度** | **未验证** | 仅验证单机主世界 |
| **结构/地物在 2^31 的完整性** | **部分** | 结构键与几何已修；实际落块完整性未系统验收 |
| **并行 worldgen** | **默认关闭** | 曾出现生成停滞（`genQueue` 不前进），`-Dfarlands.worldgen.parallel=true` 可开 |
| **切帧耗时** | **未达标** | 首帧 190–270ms、后续 20–90ms（`poi`/`light`/`ent` 为主），目标 <25ms |

## 战线

| 战线 | 状态 | 边界 / 重启条件 | 验收证据 |
|---|---|---|---|
| **S 线：服务端远 chunk** | **closed** | 不再加功能；只修回归 | `/farlands wide load|read|send|unload`；生成即落 sidecar（25 个）；重载经调度器 hash 一致 `ec9f558c63300cd1` |
| **C-debug：宽 chunk 调试可视化** | **closed**（用户实机确认） | 明确为调试渲染，非 vanilla 方块渲染；不承诺可走 | 用户机：线框盒 + 地表红面，画面正常、相机在 2^44 级坐标、服务器不卡；headless：`[GIZMO] match=true`、点云/面 2049 一致、方块查询 36864/0 |
| **C-real：vanilla 渲染 + 可走** | **closed（≤67,108,863 方块）** | 超出该范围需 W 系列（宽键/长坐标载荷） | **真实客户端 60M 实测通过**：地形渲染、拆/放方块、门两半联动、红石、生物攻击、掉落物物理与拾取全部正常。关键修复：`SectionPosPatch` 误注释、删除越权 `LevelSetBlockMixin`、禁用会破坏渲染的 `BoundingBoxPatch`、远域方块更新直发、实体攻击/拾取回退、世界边界在远域视为界内。默认指纹 `topY=62 floor=8936c275d063 surf=b9216bad2029 biome=4bf4e2ea5526` 未变 |
| **W：ChunkPos 2048b / SectionPos 2560b** | **paused**（2026-12-01，交 GPT 做架构改造） | 边界：远域未闭环，不宣称可玩。当前实测：2^31−1 可进、有碰撞、F3 坐标正确，但客户端不渲染（已加载恒 637）且实体阴影卡渲染线程（守卫未验证）。重启条件：读 `docs/HANDOFF-FULL.md`；基线 tag `pre-arch-migration-20261201`，产物备份 `C:\Project-G1.1_artifacts\20261201-pre-arch\` | SectionPos 29+29+6（±4.29e9 方块）；ChunkPos 块坐标 getter→long（3088 调用点）；BiomeManager/MaterialSystem/MaterialRuleContext 已用 long 列坐标；密度栈 344 调用点已测绘；2048/2560 与 W2 共存方案见 `docs/REVIEW-2048-2560-EN.md` |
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
| `ClientScreenshotProbeMixin` | `-Dfarlands.testgen.screenshot` | 测试用（本机环境不可用） |
| 各类 testgen 探针 | `-Dfarlands.testgen.*` | 测试用 |

## 不允许的事

- 在 C-real/W 决策未定时开新战线；
- 把调试渲染说成"可玩"；
- 以"代码存在/大概能跑"关闭战线。
