# W2-SOURCE：源码级 fork 可行性（实测）

> 日期：2026-11-26。依据：`C:\Project-G2\docs\ASM-TO-SOURCE-GUIDE.md`。
> 结论先说：**可行，但不是“一刀”**。整 jar 反编译 7301 个源文件，javac 全量编译仅剩约 560 个错误（反编译产物问题，非逻辑问题）；真正成本在于把 worldgen 的 int API 换成 long，并维护与上游的合并。

## 1. 实测数据

| 步骤 | 结果 |
|---|---|
| Vineflower 1.12 反编译 26.3 客户端 jar | 7301 个 `.java`，耗时数分钟，无崩溃 |
| javac（26.3 jar + 全部 Gradle 依赖做 classpath） | 560 errors / 439 行错误（含多行） |
| 错误类型 top | `cannot find symbol`（131+）、泛型/类型推断、`@Nullable` 注解位置、record/模式匹配、合成方法 |

说明：错误集中在反编译器的“表达还原”上（例如 `StreamCodec` 的 `<S> cast()`、`TypedDataComponent` 的静态类型变量、`LevelBasedValue` 的模式匹配），属于可修的一次性成本。

## 2. 两种落地方式

### A. 整 jar 源码构建（G2 路线）
- 反编译 → 修 560 个编译错误 → 全量编译 → 用产物 jar 取代“补丁 jar”。
- 优点：一处改 long，全链生效；无 ASM 描述符问题。
- 代价：一次性修 560 错；此后所有 Minecraft 逻辑改动都在源码里；与上游合并成本高。
- 合规：反编译源码**不提交仓库**，只提交“修改过的源文件 + 构建脚本”，构建时本地反编译原始 jar。

### B. 子集源码替换（推荐先走）
- 只把 worldgen/level 子树（约数百类）改为源码编译，其余保持原 jar 二进制。
- 边界类保持 int 签名（如 `ChunkGenerator` 对外接口不变），内部全部 long。
- 优点：错误量小一个数量级；可逐步替换；与现有 ASM 补丁共存。
- 代价：边界处必须做显式 long↔int 收敛，且要保证“同一调用链全 long”。

## 3. W2 分片（每片都要能启动 + 默认指纹不变）

1. **S1**：`DensityVolume`/`NoiseChunk` 边界 long 化（子集编译），修 Aquifer 网格溢出。
2. **S2**：`DensityFunction.sampleValue` 系列 long 化（子集内闭环）。
3. **S3**：`ChunkGenerator/NoiseBasedChunkGenerator` 内部 long，对外仍 int。
4. **S4**：结构放置 / Carver / Surface 的 long 化。
5. **S5**：渲染相机相对（客户端，独立于 S1–S4）。
6. **S6**：网络/存档 long 载荷 + region 文件名。

## 4. 当前状态与建议

- int 域已榨干：W1 实测 1e8、1.2e9、2^31−16 可用（结构、光照、红石、重载均通过）。
- 3e9 属回绕（不是跨 int），已确认。
- 建议：先做 **S1 的可行性切片**（子集编译 DensityVolume/NoiseChunk/Aquifer）；如果能稳定启动并让 2^31 边界不再 OOM，再决定是否转 A。

## 5. 实机里程碑（2026-11-27）

构建期迁移（无运行时 agent）已在 26.3 实机启动成功：

- 工具：`tools/typed/TypedJarTransform.java`（MixinTA analyzer + 离线 apply）
- 目标：`net.minecraft.core.Vec3i.getX()I → ()J`（final 化后）
- 实测：11383 类参与分析，**888 个调用点**改写，残留 `getX()I` 调用 0
- 处理的两个硬缺口：
  1. 方法引用（`Vec3i::getX`）：改写为静态桥 `Vec3i.farlands$getXInt(Vec3i)I`；
  2. 继承 owner（`BlockPos.getX` 等）：统一归一化到 `Vec3i` 后再分析。
- 实机：仅需把 mod 侧 `Vec3RealCoordsMixin` 改成 long 访问器，即可启动成功。
- 注意：未迁移的调用点自动插入 `L2I`，所以这一步**只证明描述符迁移可行**，远坐标仍需继续迁移消费方（getY/getZ、ChunkPos/SectionPos/Level）。

## 6. 下一步

- S1 继续：`getY/getZ`、`ChunkPos`/`SectionPos` 的 long 化（同一工具逐条扩表）；
- 消费方迁移：Level/Entity/碰撞/渲染读取路径；
- 迁移后必须重新扫描残留旧描述符调用（`tools/typed/ScanRefs`）。