**W2 本轮决策：先修地表 biome 的区域寻址。16 处里，2 处直接改 `long`，4 处先用 `long` 算 quart 再收窄，1 处保留显式密度 ABI 边界，9 处保留旧 `int` 语义。** 在现有 `Densit
yVolume` 和采样接口下，`createNoiseChunk` 可以保存 3e9 处的真实原点，现有密度采样器仍会收到折返后的坐标。这两个结果需要分别验收。

我读了 W2 账本、交接和源码。当前工作区里，这 16 处已经有临时 `(int)`，所以以下清单以这些临时转换为修改起点。未改仓库，未运行构建或实机实验。

## 1. 16 处逐行判定

| 位置 | 本轮改法 | 理由 |
|---|---|---|
| `ServerLevel:507` | 保留 `(int)` | `tickChunk` 的 `getBlockRandomPos` 仍用 int 方块 X。 |
| `ServerLevel:508` | 保留 `(int)` | 同一降水路径的 Z。 |
| `ServerLevel:553` | 保留 `(int)` | `tickThunder` 的 `getBlockRandomPos` 仍用 int 方块 X。 |
| `ServerLevel:554` | 保留 `(int)` | 同一雷击路径的 Z。 |
| `ChunkGenerator:149` | `Math.toIntExact(pos.getMinBlockX() >> 2)` | `createResolverForChunk` 要的是 quart X。3e9 的方块 X 超 
int，其 quart X 仍可表示。 |
| `ChunkGenerator:151` | `Math.toIntExact(pos.getMinBlockZ() >> 2)` | 同一 resolver 的 quart Z。 |
| `ChunkGenerator:466` | 保留 `(int)` | `getWritableArea` 的 `BoundingBox` 构造器仍接收 int 方块 X，含 `+15` 端点。 |
| `ChunkGenerator:467` | 保留 `(int)` | 同一写入边界的 Z。 |
| `ChunkGenerator:649` | 保留 `(int)` | `createReferences` 的 `BoundingBox.intersects` 仍接收 int 方块 X。这里与循环里的 chunk X 是两种坐标。
 |
| `ChunkGenerator:650` | 保留 `(int)` | 同一结构引用相交测试的 Z。 |
| `MaterialSystem:98` | `final long minBlockX = chunkPos.getMinBlockX();` | 列位置和 biome 查询需要真实方块 X。 |
| `MaterialSystem:99` | `final long minBlockZ = chunkPos.getMinBlockZ();` | 同一地表路径的 Z。 |
| `NoiseBasedChunkGenerator:114` | 将 X/Z 原点先读成 `long`，只在 `new DensityVolume(...)` 处显式 `(int)` | 体积构造器接收 int 方块坐标。这个转换会保
留旧密度行为。 |
| `NoiseBasedChunkGenerator:405` | `Math.toIntExact(sourcePos.getMinBlockX() >> 2)` | `getBiomeGenerationSettingsForCar
ver` 的 resolver 接收 quart X。 |
| `NoiseBasedChunkGenerator:406` | `Math.toIntExact(sourcePos.getMinBlockZ() >> 2)` | 同一 carver resolver 的 quart Z。 |
| `NoiseBasedChunkGenerator:603` | 两轴保留 `(int)` | `WorldgenRandom.setDecorationSeed` 仍用 int 方块输入。本轮保留原有刷怪种子序列。 |

天气、结构和刷怪行里的转换属于兼容处理，对应路径的远域行为仍待验收。四个 quart 改动保证传给 resolver 的坐标正确。后续如果 climate sampler 把 quart 左移回 int 方块坐标，密度采样仍会折返。

## 2. `MaterialSystem` 和 `createNoiseChunk` 的最小改动

**`MaterialSystem.buildSurface(...)` 保持原签名，不需要新增字段。** 循环的 `x/z`、高度和梯度继续是 `int`。每列同时持有真实的 `long blockX/blockZ`，以及只给现有材料评
估接口使用的 `int sampleX/sampleZ`。

```java
long blockX = minBlockX + x;
long blockZ = minBlockZ + z;
int sampleX = (int) blockX;
int sampleZ = (int) blockZ;

columnPos.setLongX(blockX);
columnPos.setLongZ(blockZ);
Holder<Biome> surfaceBiome = biomeManager.getBiome(blockX, startingHeight, blockZ);
```

