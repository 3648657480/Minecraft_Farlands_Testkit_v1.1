**W2 建议先修生成链上的坐标语义，同时把跨边界的区块身份作为实机验收的前置条件。** 保留 `DensityFunction`、`SamplerContext`、`DensityVolume` 的现有 ABI，给远域生成增加显式 lo
ng 路径。数组、插值和网格缓存继续使用局部 int 索引，绝对坐标以 long 传到实际消费它的采样器。第一轮先证实 Aquifer 的窗口及其索引，再向密度叶节点推进。

我核对了 [状态账本](/C:/Project-G1.1/docs/STATUS.md)、[W2 交接](/C:/Project-G1.1/docs/HANDOFF-W2.md) 和当前 Aquifer 覆盖源码。本次是方案评审，未修改仓
库或运行游戏。账本中的 W 线仍为 `paused`。渲染注入点来自公开的 26.3 类实现，落地前应以项目实际部署的 `26.3-A FarLands.jar` 和配套 shader 资源核对描述符与绑定。

## 1. 优先级与依赖

```text
⑥ 固定基线、确认运行产物、记录共享状态
  ├─ ② Aquifer 窗口与网格数学 → ① wide 密度求值闭环 ──┐
  └─ ⑤ 跨边界身份闭环 ────────┬─→ ④ 网络与存档 ──────┤
                              └─→ ③ 渲染与交互 ──────┴─→ ⑥ 实机验收
```

先做 **⑥ → ② → ①**，以独立探针验证绝对坐标与局部索引。**⑤ 的最小版本在加载跨界邻区之前必须就绪**，否则生成正确也可能提交到错误的 holder、缓存槽或客户端 section。④ 和 ③ 各自按轮验证，最后合并验收。完
整 2048b/2560b 运行时设计可后置。

`+2^31−1` 已经要求跨界邻域。应从视距、模拟距离和各 `ChunkStatus` 的实际依赖推导外围 halo，验收每个邻区所用的身份和坐标。`28` 位有符号 section 坐标能覆盖 `[-2^31, 2^31−1]` 的中
心方块，紧邻的下一个 section 已超出该格式。

## 2. 生成与 Aquifer 的改动边界

选 **(a) 保留 ABI + (c) 局部索引**，只在确定需要访问绝对坐标的路径上使用 **(b) 局部覆盖**。在生成路径入口按世界配置选实现。默认路径保留原求值顺序、缓存和噪声调用。以下是**建议新增的签名**，重编范围以最终 
jar 的调用闭包为准。

| 位置 | 源码或构建期改动 |
|---|---|
| `NoiseBasedChunkGenerator.createNoiseChunk` | 为 wide 路径增加创建入口，从 `ChunkPos` 的 long 段坐标计算 block origin，例如 `Math.multipl
yExact(chunkX, 16L)`。沿生成填充、基准高度与基准列查询等入口追踪，保证它们得到同一个 wide 上下文。 |
| `NoiseChunk` 及其实际消费坐标的内部类 | 新增 `WideDensityVolume`，字段为 `long minBlockX/minBlockZ`、`int minBlockY`，尺寸和步长保持 `int`。插值、ce
ll 循环及数组地址继续使用 `int`。在进入绝对坐标消费者时构造 `WideSamplePoint(long blockX, int blockY, long blockZ)`，热路径可复用上下文。审计上下文 provider、插值器
、flat/2D cache、preliminary surface cache 的键与缓存生命周期。 |
| `Aquifer` / `Aquifer$NoiseBasedAquifer` | 加 wide 工厂或实现。新增 `maxSurfaceLevel(long minBlockX, long minBlockZ, long maxBl
ockX, long maxBlockZ)`，返回高度仍为 `int`。块坐标 → 网格 → 采样点全程保留 long X/Z。局部缓存用索引或坐标元组，复核中心点缓存里的 `BlockPos.asLong()`、空值哨兵、种子派生和距离
排序。 |
| `DensityFunction` / `SamplerContext` / `DensityVolume` | 保留既有签名和 record 布局。新增项目自有 `WideDensityEvaluator`，入口可为 `double
 sampleWide(DensityFunction root, long x, int y, long z)`。首版限定经过枚举验证的 router 图，未覆盖节点在生成前报告具体类型。 |
