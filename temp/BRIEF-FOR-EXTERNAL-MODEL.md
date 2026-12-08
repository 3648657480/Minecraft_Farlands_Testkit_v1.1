# 外部模型任务简报（W2：跨 int 坐标）

> 用途：把下面「一、可直接粘贴的 Prompt」整段发给外部模型；「二、证据附录」按需附上。
> 注意：不要整包发送反编译的 Minecraft 源码；只发我们自己的改动片段与签名/堆栈。

---

## 一、可直接粘贴的 Prompt

我在做一个 Minecraft 26.3（Java 25，classfile 69，Fabric Loader 0.19.5，Mixin 0.17.4）的长期项目：**解除水平坐标（X/Z）的 32 位限制**，先做到 2^31−1 方块完全可玩，最终目标 2^53 量级；Y 轴在 CWG 之前保持 320（不改）。默认构建与正常世界必须逐位不变。

### 当前实现架构（重要）

1. **补丁 jar（ASM，构建期）**：对 Mojang 客户端 jar 做身份层补丁：
   - `Vec3i` 字段 int→long，新增 `getLongX/Y/Z()`；
   - `BlockPos` 新增 `(long,long,long)` 构造，`containing(double…)` 用 long floor；
   - `SectionPos` 打包改为 28+28+8（±134,217,727 段 = ±2^31 方块），新增 `blockToSectionCoordLong(long)`；
   - `Level`/`WorldGenRegion` 的若干查找改为 `getLongX` + 长段坐标；
   - `BlockCollisions` 源码重写为 long 遍历；
   - `FriendlyByteBuf` 的 BlockPos 编解码改为 3×int。
2. **构建期类型迁移（自研，基于 MixinTypeAnalysis）**：把 `Vec3i.getX/Y/Z()` 和 `ChunkPos.x()/z()` 的返回类型从 `int` 改为 `long`，全 jar 11383 个类、2989 个调用点被改写；**未迁移调用点自动插入 `L2I` 收缩**。因此行为目前仍等价于 int 截断，只是描述符变成了 long。
3. **源码级覆盖编译**：把 `Level`、`Entity`、`ServerChunkCache`、`ChunkMap`、`ServerLevel`、`ChunkGenerator`、`NoiseBasedChunkGenerator`、`NoiseChunk`、`Aquifer` 从“已迁移的 jar”反编译出来，用该 jar 作 classpath 重新编译并覆盖（编译通过，实机可启动）。
4. **mod jar 适配**：mod 侧仍按旧 int API 编译，加载前用工具把 mod 字节码里的 `()I` 调用改成 `()J`+`L2I`，方法句柄改指合成静态桥。

### 已实测

- 正常世界、60M、1.2e9：可玩（渲染/碰撞/红石/结构均正常，靠的是身份层补丁）。
- 当前构建：客户端可启动，新建世界正常。
- **2^31−1 处新建区块崩溃**：
  `java.lang.IllegalArgumentException: Size must be positive, was: -1073741817x1x7`
  位置在 `Aquifer.maxSurfaceLevel`：`maxGridX*16+9` 等网格表达式在 int 边界溢出，`DensityVolume` 拿到负的 size。
  我加了 long 计算 + 窗口夹紧（`quartSizeX` 夹到 1..1024）作为**防崩守卫**，但这不是正确解，尚未验证。
- 3e9 之前表现为“能启动但碰撞/渲染坏”，本质是大量 `L2I` 回绕，不是真正跨 int。

### 真正的难点（请逐条给方案，不要泛泛而谈）

1. **worldgen 密度栈的 long 化**
   - `DensityFunction.sampleValue(int,int,int)` 与 `SamplerContext` 全家族都是 int 坐标；`DensityVolume` 是 record(int sizeX, sizeY, sizeZ, int minBlockX, …)。
   - 改成 long 会变更 JVM 描述符，所有已编译调用方都要一起重编译；我不可能重编整个 jar（会引入数百个反编译错误）。
   - 可选路线：(a) 保留 int API，新增 long 入口 + 适配器；(b) 只对 worldgen 子树做源码 fork；(c) 把坐标改为 chunk/quart 相对量，绝对坐标只在边界处传入。请评估并给出最小 blast radius 的方案，说明哪些类必须动、哪些可以不动。