我核对了 `widesrc` 的 `MutableBlockPos`。它有 `set(int,int,int)` 和 `set(double,double,double)`。直接写 `blockPos.set(blockX, y, blo
ckZ)` 会选中 double 重载，再走 int `Mth.floor`。已有的 `setLongX/setLongY/setLongZ` 会直接写入 `Vec3i` 的 long 字段。冻结海洋路径如果要设置真实位置，也用这三个 s
etter。

- `erodedBadlandsExtension(BlockColumn, long, long, int, LevelHeightAccessor)` 的 X/Z 改成 `long`。其中的 `Noise.get` 本来就吃 dou
ble。
- `frozenOceanExtension(int, Biome, BlockColumn, MutableBlockPos, long, long, int)` 的 X/Z 同样改成 `long`。直接噪声和 `BlockPos` 
使用真实位置。随机数工厂走原有 int 入口时，在 `noiseRandom.at((int) blockX, 0, (int) blockZ)` 显式保留旧种子语义。
- `context.updateXZ(sampleX, sampleZ, gradientX, gradientZ)` 和 `rule.tryApply(sampleX, y, sampleZ)` 保持与 `narrowedVolume
` 相同的采样坐标。源码还有第二条 biome 查询入口，`MaterialRuleContext` 构造器中的 `biomeManager::getBiome`。把它改为以当前 chunk 原点恢复 X/Z 的回调，否则规则内部查 bi
ome 时仍可能把折返坐标送入区域查找：

```java
pos -> biomeManager.getBiome(
    minBlockX + (int) (pos.getX() - minBlockX),
    Math.toIntExact(pos.getY()),
    minBlockZ + (int) (pos.getZ() - minBlockZ)
)
```

这里的 `(int)` 取的是**相对 chunk 原点的偏移**。例如 `3_000_000_015` 折返后传入回调，减去 `3_000_000_000L` 得到 `-4_294_967_281L`，收窄成 `15`，再恢复为 `3_
000_000_015L`。这个回调作用于本 chunk 的地表规则。

**`NoiseBasedChunkGenerator.createNoiseChunk(...)` 也保持原签名。** 在入口取得真实原点。原点若要随 `NoiseChunk` 保留给下游，就在已有 `DensityVolume` 旁加
两个 `private final long` 字段 `minBlockX`、`minBlockZ`，以及 `public long minBlockX()`、`public long minBlockZ()`。增加如下构造重载，并由 `
createNoiseChunk` 调用：

```java
public NoiseChunk(
    RandomState randomState, @Nullable Beardifier beardifier,
    NoiseGeneratorSettings settings, Aquifer.FluidPicker globalFluidPicker,
    Blender blender, DensityVolume volume, long minBlockX, long minBlockZ
)
```

旧构造器保留，由它委托新构造器并传 `volume.minBlockX()`、`volume.minBlockZ()`。实际生成路径用以下边界，`chunkVolume` 可改为 `private static DensityVolume
 chunkVolume(NoiseSettings settings, long minBlockX, long minBlockZ)`：

```java
ChunkPos pos = chunk.getPos();
long minBlockX = pos.getMinBlockX();
long minBlockZ = pos.getMinBlockZ();

DensityVolume volume = new DensityVolume(
    16, noiseSettings.height(), 16,
    (int) minBlockX, noiseSettings.minY(), (int) minBlockZ
);
```

`MaterialSystem` 本身可以继续从 `protoChunk.getPos()` 读取原点，因此只修 biome 查找的构建可以独立于新增 `NoiseChunk` 字段。**在 X = 3e9，真实原点是 `3_000_00
0_000L`，体积原点是 `-1_294_967_296`。** 当前 `NoiseChunk` 把 `volume` 交给 Aquifer，填充阶段又调用 `finalDensity.sampleVolume(volume)`，两者都
会看到后者。增加两个原点字段只解决坐标传递。要让密度值也按真实绝对坐标求值，需要另外实现宽坐标采样执行路径，覆盖体积采样、插值、缓存和 Aquifer 等消费者。只改这几个调用点无法实现该目标。

## 3. `BiomeManager` 的 long 入口