| 密度节点与外部消费者 | 构建期列出 router 中的实际节点类型。算术、clamp、range choice、spline、wrap/cache 需要保持子节点调用顺序、短路、舍入和缓存语义。实际读取 X/Z 的噪声、shift、
地表预采样、随机位置工厂以及参与该图的 blender/beardifier 等，按真实依赖增加 long 入口或窄 accessor。只有在输入域和内部运算都已证明安全时，才调用旧 int 入口。 |

首批产物只需覆盖 `NoiseBasedChunkGenerator`、`NoiseChunk` 及受影响内部类、`Aquifer` 及受影响内部类，再加入项目自有类型。`ChunkGenerator` 仅在最终字节码显示它提前收缩坐标或
拥有必须迁移的入口时纳入。对其他密度节点，优先用构建期 accessor 和项目实现，按需覆盖实际拥有坐标语义的类。密度闭环之后，地表规则、biome/quart 查询、carver、结构和 feature 仍各有绝对坐标入口，需要逐条核
验才能宣称完全可玩。

**窗口算法。** 逐个保留原函数的网格步长、偏置、除法和边界规则。只在源码原语义为 floor 时使用 `floorDiv/floorMod`。已确认的水平表达式用 `gridX * 16L + offset`，需要拒绝 long 溢出
时使用 `multiplyExact/addExact`。Quart 用 `Math.floorDiv(blockX, 4L)`，转回 block 用 `Math.multiplyExact(quartX, 4L)`。窗口宽度用 `Mat
h.toIntExact(Math.addExact(Math.subtractExact(maxQuartX, minQuartX), 1L))`，再根据该生成路径实际可达的网格跨度检查尺寸和分配量。局部缓存索引用 `Math.toIn
tExact(gridX - minGridX)`，并检查下标。Y 的高度、步长和有效范围保持现状。

仓库里的夹紧发生在 `maxSurfaceLevel` 的 int 入参之后。`(long) maxQuartX - minQuartX` 能保护减法，但无法恢复 `fromGridX(maxGridX, 9)` 已经丢掉的高位。首轮预期
为 **跨界窗口仍保持与其网格跨度一致的小尺寸，首尾绝对坐标有序，每个采样点间隔为 4**。都可先在纯算术探针验证。

**逐位一致的判据。** 对旧路径内部运算均有定义且无溢出的窗口，比较逐点样本的 `Double.doubleToRawLongBits`、采样顺序、插值结果、Aquifer 中心点及最终方块。对跨界窗口，用独立 long 标量参考逐点枚
举，对其有重叠的安全域再与旧路径比对。噪声叶节点保持原有乘加顺序、取整和周期规约，随机种子保留既有有符号扩展及 `long` 模 \(2^{64}\) 的混合行为。默认关闭的路径以实际旧 jar 为基准单独比对。

## 3. 26.3 渲染注入点

