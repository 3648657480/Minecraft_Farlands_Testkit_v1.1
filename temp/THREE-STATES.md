# 三状态（A/B/C）——配置切换版

> 版本：见仓库根 `VERSION`（唯一权威）。
> 三种状态**不分版本**：同一安装（fork jar + mod），用配置选择。
> 方向依据：用户 2026-09-30（可切换并交付；用 `farlands.properties` 或 JVM 参数控制；
> C = **代码行为对齐 / 机制对齐**）。
> **当前阶段**：epoch 架构（本地域 / 真实原点 / 归档重定位）已退役；三态保留，
> `aligned` 走**宽身份方向**（真实坐标注入通道待 P2），不再有 epoch / laps。

## 怎么选

- **每个世界**：改 `<world>/farlands.properties` 的 `mode=`（或在创建世界的"地形"页选择），
  重进世界生效（只影响**新生成**区块）。

| `mode` | 状态 | 行为 |
|---|---|---|
| `vanilla` | **A** | 地形生成器 = 原版 26.3（无边境之地；不注入真实坐标） |
| `native` | **B** | 官方调试"边境之地-Like"（跳过坐标折返 + 关流体；实测：≥~2.9M 起**空地形**，见 PORT §17.12） |
| `aligned` | **C** | 本引擎（交付本体；宽身份方向，真实坐标注入通道待 P2） |

- **全局/临时**：JVM 参数 `-Dfarlands.mode=<值>`（覆盖世界文件）。
- 默认：`aligned`。非法值 → `POLICY VIOLATION` → 世界加载中止（抛 `ConfigException`，fail-fast）。

## 各状态要点与证据

| 状态 | 实现要点 | 证据 |
|---|---|---|
| A | 仅切换**地形生成器**：原版 26.3 行为（不注入真实坐标、无远域种子偏移） | 代码：`FarConfig.vanillaMode()`；历史无头回归见 `PORT-26.3.md` §17.10 |
| B | `GradientNoiseNativeMixin`（`wrap` HEAD：native → `return x`）+ `FlowingFluidNativeMixin` / `AquiferFluidNativeMixin` / `NoiseBasedChunkGeneratorFluidNativeMixin`（native → 关流体，否则原值） | 反编译+字节码定位见 `PORT-26.3.md` §17.4；无头 A/B 见 §17.5/§17.7 |
| C | 本引擎（宽身份方向；真实坐标注入通道待 P2）；不再有 epoch / 本地域 / 圈层 | `PORT-26.3.md` §17.6（历史） |

## 隔离红线

0. **三态共用基础设施**（配置加载 / 宽域补丁 / F3 精度显示）——它们**不随 `mode` 变化**；
   `mode` 只切换**地形生成器**。epoch、重定位、`/realtp`、归档目录已整体移除，不在任何一态里。
1. **A ↔ C**：正常坐标必须逐位一致（历史 oracle 回归；每次改 C 后重跑）。
2. **B 与真旗标混用 = 进入世界时直接中止**：JVM 带 `MC_DEBUG_ENABLED`+`MC_DEBUG_ENABLE_FARLANDS`
   且世界 `mode≠native` → `POLICY VIOLATION`（不静默覆盖）；`mode=native` + 旗标 = 一致（放行）。
   B 只是参照态，不是交付目标。
3. 配置按世界生效；`mode` 只影响**新生成**区块。

## 可选：纯原版对照目录

`tools/make-vanilla-control.ps1` 可从现部署（C）复制出一个**纯原版对照**版本目录
（干净 jar、无 mod、无参数），用于验证"A 态 == 原版"与"原版到远处无边境现象"。
验证完可删。默认名：`26.3-A 原版`。

## 验收清单

- [x] A：`mode=vanilla` + 原点 oracle 与历史基线一致（`floor=8936c275d063 biome=4bf4e2ea5526`）✓
- [ ] A·对照：纯原版目录去远域 ⇒ 无边境现象（若有 → 报告排查；用户实机项）
- [x] B：`mode=native` ≡ 真·四旗标（历史记录，epoch 时期 2^70 逐位一致：`topY=-65 floor=24f0da917e3a biome=86c09cb8d688`）✓
- [x] C：`aligned` 原点回归（历史 oracle 不变）✓
- [ ] C·宽身份：真实坐标注入通道（P2）——待落地后另立 oracle