**需要宽坐标入口。采用 `public Holder<Biome> getBiome(long x, int y, long z)`，保留现有 `getBiome(int,int,int)`。** `getBiome(BlockPos)
` 转发到 long 重载。把现有八角循环提成一个私有方法，两条入口只负责各自的减二运算：

```java
public Holder<Biome> getBiome(BlockPos pos) {
    return getBiome(pos.getX(), (int) pos.getY(), pos.getZ());
}

public Holder<Biome> getBiome(int x, int y, int z) {
    return getBiomeFromZoomOrigin(x - 2, y - 2, z - 2);
}

public Holder<Biome> getBiome(long x, int y, long z) {
    return getBiomeFromZoomOrigin(x - 2L, y - 2, z - 2L);
}

private Holder<Biome> getBiomeFromZoomOrigin(long absX, int absY, long absZ) {
    int parentX = Math.toIntExact(absX >> 2);
    int parentY = absY >> 2;
    int parentZ = Math.toIntExact(absZ >> 2);
    double fractX = (absX & 3L) / 4.0;
    double fractY = (absY & 3) / 4.0;
    double fractZ = (absZ & 3L) / 4.0;
    // 原样移入现有八角循环、距离计算和最终 resolver 调用。
}
```

安全域内，减二、带符号右移、低两位和传入 LCG 的角点值逐位一致。保留角点遍历顺序、浮点运算顺序和 `minFiddledDistance > next`，平局也会选中同一个角。旧 int 重载在 `Integer.MIN_VALUE`
 附近仍保留原来的减二回绕行为。宽入口在该边界计算真实坐标。

X = `3_000_000_000L` 时，`absX = 2_999_999_998L`，候选 quart X 为 `749_999_999` 和 `750_000_000`，对应 chunk X 为 `187_499_999` 和 
`187_500_000`。从 resolver 到 `[WGR]` 的检查点是 **quart → chunk 用 `>> 2`，中间全程保持 quart 或 chunk 单位**。如果该路径先把 quart 左移成 int 方块再换算
 chunk，就在那个转换点改为直接从 quart 求 chunk。对负坐标同样用算术右移。

## 4. 编译停点和实机验收

1. **先建立基线。** 记录当前安装的游戏 jar 和适配后 mod jar 的 hash、版本标记、固定 seed、配置和目标坐标。预先写下期望，用新世界在 `2^31−1` 复核现有请求栈，日志只采首个异常请求及其中心、block
、quart、chunk 坐标。正常域记录地形统计和交接中的指纹 `topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526`，该指纹对交接所用的同一夹具有效。
2. **第一轮只改地表 biome 寻址。** 先改 `BiomeManager.java`，再改 `MaterialSystem.java` 的列位置与两个 biome 入口。其余临时 cast 先保留。对本轮 typed jar 的
暂存副本运行 `.\tools\typedcomp.ps1 -CompileOnly -Jar <暂存jar>`。先确认四个 getter 的描述符为 `()J`，再确认编译通过、地表调用命中 `(JIJ)` 的 biome 重载、列位置
使用 `setLongX/setLongZ`。构建成功后才安装游戏 jar 和匹配的适配 mod，刷新日志并核验启动标记。
3. **验收第一轮。** 同一 seed、配置和坐标再开新世界，先跑 `2^31−1`，再跑 `+3e9`、`-3e9`，至少有一组让 Z 越界。预期地表直接查询和材料规则回调都命中实际邻域，用户日志中的 `center=(134217
729,2)` 不再因该调用链请求 `(-134217728,2)`。记录正常域指纹、远域高度范围和 biome 统计。若仍出区，抓第一条请求并对照 block → quart → chunk 三个观测值。
4. **后续两轮分别提交 quart 改动和原点传递。** 先改 `149/151/405/406`，确认字节码先 `lshr` 再收窄，日志确认 biomes 和 carver resolver 收到正确 quart。再改 `Nois
eBasedChunkGenerator.java` 与 `NoiseChunk.java` 的原点传递，确认 `+3e9` 日志同时显示真实原点 `3_000_000_000`、采样体积原点 `-1_294_967_296`，正常域指纹
一致。每轮独立使用新世界和编号记录。