2. **Aquifer/NoiseChunk 的正确 long 语义**（不是 clamp）：
   - 网格索引 `gridX/gridY/gridZ`、`fromGridX(grid, offset)`、`QuartPos` 在 int 边界如何用 long 表示；
   - `DensityVolume` 是否应该改成 long 的最小块坐标 + int 尺寸；
   - 采样窗口跨 int 时如何保证与 int 域内的结果逐位一致（默认构建不能变）。
3. **渲染的相机相对坐标**
   - 现在顶点/区块原点是绝对坐标，3e9 进 float 必丢精度；
   - 需要一套在 26.3 渲染管线（`LevelRenderer` / `SectionRenderDispatcher` / shader uniform / 矩阵栈）里把世界平移改为“相机相对”的方案，并说明哪些地方必须用 double 计算后再转 float。
4. **网络与存档**
   - `FriendlyByteBuf` 的 BlockPos 已是 3×int（只覆盖 int 域），`ChunkPos.pack` 是 32+32，region 文件名/NBT 仍是 int；
   - 需要一套向后兼容的 wide payload 设计（旧客户端/旧存档不崩），以及 region 文件命名在 >2^31 方块时的方案。
5. **身份键**
   - 目前 `SectionPos` 28+28+8 只到 ±2^31 方块；再往上需要更宽的 section 键（目标是 ChunkPos 2048b / SectionPos 2560b 的讨论稿），但运行时大量代码仍用 `long` 打包键；
   - 请给出“键宽升级”的迁移策略，以及它与第 1 条（worldgen long）的依赖顺序。
6. **验证与顺序**
   - 我每步只认实测：默认世界指纹（`topY=62 floor=… surf=… biome=…`）不变、实机启动、指定坐标可站/可拆放、残留旧描述符调用为 0；
   - 请在方案里给出**分阶段验收点**和每阶段的风险/回滚方式。

### 约束

- 不能改 Y（保持 320），不能改变默认世界生成结果（逐位一致）。
- 只能局部重编译类（我有反编译 + 用迁移后的 jar 作 classpath 重编的工具链），不能整包重建。
- Java 25；补丁在构建期完成，**不允许**依赖运行时 java agent 改字节码（那条路试过，会产出 truncated class / 死锁）。
- 崩溃后服务端常与 emergencySave 死锁，所以我需要能静态推理的方案，而不是“跑起来看”。

### 我想要的输出

1. 对上面 6 条的优先级排序与依赖图；
2. 第 1、2 条的具体类/方法级改动清单（含签名、边界、需要重编的类集合）；
3. 第 3 条在 26.3 上的具体注入点（类名/方法名/需要改的 uniform）；
4. 指出我当前方案里**错误的假设**（如果有），以及你会先验证什么。

---

## 二、证据附录（按需附上）

### A. 关键崩溃

```
java.lang.IllegalArgumentException: Size must be positive, was: -1073741817x1x7
  at DensityVolume.<init>
  at Aquifer$NoiseBasedAquifer.maxSurfaceLevel(Aquifer.java:178)
```

对应代码（反编译后）：

```java
int maxQuartX = QuartPos.fromBlock(maxBlockX);
DensityVolume volume = new DensityVolume(
    maxQuartX - minQuartX + 1, 1, maxQuartZ - minQuartZ + 1,
    QuartPos.toBlock(minQuartX), 0, QuartPos.toBlock(minQuartZ), 4, 1, 4);
```

### B. 迁移工具的输出

```
classes=11383 writable=11383
callSites=2989
transformed=11383
残留旧描述符调用: oldCalls=0  newCalls=2989  intDecl=0  longDecl=6
```

### C. `DensityVolume` 现状

```java
public record DensityVolume(int sizeX, int sizeY, int sizeZ,
                            int minBlockX, int minBlockY, int minBlockZ,
                            int stepBlockX, int stepBlockY, int stepBlockZ)
```

`NoiseBasedChunkGenerator.createNoiseChunk`：

```java
return new DensityVolume(16, noiseSettings.height(), 16,
    pos.getMinBlockX(), noiseSettings.minY(), pos.getMinBlockZ());
```

### D. 默认指纹（不能变）

```
topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526
```