- **`LevelRenderer.extractSectionDrawGroups(...)` 是地形提交的主注入点。** 公开实现从 section render offset 构造 `DynamicGpuData.ChunkSec
tionInfo`。在 wide 路径中用真实 long section origin 和当帧整数相机锚点计算 `origin - anchor`，校验后写入现有整数 offset 字段。保留网格局部顶点。相机余量 `camera - a
nchor` 在 double 中算出，随后进入现有相机偏移或矩阵平移路径。shader 中的目标坐标是 `localVertex + (origin - anchor) - (camera - anchor)`，余量只扣一次。 [26.
3 `LevelRenderer` 实现](https://mc-packet-reference.netlify.app/26.x/source/net/minecraft/client/renderer/levelrenderer/)
- **同时覆盖 `prepareChunkRenders` 和 `prepareChunkRendersIndirect`。** 普通路径已确认把 section 数据绑定为 `ChunkSection`，并用 `writeTerrai
nTransform` 写地形变换。保留 `ChunkSection` 的布局，变更 wide 路径写入的 offset 含义。在产品 jar 中追踪 `writeTerrainTransform`、间接路径对应的逐 section 缓冲
及 terrain vertex shader 的相机消费点。优先复用现有绑定与字段。具体相机 uniform 成员名、间接路径绑定名和 GLSL 布局仍需从该 jar 核实。两条 draw 路径必须共享同一帧锚点、余量与 model-v
iew 状态。 [26.3 地形提交实现](https://mc-packet-reference.netlify.app/26.x/source/net/minecraft/client/renderer/levelrenderer/)
- **在 `SectionRenderDispatcher.RenderSection` 审计 origin 的来源、重定位、邻接、编译结果提交及 `resortTransparency`。** 世界查询和异步任务持有真实 sectio
n 身份。`SectionCompiler` 产出的模型和流体顶点保持 section 局部。检查 `LevelExtractor`、视锥和遮挡图消费的 AABB 与邻接身份。视锥、透明排序、实体插值、粒子及 `PoseStack.tra
nslate` 的平移量均先做 double 差，进 float 矩阵或顶点缓冲前才转型。对于 \(2^{53}\) 量级的位置，用整数锚点加独立的小数余量保存实体和相机位置，避免在两项相减之前，小数已被绝对 double 舍入。 [26
.3 `LevelExtractor` 实现](https://mc-packet-reference.netlify.app/26.x/source/net/minecraft/client/renderer/extract/level
extractor/)
- **处理仓库里的 `LevelRendererCamWrapMixin`。** `submitBlockOutline`、`submitBlockEntities` 和 `submitBlockDestroyAnimation` 当前
在对应条件下把相机整数部分收缩到 int。wide 路径应在坐标差发生处修正，并检查 `submitEntities` 和 `submitTransientBlocks`。验收同时观察方块本体、选框、破坏动画与方块实体是否重合。 [现有 
mixin](/C:/Project-G1.1/mod/src/main/java/com/farlands/g1/mixin/LevelRendererCamWrapMixin.java:12)

## 4. 网络、存档与键宽

**网络。** 以实际兼容的基线协议为 legacy，先确认 `3×int` 是否只在补丁双方之间使用。未经能力协商就替换原有 `BlockPos` 字段，无法保证旧端能解码。建议增加独立 wide payload ID，在双方确认版本、
能力和可接受坐标范围后启用。首版可用定长有符号 `long X/Z`、现有范围的 `int Y`，实体需要精度时另带局部小数。服务端在任何坐标敏感包发出前检查能力及表示范围。legacy 客户端进入可表示区域，越界动作在服务端提前拒绝或返
回可理解的消息。迁移覆盖 chunk/light、卸载、方块和方块实体更新、移动/传送、交互目标及客户端缓存键。分阶段验证也要覆盖短包、错误版本及混合客户端。

**存档。** `regionX = floorDiv(chunkX, 32L)`，槽号按 `floorMod` 算 `0..31`。`3e9` 方块对应 `187500000` chunk 和 `5859375` region，这两个值
仍可装入 int，`32+32` chunk 键也仍可表达。真正需要优先修的是提前收缩的绝对 block 字段和不足的 section 字段。建议为 wide 世界使用带版本元数据的独立存储命名空间，region 名采用 canonica
l 有符号十进制，例如 `r.<regionX>.<regionZ>.mca`。同一坐标的唯一写入方由格式版本明确，沿用项目已有 sidecar 时也按这一原则。新读取器识别旧格式并核对 payload 身份与 region 槽，wide
 写入同时涵盖 chunk、实体、POI 和相关绝对位置字段。旧世界继续按现有配置政策读取。wide 存档的回滚用写入前快照或实验世界，避免旧程序误开后覆盖数据。

**身份键。** W2 建议先用值语义 `ChunkKey(long x, long z)`、`SectionKey(long x, int y, long z)` 或分层容器。先迁移 holder/ticket/调度与邻域闭包，再迁移 
lighting/POI/sections、客户端缓存、`ViewArea` 和渲染图。每个容器入口校验其身份域，对仍使用 `long` 的局部索引或已证明可表达的 packed key 保留显式边界检查。探针要构造旧 28 位 sect
ion 键会混叠的一对坐标，验证分别插入、查找、卸载与重载。两条 signed long 轴足够承载 \(2^{53}\) 量级的方块、区块与 section 坐标。2048b/2560b 的持久格式与更远坐标模型可以单独演进。跨 int
 的生成算术可以先独立验证，跨 int 的真实邻区提交依赖身份闭环。

## 5. 分轮验收与回滚

每轮先记录固定种子、坐标、运行 jar 与 mod 的配对 hash/marker、实际配置、共享缓存状态、预期值及编号。先确认 build 成功、静态验收通过和启动日志命中 marker，再在 fresh world 测。`oldCal
ls=0` 继续作为最终产物的 ABI 门禁，扫描直接调用、方法句柄和 `invokedynamic` 的 bootstrap 参数。另加独立门禁，追踪 wide 坐标到噪声、键、存储及 GPU 消费点上的 `L2I`、int 中间乘法和
打包。局部索引的合法收缩应有可验证的范围。

| 轮次 | 关闭该轮的证据 | 失败后的回滚 |
|---|---|---|
| 00 基线 | 固定样本 `topY=62 floor=8936c275d063 surf=b9216bad2029 biome=4bf4e2ea5526`，补充固定邻区方块、biome 和关键生成数据哈希。留存启动 marker 和
 flush 证据。 | 停止后续实验，先找出产物、配置或基线差异。 |
| 01 窗口 | 正负 int 边界的 X/Z 单轴和双轴组合。long 参考给出一致的网格端点、size、逐点绝对坐标和缓存下标。 | 撤回该轮 Aquifer 窗口覆盖，保留失败样本。 |
| 02 密度 | 安全域逐点 raw bits 一致，跨界与独立参考一致。同一绝对采样点从相邻 chunk 得到一致结果。未知节点在生成前明确失败。 | 关闭 wide 生成入口，恢复成对 jar/mod。 |
| 03 身份 | holder、ticket、light、客户端和渲染查询均返回正确坐标。旧键混叠对可独立加载、修改和卸载。 | 撤回这一轮容器改动，丢弃实验世界。 |
| 04 协议与存档 | legacy/wide 握手矩阵、跨界 payload 往返、保存 flush、停机重启、chunk/实体/POI 重载一致。 | 恢复写入前快照和对应版本。 |
| 05 渲染与实机 | 依序验收正常点、60M、1.2e9、正负 int 边界两侧、3e9。能跨过边界站立、拆放并重载。检查选框、光照、透明、方块实体、红石和结构。分测普通与间接绘制。 | 回退 wide 渲染提交，留存上一轮可读存档及
独立生成结果。 |

考虑到 `emergencySave` 可能卡住，01–04 先用进程外超时的独立检查，把运行版本、首个异常和线程转储写到实验世界之外。两次理论失败后，下一轮直接测量首个失真的坐标、键或缓冲字段。账本只在实际状态变化时与代码一起更新，探针
明确标注并在关闭该轮时处置。

**我会先验证一条传值链。** 固定坐标在 `+2^31−1`，记录 `Aquifer` 构造时的 `min/maxGridX`、`fromGridX(maxGridX, 9)` 的数学结果及实际 JVM 值、quart 端点和实际邻区 
section key。再对 `−2^31` 与 Z 轴重复同一检查。当前最容易误判的三件事都能在这里定位：夹紧掩盖了上游溢出，`oldCalls=0` 只证明链接迁移，而且边界中心可表示并不能保证它的生成与渲染邻域可表示。
tokens used
28,011
**W2 建议先修生成链上的坐标语义，同时把跨边界的区块身份作为实机验收的前置条件。** 保留 `DensityFunction`、`SamplerContext`、`DensityVolume` 的现有 ABI，给远域生成增加显式 long 路径。数组、插值和网格缓存继续使用局部 int 索引，绝对坐标以 long 传到实际消费它的采样器。第一轮先证实 Aquifer 的窗口及其索引，再向密度叶节点推进。

我核对了 [状态账本](/C:/Project-G1.1/docs/STATUS.md)、[W2 交接](/C:/Project-G1.1/docs/HANDOFF-W2.md) 和当前 Aquifer 覆盖源码。本次是方案评审，未修改仓库或运行游戏。账本中的 W 线仍为 `paused`。渲染注入点来自公开的 26.3 类实现，落地前应以项目实际部署的 `26.3-A FarLands.jar` 和配套 shader 资源核对描述符与绑定。

## 1. 优先级与依赖

```text
⑥ 固定基线、确认运行产物、记录共享状态
  ├─ ② Aquifer 窗口与网格数学 → ① wide 密度求值闭环 ──┐
  └─ ⑤ 跨边界身份闭环 ────────┬─→ ④ 网络与存档 ──────┤
                              └─→ ③ 渲染与交互 ──────┴─→ ⑥ 实机验收
```

先做 **⑥ → ② → ①**，以独立探针验证绝对坐标与局部索引。**⑤ 的最小版本在加载跨界邻区之前必须就绪**，否则生成正确也可能提交到错误的 holder、缓存槽或客户端 section。④ 和 ③ 各自按轮验证，最后合并验收。完整 2048b/2560b 运行时设计可后置。

`+2^31−1` 已经要求跨界邻域。应从视距、模拟距离和各 `ChunkStatus` 的实际依赖推导外围 halo，验收每个邻区所用的身份和坐标。`28` 位有符号 section 坐标能覆盖 `[-2^31, 2^31−1]` 的中心方块，紧邻的下一个 section 已超出该格式。

## 2. 生成与 Aquifer 的改动边界

选 **(a) 保留 ABI + (c) 局部索引**，只在确定需要访问绝对坐标的路径上使用 **(b) 局部覆盖**。在生成路径入口按世界配置选实现。默认路径保留原求值顺序、缓存和噪声调用。以下是**建议新增的签名**，重编范围以最终 jar 的调用闭包为准。

| 位置 | 源码或构建期改动 |
|---|---|
| `NoiseBasedChunkGenerator.createNoiseChunk` | 为 wide 路径增加创建入口，从 `ChunkPos` 的 long 段坐标计算 block origin，例如 `Math.multiplyExact(chunkX, 16L)`。沿生成填充、基准高度与基准列查询等入口追踪，保证它们得到同一个 wide 上下文。 |
| `NoiseChunk` 及其实际消费坐标的内部类 | 新增 `WideDensityVolume`，字段为 `long minBlockX/minBlockZ`、`int minBlockY`，尺寸和步长保持 `int`。插值、cell 循环及数组地址继续使用 `int`。在进入绝对坐标消费者时构造 `WideSamplePoint(long blockX, int blockY, long blockZ)`，热路径可复用上下文。审计上下文 provider、插值器、flat/2D cache、preliminary surface cache 的键与缓存生命周期。 |
| `Aquifer` / `Aquifer$NoiseBasedAquifer` | 加 wide 工厂或实现。新增 `maxSurfaceLevel(long minBlockX, long minBlockZ, long maxBlockX, long maxBlockZ)`，返回高度仍为 `int`。块坐标 → 网格 → 采样点全程保留 long X/Z。局部缓存用索引或坐标元组，复核中心点缓存里的 `BlockPos.asLong()`、空值哨兵、种子派生和距离排序。 |
| `DensityFunction` / `SamplerContext` / `DensityVolume` | 保留既有签名和 record 布局。新增项目自有 `WideDensityEvaluator`，入口可为 `double sampleWide(DensityFunction root, long x, int y, long z)`。首版限定经过枚举验证的 router 图，未覆盖节点在生成前报告具体类型。 |
| 密度节点与外部消费者 | 构建期列出 router 中的实际节点类型。算术、clamp、range choice、spline、wrap/cache 需要保持子节点调用顺序、短路、舍入和缓存语义。实际读取 X/Z 的噪声、shift、地表预采样、随机位置工厂以及参与该图的 blender/beardifier 等，按真实依赖增加 long 入口或窄 accessor。只有在输入域和内部运算都已证明安全时，才调用旧 int 入口。 |

首批产物只需覆盖 `NoiseBasedChunkGenerator`、`NoiseChunk` 及受影响内部类、`Aquifer` 及受影响内部类，再加入项目自有类型。`ChunkGenerator` 仅在最终字节码显示它提前收缩坐标或拥有必须迁移的入口时纳入。对其他密度节点，优先用构建期 accessor 和项目实现，按需覆盖实际拥有坐标语义的类。密度闭环之后，地表规则、biome/quart 查询、carver、结构和 feature 仍各有绝对坐标入口，需要逐条核验才能宣称完全可玩。

**窗口算法。** 逐个保留原函数的网格步长、偏置、除法和边界规则。只在源码原语义为 floor 时使用 `floorDiv/floorMod`。已确认的水平表达式用 `gridX * 16L + offset`，需要拒绝 long 溢出时使用 `multiplyExact/addExact`。Quart 用 `Math.floorDiv(blockX, 4L)`，转回 block 用 `Math.multiplyExact(quartX, 4L)`。窗口宽度用 `Math.toIntExact(Math.addExact(Math.subtractExact(maxQuartX, minQuartX), 1L))`，再根据该生成路径实际可达的网格跨度检查尺寸和分配量。局部缓存索引用 `Math.toIntExact(gridX - minGridX)`，并检查下标。Y 的高度、步长和有效范围保持现状。

仓库里的夹紧发生在 `maxSurfaceLevel` 的 int 入参之后。`(long) maxQuartX - minQuartX` 能保护减法，但无法恢复 `fromGridX(maxGridX, 9)` 已经丢掉的高位。首轮预期为 **跨界窗口仍保持与其网格跨度一致的小尺寸，首尾绝对坐标有序，每个采样点间隔为 4**。都可先在纯算术探针验证。

**逐位一致的判据。** 对旧路径内部运算均有定义且无溢出的窗口，比较逐点样本的 `Double.doubleToRawLongBits`、采样顺序、插值结果、Aquifer 中心点及最终方块。对跨界窗口，用独立 long 标量参考逐点枚举，对其有重叠的安全域再与旧路径比对。噪声叶节点保持原有乘加顺序、取整和周期规约，随机种子保留既有有符号扩展及 `long` 模 \(2^{64}\) 的混合行为。默认关闭的路径以实际旧 jar 为基准单独比对。

## 3. 26.3 渲染注入点

- **`LevelRenderer.extractSectionDrawGroups(...)` 是地形提交的主注入点。** 公开实现从 section render offset 构造 `DynamicGpuData.ChunkSectionInfo`。在 wide 路径中用真实 long section origin 和当帧整数相机锚点计算 `origin - anchor`，校验后写入现有整数 offset 字段。保留网格局部顶点。相机余量 `camera - anchor` 在 double 中算出，随后进入现有相机偏移或矩阵平移路径。shader 中的目标坐标是 `localVertex + (origin - anchor) - (camera - anchor)`，余量只扣一次。 [26.3 `LevelRenderer` 实现](https://mc-packet-reference.netlify.app/26.x/source/net/minecraft/client/renderer/levelrenderer/)
- **同时覆盖 `prepareChunkRenders` 和 `prepareChunkRendersIndirect`。** 普通路径已确认把 section 数据绑定为 `ChunkSection`，并用 `writeTerrainTransform` 写地形变换。保留 `ChunkSection` 的布局，变更 wide 路径写入的 offset 含义。在产品 jar 中追踪 `writeTerrainTransform`、间接路径对应的逐 section 缓冲及 terrain vertex shader 的相机消费点。优先复用现有绑定与字段。具体相机 uniform 成员名、间接路径绑定名和 GLSL 布局仍需从该 jar 核实。两条 draw 路径必须共享同一帧锚点、余量与 model-view 状态。 [26.3 地形提交实现](https://mc-packet-reference.netlify.app/26.x/source/net/minecraft/client/renderer/levelrenderer/)
- **在 `SectionRenderDispatcher.RenderSection` 审计 origin 的来源、重定位、邻接、编译结果提交及 `resortTransparency`。** 世界查询和异步任务持有真实 section 身份。`SectionCompiler` 产出的模型和流体顶点保持 section 局部。检查 `LevelExtractor`、视锥和遮挡图消费的 AABB 与邻接身份。视锥、透明排序、实体插值、粒子及 `PoseStack.translate` 的平移量均先做 double 差，进 float 矩阵或顶点缓冲前才转型。对于 \(2^{53}\) 量级的位置，用整数锚点加独立的小数余量保存实体和相机位置，避免在两项相减之前，小数已被绝对 double 舍入。 [26.3 `LevelExtractor` 实现](https://mc-packet-reference.netlify.app/26.x/source/net/minecraft/client/renderer/extract/levelextractor/)
- **处理仓库里的 `LevelRendererCamWrapMixin`。** `submitBlockOutline`、`submitBlockEntities` 和 `submitBlockDestroyAnimation` 当前在对应条件下把相机整数部分收缩到 int。wide 路径应在坐标差发生处修正，并检查 `submitEntities` 和 `submitTransientBlocks`。验收同时观察方块本体、选框、破坏动画与方块实体是否重合。 [现有 mixin](/C:/Project-G1.1/mod/src/main/java/com/farlands/g1/mixin/LevelRendererCamWrapMixin.java:12)

## 4. 网络、存档与键宽

**网络。** 以实际兼容的基线协议为 legacy，先确认 `3×int` 是否只在补丁双方之间使用。未经能力协商就替换原有 `BlockPos` 字段，无法保证旧端能解码。建议增加独立 wide payload ID，在双方确认版本、能力和可接受坐标范围后启用。首版可用定长有符号 `long X/Z`、现有范围的 `int Y`，实体需要精度时另带局部小数。服务端在任何坐标敏感包发出前检查能力及表示范围。legacy 客户端进入可表示区域，越界动作在服务端提前拒绝或返回可理解的消息。迁移覆盖 chunk/light、卸载、方块和方块实体更新、移动/传送、交互目标及客户端缓存键。分阶段验证也要覆盖短包、错误版本及混合客户端。

**存档。** `regionX = floorDiv(chunkX, 32L)`，槽号按 `floorMod` 算 `0..31`。`3e9` 方块对应 `187500000` chunk 和 `5859375` region，这两个值仍可装入 int，`32+32` chunk 键也仍可表达。真正需要优先修的是提前收缩的绝对 block 字段和不足的 section 字段。建议为 wide 世界使用带版本元数据的独立存储命名空间，region 名采用 canonical 有符号十进制，例如 `r.<regionX>.<regionZ>.mca`。同一坐标的唯一写入方由格式版本明确，沿用项目已有 sidecar 时也按这一原则。新读取器识别旧格式并核对 payload 身份与 region 槽，wide 写入同时涵盖 chunk、实体、POI 和相关绝对位置字段。旧世界继续按现有配置政策读取。wide 存档的回滚用写入前快照或实验世界，避免旧程序误开后覆盖数据。

**身份键。** W2 建议先用值语义 `ChunkKey(long x, long z)`、`SectionKey(long x, int y, long z)` 或分层容器。先迁移 holder/ticket/调度与邻域闭包，再迁移 lighting/POI/sections、客户端缓存、`ViewArea` 和渲染图。每个容器入口校验其身份域，对仍使用 `long` 的局部索引或已证明可表达的 packed key 保留显式边界检查。探针要构造旧 28 位 section 键会混叠的一对坐标，验证分别插入、查找、卸载与重载。两条 signed long 轴足够承载 \(2^{53}\) 量级的方块、区块与 section 坐标。2048b/2560b 的持久格式与更远坐标模型可以单独演进。跨 int 的生成算术可以先独立验证，跨 int 的真实邻区提交依赖身份闭环。

## 5. 分轮验收与回滚

每轮先记录固定种子、坐标、运行 jar 与 mod 的配对 hash/marker、实际配置、共享缓存状态、预期值及编号。先确认 build 成功、静态验收通过和启动日志命中 marker，再在 fresh world 测。`oldCalls=0` 继续作为最终产物的 ABI 门禁，扫描直接调用、方法句柄和 `invokedynamic` 的 bootstrap 参数。另加独立门禁，追踪 wide 坐标到噪声、键、存储及 GPU 消费点上的 `L2I`、int 中间乘法和打包。局部索引的合法收缩应有可验证的范围。

| 轮次 | 关闭该轮的证据 | 失败后的回滚 |
|---|---|---|
| 00 基线 | 固定样本 `topY=62 floor=8936c275d063 surf=b9216bad2029 biome=4bf4e2ea5526`，补充固定邻区方块、biome 和关键生成数据哈希。留存启动 marker 和 flush 证据。 | 停止后续实验，先找出产物、配置或基线差异。 |
| 01 窗口 | 正负 int 边界的 X/Z 单轴和双轴组合。long 参考给出一致的网格端点、size、逐点绝对坐标和缓存下标。 | 撤回该轮 Aquifer 窗口覆盖，保留失败样本。 |
| 02 密度 | 安全域逐点 raw bits 一致，跨界与独立参考一致。同一绝对采样点从相邻 chunk 得到一致结果。未知节点在生成前明确失败。 | 关闭 wide 生成入口，恢复成对 jar/mod。 |
| 03 身份 | holder、ticket、light、客户端和渲染查询均返回正确坐标。旧键混叠对可独立加载、修改和卸载。 | 撤回这一轮容器改动，丢弃实验世界。 |
| 04 协议与存档 | legacy/wide 握手矩阵、跨界 payload 往返、保存 flush、停机重启、chunk/实体/POI 重载一致。 | 恢复写入前快照和对应版本。 |
| 05 渲染与实机 | 依序验收正常点、60M、1.2e9、正负 int 边界两侧、3e9。能跨过边界站立、拆放并重载。检查选框、光照、透明、方块实体、红石和结构。分测普通与间接绘制。 | 回退 wide 渲染提交，留存上一轮可读存档及独立生成结果。 |

考虑到 `emergencySave` 可能卡住，01–04 先用进程外超时的独立检查，把运行版本、首个异常和线程转储写到实验世界之外。两次理论失败后，下一轮直接测量首个失真的坐标、键或缓冲字段。账本只在实际状态变化时与代码一起更新，探针明确标注并在关闭该轮时处置。

**我会先验证一条传值链。** 固定坐标在 `+2^31−1`，记录 `Aquifer` 构造时的 `min/maxGridX`、`fromGridX(maxGridX, 9)` 的数学结果及实际 JVM 值、quart 端点和实际邻区 section key。再对 `−2^31` 与 Z 轴重复同一检查。当前最容易误判的三件事都能在这里定位：夹紧掩盖了上游溢出，`oldCalls=0` 只证明链接迁移，而且边界中心可表示并不能保证它的生成与渲染邻域可表示。