这一轮的完成证据是**地表 biome 的真实坐标和区域寻址通过实机验收**。`docs/STATUS.md` 随对应代码提交更新，W2 的绝对密度验收继续保留为待完成项。
tokens used
35,366
**W2 本轮决策：先修地表 biome 的区域寻址。16 处里，2 处直接改 `long`，4 处先用 `long` 算 quart 再收窄，1 处保留显式密度 ABI 边界，9 处保留旧 `int` 语义。** 在现有 `DensityVolume` 和采样接口下，`createNoiseChunk` 可以保存 3e9 处的真实原点，现有密度采样器仍会收到折返后的坐标。这两个结果需要分别验收。

我读了 W2 账本、交接和源码。当前工作区里，这 16 处已经有临时 `(int)`，所以以下清单以这些临时转换为修改起点。未改仓库，未运行构建或实机实验。

## 1. 16 处逐行判定

| 位置 | 本轮改法 | 理由 |
|---|---|---|
| `ServerLevel:507` | 保留 `(int)` | `tickChunk` 的 `getBlockRandomPos` 仍用 int 方块 X。 |
| `ServerLevel:508` | 保留 `(int)` | 同一降水路径的 Z。 |
| `ServerLevel:553` | 保留 `(int)` | `tickThunder` 的 `getBlockRandomPos` 仍用 int 方块 X。 |
| `ServerLevel:554` | 保留 `(int)` | 同一雷击路径的 Z。 |
| `ChunkGenerator:149` | `Math.toIntExact(pos.getMinBlockX() >> 2)` | `createResolverForChunk` 要的是 quart X。3e9 的方块 X 超 int，其 quart X 仍可表示。 |
| `ChunkGenerator:151` | `Math.toIntExact(pos.getMinBlockZ() >> 2)` | 同一 resolver 的 quart Z。 |
| `ChunkGenerator:466` | 保留 `(int)` | `getWritableArea` 的 `BoundingBox` 构造器仍接收 int 方块 X，含 `+15` 端点。 |
| `ChunkGenerator:467` | 保留 `(int)` | 同一写入边界的 Z。 |
| `ChunkGenerator:649` | 保留 `(int)` | `createReferences` 的 `BoundingBox.intersects` 仍接收 int 方块 X。这里与循环里的 chunk X 是两种坐标。 |
| `ChunkGenerator:650` | 保留 `(int)` | 同一结构引用相交测试的 Z。 |
| `MaterialSystem:98` | `final long minBlockX = chunkPos.getMinBlockX();` | 列位置和 biome 查询需要真实方块 X。 |
| `MaterialSystem:99` | `final long minBlockZ = chunkPos.getMinBlockZ();` | 同一地表路径的 Z。 |
| `NoiseBasedChunkGenerator:114` | 将 X/Z 原点先读成 `long`，只在 `new DensityVolume(...)` 处显式 `(int)` | 体积构造器接收 int 方块坐标。这个转换会保留旧密度行为。 |
| `NoiseBasedChunkGenerator:405` | `Math.toIntExact(sourcePos.getMinBlockX() >> 2)` | `getBiomeGenerationSettingsForCarver` 的 resolver 接收 quart X。 |
| `NoiseBasedChunkGenerator:406` | `Math.toIntExact(sourcePos.getMinBlockZ() >> 2)` | 同一 carver resolver 的 quart Z。 |
| `NoiseBasedChunkGenerator:603` | 两轴保留 `(int)` | `WorldgenRandom.setDecorationSeed` 仍用 int 方块输入。本轮保留原有刷怪种子序列。 |

天气、结构和刷怪行里的转换属于兼容处理，对应路径的远域行为仍待验收。四个 quart 改动保证传给 resolver 的坐标正确。后续如果 climate sampler 把 quart 左移回 int 方块坐标，密度采样仍会折返。

## 2. `MaterialSystem` 和 `createNoiseChunk` 的最小改动

**`MaterialSystem.buildSurface(...)` 保持原签名，不需要新增字段。** 循环的 `x/z`、高度和梯度继续是 `int`。每列同时持有真实的 `long blockX/blockZ`，以及只给现有材料评估接口使用的 `int sampleX/sampleZ`。

```java
long blockX = minBlockX + x;
long blockZ = minBlockZ + z;
int sampleX = (int) blockX;
int sampleZ = (int) blockZ;

columnPos.setLongX(blockX);
columnPos.setLongZ(blockZ);
Holder<Biome> surfaceBiome = biomeManager.getBiome(blockX, startingHeight, blockZ);
```

