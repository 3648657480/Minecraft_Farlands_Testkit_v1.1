# P2 宽坐标采样（XZ）设计与状态

> 状态：P2a 已实现（2026-11-18），P2b 未做。
> 前置：epoch 已退役；2560 身份 opt-in（M1）；Y-C1 已落。
> 纪律：机制可抄、策略自造；不参考 G2。

## 0. 目标

让 XZ 的**真实坐标**（超出 int 的区块）进入 26.3 的密度/噪声采样链，且默认构建逐位不变。

## 1. 26.3 管线事实（本机 jar，javap）

| 事实 | 证据 | 影响 |
|---|---|---|
| 采样入口仍是 `DensitySampler.sampleValue(SamplerContext,int,int,int)` 与 `sampleVolume(...,DensityVolume)` | `javap DensitySampler` | 坐标以 int 进入；真实坐标必须在 int→double 处注入 |
| `NoiseFunction$Sampler.sampleValue` 对 x/z 做 `iload;i2d` | `javap -c` | 可直接替换为 helper |
| `PerlinNoise.addToVolume` 用 `DensityVolume.blockX/blockZ` + `i2d` | `javap -c` | 同上 |
| `BlendedNoise` 的采样器 = 3 个 `NoiseFunction$Sampler`（min/max/main） | `javap -c BlendedNoise.compileSampler` | 打 `NoiseFunction$Sampler` 即覆盖基础噪声 |
| `NoiseBasedChunkGenerator.buildTerrain` 通过 `CompletableFuture.supplyAsync(lambda$buildTerrain$0, executor)` 异步生成 | `javap -c` | 原点必须在**lambda 内**发布，不能包在 buildTerrain 外层 |
| `DensityVolume` 的 `minBlockX/Y/Z` 是 int | `javap DensityVolume` | 超过 int 的区块原点由我们的 2560 身份提供 |

## 2. P2a（已实现）

1. `FarProjection` 增加线程内"生成原点"：
   - `setGenerationOrigin(blockX, blockZ)` / `clearGenerationOrigin()`；
   - `samplerX/Z(int)`：有原点时 `origin + (v - (int) origin)`（v 与 `(int) origin` 模 2^32 同余，差值是 chunk 内偏移）；无原点时恒等。
2. 字节码补丁 `WideSamplerPatch`（`-Dfarlands.sample_wide=true`，依赖 `wide`）：
   - 目标：`NoiseFunction$Sampler` / `ShiftedXzSampler` / `ShiftedXyzSampler` / `PerlinNoise` / `SimplexNoise` / `NoiseStack` / `SmearedPerlinNoise` / `BlendedNoise`；
   - `sampleValue` 的 x/z `i2d` 与 `DensityVolume.blockX/blockZ` 后的 `i2d` 换成 `FarProjection.samplerX/Z`。
3. 生成侧原点：`NoiseBasedChunkGeneratorWideOriginMixin` 注入 `lambda$buildTerrain$0` HEAD/RETURN；原点 = 宽 chunk 坐标 ×16（需要 wide2560 身份），无身份时不发布。
4. 缓存/工具链：`G1JarProcessor.Spec` 纳入 `sample_wide`（否则会复用旧 jar）。

### 2.1 验收

| 检查 | 结果 |
|---|---|
| 补丁扫描（sample_wide on） | `patched 16`，其中 `WideSamplerPatch: 5`，无新增 SKIP |
| 数学探针 | 无原点：`x(123)=123, z(-7)=-7`；原点 `(2^40,-2^40)`：`x=1.0995e12+123`、`z=-1.0995e12-7` |
| 默认 (sample_wide off) | `(0,0)` 指纹不变：`topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526` |
| sample_wide on（原点 0） | 同一指纹，逐位一致（原点在 int 内时 helper 恒等） |

## 3. P2b（未做）

1. **宽区块加载/传送**：现在没有 `/realtp`，`level.getChunk(int,int)` 也进不了 int 外；需要一个测试/玩家入口（例如按宽 chunk 坐标构造 `ChunkPos` 并走 `ServerChunkCache`/`ChunkMap`），否则 P2 无法端到端验收。
2. **其他 int 坐标消费者**：`getBaseHeight/getBaseColumn/iterateNoiseColumn`（刷怪/高度图/结构搜索）、aquifer、material rules、carver、feature 放置——P2a 只覆盖最终密度链的采样点，其余需逐项审计（沿用 M1/M2 的 2560 身份，不要回 epoch）。
3. **精度**：P2a 是 double 原点 + 偏移；|坐标| > 2^53 后仍会量化。P2c 再接 Binary1280/128-bit 容器（见 sw 需求单）。
4. **客户端**：G2 的渲染 wide key 不抄；客户端 2560 需要另立设计。

## 4. 风险

- `WideSamplerPatch` 依赖私有/合成方法名（`lambda$buildTerrain$0`），26.3.x 小版本升级可能改名；mixin 用 `required=true`，命中失败会启动即崩，升级时先跑扫描。
- 原点在 int 内时 helper 恒等，所以默认世界逐位不变；但只要启用 sample_wide 且区块在原 int 域外，**double 精度**就是新的边界（P2c 解决）。
- 只注入 `buildTerrain` 的填充路径；`getBaseHeight` 等旁路仍是 int 域，远区块的高度/结构查询会不一致，P2b 处理。