我核对了 `widesrc` 的 `MutableBlockPos`。它有 `set(int,int,int)` 和 `set(double,double,double)`。直接写 `blockPos.set(blockX, y, blockZ)` 会选中 double 重载，再走 int `Mth.floor`。已有的 `setLongX/setLongY/setLongZ` 会直接写入 `Vec3i` 的 long 字段。冻结海洋路径如果要设置真实位置，也用这三个 setter。

- `erodedBadlandsExtension(BlockColumn, long, long, int, LevelHeightAccessor)` 的 X/Z 改成 `long`。其中的 `Noise.get` 本来就吃 double。
- `frozenOceanExtension(int, Biome, BlockColumn, MutableBlockPos, long, long, int)` 的 X/Z 同样改成 `long`。直接噪声和 `BlockPos` 使用真实位置。随机数工厂走原有 int 入口时，在 `noiseRandom.at((int) blockX, 0, (int) blockZ)` 显式保留旧种子语义。
- `context.updateXZ(sampleX, sampleZ, gradientX, gradientZ)` 和 `rule.tryApply(sampleX, y, sampleZ)` 保持与 `narrowedVolume` 相同的采样坐标。源码还有第二条 biome 查询入口，`MaterialRuleContext` 构造器中的 `biomeManager::getBiome`。把它改为以当前 chunk 原点恢复 X/Z 的回调，否则规则内部查 biome 时仍可能把折返坐标送入区域查找：

```java
pos -> biomeManager.getBiome(
    minBlockX + (int) (pos.getX() - minBlockX),
    Math.toIntExact(pos.getY()),
    minBlockZ + (int) (pos.getZ() - minBlockZ)
)
```

这里的 `(int)` 取的是**相对 chunk 原点的偏移**。例如 `3_000_000_015` 折返后传入回调，减去 `3_000_000_000L` 得到 `-4_294_967_281L`，收窄成 `15`，再恢复为 `3_000_000_015L`。这个回调作用于本 chunk 的地表规则。

**`NoiseBasedChunkGenerator.createNoiseChunk(...)` 也保持原签名。** 在入口取得真实原点。原点若要随 `NoiseChunk` 保留给下游，就在已有 `DensityVolume` 旁加两个 `private final long` 字段 `minBlockX`、`minBlockZ`，以及 `public long minBlockX()`、`public long minBlockZ()`。增加如下构造重载，并由 `createNoiseChunk` 调用：

```java
public NoiseChunk(
    RandomState randomState, @Nullable Beardifier beardifier,
    NoiseGeneratorSettings settings, Aquifer.FluidPicker globalFluidPicker,
    Blender blender, DensityVolume volume, long minBlockX, long minBlockZ
)
```

旧构造器保留，由它委托新构造器并传 `volume.minBlockX()`、`volume.minBlockZ()`。实际生成路径用以下边界，`chunkVolume` 可改为 `private static DensityVolume chunkVolume(NoiseSettings settings, long minBlockX, long minBlockZ)`：

```java
ChunkPos pos = chunk.getPos();
long minBlockX = pos.getMinBlockX();
long minBlockZ = pos.getMinBlockZ();

DensityVolume volume = new DensityVolume(
    16, noiseSettings.height(), 16,
    (int) minBlockX, noiseSettings.minY(), (int) minBlockZ
);
```

`MaterialSystem` 本身可以继续从 `protoChunk.getPos()` 读取原点，因此只修 biome 查找的构建可以独立于新增 `NoiseChunk` 字段。**在 X = 3e9，真实原点是 `3_000_000_000L`，体积原点是 `-1_294_967_296`。** 当前 `NoiseChunk` 把 `volume` 交给 Aquifer，填充阶段又调用 `finalDensity.sampleVolume(volume)`，两者都会看到后者。增加两个原点字段只解决坐标传递。要让密度值也按真实绝对坐标求值，需要另外实现宽坐标采样执行路径，覆盖体积采样、插值、缓存和 Aquifer 等消费者。只改这几个调用点无法实现该目标。

## 3. `BiomeManager` 的 long 入口

**需要宽坐标入口。采用 `public Holder<Biome> getBiome(long x, int y, long z)`，保留现有 `getBiome(int,int,int)`。** `getBiome(BlockPos)` 转发到 long 重载。把现有八角循环提成一个私有方法，两条入口只负责各自的减二运算：

```java
public Holder<Biome> getBiome(BlockPos pos) {
    return getBiome(pos.getX(), (int) pos.getY(), pos.getZ());
}

public Holder<Biome> getBiome(int x, int y, int z) {
    return getBiomeFromZoomOrigin(x - 2, y - 2, z - 2);
}

public Holder<Biome> getBiome(long x, int y, long z) {
    return getBiomeFromZoomOrigin(x - 2L, y - 2, z - 2L);
}

private Holder<Biome> getBiomeFromZoomOrigin(long absX, int absY, long absZ) {
    int parentX = Math.toIntExact(absX >> 2);
    int parentY = absY >> 2;
    int parentZ = Math.toIntExact(absZ >> 2);
    double fractX = (absX & 3L) / 4.0;
    double fractY = (absY & 3) / 4.0;
    double fractZ = (absZ & 3L) / 4.0;
    // 原样移入现有八角循环、距离计算和最终 resolver 调用。
}
```

安全域内，减二、带符号右移、低两位和传入 LCG 的角点值逐位一致。保留角点遍历顺序、浮点运算顺序和 `minFiddledDistance > next`，平局也会选中同一个角。旧 int 重载在 `Integer.MIN_VALUE` 附近仍保留原来的减二回绕行为。宽入口在该边界计算真实坐标。

X = `3_000_000_000L` 时，`absX = 2_999_999_998L`，候选 quart X 为 `749_999_999` 和 `750_000_000`，对应 chunk X 为 `187_499_999` 和 `187_500_000`。从 resolver 到 `[WGR]` 的检查点是 **quart → chunk 用 `>> 2`，中间全程保持 quart 或 chunk 单位**。如果该路径先把 quart 左移成 int 方块再换算 chunk，就在那个转换点改为直接从 quart 求 chunk。对负坐标同样用算术右移。

## 4. 编译停点和实机验收

1. **先建立基线。** 记录当前安装的游戏 jar 和适配后 mod jar 的 hash、版本标记、固定 seed、配置和目标坐标。预先写下期望，用新世界在 `2^31−1` 复核现有请求栈，日志只采首个异常请求及其中心、block、quart、chunk 坐标。正常域记录地形统计和交接中的指纹 `topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526`，该指纹对交接所用的同一夹具有效。
2. **第一轮只改地表 biome 寻址。** 先改 `BiomeManager.java`，再改 `MaterialSystem.java` 的列位置与两个 biome 入口。其余临时 cast 先保留。对本轮 typed jar 的暂存副本运行 `.\tools\typedcomp.ps1 -CompileOnly -Jar <暂存jar>`。先确认四个 getter 的描述符为 `()J`，再确认编译通过、地表调用命中 `(JIJ)` 的 biome 重载、列位置使用 `setLongX/setLongZ`。构建成功后才安装游戏 jar 和匹配的适配 mod，刷新日志并核验启动标记。
3. **验收第一轮。** 同一 seed、配置和坐标再开新世界，先跑 `2^31−1`，再跑 `+3e9`、`-3e9`，至少有一组让 Z 越界。预期地表直接查询和材料规则回调都命中实际邻域，用户日志中的 `center=(134217729,2)` 不再因该调用链请求 `(-134217728,2)`。记录正常域指纹、远域高度范围和 biome 统计。若仍出区，抓第一条请求并对照 block → quart → chunk 三个观测值。
4. **后续两轮分别提交 quart 改动和原点传递。** 先改 `149/151/405/406`，确认字节码先 `lshr` 再收窄，日志确认 biomes 和 carver resolver 收到正确 quart。再改 `NoiseBasedChunkGenerator.java` 与 `NoiseChunk.java` 的原点传递，确认 `+3e9` 日志同时显示真实原点 `3_000_000_000`、采样体积原点 `-1_294_967_296`，正常域指纹一致。每轮独立使用新世界和编号记录。

这一轮的完成证据是**地表 biome 的真实坐标和区域寻址通过实机验收**。`docs/STATUS.md` 随对应代码提交更新，W2 的绝对密度验收继续保留为待完成项。