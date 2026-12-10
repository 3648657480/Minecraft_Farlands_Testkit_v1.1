# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-12-10

## 远域区块提供者 · 01

- **closed**。起点 `66d57a0`。完成定义见 `docs/TASK.md`。本轮验收实际 `buildTerrain` 入口的采样、区块方块、确定性、近域对照和耗时。测试使用 26.3-A fork、JDK 25、种子 1729、独立全新普通世界、关闭结构生成及并行调度。
- 01.1 近域基线在零帧局部区块 (50,-29) 跑原版 `doFill`。01.2 在地形 worker 提交处按绝对方块范围决定远域采样。输入为 section 单位的精确绝对 X/Z，任一轴有方块超出 ±2^53 即走远域。采样复用探针的两八度格点缓存和 4×8×4 插值，只求密度可能过零的 Y 切片。远域写入目标区块内的 section 并初始化地形高度图。边界检查与探针 256 列地表高度对照通过，范围 Y=91..93。
- 01.3 `gradlew.bat :mod:build` 成功。候选第一次完整构建在原有 `frameCoordinateCheck` 的 Windows 临时目录清理处失败（`DirectoryNotEmptyException`），原样重试通过，失败构建未用于运行或安装。
- 01.4 远帧原点 section 为 (10^307/16,0,-2)，目标局部区块 (0,0)，首格绝对方块 X/Z 为 (10^307,-32)。原样启动在 `SectionStorageFrameMixin.farlands$readPoi` 通过 `LocalFrame.absoluteIntNarrow` 将 POI 区块 X 转为 int 时阻塞。临时隔离 POI 读取后，启动时的保存又在 `EntityStorageFrameMixin` 的空区块键处遇到同一窄化限制。验收用临时探针只对远帧提供空 POI 和实体读取并跳过实体写出，随后用原 `testgen-grid-v4` 请求一个 FULL 区块。生产安装件不含探针。存储缺口的恢复条件是分别验证 POI 与实体区块存储可接受精确绝对列。本轮结构、地物、含水层、生物群系和光照的正确性不在验收范围。
- 01.4 两次独立计时的运行均输出 `terrain-probe-v1`、`vanilla=false`、`pathInterp=0` 并正常停服。提供者耗时分别为 54.623、100.481 ms，地形任务完成耗时 55.401、101.187 ms。单次 FULL 请求含依赖区块，耗时 1612.386、1411.127 ms。两次 98,304 个方块状态逐字节一致，SHA-256 为 `21ee3cb784f71b1fd93175f8dc837180697e3876e9b59f5577660b034cf63be0`。局部 (0,0) 竖列为 -64..-63 基岩、-62..86 石头、87..90 泥土、91 草方块、92..319 空气、320 越界返回 void_air。近域候选仍执行原版 `doFill`，地形方块状态和 FULL 存档 NBT 分别与基线逐字节一致，SHA-256 为 `2e690b14ccf9297dd7b464888fcf55b3316c82d6b38c871b81008c4d74cabe36`、`e10d677ee7a13a97e1a302c0af411685c6f4d66c4395400201bbcdd063302c13`。探针、385 行竖列和运行日志保存在 `%TEMP%/g1-far-terrain-01`。
- 01.5 覆盖安装到 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`。构建件与安装件 SHA-256 同为 `B9DC750C21004F6B864F179204486145977F1E84B8CCCEFAC8C50B42DE9F1D73`。原安装件备份后缀为 `.before-far-terrain-66d57a0`，SHA-256 `97CCAFBA85108655F849B1BAA08FD271394F57A48BBCA80E2AAB2AD2933AAC00`。fork SHA-256 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。

## 精度采样性能探针 · 02

- **closed**。从 `ecc7a60` 的干净工作树起步。保留 `tools/precision-spike/` 命令行探针。固定种子 1729，X 从 10^307 到 10^307+15，Z 从 -32 到 -17，Y 从 -64 到 320，均含端点。JDK 21.0.13 以 `javac -Xlint:all -Werror` 构建。各步在两个独立 `-Xmx256m` JVM 内确认并刷新版本标记，先预热同一坐标区块，再用全新采样状态生成并计时。时间含准备、密度与地表计算，排除输出。原始输出和计时日志在 `%TEMP%/g1-precision-performance-02`。

| 步骤 | 平均 ms/列，两次 | 16×16 实测 ms，两次 | 两次标准输出逐字节一致 |
| --- | ---: | ---: | --- |
| 02.0 原采样器 | 50.738 / 52.499 | 12988.963 / 13439.754 | 是 |
| 02.1 每轴一次分解，Y 递增 | 50.196 / 48.135 | 12850.139 / 12322.655 | 是 |
| 02.2 复测已有的双精度小数与插值 | 45.880 / 47.395 | 11745.302 / 12133.186 | 是 |
| 02.3 4×8×4 角点采样 | 0.617 / 0.645 | 158.051 / 165.010 | 是 |
| 02.4 区块内共享格点哈希 | 0.063475 / 0.047270 | 16.250 / 12.101 | 是 |

- 列均由实测区块除以 256，乘回 256 的外推与区块实测相同（取整前）。02.1 的预跑按八度各做一次分解，耗时 46.826 / 46.788 ms/列，区块 11987.531 / 11977.658 ms，两次输出一致。表中 02.1 改为每轴只做一次 32 格分解，从它推导 16 格结果，连同 Y 游标一起移出逐点分解。02.0–02.2 的地形数据逐字节一致，02.2 与 02.1 使用同一代码。
- 02.3 每 section 有 5×3×5 个角点，共用边界采样面。区块内 784 个可直接对照的角点密度与 02.0 一致。02.4 按八度隔离缓存，先按绝对格点 X/Z 绑定竖列，再按 Y 缓存哈希映射的双精度值。每次区块生成单独持有缓存。抽查该坐标的 19,600 次查询含 290 个格点值（粗、细八度分别为 56 和 234），命中 19,310 次。02.3 与 02.4 的地形数据逐字节一致。
- 最终标记 `precision-spike-v2.4`，两次完整标准输出均为 3,477,509 字节，SHA-256 为 `b21ba658b41e2feffa7e2d421f315151905669033ab1d22960a116c038311d46`。每次 98,560 个有限密度样本，地表 Y=91..93，同一 Y 的密度随坐标变化。区块内 X/Z 各 240 对邻列及 X+16 区块接缝的最大高度差均为 1。另以 ±10^307 和各自向负 X 偏移 1 的起点验证全局对齐，两组各 240 个重叠列的密度和高度逐字节一致。两次主样本均达到 400 ms 目标。结论仅覆盖该离线探针及上述条件。

## 精度采样独立探针 · 01

- **closed**。基线 `b8e044f`，工作树干净。范围为 `docs/PRECISION-SAMPLING.md` 第 4 节的离线验收。保留 `tools/precision-spike/` 作为独立命令行探针。JDK 21.0.13 的 `javac -Xlint:all` 构建通过，运行标记 `precision-spike-v1`。固定种子 1729，先跑 X=0 对照，只改变 X 复跑远域组。Z 从 -21 到 -14，Y 从 -64 到 320，均含端点。格宽为 32 和 16，密度为 `96 - y` 加两个经三次平滑插值的八度。地表取密度非负的最高 Y。
- 01.1 地形与计时实测如下。每组两次启动 JVM，均用 `-Xmx256m`。每次预热同组 8 列后计时，列均值和单点均值为两次运行各自结果的范围，排除格式化和输出。区块耗时为 256 列串行外推，反映此探针逐点重算格点的开销。

| X | 8 列地表 Y（按 Z 递增） | 相邻 Z 最大差 | 平均毫秒/列 | 平均毫秒/点 | 估算毫秒/16×16 区块 |
| --- | --- | ---: | ---: | ---: | ---: |
| 0 | 94, 94, 94, 94, 94, 94, 94, 94 | 0 | 17.261–18.282 | 0.044834–0.047487 | 4419–4680 |
| 10^307 | 92, 92, 92, 92, 92, 92, 93, 93 | 1 | 45.775–47.963 | 0.118897–0.124580 | 11718–12279 |
| 10^307 + 16 | 93, 93, 93, 93, 93, 93, 93, 94 | 1 | 45.968–49.898 | 0.119398–0.129606 | 11768–12774 |

- 01.2 三组高度序列两两不同，两个远域组的相邻 Z 最大差均为 1，低于 8 格上限。X=0 的密度随 Z 变化，但 Y=94 的 8 个密度均为正（约 0.092–0.272），Y=95 均为负（约 -0.946 至 -0.769），因此 8 列取同一整数高度。
- 01.3 每组各有 3,080 个有限密度样本和 8 个地表高度。对同一 X 逐字节比较两次运行的标准输出完全一致。核验标记为 `PASS precision-spike-v1`，原始标准输出与计时日志位于临时目录 `g1-precision-spike-01-btl01cr1`。本轮结论限于上述样本与探针算法。

## 结构起点宽坐标存档 · 02

- **closed**。起点为 `73fc88c`，已跟踪工作树干净。完成定义及验收预期见 `docs/TASK.md`。本轮只改变结构起点存档编码，离线验证结构 NBT，未启动游戏世界。
- 02.1 审计安装 fork 的类常量池及 `javap -p -c`。`StructureStart.createTag` 以 int 写出 `ChunkX`、`ChunkZ`。`StructureStart.loadStaticStart` 读取两值构造局部 `ChunkPos`，海底神殿重建也使用该列。唯一外部调用者为 `SerializableChunkData.unpackStructureStart`。另一处读取为 `LegacyStructureFileFix.extractLegacyStructureData`，将旧世界独立结构文件的数据按 int 打包后迁入区块，当前区块 sidecar 不经过该入口。`StructureCheck` 的存在性扫描读取结构 ID 和引用计数。
- 02.2 仓库的字段读写集中在 `StructureStartTags`。`SerializableChunkData.copyOf` 在快照中增加 `FarlandsChunkX`、`FarlandsChunkZ`，编码为 `BigInteger.toByteArray()` 的大端有符号二进制补码。`ChunkX`、`ChunkZ` 每轴写 int 域内的真实绝对值，越界钳制到对应端点。额外的 `FarlandsLocalChunk` 是两项 int 数组，保存结构部件所在的局部列。`SerializableChunkData.read` 先比对宽列与所属绝对列，错误报告结构 ID 和两列。验证后在交给 vanilla 的临时标签中恢复局部列，再用现有逻辑迁移几何和绑定起点。旧标签直接走 vanilla 的窄字段路径，残缺的新格式会报错。旧 mod 或 vanilla 直接读取新格式会将绝对值或端点当作几何列，非零帧存档应使用支持三个新增标签的版本读取。
- 02.3 26.3-A fork 与实际应用 Mixin 的离线探针输出 `PASS structure-start-nbt-baseline-73fc88c` 及 `PASS structure-start-nbt-v1 assertions=17 seed=1729`。远列 `(1208925819614629174706183,-1208925819614629174706180)` 经 sidecar 写盘、重开并换帧后保持精确，局部列从 `(7,-4)` 恢复到 `(4,-2)`，部件同步平移。改写一个窄字段并移除另一个仍可回读。篡改宽 X 后，异常同时报告保存 X `1208925819614629174706184` 和所属 X `1208925819614629174706183`，两列 Z 均为 `-1208925819614629174706180`。仅有旧窄字段的样本通过换帧恢复。零帧 `(7,-4)` 移除新增字段后结构 NBT 与基线 SHA-256 一致，均为 `0c7a3b68c0fb057f5a219c57884fbb7d60c648e70d1625abc88b01d27e718e47`。非零帧 int 域样本的部件标签照旧，两个窄字段从旧局部列 `(7,-4)` 改为真实绝对列 `(107,-54)`。探针和控制台日志保存在临时目录 `g1-structure-start-nbt-02`。
- 02.4 JDK 25 `gradlew.bat --offline :mod:build` 通过，包含现有 `frameCoordinateCheck`。构建、夹具与覆盖安装的 mod SHA-256 均为 `E1BC6D6A1D9F167BC649D8FC914444C42FF04277D1654A922317D43C3CDBF7CD`。已验证旧 mod 备份 `farlands-g1-mod-1.0.3.jar.before-structure-start-nbt-73fc88c` 的 SHA-256 为 `CC487D5E3830603517AD1AFB932527316AAE43DF9D5E40203F195B396F05F1E0`。配套 fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。

## 结构绝对列宽键 · 01

- **closed**。基线为 `945dbd4`，工作树干净。26.3-A FarLands 原安装 mod SHA-256 为 `3E9C9A5B55BE10A0FA15624EEECA7CEBEEAA960FC023B991E7B6A327B8C4FCC5`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。
- 完成定义：使用真实 26.3 类和 Mixin 在离线夹具验证绝对列 (7,-4) 与 (4294967303,-4)，预期截断打包相同、候选各自命中正确起点。验证缓存读写与引用增量、NBT 回读和零帧结构数据对照。仅变更结构列键路径，不运行地形生成实验。构建通过后覆盖安装并核对哈希，中文提交。
- 安装 fork 的 `javap -p -c` 审计：`StructureManager` 持有一个 `StructureCheck`，没有 `structureStarts` / `structureChecks` 列表。起点的 `Map<Structure, StructureStart>` 在各 `ChunkAccess`，由 `get/setStartForStructure` 读取与写入，由 `getAllStarts/setAllStarts` 参与保存、加载和区块升级。 `StructureStart.chunkPos` 是局部 `ChunkPos`；构造器及 `loadStaticStart` 置值，`getChunkPos` 取值，`createTag` 使用传入的局部 owner 写 `ChunkX/ChunkZ`。项目切帧和读档迁移局部几何，另存精确绝对列。
- `StructureCheck.loadedChunks` 为 `Long2ObjectMap<Object2IntMap<Structure>>`，`checkStart` 读，`tryLoadFromStorage/onStructureLoad → storeFullResults` 写，`incrementReference` 更新。`featureChecks` 为 `Map<Structure, Long2BooleanMap>`，`checkStart` 查询与计算，`storeFullResults` 清除对应项。`chunksWithoutStartsInStorage` 为 `LongSet`，`checkStart` 查缺、添加和容量清理，`storeFullResults/incrementReference` 删除。`tryLoadFromStorage` 经 `scanChunk` 扫描。
- `ChunkAccess.structureReferences` 为 `Map<Structure, LongSet>`，`addReferenceForStructure` 写，`startsForStructure/getAllStructuresAt → fillStartsForStructure` 解键后查局部区块；`SerializableChunkData.packStructureData/unpackStructureReferences` 存取 NBT。`ChunkGenerator` 的生成引用、装饰与刷怪查询经这些入口。
- 选择 A。窄列继续使用原容器和编码。越界列的缓存跟随每个 `StructureCheck`，引用跟随所属区块并用独立 NBT 字段保存。非零帧继续按局部坐标即时预测。
- 01.1 基线探针 `PASS structure-baseline-945dbd4`。直接截断再打包时，两列均得到 `fffffffc00000007`。实际旧安装件触发守卫 `structure chunk X: absolute=4294967303 is outside int range`。
- 01.2 候选探针 `PASS structure-wide-v1`。种子 1729，用真实 26.3 类和已应用的 Mixin 构造两个有不同几何的起点。两列均命中正确起点；远列引用计数从 0 增到 1，近列仍为 0。宽引用经 NBT 写入、回读、换帧后重新解析；真实 I/O worker 扫描 sidecar 后正确报告存在及已引用。零帧基线和候选的结构 NBT SHA-256 均为 `0c7a3b68c0fb057f5a219c57884fbb7d60c648e70d1625abc88b01d27e718e47`。共 15 项断言通过，探针位于临时目录 `g1-structure-wide`。本轮证据覆盖结构路径，未启动游戏世界。
- 构建验收 `PASS structure-wide-columns-v1`，覆盖两个相差 2^32 的远键、int 边界混合引用、±2^80 引用 NBT 和带原值的局部换算护栏。JDK 25 下 `gradlew.bat :mod:build` 成功。构建件、已测件与覆盖安装件 SHA-256 均为 `CC487D5E3830603517AD1AFB932527316AAE43DF9D5E40203F195B396F05F1E0`。已验证旧 mod 备份 `farlands-g1-mod-1.0.3.jar.before-structure-wide-945dbd4`，配套 fork 哈希同基线。
- 局部起点 `ChunkPos`、几何及 `ChunkX/ChunkZ` 仍为 int。局部换算越界报告绝对列和原点，几何平移越界报告两个局部列和位移。vanilla `LongSet` 只表示能打包的子集，当前 26.3 引用查询和保存入口还读取宽键子集。绝对宽引用保存在 `structures.farlands:wide_references`，起点绝对身份由所属区块的绝对列恢复。

## 绝对坐标 BigInteger 迁移 · 01

- **closed**。基线为 `migration/moving-origin-int` 的 `7f8732c`，工作树干净。原安装 mod SHA-256 为 `E1A6F9B5ACCBA61D815F97544092D61DB298FE067D1944FAF62BE3489C9E1644`，fork SHA-256 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。
- 验收预期：固定原点区段 X/Z = ±2^80，局部列 (3, -4)、局部方块 (53, -61) 可精确往返；零帧与旧 long NBT 仍可读；region 在 ±2^27 边界两侧正确选路；相差 2^64 的两个远端列各自写入并在重开后读回。此轮使用坐标与存储夹具，不启动地形生成。构建通过后核对安装哈希。
- 结构列键已在「结构绝对列宽键 · 01」验收。网络区块包继续使用局部 int，帧消息的原点差进入客户端 int 区块迁移前有带原值的护栏。网络协议的恢复条件为独立立项并覆盖两端互通的验收。
- 现有其他边界：实体/POI 的 region 地址仍走 int，实体、传送和振动等小数坐标仍走 double。整数 NBT 继续读取 int/long；超过 long 的标量用有符号字节数组，位置向量用包含 X/Y/Z 的复合标签。票据保留原有数组和 long 字段格式，超过 long 的字段写十进制字符串。区块 sidecar 使用 scalarwide 的有符号 1024 位列键。
- 验收：JDK 25 `gradlew.bat :mod:compileJava` 与 `gradlew.bat :mod:build` 成功。`LocalFrameTest` 通过 10,027 组方块测试；安装 JAR 搭配目标 fork 运行 `:mod:frameCoordinateCheck`，输出 `PASS frame-bigint-v1`。方块 X/Z 为 `19342813113834066795298869` / `-19342813113834066795298877`，区块 X/Z 为 `1208925819614629174706179` / `-1208925819614629174706180`。区块边界、越界原值、相差 2^64 的 sidecar 列及旧 long NBT 均通过。此证据覆盖坐标和存储组件，未启动游戏世界。
- 构建和安装的 `farlands-g1-mod-1.0.3.jar` SHA-256 均为 `3E9C9A5B55BE10A0FA15624EEECA7CEBEEAA960FC023B991E7B6A327B8C4FCC5`。旧 mod 含有当前分支构建中没有的类（如 `LightRingProbe`），以 `farlands-g1-mod-1.0.3.jar.before-bigint-7f8732c` 保留在原目录，哈希与基线一致。

## 当前未完成项（2026-12-08，本分支视角）

| 项 | 状态 | 下一步 |
|---|---|---|
| 暗圈（前沿一格宽暗环） | paused | 边界为现有探针记录（`noSky=0`、`missing=0`、前沿 `skyMin=15`）。在有 `[LightRing]` 探针的构建中复现暗圈后，验证 `F3+A` 是否消除；若消除，再验证切帧/光照后标记重键区块 dirty |
| Y 轴窗口 | 未开始 | 用户 2026-12-02 决定保留，排在 X/Z 之后 |
| 2^53 精度 | 未开始 | 需高精度采样与窄化点审计 |
| 多人 / 其他维度 | 未验证 | 仅单机主世界 |
| 结构/地物在 2^31 完整性 | 部分 | 键与几何已修，落块完整性未验收 |
| 并行 worldgen | 默认关闭 | 曾出现生成停滞 |
| 切帧耗时 | 未达标 | 20–90ms，目标 <25ms |


## 单人世界启动与加载预算

- **paused**。边界为现有启动计时和加载预算实现，恢复条件为安排下列固定种子实机采样。01 轮只加启动计时。预期每次进入单人世界输出一条 `[Boot]`，覆盖原点、实体存储、区块缓存、出生点准备和首个列请求。验收用 26.3 fork、固定种子 1729 的新世界，记录固定点 (50, -29) 的地表高度、运行标记和各段耗时。
- 02 轮在 01 样本后单独改预算。预期上一 tick 超过 25 ms 时减半，低于 15 ms 且有待提交列时增长，队列非空至少提交一列。验收包括阈值、上下限、首列进度、运行日志、构建和安装件哈希。
- 01 前 HEAD 为 `e366526`，已跟踪文件干净。26.3-A FarLands 原安装件 SHA-256 为 `C6D76C4AEA87ABD5743ABBFF3C66C0012E8E45E5CC7AEAD3C9FDA1C90E7FFB2A`。已有未跟踪提示文件和探针目录。

## testgen 生成基准 · 01

- **closed**。共享基线 HEAD `84c3abc`，受跟踪文件干净，已有未跟踪提示文档和探针目录。本轮只扩展 testgen。
- 实施前预期：种子 1729、局部区块 (80,-80)、零帧，各用新世界。先走旧单区块入口记录高度与地形指纹，再验 2×2 的四个 FULL 样本、摘要、自动停服与 keep。使用构建件和刷新的运行标记确认代码生效。近域冒烟只验证工具与配置标签。实测 raw 差异需在触发现有 raw 选路的固定远域坐标，各用全新世界，保持其余设置相同。验收要求构建成功并中文提交。
- 用法：服务端 JVM 参数 `-Dfarlands.testgen=80,-80 -Dfarlands.testgen.grid=2`。网格宽度为偶数时，额外的一行和一列放在负方向。逐个等待 FULL，摘要中总耗时及各分位用毫秒表示，吞吐用区块/秒，`origin` 为运行帧的区段原点。加 `-Dfarlands.testgen.keep=true` 可继续运行。自 06 起仅记录插值生成次数。
- 验收：JDK 25 下 `gradlew.bat --offline :mod:build` 成功。用构建 JAR 在 26.3-A fork 上依次启动三个独立的新世界，按上述种子和坐标设置。关闭网格时旧入口输出 `topY=62`、地形指纹 `surf=59b29b832774 floor=14e284509924 biome=6c0072725b7f`，并完成旧保存流程。网格运行命中 `testgen-grid-v1`，起点 (79,-81)，四个样本，`totalMs=2361.406 p50=219.244 p95=1737.841 max=1737.841 chunksPerSec=1.694`，摘要后自动保存停服。keep 运行输出一次摘要，继续运行至少两秒，收到控制台 `stop` 后保存退出。此轮未进行远域 raw 和插值性能对比。

## testgen raw 选路基准 · 02

- **closed**。06 已移除逐点选路和计数，本节保留旧版实验记录。开工前 HEAD `8d1ff55`，已跟踪文件干净。
- 实施前预期和验收：使用同一个带 `testgen-grid-v2` 标记的构建，在 26.3-A FarLands fork 运行两个种子 1729 的全新普通世界。固定零帧、主世界区块 (134217727,0)、grid=1、视距/模拟距离 4，只切换 raw 开关。minBlockX=2147483632，超过上界 2147483568。预期 true 的 pathRaw>0，false 的 pathRaw=0 且 pathInterp>0。验收包括构建成功、两次 FULL 摘要和正常保存停服。路径计数覆盖计时期间进入生成分支的区块，包括 FULL 所需邻块。

- 实测：JDK 25 离线构建成功。同一构建和 fork 在两套空目录中均确认创建新世界、零帧和 `testgen-grid-v2`。true 在基准开始后进入 raw sampler bridge，随后 `ChunkMap.applyStep` 报 `Parent chunk missing`。false 未出现 bridge 日志，两份线程转储均显示服务端线程在 `ServerChunkCache.getChunk` 内等待 FULL。两个进程均由本轮终止，未得到计数和性能摘要。日志与转储保存在临时目录 `g1-bench-paths-82b410ec`。

## testgen 基准帧原点 · 03

- **closed**。共享基线 HEAD `e7ded7a`，受跟踪文件干净，已有未跟踪提示文档和探针目录。当时 02 保持暂停，本轮只改变基准运行帧。
- 实施前预期与完成条件：沿用 02 的 26.3-A FarLands fork、种子 1729、主世界绝对区块 (134217727,0)、grid=1、raw=true、视距与模拟距离 4，使用一个全新世界。原点设为 (134217727,0,0)，目标局部区块为 (0,0)，绝对最小方块坐标为 (2147483632,0)。预期刷出新版运行标记、远域原点行及含路径计数的单样本 FULL 摘要，正常保存停服。验收记录原始日志与目标地形高度，构建成功后中文提交。
- 首次启动在创建区块之前退出：服务端创建新世界时已写出 `level.dat`，文件存在性误判。修正为在 `createLevels` 入口检查主世界初始化标记，构建后用空目录按相同参数重试。
- 用法：新世界的网格基准可加 `-Dfarlands.testgen.origin=sectionX,sectionY,sectionZ`。`farlands.testgen` 的中心此时按绝对区块坐标解释，选定维度在构造时发布帧，调度使用换算后的局部区块坐标。省略新属性时沿用原来的帧与局部坐标语义。
- 验收：JDK 25 `gradlew.bat --offline :mod:build` 成功。临时目录 `g1-bench-origin-59a2a4f0` 中的构建 JAR SHA-256 为 `C21F49470B47D6E7918F62F5372CAE69961FC04BE31F54C31C7B2CC1B4AECDB2`。服务端发布指定帧，完成 FULL 请求，三个维度保存后正常退出，日志未出现 `Parent chunk missing`。

```text
[Bench] start version=testgen-grid-v3 dimension=minecraft:overworld center=(0,0) min=(0,0) grid=1
[Bench] frame origin=(134217727,0,0) absoluteMin=(2147483632,0)
[Bench] grid=1 n=1 totalMs=9331.539 p50=9331.538 p95=9331.538 max=9331.538 chunksPerSec=0.107 raw=true origin=(134217727,0,0) seed=1729 pathRaw=25 pathInterp=0
[Bench] center topY=62
```

## testgen 断层探针 04

- **closed**。起点 `0cb897f`，受跟踪工作区干净，已有未跟踪提示稿和探针目录。当时 02 保持暂停。沿用 03 的 26.3-A FarLands fork（SHA-256 `A916F5A4AB8C42E1213251DE14CFDD522CFB366855FFD6279F9B4F803EE20270`）及中心基准（种子 1729、帧原点 `134217727,0,0`、中心局部列 `0,0` 的 WORLD_SURFACE 为 62）。
- 运行前预期与验收：新构建通过后使用两个独立新世界，固定普通主世界、种子 1729、相同原点及中心、视距和模拟距离 4、半径 2，仅切换 raw。两次均应打印版本和路径计数、5 个 FULL 区块指纹、4 条边界统计并自动退出。预期 raw=true 有 raw 采样，raw=false 只有插值；用同带另外三条边界作对照，检查 `134217727→134217728` 的高度变化是否异常，以及相邻高度矩阵是否重复或沿 X 镜像。比较两个进程的逐块指纹，不预设相等。
- 用法：`-Dfarlands.testgen=134217727,0 -Dfarlands.testgen.origin=134217727,0,0 -Dfarlands.testgen.seam=2 -Dfarlands.widegen.raw=true`。此模式是 testgen 探针。区块行的 minY/maxY 是 WORLD_SURFACE 的最小和最大值，方块指纹覆盖维度 Y 范围，每 8 格采样，X/Z 每 4 格采样。群系取中心列地表的 quart 位置。
- 验收：JDK 25 `gradlew.bat --offline :mod:build` 通过，运行标记为 `testgen-seam-v1`，两次都生成 5 个 FULL 区块、打印 4 条边界并自动退出。构建 JAR SHA-256 为 `298BDCAAD91E1DBD32604855FCFEA3C6B8C722CFB6277FE12A3E27EB5DEF7997`，日志位于临时目录 `g1-seam-a68dbe1d/{true,false}/console.log`。raw=true 的路径计数为 36 raw、5 插值，raw=false 为 0 raw、41 插值，计数包含依赖区块。
- 结果：`134217727,0→134217728,0`（方块 X `2147483647→2147483648`）两次高度差均值和最大值均为 0。同带其他边界最大值仅 raw=true 的 `134217726→134217727` 为 1（均值 0.0625）。跨缝相同及镜像标记由全 62 的平坦地表触发，两侧的方块采样指纹各自不同。两次相比，5 个区块的方块指纹全异，X=134217725、134217726 的高度指纹不同，另 3 个相同，群系全部为 `minecraft:lukewarm_ocean`。本轮结论限于地表和离散方块采样，密度连续性未测。

## testgen 起伏扫描与断层探针 05

- **closed**。起点 `1d484ee`，已跟踪工作区干净，沿用 04 的 fork、种子、原点及平坦海面基线。当时 02 保持暂停。扫描与断层均为 headless 探针。
- 05.1 预期与验收：种子 1729、原点 (134217727,0,0)、中心 (134217727,8)、raw=true，使用新世界。预期见新版启动标记、297 个 FULL 区块的地表统计、按总体标准差降序排列的前三名和自动停服。varied 取偏离众数的列数比例。前三名是否有起伏以实测为准。
- 05.2 预期与验收：固定扫描首名为中心，使用两个新世界，半径 2，仅切换 raw。期待两次均刷出探针标记、5 个 FULL 样本、4 条边界和路径计数并自动停服。用同一 Z 的邻接边界作对照；若窗口未覆盖 2^31，再在同一 Z 以边界左区块为中心补测。以完整地表矩阵判定重复及镜像，以边界的 16 对列判定高度跳变。构建成功并中文提交。

- 05.1 实测：26.3-A FarLands fork（哈希同 04），JDK 25 `gradlew.bat --offline :mod:build` 成功。构建件 SHA-256 `e235f757d7689b0c97682fa17d757738e686b332eb5ff269231d04fa4db82d1a`。运行标记 `testgen-scan-v1`，297 个唯一候选、排名及停服已核对。前三名依次为 (134217724,16) 62–113 / 10.669100 / 0.207031，(134217720,11) 71–103 / 8.537129 / 0.914063，(134217722,12) 79–111 / 8.197122 / 0.925781（高度范围 / 标准差 / varied）。
- 05.2 实测：首名为中心、半径 2，X=134217722–134217726。raw=true 路径计数 25 raw / 20 插值，raw=false 为 0 / 45。Z=16 的 134217723→134217724 相邻列高度差均值 / 最大值，true 为 29.3125 / 63，false 为 2.1250 / 15；同窗口其余边界最大值分别不超过 7 / 9。该处在 true 条件下存在明显地表跳变，两次均无完整高度矩阵重复或 X 镜像。
- 05.3 实测：按预定条件补测中心 (134217727,16)，半径 2，raw=true 路径计数 40 / 5，raw=false 为 0 / 45。跨 2^31 边界的绝对高度差均值 / 最大值分别为 0 / 0 和 0.5000 / 1。true 两侧全部为 Y=62，`sameHeights=true mirrorX=true` 由平面触发，方块采样指纹不同。false 两侧高度范围 69–80 和 63–76，`sameHeights=false mirrorX=false`，相邻边界均值为 0.5625 和 0.6875，最大值均为 1。此 Z 的跨界地表未见异常跳变或有起伏地形镜像，true 的平坦样本对镜像判别有限。首名窗口与补测窗口的重叠样本中有指纹差异（true 的 X=134217726 高度指纹，false 的 X=134217725 方块指纹），原因未测。
- 四次 `testgen-seam-v1` 均完成 5 个 FULL 区块和 4 条边界统计并正常退出。五次均使用独立新世界，日志在临时目录 `g1-scan-05/{scan,winner-true,winner-false,boundary-true,boundary-false}/console.log`。

## 仅保留插值地形生成 · 06

- **closed**。开工前 HEAD `b5515e6`，已跟踪文件干净，有未跟踪提示文档及帧检查目录。安装 mod SHA-256 为 `F510B9EFAFE5B521782AA261C4A7B9A10839C11468E5F25558552B9166A7935B`，fork 为 `A916F5A4AB8C42E1213251DE14CFDD522CFB366855FFD6279F9B4F803EE20270`。02 和 M5-lite 随逐点路径退役关闭，保留历史记录。
- 06.1 基线与预期：05 的纯插值起伏边界均值/最大值为 2.1250/15，跨 2^31 为 0.5000/1，旧网格吞吐约 5.7 区块/秒。对照使用旧构建的插值路径；候选只删除逐点路径及对应 fork 补丁。每次使用全新普通世界、种子 1729、视距和模拟距离 4。近域对照固定零帧、中心 (80,-80)、半径 2，要求地表、方块和群系指纹一致。
- 06.2 验收：JDK 25 构建通过，候选带新运行标记及配套 wide + continuity fork。帧原点 (134217727,0,0)，扫描 297 个 FULL 区块；起伏地形 seam=2 的边界均值均 <5、最大差低于 60；(134217727,16) 跨 2^31 最大差 ≤1；(134217727,0) 的 3×3 网格报告 p50/p95/吞吐及插值计数。扫描、断层和网格均为探针。核对正常保存停服、安装哈希和源码/产物废弃符号，再提交。
- 06.3 性能对照：首次候选吞吐 4.531，低于历史 5.740。既有结果跨时段，追加同机相邻时段的旧插值与候选对照，各独立新世界，参数与 06.2 网格相同。预期两组均为 9 个 FULL、49 次插值、中心 Y=62，报告所有实测值。
- 06.4 历史异常边界复验：沿用 05.2 中心 (134217724,16)、半径 2，使用新世界。预期 134217723→134217724 与 05.2 的纯插值对照一致（均值 2.1250、最大 15），用于和同一位置的历史混合路径 29.3125/63 比较。
- 06.5 近域追加对照：首组 5 个 FULL 样本中 4 个完全一致，(78,-80) 的保存数据有 93 个方块状态差异（如岩石变体和树叶），5 块群系和结构数据一致。复跑旧构建的同参数 FULL，另用内置关闭随机刻的 `wgHash` 对照 5 块生成高度及群系。预期生成高度和群系一致，通过旧构建重复运行检验 FULL 特征差异是否早已存在。

- 06.2 实测：JDK 25 `gradlew.bat :mod:build` 成功。修订 19 的 wide + continuity fork 与原安装 fork 仅 4 个噪声类字节码有差异。`testgen-scan-v2` 扫描 297 块，首名 (134217725,15) 地表 71–114、标准差 11.566762。半径 2 的四条边界均值/最大值为 2.1250/7、1.8750/3、1.6875/4、0.5000/1，插值计数 45。中心 (134217727,16) 的跨界边为 0.5000/1（方块 X=2147483647→2147483648），插值计数 45。
- 06.3 实测：`testgen-grid-v4` 首次 p50/p95 为 105.131/948.476 ms、4.531 区块/秒，复跑为 127.129/933.612 ms、4.501 区块/秒。同一时段旧插值为 146.599/1075.067 ms、3.641 区块/秒；历史为 89.412/733.313 ms、5.740 区块/秒。本轮三次均为 9 个 FULL、49 次插值、中心 Y=62。
- 06.4 实测：历史异常边界为 2.1250/15，整个窗口边界均值均低于 5，插值计数 45。
- 06.5 实测：旧构建两次 FULL 保存相差 6 个方块状态。关闭随机刻的成对运行中，5 块的生成高度/群系指纹一致，保存群系、Heightmaps 与结构数据一致。FULL 存档仍有离散方块状态差异。逐点关闭时的插值调用和含水层连续性桥保持同一语义。`EndIslandMath` 余下代码用于既有 `:mod:endIslandProbe` 数值探针。
- 产物与安装：探针正常保存停服，日志位于临时目录 `g1-interpolation-06`。源码及 mod、补丁器和 fork 已核对项目逐点符号，候选日志只保留 `pathInterp`。已覆盖安装 mod 和配套 fork，SHA-256 分别为 `06BF716CB6EAE5EC200E0CA0C5338CFFC807B2BC10882B5020EA58FFEE3D8173`、`EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。旧安装件在临时目录的 `pre-install`。

## 结构生成坐标 · 07

- **closed**（生成坐标审计、入口守卫和目标帧验收）。起点 `1bc4a8d`，已跟踪文件干净，已有未跟踪 `frame-check-9TupJL/`。原安装 mod 与 fork 哈希同 06。
- 07.1 基线预期：用安装件和全新主世界，固定种子 1729、普通生成、结构开启、视距和模拟距离 4。远域固定原点 (134217727,0,0)、绝对中心 (134217727,0)、seam=2，记录运行标记及结构高度调用是否复现异常。零帧固定中心 (80,-80)、seam=2，记录地形指纹。
- 07.2 验收：同条件分别用独立新世界对照，仅更换 mod。远域完成 5 个 FULL 样本和 4 条边界且正常停服，检查结构生成是否实际调用高度查询。零帧的采样指纹应一致。核对构建、运行及安装标记和哈希，中文提交。
- 07.1 实测：安装件在指定远帧已完成 5 块和 4 条边界（地表均为 62），零帧也完成 5 块。客户端崩溃发生在原点 (6,0,7)，传送的局部 X 为 2147483504.5，崩溃列为 (134217727,1)。补充旧帧对照，固定其他参数，只把原点换成 (6,0,7)。旧版预期在体积或调度层失败，新版预期在生成入口给出越界坐标。远跳需要在请求区块前切至目的帧，先在命令入口拒绝越界目标。本轮范围是生成坐标审计、越界保护与已建立目标帧的生成。
- 07.3 补测预期：在远帧只更改测试数据包的废弃传送门分布，使每个区块尝试生成，JFR 应记录传送门调用高度查询且 FULL 正常完成。零帧关闭随机刻后重复旧版，以判断高度指纹差异能否在同一构建复现。控制台用已加载的实体检查越界传送被拒绝、帧内传送成功。
- 字节码审计使用安装 fork。结构起点阶段由 `ChunkGenerator.createStructures` 读取 `ChunkAccess.getPos()`，`tryGenerateStructure` 原样交给 `Structure.generate` 和 `GenerationContext`。`findValidGenerationPoint` 调用各结构的生成点实现，生成点返回的 `BlockPos` 也用于群系校验。废弃传送门从上下文的 chunk 最小方块位置构造模板与包围盒，用包围盒中心 X/Z 查询 `getBaseHeight`。高度查询原样传给 `iterateNoiseColumn`，列体积由 `NoiseChunk` 交给 `Aquifer.Config.create`。Aquifer 从同一体积算最小和最大网格索引，最大网格边缘回算为 int 方块坐标时回绕，随后减去最小 quart 索引得出负宽度。绝对结构键独立于这条几何路径。切帧事务已按区块差平移 piece，替换 start 的本地 chunk 并清掉缓存包围盒。模板 piece 的 move 同时更新模板位置。区块读入时根据保存的本地 chunk 与当前 owner 的差平移后重建 start。
- 07.2 实测：JDK 25 离线构建通过。指定远帧的候选运行输出 `testgen-seam-v3`，完成 5 个 FULL 区块、41 次插值、4 条边界（地表均为 62，边界最大差均为 0），保存三维度后停服。JFR 复测记录 182 次结构阶段的高度查询。旧帧候选在废弃传送门的高度入口报告局部方块 (2147483604,-291) 越界。将旧帧测试中心改为绝对区块 (134217733,8) 后，旧版阻塞在等 FULL，新版在传送门高度入口报告 (2147483625,89) 越界。三个等候中的进程在采样后终止。客户端崩溃日志保留原始负宽度证据。
- 零帧控制：关闭随机刻的 A/B 样本中，5 块的群系指纹一致，4 块的地表/海床生成指纹同时一致。(78,-80) 地表/海床指纹有差异。旧版重复运行自身也在 (78,-80) 波动，海床指纹与候选相同，另在 (81,-80) 出现地表波动。FULL 采样也有差异，整块逐位一致未建立。在安全域内，新增入口只检查输入并原样执行现有生成流程。
- 07.3 实测：同种子和原点，临时探针数据包只改废弃传送门结构集的 spacing/separation 为 1/0。JFR 捕获 2876 次来自 `RuinedPortalStructure.findGenerationPoint` 的 `getBaseHeight` 调用，5 块 FULL 完成，四条边界最大差均为 0，正常保存退出。控制台在全新零帧世界拒绝猪向 X=2147483600.5 的传送，随后成功把它传到 X=16.5。探针数据包、JFR 和日志位于临时目录 `g1-structure-07`。
- 产物：候选 mod SHA-256 `DD3598080788974E86BB50229D6479F0A3752A8E6E356C61F9099334CD7C39A2`，安装到 26.3-A FarLands，沿用 06 的 fork。无包或存档格式变更。

## 大跨度传送时切换目的帧

- **paused**（08）。历史共享基线 `9d65715`，当时的安装件沿用 07。边界为预切换目标帧实现；恢复条件为有带运行标记的新世界，并按 08.2 固定种子和坐标重新验收。
- 08.1 完成定义与运行前预期：命令目标先解析为绝对位置，近域执行原路径；远域在目标区块请求前完成目的帧事务，非阻塞且有界重试，超时只拒绝本次传送。成功落点绝对误差每轴小于 `1e-6`，输出 `tp-far` 的起终点、原点、staged 和耗时。不得改包及存档格式。
- 08.2 验收预期：JDK 25 构建成功；26.3-A 配套 fork、种子 1729、全新世界，控制台验证帧内、`2^31`、相对/局部坐标和失败恢复；固定远帧重跑 `testgen=134217727,0` / `seam=2`，应完成 5 个 FULL、4 条边界，且无 `Size must be positive`。核对版本、安装哈希，中文提交根因与实测数据。测试工具均为仓库外探针。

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
| **滑动原点 int 移植** | **paused** | 边界：房主 tick、列票据与存档地址适配已接入；重启条件：本机 JDK 25 运行 `:mod:compileJava` 并取得结果 | 两个独立 JDK 测试通过；已核对 26.3 缓存 JAR 的相关 int ABI 和 mixin 注册 |
| **B1：帧传输** | **paused** | 边界：仅 FrameChange / FrameAck 和日志。重启条件：用户运行 `:mod:compileJava` 并安排游戏内收发验收 | 26.3 缓存 JAR 的 codec 与处理入口已用 javap 核对，变更 Java 源文件通过 JDK 25 javac 编译。实机预期：同 section 无发送；首次建立帧及 X/Y/Z 原点变化每次各广播一次；客户端逐包记录并回 ACK；错序只告警，写包失败只记录 |
| **B3a：服务端切帧** | **paused** | 边界：BE、POI、计划 tick 的事务与非超平坦入口已实现并离线验证。重启条件：用户运行 Gradle，再在带版本标记的固定种子新世界验证带状态切帧与复读。 | 干净区域实机通过（tag `moving-origin-clean-area-ok`）。两份 26.3 Loom JAR 的 JDK 25 独立编译与状态迁移回滚夹具通过，见 B3a · 11。 |
| **B3b · 02：切帧光照** | **paused** | 服务端光照迁移与同 tick 重发已通过离线验证。重启条件：安排带运行版本标记的固定种子新世界验收。 | 两份 26.3 Loom JAR 上 JDK 25 编译及光照读值、包数据、重叠键和回滚夹具通过。 |
| **B3b · 03：窗口半径、切帧滞回与重发预算** | **paused** | 边界：代码和离线验证已完成；重启条件：用户运行 Gradle，并用带版本标记的固定种子新世界核对视野、切帧频率与补发日志 | 两份 26.3 Loom JAR 上 JDK 25 编译及现有窗口测试通过 |
| **B3b：客户端应用帧** | **paused** | 边界：单机干净超平坦的原地重键、追踪中心、补发和渲染平移已实现。重启条件：用户运行 Gradle，再安排有版本标记的固定种子新世界，检查静止切帧及高速飞行。 | 门槛①、②通过两份 26.3 Loom JAR 的 JDK 25 独立编译。门槛②通过环形槽位及八叉树离线检查，待实机验收。 |
| **B3a：存档地址边界** | **paused** | 边界：区块存档与持久票据地址已接入。重启条件：用户运行 `:mod:compileJava` 并安排游戏内存盘和重载验收 | JDK 25 独立编译、离线 Mixin 变换和存储探针通过。见 B3a · 05。 |
| **B3a：X/Z 地址适配** | **paused** | 边界：从服务端运行时帧取得 X/Z 偏移，当前使用零偏移帧；Y 偏移固定为 0。重启条件：用户运行 `:mod:compileJava` 并安排实机注入验收。 | 26.3 JAR ABI 与 JDK 25 独立编译通过。独立验证了正负偏移、int/long 越界、G2S2 键、worker 上下文和自检开关。 |
| **滑动原点坐标框架** | **closed** | 独立坐标转换已验收；玩家位置接入另轮立项 | JDK 21 编译并运行 `LocalFrameTest` 通过，覆盖 10,027 组方块坐标、负坐标对齐、int/long 越界及原点切换；`MovingOriginTest` 通过 |
| **Y 轴窗口（三轴无限）** | **paused** | 当前 Y 偏移固定 0；在 2^31 存档与切帧验收后启动 | 用户 2026-12-02 决定保留三轴无限目标 |
| **M5-lite：远域生成采样** | **closed** | 逐点实现退役，保留插值、坐标传播与 P2 可选桥。 | 06 的构建、服务端探针及安装哈希。 |
| **结构键帧换算** | **closed** | 结构起点、引用与存在性缓存的跨帧查找 | 旧包离线复现，26.3 fork 与两份 Loom JAR 各 25 项断言通过，Gradle 构建及安装验收通过 |
| **实体存档坐标** | **closed** | 存档边界与启动帧 | 见实体存档坐标 01 |

## 加载前瞻 01

- **closed**（构建、覆盖安装、提交）。起点 HEAD `14b552b`，已跟踪文件无改动，保留已有未跟踪文件。实例原安装件 SHA-256 为 `DAD8B292C5876E97D3156E6C9788B4467F8AE841DBFA147C94B56BE68EDABBA8`。
- 实施前预期：连续运动形成前瞻，传送和换维清空速度历史，玩家与加载中心保留两格 section 安全边界。加载票据预算按速度分档并服从上限，每 100 tick 输出队列与客户端收发指标。构建成功后覆盖安装并核对哈希，以中文提交。
- 默认单人 clean-switch 路径增加水平加载窗口，避免原窗口加载器被该路径绕过。前瞻距离使用 `clamp(speed × 40, 0, radius / 2.0)` 个 section。速度是最近 20 tick 的水平位移向量均值的模，沿方向投影后对各分量向零取整，欧氏距离超过 `radius - 2` 时回退到玩家列。运行帧迁移同步平移票据索引和采样基准。
- 每 tick 新增票据上限按慢速、中速、高速分别为 3ms/32 列、6ms/48 列、12ms/96 列。阈值为低于 0.1、高于 0.5 格/tick；飞行直接走高速档。默认配置上限为 12ms/96 列，显式属性独立限幅。窗口外释放票据，原版跟踪视野内由原版补货。
- `[Load]` 默认开启，`farlands.load.log=false` 关闭。字段为水平速度、窗口半径、窗口内缺失的 FULL 列数、dispatcher 忙标志加并行池未完成批数、上一 tick 发出的列包数、最近采样的客户端已加载列数（缺样为 -1）、限幅后的票据入队时间预算。
- 临时探针核对了速度分档边界、飞行、上限和多方向的前瞻约束。26.3 fork 上，基线和候选构建各用一个新世界，种子 1729，固定点 (50, -29) 的 motion-blocking 高度均为 63。候选日志有 `a2-v1` 和 `load=lookahead-v1`。两次均 flush 后停服并核对 region 文件。
- JDK 25 下 `gradlew.bat --offline :mod:build` 成功。覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，构建件、冒烟件与安装件 SHA-256 同为 `BFD65A295CA452300565C70529B76D8EB00F9229F34AA90951A24F3006D99B94`。
- 图形客户端疾跑效果验证 **paused**。独立服冒烟覆盖启动和保存。恢复条件为在固定种子的新单人世界中沿固定路线实测，比较基线与候选的可见区块缺口、`[Load]` 和 tick 耗时，并核对传送与换维首帧的速度。

## 并行 worldgen · 01

- **closed**（调度移植、验证与安装）。开工基线为 HEAD `12b5662`，已跟踪文件干净，保留已有未跟踪文件。原安装包 SHA-256 为 `00BFB058325054D7CA9470BB74615A171F6B1A3943590CDA7ECDA02CFC0130FA`。
- 完成条件为 26.3 仅 worldgen dispatcher 默认进入全局池，关闭开关和光照均走原版。预期相交的 ±2 区域互斥，远隔批次可同时运行，异常记录一次并重新抛出，切帧门在调度器交接和工作池排队或执行期间保持关闭。验收依据为 26.3 字节码、构建、运行标记、调度断言及安装哈希。固定种子 1729 新世界先用串行基线记录固定点地形，再只改变并行开关重复。

- 26.3 `ChunkMap.<init>` 在 @315 和 @335 分别传入 `worldgen` 和 `light`。`scheduleForExecution` @1 读取 `TasksForChunk.tasks`，@33 执行 `allOf`，@42 登记补货。生成批次改为入全局池后立即补货。每个 dispatcher 独立持有坐标锁表，锁按 x、z 顺序获取，最后一个使用者释放后回收。
- `FrameSwitchGate` 沿用生成队列、holder 与保存检查。并行开启时也检查调度执行器是否静止，覆盖 `lambda$pollTask$0` 从 @1 取批到 @19 调用注入方法的交接。批次在提交前计入 `hasWork()`，释放坐标锁后才减计数。
- 仓库外 Fabric 夹具在 26.3 安装目录的 fork 上验证：中心相距 5 列时两批可重叠执行，相距 4 列时互斥，光照与关闭开关时保持串行。工作线程名称和优先级符合预期，调度器排空后仍能看到执行中的池批次。注入失败后日志仅一条，工作线程抛出原异常，同一区域随后能继续调度。
- 两个独立的新普通世界均使用种子 1729、零帧、4 个可用处理器，先串行后默认并行。运行标记分别为 `a2-v1 parallel=false workers=0` 和 `a2-v1 parallel=true workers=2`。主世界方块列 (50, -29) 的 motion-blocking 高度均为 63。两次均执行 `save-all flush` 并正常停服，磁盘 region 的 (3, -2) 槽均有数据。图形客户端疾跑飞行和加载吞吐未测。
- `gradlew.bat :mod:build` 成功。已覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，安装件与构建件 SHA-256 同为 `DAD8B292C5876E97D3156E6C9788B4467F8AE841DBFA147C94B56BE68EDABBA8`。

## 切帧按需补发 01

- **paused**。代码、离线验收和覆盖安装完成。剩余边界为图形客户端往返飞行与画面光照，重启条件为在固定种子新世界取得基线与往返切帧日志。开工时 HEAD 为 `066f38e`，已跟踪文件干净，原安装包 SHA-256 为 `B259459307C75D39950F67B7FEE6112A73A62CA8F349BEF497622860EBA100C0`。
- 完成条件：默认只由客户端重键丢列触发补发，保留上一帧尚未完成且仍被追踪的请求；开关恢复遍历全部追踪列；每次客户端成功应用帧打印实际保留和丢弃数。预期无丢列的默认切帧补发队列为空；光照夹具在不收补发包时保留天空光和方块光；构建成功后覆盖安装并核对哈希。往返飞行的图形验收需在种子 1729 的新世界先记录固定点地形、版本标记和光照读值。
- 旧路径每次切帧把全部追踪列加入整包补发。默认关闭这次遍历，沿用客户端以绝对列回报丢列、服务端按当前帧排队的路径。`-Dfarlands.frame.bulkResend=true` 恢复旧行为。`[Frame] resend-plan` 记录开关、保留数、丢弃数及 epoch，服务端同一 epoch 的切帧与补发日志用于核对队列。
- 仓库外队列探针覆盖默认无请求不发送、已有请求跨帧、丢列请求恢复发送、过期清理、发送上限及开关恢复整批入队。26.3 fork 上，Fabric 加载原安装包和新构建包，光照探针在固定点 `(133,10,-71)` 按列差 `(7,-3)` 平移后再移回，两次运行的方块光和天空光均为 `9 → 9 → 9`，全程无补发包。该结果验证现有重键能独立迁移保留列的采样值，光照补发策略本轮维持原样。
- `gradlew.bat :mod:build` 成功。覆盖安装至 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，构建件与安装件 SHA-256 同为 `778A342FA296A2A721E98242867F5935B8F7683ED49DB56CFA4478730242DF21`，安装件字节码含新开关和日志。

## 重进世界诊断开销 01

- **closed**（诊断热路径、构建与安装）。共享状态为 HEAD `f775233`，已跟踪文件干净，原安装包 SHA-256 为 `8FFCA8536A20BD6DA9BCC7676291C5C8720B7119868187E2E90977EADA96DC25`。用户日志显示坐标检查计数随 tick 持续增长，写盘期间连续报告回读。
- 开工前的完成条件：默认无两类检查的计数、回读及日志；统一开关下每 1000 次坐标转换和每 256 次区块写入抽查一次，回读仅在 IOWorker 上进行；两次切帧门检查至少相隔 10 tick。以采样边界、零帧逐位一致、Gradle 构建、安装哈希及版本标记作为验收依据。
- 无界面存读盘验收预期：使用种子 1729 新建普通世界，记录绝对列 (3, -2) 内固定点 (50, -29) 的地表高度及启动标记。用同一 JAR 保存、退出并重开，预期高度相同，两次启动均有 `perf=frame-diagnostics-v1`，默认两类计数日志均为零。
- 默认跳过两类诊断的计数。统一开关 `farlands.frame.diagnostics` 启用两者，两个独立开关仍各自可用。存储日志的 `written` 是抽样位置对应的累计写入序号，`n`、`region`、`sidecar` 统计通过的回读样本。读盘位置校验保留。
- 切帧需求仍由滞回边界判断。越界后每个维度的切帧门扫描至少间隔 10 tick，实际切帧依据同 tick 的门结果。补发有 3 ms 循环预算、每 tick 最多发送 8 列，空队列直接返回。
- 仓库外 Fabric 夹具使用 26.3 安装目录的 fork。默认模式计数为 0，主线程直接写 256 次也不触发回读。开启后坐标日志位于 1000、2000，区块日志位于 256、512，分别在 I/O worker 成功验证 region 和 sidecar。零帧整数边界、偏移帧换算、保存并 flush 后重读的 NBT 均通过断言。安装包字节码确认 10 tick 限流位于切帧门调用之前。
- `gradlew.bat :mod:build` 成功。已覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，安装件与构建件 SHA-256 均为 `B259459307C75D39950F67B7FEE6112A73A62CA8F349BEF497622860EBA100C0`。用安装件副本无界面启动、flush、停服并重开，运行标记与预期一致，地表高度两次均为 63，两类计数日志均为 0。图形客户端重进的帧时间与 tick 时间未测。

## 实体存档坐标 01

- 共享状态始于 HEAD `a80ba8f`，已跟踪文件干净。游戏原 JAR SHA-256 为 `3367F17828FF59FB3DB8456D8DB621D32C28371F80D54082ADA458886FE790EA`。保留已有未跟踪夹具和提示文件。
- 开工前的验收定义为磁盘 Pos 与实体列使用绝对坐标，重进先建立运行帧再一次性解码。玩家与一个生物的绝对位置误差各小于 1e-6，零帧原值逐位保留，缺原点每维度一条 warn。验收依据为 26.3 javap、Gradle 构建、安装哈希和运行断言。使用固定种子 1729 的新世界，先记录固定点地形统计和版本标记。
- `PlayerDataStorage.save` @26 调用 `Entity.saveWithoutId`，后者 @38/@56 写载具或实体的运行时 Pos，@92 单独写 Rotation。现于玩家 NBT 写盘边界转换 Pos。`PrepareSpawnTask.start` @115 解码位置以申请局部票据，`Ready.spawn` @112 加载玩家，@135 按准备阶段的位置与角度落位。两个阶段各自读取原始绝对 Pos 的副本，落位后断言。
- `EntityStorage.storeEntities` @116/@127 原来将局部列写入 Position 与 region 槽，`loadEntities` @29 也按局部列读，反序列化 @205 加载实体。现将磁盘槽、Position 和空列缓存改用绝对列，解码 Pos 后将局部列交给只索引内存 section 的 `EntitySectionStorage` 所在管理链路。`SerializableChunkData` 的 legacy/proto 小写 entities 原未被 `FramePositionTags` 遍历，现与 Passengers 一并转换。
- `ServerLevel.<init>` 原在返回时读取追踪位置，运行帧仍从零开始。现于 @184 取 DataFixer 时建立运行帧，早于 @239 构造 EntityStorage 和 @313 构造 ServerChunkCache。原点文件用 `frame-v1` 区分运行帧与旧三字段追踪位置。缺文件时每维度记录一条 warn，随后用零帧。旧版偏移帧中写出的局部记录缺少来源帧，无法可靠还原。集成服务器的客户端直接继承帧元数据。
- 仓库外探针在种子 1729 的新世界中，固定绝对点 (50.25, -28.75) 在零帧与偏移帧 (3, 0, -2) 下的 motion-blocking 地表高度均为 63。版本标记为 `entity-save-v1`。冻结的猪写到绝对列 (3, -2)，磁盘 Pos 为 (50.25, 65.5, -28.75)，独立进程重开后局部 Pos 为 (2.25, 65.5, 3.25)，绝对误差为 0.0。玩家经实际 PlayerDataStorage 写出绝对 Pos (50.25, 69.5, -28.75)，Rotation 为 (27.25, -12.5)。
- `gradlew.bat :mod:build` 输出 `BUILD SUCCESSFUL in 7s`，有既有 Unsafe 和重映射告警。已覆盖 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，安装文件与构建件 SHA-256 同为 `8FFCA8536A20BD6DA9BCC7676291C5C8720B7119868187E2E90977EADA96DC25`。
- 玩家读档使用带 raw sampler bridge 的 26.3 Loom JAR。仓库外探针运行真实 `PrepareSpawnTask.start` 与 `Ready.spawn`，跳过图形连接及等区块环节。恢复局部 Pos (2.25, 69.5, 3.25)，绝对位置断言误差 0.0，Rotation 两个 float 的原始位均一致。图形操作已停止，完整客户端重进仍未验证。图形复验恢复条件为在隔离世界中完成进服、保存退出和重进，核对客户端画面与服务端断言。

## 结构键帧换算 · 01

- 共享状态基于 HEAD `9847fa3`。跟踪文件干净，已有未跟踪提示文档与离线夹具。服务端在生成任务空闲后执行重键事务。生成 region 使用局部列键。每列的结构引用与每维度的存在性缓存分别保存。
- 完成条件为零帧保留原版键和查找次序，正负 X/Z 位移后起点绝对列不变，FEATURES 与 Beardifier 均请求当前 region 内的局部列。验收涵盖读写、缓存、切帧抽查与回滚、移除 EMPTY 回退、Gradle 构建及安装哈希和时间。
- 26.3 中 `ChunkAccess.structureStarts` 以结构类型为每列的内部键，`StructureManager.setStartForStructure` 在 @3 委托给该列。`ChunkGenerator.createReferences` 在 @82 打包局部列并在 @176 写入引用。`StructureManager.fillStartsForStructure` 在 @35 解包、@59 按当前 region 取列，`applyBiomeDecoration` 在 @143 直接调用它，Beardifier 经谓词版 `startsForStructure` 调用它。旧引用键在切帧后仍按局部列解包，因此会越过 region 的依赖半径。
- 写入和载入起点时绑定绝对列，结构引用写入绝对列，遍历时从绝对列还原局部列。`StructureCheck.checkStart`、`tryLoadFromStorage`、`onStructureLoad`、`incrementReference` 的打包点依次为 @1、@218、@1、@1。缓存和 @77 的按盘查询走绝对列。非零帧重新计算依赖局部坐标的推断，零帧沿用原版推断缓存。
- `SerializableChunkData.read` 在 @627 安装起点、@642 读取并按距离筛选引用。按绝对列筛选，起点几何按现有 `ChunkX/ChunkZ` 所表达的保存帧恢复。切帧在原有区块迁移阶段平移结构几何与 Jigsaw 连接点，保留事务阶段顺序。现有检查阶段抽查一个有效起点及其归属列，失败回滚。有样本时记录 `[Frame] structure column ok`，成功切帧标记为 `repair=structure-keys-v1`。
- 离线夹具加载实际构建产物，由 Fabric Loader 0.19.5 应用 Mixin，未启动游戏。种子 1729，固定中心列 `(102,-87)`、起点 `(103,-87)`。旧安装包在首轮位移后复现 FEATURES 的 `Requested chunk unavailable during world generation`。新包分别在游戏目录的 26.3 fork 和两份 Loom JAR 上通过 25 项断言。帧差依次为 `(100,-90)` 和 `(-173,209)`，Beardifier 样本位型保持 `bec45f75`。断言涵盖实际 region 查找、缓存和区域扫描、NBT 读回、Jigsaw、结构抽查与故障回滚。夹具仅在仓库外用作验收探针。
- `gradlew.bat :mod:build` 输出 `BUILD SUCCESSFUL in 7s`，`compileJava` 和 `remapJar` 均成功，7 项任务中 3 项执行、4 项已最新。仍有既有的 Unsafe 和重映射告警。`26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar` 已覆盖，修改时间由 2026-12-02 14:35:50.986 更新为 2026-12-02 14:56:07.441（UTC+8），SHA-256 与构建产物一致，为 `99270915b99b89a76472d424f2f9b9ef1828cf6eeb44969988db60f97d09bf1f`。
- 实机续验以种子 1729 的全新普通地形世界为准，固定绝对列记录零帧版本标记、结构起点及整列地形指纹，再核对连续切帧与 FEATURES 推进。早期已在非零帧写盘的引用可能混用旧帧坐标，现有记录无法可靠推断每条引用的来源帧。`ChunkPos.pack(int,int)` @2–15 的现有 64 位布局限定每轴有符号 32 位。

## B3a · final 字段写入

- 完成条件：核对 26.3 字段修饰符，离线编译，验证 final 写入和反向恢复，并检查写入失败时的去重、阈值及发布闸门。
- 共享状态（HEAD 382d572）：服务端先准备写入与断言，再应用、检查和发布。BE、POI、实体及列索引共用一次事务。客户端复用 BE 迁移，失败列可走卸载及补发。
- 本轮状态：**paused**。边界：已修复字段写入和可恢复失败路径，待用户运行 Gradle；实机重启条件为使用带版本标记的固定种子新世界，复核带幽匿监听器的切帧。
- 验收：两份本地 26.3 Loom JAR 均通过 JDK 25 独立编译，各有 5 条 `Unsafe` 内部 API 告警。离线夹具验证引用、int、long、double 和普通字段写入，实际 `BlockPositionSource.pos` 的 record 写入限制，Δ=(-6,0,-1) 的位置源替换及原引用恢复，以及失败对象按身份去重、第 10 个仍处理后续写入、第 11 个中止和逆序恢复。JDK 25 也会输出 `Unsafe.objectFieldOffset` 运行时弃用告警。
- 服务端完成写入扫描后若有必需字段失败，保留旧帧并回滚，避免发布混用两帧的坐标索引。第 11 个失败对象提前结束扫描。客户端列事务失败后用旧坐标卸载并请求补发，遮挡图字段失败时重建渲染状态。

## B3a · 11：带状态切帧

- 完成条件：提交新帧前抽查 BE、POI、计划 tick 坐标按 Δ×16 平移，保留记录数、调度时间和优先级，失败逆序回滚。验收依据为 26.3 javap、JDK 25 编译及用户后续实机日志。
- 共享状态（HEAD 60b061a）：干净区域已经实机验收。服务端在 tick 入口暂缓切帧直到 holder、任务、光照和实体门通过。POI 读写已有绝对地址转换，脏回调按当前帧重算。

- 事务写入顺序：房主和实体段 → 区块身份 → 票据 → BE 与方块事件 → POI → 方块及流体 tick → 光照与追踪。发布前执行坐标自检。失败按逆序恢复，日志含 `ok=false`、epoch、Δ 和各阶段耗时。成功用 `repair=state-v1` 标记。
- BE：`LevelChunk.getBlockEntity` 在 1/19 读取 live/pending 表，`updateBlockEntityTicker` 在 34 读 ticker 表。 `BlockEntity.getBlockPos` 在 1 读 `worldPosition`，`BoundTickingBlockEntity.getPos` 在 4 读取 BE 位置。特殊引用包括折跃门 `exit_portal`（`saveAdditional` 18/24，`loadAdditional` 20/45）、蜂巢 `flower_pos` 与蜂实体 `bees[].entity_data.flower_pos/hive_pos`、测试方块 `errors[].pos`、幽匿催发体 `cursors[].pos`、幽匿感测体及尖啸体的监听器位置和当前/候选振动位置、潮涌核心 `effectBlocks`、嘎枝之心 `emitterTarget`。结构方块 `structurePos` 和渲染盒 `localPos` 是相对量，UUID 引用和用户自定义载荷保留原语义。
- POI：`SectionStorage.unpackPendingLoads` 在 44 调用 `getNow`，在 61/71 读取并解包列键，在 83 消费 packed payload。已完成的请求重键并复制平移 payload。仍在读盘/解码的 future 会推迟切帧，持 `loadLock` 复查后执行事务。`setDirty` 在 46/50/53 把 section 键转换为列键。`PoiRecord.pack` 在 5 读取位置，`hashCode` 在 1/4 读取并哈希位置，因此也重建 `byType`。`SectionStorageFrameMixin` 已覆盖 `getOrCreate` 54 和 `lambda$unpackChunk$1` 12 的脏回调，按当前帧恢复新 section 键。region 读写仍由同一 mixin 转为绝对列。
- Tick：`LevelChunkTicks.schedule` 在 1 读取去重表，`scheduleUnchecked` 在 1 读队列，`unpack` 在 1 读取 pending 表并在 71 置空。`LevelTicks.addContainer` 在 6/29 读取两套列索引，`updateContainerScheduling` 在 5/8 从 tick 位置生成列键。保持类型、延迟、触发时刻、优先级和子顺序。 `LevelTicks.tick` 在 67 清理临时队列，切帧发生在 `ServerLevel.tick` 入口。
- 入口：服务端和客户端共用切帧开关，普通地形也进入现有帧协议。客户端保留列复用 BE 位置迁移，避免仅因含 BE 将列送往重载。保留单机未公开、房主唯一实体、等待传送 ACK、区块任务/写盘、票据、光照等闸门。
- 离线验收：两份 26.3 Loom JAR 上 JDK 25 编译通过。夹具按 Δ=(7,0,-3) 验证 BE、POI 哈希索引、已完成 POI 读请求、pending/queued/proto tick、下一次触发索引、逆序恢复及 BE 标签双向转换。没有运行 Gradle、客户端或服务端。

## B3b · 门槛②：渲染切帧

- 完成条件：纯 X/Z 切帧保留重叠 RenderSection、网格、dispatcher 与遮挡图，平移渲染原点和坐标索引。预期稳定窗口内无待重编译段时 rebuilt=0，关闭 renderShift 恢复原重载。验收证据为 26.3 javap、JDK 25 编译和用户安排的实机画面及日志。
- 共享状态（HEAD 62f08c8）：客户端在包队列帧边界重键区块与光照。渲染环形索引以坐标取模，遮挡图有异步全量任务；dispatcher 编译任务持旧帧区域，提取器另有脏段环。
- 实现：`ClientRenderShift` 将 X/Z 局部坐标减去帧差，平移渲染环、脏段环、遮挡等待键及八叉树分支边界。保留 RenderSection.index 与遮挡图数组下标。相机排序基准和捕获视锥同步平移。默认开启 `farlands.frame.renderShift`，关闭则走原重载。
- 26.3 字节码：`RenderSection.setSectionNode` 在 1 调用 reset，在 6 写 sectionNode，在 44 写 renderOrigin，在 81 写 bb。`RotatingSectionStorage.getValue(III)` 在 25/36 对 X/Z 取模，`getSectionIndex` 在 14 完成线性下标；迭代器 hasNext 在 11–14 用 length-1，平移用完整 forEach。`SectionToNodeMap.get` 在 1 读 index，`Octree.Branch.visitNodes` 在 9–12 读取绝对包围盒。
- 工作队列：`runTask` 在 67 调用 doTask、76 标记完成，两处提交入口都受 worker 门控制。`CompileTask.doTask` 在 18 读 sectionNode，85 读创建时捕获的 region，100 编译；旧帧待执行任务改按新坐标标脏。原网格继续绘制。仅丢失列的 section 重置；丢列导致遮挡拓扑变化时请求原版异步图更新，旧图继续使用至发布。
- 验收：JDK 25 对两份 26.3 Loom JAR 独立编译通过，离线验证半径 0/2/7、负坐标、跨环宽、零差值及连续平移的槽位身份，并验证八叉树根和分支包围盒原地平移。探针已移除。Gradle 由用户运行，实机画面与日志待验收。

## M5-lite · 02：切帧后的结构地形适配

本节记录历史回退。结构键帧换算已撤除该回退。

- 本轮状态：**paused**。边界：离线验收完成。重启条件：用户运行 Gradle，再按下述固定种子条件做实机验收。共享状态（HEAD 506359c）：TERRAIN 使用原版 region，直接依赖包含半径 8 的 STRUCTURE_STARTS。切帧会迁移区块位置，结构引用仍使用生成时缓存的列键。
- 完成条件：缺失起点时仅 raw Beardifier 回退为空；可用起点及无 raw 路径调用原版。诊断默认关闭。验收为 26.3 javap、JDK 25 离线编译及后续用户实机验证。实机预期：种子 1729 固定列的全新世界，先记录零帧版本标记和地形指纹，切帧后失配列记录 center/radius/missing 并完成 TERRAIN，零帧同列指纹与基线逐位一致。
- 离线验收：两份 26.3 Loom JAR 上 JDK 25 独立编译通过。离线夹具验证无 raw 路径及 raw 可用路径返回原版实例，缺失起点返回 EMPTY，其他异常原样传播，作用域在返回和抛出时清除。诊断开关两档符合预期，开启时记录 center=(2, -3)、radius=8、missing=(34, -3)。静态核对确认无 raw 时仍以相同实参调用同一原版方法。实机整列指纹待验。

## M5-lite · 01：26.3 远域密度与表层

本节为历史逐点实现记录，已由 06 的纯插值路径取代。

- 完成条件与预期：固定种子、固定 X/Z 的新世界中，近域开关两档的区块指纹逐位相同，关闭后近远域均与旧路径相同。打开时，远域按绝对 X/Z 逐点采样 finalDensity，表层和含水层的噪声得到同一绝对坐标。以运行 JAR 版本、补丁标记、坐标与密度/高度/流体及表层指纹记录验收。本轮不跑游戏，Gradle 由用户运行。
- 共享状态：在 HEAD d8c92ef，运行时帧仍为零，B3a 切帧保持暂停。26.3 Loom JAR（hash.452767092-v2）由生成 worker 创建同一 NoiseChunk，随后运行填充、表层和 carving；三个阶段共享其采样器。已有 P2 坐标上下文为线程局部，旧路由须保留。

- 26.3 远域条件：运行时 X/Z 帧任一原点非零，或任一绝对区块起点落在闭区间 `[-2,147,483,584, 2,147,483,568]` 外。区间按 16 个区块内方块与两端 64 格采样余量计算。Aquifer 最远的表面探测为中心再向外 3 个区块，中心可位于本区块前一列。零帧读取宽 ChunkPos 的真实值。采样边界保持 long，传给噪声时转 double。Y 仍以本分支现有高度域为准。
- 密度依据：`NoiseBasedChunkGenerator.buildTerrain → supplyAsync` 发布坐标，`doFill(NoiseChunk, ChunkAccess)` 读取 `NoiseRouter.finalDensity()` 后调用 `DensitySampler.Bound.sampleVolume(DensityVolume)`。`Bound` 的两个体积入口改用原版 `sampleVolumeNaive`，`InterpolatedFunction$Sampler.sampleValue(SamplerContext, int, int, int)` 直接调用 `input.sampleValue`。`WideSamplerPatch` 接入普通、XZ/XYZ shifted 和 ShiftB 的 X/Z 转 double 位置。旧 P2 体积路径及其原有 point X 行为在关闭 raw 时保留。补丁修订为 18。
- 表层依据：`lambda$applyCarvingMask$0` 调用 `MaterialSystem.topMaterial(..., DensitySamplerSet, BlockPos, boolean): Optional`，由调用点用 `try/finally` 发布该列。正常地表构建沿用同一 worker 范围。`MaterialRuleContext$1/$2.getAsDouble()` 和 `MaterialSystem` 的九个 `Noise.get(DDD)F` 调用在远域取绝对 X/Z。
- 含水层依据：26.3 的构造器收 `DensityVolume`，`computeSubstance(IIID)` 以 int 网格计算，并以 `BlockPos.asLong(III)` 暂存中心。旧 `AquiferLatticePatch` 的构造描述符已失配，旧 `AquiferContextPatch` 在此类只命中随机工厂桥。远域通过 `NoiseChunk` 的 `Aquifer.Config.create` 接入 64 格对齐的相对网格，继续用原版含水层；采样还原真实方块坐标或 16/64 格粗坐标。不同 int 坐标视图共用同一个 NoiseChunk 时关闭采样器的 int 键缓存。
- 末地依据：26.3 内置 `end/islands` 将主岛径向密度交给 `DistanceToPointFunction$Sampler.sampleValue`，外岛交给 `EndIslandFunction$Sampler.sampleValue`。外岛按绝对 X/Z 除 8 计算，以 26.3 内核从 -100 起算；离线与原版私有 `getHeightValue(SimplexNoise, int, int)` 对过四组位型。内置路由的 gradient 与显式 slice 都只用 Y，自定义数据包的横轴 gradient 和 slice 本轮未迁移。
- 改动文件：
  - 坐标与 worker：`FarProjection.java`、`FrameCoordinates.java`、`WideIdentity.java`、`NoiseBasedChunkGeneratorWideOriginMixin.java`。
  - 密度：`NoiseChunkWideMixin.java`、`DensitySamplerBoundWideMixin.java`、`InterpolatedDensitySamplerWideMixin.java`、`WideSamplerPatch.java`、`FarLandsPatcher.java`。
  - 表层：`SurfaceWide.java`、`MaterialSystemRealCoordsMixin.java`、`MaterialRuleContextNoise2dMixin.java`、`MaterialRuleContextNoise3dMixin.java`。
  - 含水层与末地：`FarAquiferHelper.java`、`AquiferWideSamplerMixin.java`、`EndIslandMath.java`、`EndIslandFunctionSamplerMixin.java`、`DistanceToPointSamplerWideMixin.java`。新增 Mixin 注册在 `farlands-world.mixins.json`。
- 离线验收：JDK 25 `javac --release 21 -proc:none` 编译 206 个 Java 源文件；本机 26.3 上 10 个 Mixin 目标变换，通过 4 种噪声叶子双轴 ASM 调用检查。近域对原版、开和关均得 `0x41600000`；非零帧合成缓冲按预期为 `5/8/11/14`，恰好调用 4 次点采样。表层验证放缩与异常退出后的父作用域恢复；Aquifer 验证 16/64 格采样及正负接缝的 3×3 X/Z 网格。探针仅离线运行并清理，没有启动游戏。

## B3a · 01：切帧前结构审计（`ac94ab6`）

- 完成条件：同段无切帧，三轴跨段时所有服务端坐标索引在同一 tick 切换。抽 3 个已加载列，以新原点逆算，须等于旧帧换算的绝对键。日志覆盖键迁移、实体平移、光照/POI/计划 tick 清理和自检，另记录 POI 与计划 tick 的清理数量。验收证据为 Gradle 编译和固定种子新世界的版本标记、切帧日志及服务端继续运行记录。本轮仅做静态审计。
- 共享状态：`javap -p -c` 核对本 worktree 的 Loom 26.3 JAR（`hash.452767092-v2`）。三张 ChunkMap 表是 `Long2ObjectLinkedOpenHashMap`，可按原迭代顺序重建。另有 `toDrop`、`chunkTypeCache`、`nextChunkSaveTime`、`chunksToEagerlySave`。Holder 的 `pos` 实际声明在 `GenerationChunkHolder`，且为 final。已完成的 chunk 另有独立的 `ChunkAccess.chunkPos`。
- 暂停依据：`ChunkMap.scheduleUnload` 在 `thenRunAsync` 前将旧键捕获进 Runnable，`lambda$scheduleUnload$0` 用旧键重排卸载或执行 `pendingUnloads.remove(long, Object)`。迁移 map 后回调会跳过原计划的卸载清理。生成任务也持有 final `pos` 和 `StaticCache2D`，调度队列持有按 long 键索引的 Runnable。
- 迁移方案的前置条件：先明确异步任务与其坐标域，再按 `localNew = localOld - delta` 同步重建列键与票据派生索引。票据的 active/deactivated 表、强制加载集合、距离传播状态以及玩家票据队列必须一致。`TicketStorage.packTickets()` 还需要在现有保存边界使用绝对键。实体需同步更新空间索引与追踪状态，方块坐标按 `-delta * 16` 移动。列键只含 X/Z，Y 轴还依赖 `LevelHeightAccessor.getSectionIndexFromSectionY` 的垂直索引语义。
- 目标日志 `[Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L ok=true/false`。本轮无切帧耗时数据。

## B3a · 02：卸载回调与切帧边界（`ac94ab6`，2026-12-01）

- 本轮定义与预期：以同一个 `ChunkHolder` 对象为删除条件。旧键仍匹配时移除该对象；旧键被另一对象占用且原对象已换键时只移除原对象；原对象已离表时返回 `false`。重排卸载仍经原保存 future。验收证据为 26.3 JAR 的调用点及描述符、JDK 25 编译、上述分支的独立检查。完整 B3a 仍按 01 的三轴与实机验收条件。
- 共享状态与注入点：`javap -p -c ChunkMap` 中 `pendingUnloads` 共五处引用。构造器初始化，`updateChunkScheduling` 按 long 键取回，`processUnloads` 按 long 键入表，`hasWork` 判空，`lambda$scheduleUnload$0(ChunkHolder, CompletableFuture, long)` 条件删除。只替换最后一处的 `Long2ObjectLinkedOpenHashMap.remove(JLjava/lang/Object;)Z`。回调重排仅把捕获的 long 传给下一次回调；回调后续的光照清理和保存冷却键从 `ChunkAccess.getPos()` 取得。
- 静止门待接入 `ServerLevel.tick(BooleanSupplier)` 开头：`pendingUnloads`、`unloadQueue`、`pendingGenerationTasks`、`activeChunkWrites`，以及生成调度器、holder 生成引用和保存 future 都需排空。任一在途则本 tick 保持旧帧、推迟数加一，下 tick 重算。原版 `ChunkMap.hasWork()` 也检查已加载的 `updatingChunkMap`，不能直接用作静止门。
- 列键与 holder：三表按迭代顺序以 `oldKey - (dx,dz)` 重建，并同步处理 `toDrop`、保存索引与 `ServerChunkCache` 快取。选用 `@Shadow @Final @Mutable` 更新 `GenerationChunkHolder.pos`，保留 holder 对象及其 future、监听器引用。阻塞在独立的 `ChunkAccess.chunkPos`：`ChunkMap.save` 从 `ChunkAccess.getPos()` 取 region 写键，`SerializableChunkData.copyOf` 从同一 getter 取快照列，`write` 写为 `xPos/zPos`；读取也以传入坐标选 region。只重键会分离查找键与 chunk 身份，一起改 getter 会把局部地址传给写盘。
- 距离与票据：`DistanceManager` 的 `playersPerChunk`、`ticketsToRelease`，以及加载/模拟/自然生成传播与 `PlayerTicketTracker.queueLevels` 要同帧迁移。票据需要重键 active/deactivated 与强制列集合；`TicketStorage.packTickets` 经 `forEachTicket` 直接将两张 live 表的键 `ChunkPos.unpack` 后交给 CODEC。持久票据要有独立的绝对坐标读写边界。
- 实体与垂直索引：`Entity.setPosRaw` 同步更新三份位置并调用 `EntityInLevelCallback.onMove`，`setPos` 另重算包围盒；批处理需要让 `PersistentEntitySectionManager` 的空间段、`chunkVisibility` 和 `chunkLoadStatuses` 同步，再平移 `TrackedEntity.lastSectionPos`。Y 向还需局部高度视图，因 `LevelChunk.getBlockState` 调用 `getSectionIndex`，`LevelHeightAccessor.getSectionIndexFromSectionY` 用 `sectionY - getMinSectionY()` 取数组下标。
- 清理与自检待接入：先排空 `ThreadedLevelLightEngine` 的 `lightTasks` 和调度器，再清光照并按段计数。POI 清理需处理 `SectionStorage.pendingLoads` 与脏列；计划 tick 清内容并计数，按新列重新注册 `LevelTicks` 容器。切帧后抽最多 3 个已加载列，检查新旧帧还原后的绝对键，失败携带 epoch、origin、玩家局部坐标和采样键。目标日志 `[Frame] switch epoch=N delta=(dx,dy,dz) ms=T chunks=C entities=E lightCleared=L deferred=K ok=true/false`，另记 POI 和计划 tick 清理数。
- 最小替代方案：运行时索引走局部坐标，保留现有格式，以显式边界转换将读写、票据快照及生成输入继续映射到绝对坐标，并为 Y 提供局部高度视图。生成输入同样共享 chunk 身份，`NoiseBasedChunkGenerator.buildSurface` 直接调用 `ChunkAccess.getPos()`。在允许这些坐标适配前，切帧保持暂停。
- 本轮结果：JDK 25 以 `--release 21 -proc:none` 对新增 mixin 独立编译通过。临时检查用 fastutil 实表验证三种对象身份分支，通过后移除；`javap` 核对目标唯一、注入描述符与注册项吻合。未运行 Gradle 或启动游戏。

## B3a · 03：X/Z 地址适配（2026-12-01）

- 共享状态：`MovingOriginTickMixin` 当前更新的是窗口跟踪原点，供列票据、`farlands-origin.txt` 与 B1 广播使用；现有列键仍是全局 int。旧 G2 写盘先减后加窗口原点，磁盘永久键等于快照列。运行时坐标帧从零开始，本轮保持零偏移。
- 预期：`copyOf` 的 G2 侧车使用绝对键，快照仍供原版写盘；生成 worker 捕获绝对输入并在原局部 chunk 写回；独立检查覆盖非零偏移和越界，不启动游戏。
- 26.3 Loom JAR（`hash.452767092-v2`）的 `javap -p -s -c` 签名为 `static SerializableChunkData copyOf(ServerLevel, ChunkAccess)` 和 `ChunkGenerationTask scheduleGenerationTask(ChunkStatus, ChunkPos)`。前者唯一调用 `ChunkAccess.getPos()` 取得快照列，RETURN 将单独换算的绝对键交给 G2 侧车。后者将局部位置传给 `ChunkGenerationTask.create` 构造局部 holder 缓存。生成适配点选在 `NoiseBasedChunkGenerator.buildTerrain` 唯一的 `CompletableFuture.supplyAsync(Supplier, Executor)` 调用，worker 执行时使用捕获的地址和原 `ChunkAccess`。
- 验收：JDK 25 `javac --release 21 -proc:none` 独立编译 163 个 Java 源文件。临时探针验证含负数的两轴往返和越界，确认默认和显式 `true` 各输出 `[Frame] adapter ok n=1000`、`n=2000`，`false` 跳过往返，越界仍抛带数值异常。合成快照列 `(-7,9)` 在零偏移帧写入同名永久列，在原点 `(5000000000,-4000000000)` 写入 `(4999999993,-3999999991)`，读回 Y 仍为 `-3`。worker 上下文检查、`LocalFrameTest`、`MovingOriginTest` 和 `StoreRoundtripTest` 通过。Gradle 与游戏内注入验收待跑。
- 切帧前剩余边界：侧车读回/原版 region 策略及持久票据；静止门和同 tick 的运行时帧、chunk/holder 身份与列票据索引迁移；地表、carver、结构与特征等生成输入各自的绝对坐标接入。非零帧的实际地形采样还须确认运行 JAR 启用了 `WideSamplerPatch`（`-Dfarlands.sample_wide=true`），并核对其覆盖范围。B4 处理局部 Y 高度视图。

## B3a · 04：X/Z 真切帧的范围审计（2026-12-01）

- 定义与验收证据：单人、和平、该 level 只有房主一个实体，Y 偏移为 0。有非玩家实体或有效的旧帧任务时，保留旧帧、累计推迟次数，下一 tick 重试，连续第 101 次推迟告警一次。满足静止门时，在同一 tick 完成迁移并发布新帧；抽 3 个已加载列，逐轴验证新键加 delta 等于旧键。验收需 Gradle 编译和固定种子新世界中的版本标记、推迟日志、切帧日志及继续运行记录。本轮核对 26.3 Loom JAR（`hash.452767092-v2`），只取得静态证据。
- 静止门依据：在 `ServerLevel.tick` 开头按 level 全域保守检查 `ChunkMap.pendingUnloads`、`unloadQueue`、`pendingGenerationTasks` 均为空，`activeChunkWrites.get() == 0`，`worldgenTaskDispatcher.hasWork() == false`。再检查 holder 的 `task`、`generationRefCount`、`generationSaveSyncFuture` 和 `getSaveSyncFuture()`，覆盖已出队、仍等 future 的工作。另需检查光照队列、POI 读写及实体加载；`getAllEntities()` 经 `LevelEntityGetterAdapter` 只读可见实体，房主唯一性须查实体管理器的 `sectionStorage`，并核对 `chunkLoadStatuses` 的 `PENDING` 状态与 `loadingInbox`。
- 同 tick 顺序：以旧帧换算房主的绝对位置，算出候选 origin 与 X/Z delta。静止门通过后，依次平移房主的三份位置和包围盒、更新空间段与追踪基准；重键 `updatingChunkMap`、`visibleChunkMap`、`pendingUnloads` 及 holder/chunk 身份，并更新列缓存和保存索引；重键 `playersPerChunk`、距离传播、`ticketsToRelease`、`tickets`、`deactivatedTickets` 与强制加载派生集合；清理并计数光照、POI 和方块/流体计划 tick，重新注册 tick 容器。前三个位置字段可从 `Entity.setPosRaw` 核对，该方法还会立即调用 `levelCallback.onMove`。计划中的 final 实例字段替换使用 `@Shadow @Final @Mutable`，包括 `GenerationChunkHolder.pos` 和 `ChunkAccess.chunkPos`。本轮无 final 字段修改。
- 暂停依据：`ChunkMap.save` 从 `ChunkAccess.getPos()` 取写入键，`SerializableChunkData.copyOf` 从同一 getter 取快照坐标并经 `write` 写为 `xPos/zPos`。`ChunkMap.scheduleChunkLoad → readChunk` 直接把请求键交给 region，`RegionFileStorage` 用该键定位文件和槽。例：原点 X 增加 1 后，绝对列 `(10,4)` 的局部键为 `(9,4)`。现有读写会访问原先绝对列 `(9,4)` 的槽。只在写端保留绝对键也无法让读端命中。B3a · 03 的侧车写入仅转换了侧车键。`TicketStorage.packTickets` 同样直接序列化两张票据表中持久票据的键，`fromPacked` 原样打包。
- 其他待闭合边界：`MaterialSystem.buildSurface` 从 `ChunkAccess.getPos()` 取区块起始 X/Z 供生物群系和材料规则使用，当前绝对坐标适配位于 `buildTerrain` 的 worker。`ThreadedLevelLightEngine.updateChunkStatus` 经 dispatcher 入队，须明确光照清理与重建的同步边界。POI 须处理 `SectionStorage.pendingLoads`、`dirtyChunks` 及写盘坐标。`LevelChunkTicks.removeIf` 只遍历运行队列，清理计数还须包含 `pendingTicks`。
- 目标日志 `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C tickets=K lightCleared=L poiCleared=P ticksCleared=X deferred=D ok=true/false`。计时覆盖静止门、迁移和三列自检；失败异常需包含 epoch、delta、新旧键及逆算值。
- B3b 接续条件：B3a 补齐服务端坐标边界后，客户端在 epoch 边界应用原点与房主位置，再切换 chunk 缓存和渲染状态，完成后回 ACK。用一次 X 或 Z 跨段验收，并核对旧帧移动包与待发 chunk 的处理。

## B3a · 05：存档地址边界（2026-12-01）

- 完成条件：两轴按绝对列决定后端，包含 ±2^27；原版文件名和槽均使用绝对列。超界完整 NBT 只写侧车，缺文件走空块路径。持久票据按帧往返，live 表保持局部。自检以落盘字节为准，每 100 次成功写入打印累计计数。
- 预期证据：26.3 Loom JAR（hash.452767092-v2）的 javap 调用点与签名，JDK 25 独立编译，临时数据验证非零帧的近域、边界外侧车、缺文件和字节不一致。Gradle 由用户运行，本轮不启动游戏。
- 共享状态：原版 IOWorker 按 region 键合并排队写入，读入口可从待写缓存返回。自检必须在实际写入后直接读槽；旧 G2S2 只有 section，独立的 G1S1 侧车供远 Y 窗口使用。运行时帧为零，跟踪窗口原点不用于这里换算。
- 字节码入口：`ChunkMap.scheduleChunkLoad(ChunkPos): CompletableFuture<ChunkAccess>` 在偏移 2 调用 `readChunk(ChunkPos): CompletableFuture<Optional<CompoundTag>>`；`isExistingChunkFull` 也在偏移 31 调用该入口。`ChunkMap.save(ChunkAccess): boolean` 在偏移 149 调用 `write(ChunkPos, Supplier): CompletableFuture<Void>`。文件名取自 `ChunkPos.getRegionX/Z`（右移 5），`RegionFile.getOffsetIndex` 用两个 `getRegionLocalX/Z`（低 5 位）计算槽号。
- 票据：`ServerChunkCache.<init>` 在偏移 144 绑定本维度的 `TicketStorage` 保存类型。编码先用 `packTickets(): List` 获取快照，再转换绝对列；读取先换算回局部列，再调用 `fromPacked(List): TicketStorage`。int 域保留原版 `chunk_pos` int 数组，超出 int 时以 `{x: long, z: long}` 表示。普通保存与 flush 都在调用线程编码快照，普通保存的文件写入异步，原版调用没有静止门。
- 结果：JDK 25 独立编译 171 个 Java 源文件；八个目标类的离线 Mixin 变换和 `fromPacked` 静态桥验证通过。临时数据从局部 `(9,4)` 命中绝对 `(32,-1)` 对应的 `r.1.-1.mca` 槽 992；远域 `(5000000009,-3999999996)` 反复替换一个 `.g2c` 文件，缺失返回空，全部 NBT 元数据和 Y 往返正确。验证了两轴阈值、字节不匹配报错、旧 G2S1/G2S2 section 容器测试和 int/long 持久票据往返。默认自检实测 `[Frame] storage ok n=100 written=100 region=50 sidecar=50`，显式 `false` 无该日志。
- 范围与后续：普通列的 G2 双写已移除。G1S1 仍负责既有远 Y 窗口。完整区块读取使用 `.g2c`，既有 `.g2s` 缺少恢复完整区块所需的状态和元数据，未作迁移。只转换区块列键和 NBT 顶层 `xPos/zPos`，块实体、计划 tick、结构等嵌套坐标的跨帧重定位留在切帧前置工作中。Gradle 和游戏内验收待跑。

## B3a · 06：X/Z 同 tick 切帧的启用边界（`d8c92ef`，2026-12-01）

- 完成条件与预期：单人集成服务端、和平难度，该 level 只有房主一个实体，Y 偏移固定为 0。另有实体或旧帧工作时保持旧帧、累计 `deferred`、下一 tick 重试，连续第 101 次告警一次。静止时同 tick 依次迁移房主位置、包围盒和插值历史，三张 ChunkMap 表和 holder/chunk 身份，距离与票据索引，最后清理并计数光照、POI、方块与流体计划 tick。验收须包含 Gradle 编译和固定种子新世界的版本标记、推迟与切帧日志、三列键断言及保存重进。用户已确认 X/Z 地址适配实机累计 4000 次换算。本轮只查源码与本工作树的 26.3 Loom JAR（`hash.452767092-v2`）。
- 静止门字节码：`ChunkMap.pendingUnloads`、`unloadQueue`、`pendingGenerationTasks` 判空，`activeChunkWrites.get() == 0`，`worldgenTaskDispatcher.hasWork() == false`。`ChunkTaskDispatcher.hasWork()` 只检查调度器和优先队列，另查 `GenerationChunkHolder.task`、`futures`、`generationRefCount`、`generationSaveSyncFuture` 以及 `ChunkHolder.getSaveSyncFuture()`。`ServerLevel.getAllEntities()` 最终读 `LevelEntityGetterAdapter.visibleEntities`，还需查实体段及待回收/待加载状态，光照和 POI 也各有独立队列。
- 迁移字节码：`updatingChunkMap`、`visibleChunkMap`、`pendingUnloads` 均为 `Long2ObjectLinkedOpenHashMap`。两个身份字段为 `GenerationChunkHolder.pos` 与 `ChunkAccess.chunkPos`，均是 `protected final ChunkPos`，计划以 `@Shadow @Final @Mutable` 写入。`Entity.setPosRaw` 写 `position`、`blockPosition`、`chunkPosition` 后立即调用 `levelCallback.onMove()`，`Entity.setPos` 另重算包围盒。`DistanceManager.runAllUpdates` 还消费距离传播、holder future 更新及票据释放状态。`TicketStorage` 的两张表为 `tickets` 与 `deactivatedTickets`。迁移需同时维护相应派生索引。
- 运行时反例：`LevelChunk.getBlockEntity(BlockPos, EntityCreationType)` 直接查 `blockEntities` 与 `pendingBlockEntities`。`LevelChunk$BoundTickingBlockEntity.tick` 继续从块实体取 `getBlockPos()` 查询状态。例：绝对 X=160 的箱子在 X 原点加一段后应由局部 X=144 查询，单改 chunk/holder 身份会留下 X=160 的箱子键。箱子不参与 `getAllEntities()`，即使房主唯一且队列全部排空也会触发。B3a · 05 的顶层 NBT 转换也无法补齐这些键、块实体位置与结构数据。
- I/O 与后续生成反例：`SectionStorage.tryRead` 和 `writeChunk` 分别在偏移 18 和 51 将输入列直接交给 POI 的 `SimpleRegionStorage`。`EntityStorage.loadEntities` 在偏移 29 同样按输入列读实体文件。清缓存后仍会访问旧帧下的另一绝对列。`MaterialSystem.buildSurface` 在偏移 11、18、25 用 `ChunkAccess.getPos()` 的局部列取区块起点，现有绝对坐标适配作用于 `buildTerrain` worker。静止门只约束切换时已有的工作，后续 POI/实体加载及地表生成仍会使用错位的输入。存档重进也需明确房主位置的边界，`Entity.saveWithoutId` 写当前 `position()`，`MovingOriginStorage` 当前只持久化跟踪原点。
- 失败处理：选同 tick 回滚。进入写阶段前准备可恢复的旧状态，全部步骤和抽样通过后再发布运行时帧与 epoch。失败恢复旧状态后抛错。若恢复无法完成，需要明确禁止保存受影响的玩家与维度后才能启用。`MinecraftServer.runServer` 在崩溃后仍调用 `stopServer`，后者调用 `PlayerList.saveAll` 及 `saveAllChunks`，仅抛错会让半迁移状态进入保存路径。本轮未接入迁移或回滚。
- 自检与日志口径：在实际重键结果中抽最多 3 个 chunk，逐轴断言 `新局部键 + delta == 旧局部键`，失败异常带 epoch、delta 和新旧键。成功或失败均使用 `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C tickets=K lightCleared=L poiCleared=P ticksCleared=X deferred=D ok=true/false`。
- B3b：现有 `ClientPacketListenerFrameMixin` 记录后立即回 ACK，原版 `ServerGamePacketListenerImpl.handleMovePlayer` 继续读取包中的 X/Z。服务端按新帧发 chunk 后，客户端须在同一帧边界同步应用玩家位置、chunk 缓存及渲染，再回 ACK。用单轴跨段验证旧帧移动包与待发区块的处理。服务端坐标边界和失败恢复验证是启用条件。
- 结果：运行时帧保持零偏移，未接入切帧代码。未运行 Gradle 或启动游戏。

## B3a · 07：全量重标记的阻塞审计（`d8c92ef`，2026-12-01）

- 完成条件与预期证据：单人集成服、和平、实体段内只有房主。旧帧工作在途或任一数据预检未通过时，旧帧继续运行且 `deferred++`。全部可迁移时在同一 tick 完成 X/Z 重标记。验收需要 Gradle 编译，以及固定种子新世界的版本标记、推迟与切帧日志、三列与一个块实体的键断言、同列保存重进和故障注入回滚。共享状态核对使用本工作树的 26.3 Loom JAR（`hash.452767092-v2`）及 JDK 25 `javap -p -s -c`。
- 生成阻塞：`NoiseBasedChunkGenerator.lambda$buildTerrain$0` 在偏移 286 调用 `buildSurface`，因此地表已在捕获绝对原点的 worker 上。现有 `FarProjection` 上下文只是提供绝对值，`NoiseBasedChunkGenerator.chunkVolume` 仍用 `getMinBlockX/Z(): int` 构造 `DensityVolume(IIIIII)`。末地的 `EndIslandFunction$Sampler.sampleVolume` 从该 volume 读 int X/Z，`sampleValue` 于偏移 7、12 做整数除法，再把两个 int 交给 `getHeightValue`。该 sampler 不在可选 `WideSamplerPatch` 的目标中。绝对列 X=134217728 与 X=-134217728 的方块起点分别为 2147483648 与 -2147483648，转换到 int 均为 -2147483648。B3a · 05 的存档地址能区分二者，这条生成路径不能。在现有适配和密度栈约束下，按原定范围启用会把不同绝对列交给同一个末地采样输入。
- 地表调用：`MaterialSystem.buildSurface` 在偏移 11、18、25 读 chunk 列和两个 int 方块起点，随后把坐标交给 `BiomeManager.getBiome`（279）和 `MaterialRuleContext.updateXZ`（359）。其内部 `BlockColumn` 仍用位置读写原 chunk。现有 `MaterialSystemRealCoordsMixin` 依赖已退役的 `isEpochActive()`，因此 worker 携带绝对原点并未覆盖这些调用。生成恢复时需验证采样用的绝对输入和区块查询使用的局部坐标。
- 块实体与区块存档：`LevelChunk.getBlockEntity(BlockPos, EntityCreationType)` 在偏移 5、23 分别用 `BlockPos` 查 `blockEntities` 和取出 `pendingBlockEntities`，`tickersInLevel` 也用 `BlockPos` 作键，`BoundTickingBlockEntity.tick` 从 `BlockEntity.worldPosition` 经 getter 取位置查状态。按 `-delta * 16` 平移的还有子类型引用，例如 `TheEndGatewayBlockEntity.saveAdditional/loadAdditional` 序列化并读回 `exit_portal`。区块 NBT 还带结构起点、边界框与引用。B3a · 05 只转换顶层 `xPos/zPos`，需明确嵌套持久坐标及读回规则。
- POI 与实体：`SectionStorage` 有 `storage`、`loadedChunks`、`dirtyChunks`、`pendingLoads`，创建与解包时把 section 键捕获到脏回调。`PoiRecord.pack` 保存内部 `BlockPos` 和剩余票数。`tryRead/writeChunk` 分别在偏移 18、51 将列原样传给 region I/O。`EntitySectionStorage` 有 `sections` 和 `sectionIds`，`PersistentEntitySectionManager$Callback` 保存 `currentSectionKey`，`ChunkMap$TrackedEntity` 保存独立的 `lastSectionPos`。`EntityStorage.loadEntities/storeEntities` 需要绝对槽位并处理内部 `Position` 与实体坐标。房主的 `Pos` 另经 `PlayerDataStorage.save → saveWithoutId` 保存，现有原点文件只存跟踪原点。清理这些容器会丢掉未落盘内容，旧磁盘副本无法恢复最新状态。
- 计划 tick：`LevelChunk.getTicksForSerialization` 在偏移 9、17 对方块、流体两类容器调用 `LevelChunkTicks.pack(long)`，该方法同时取 `pendingTicks` 和 `tickQueue`。`SerializableChunkData.copyOf` 在偏移 467 打包并写入 `block_ticks` / `fluid_ticks`。两类都不能整表清空，磁盘可能缺最新条目，也可能还有已执行的历史条目。可丢的是一次执行机会。应保留条目、触发时间、优先级和顺序，平移条目位置并重键 `LevelTicks.allContainers`、`nextTickForContainer`，同时验证本 tick 的临时执行队列为空。
- 静止门依据：`ChunkMap.pendingUnloads/unloadQueue/pendingGenerationTasks` 为空，`activeChunkWrites.get() == 0`，`worldgenTaskDispatcher.hasWork() == false`。`GenerationChunkHolder.task` 为空、`futures` 中非空项已完成、`generationRefCount == 0`、`generationSaveSyncFuture` 与 `ChunkHolder.getSaveSyncFuture()` 已完成。还需确认光照与 POI I/O 没有旧帧工作，实体管理器无待卸载、`PENDING` 加载及 `loadingInbox`，并遍历实体段核对唯一对象为房主。
- 回滚、自检和同步：预检与旧状态快照先于写阶段，回滚恢复旧状态后才抛错。`MinecraftServer.runServer` 的异常路径调用 `stopServer`，后者在偏移 68、231 调用 `PlayerList.saveAll` 和 `saveAllChunks`。成功发布新帧前，从实际新索引抽样，逐轴检查三列 `新键 + delta == 旧键`，块实体按方块坐标检查 `新键 + 16 * delta == 旧键`。现有 Frame ACK 只确认收包，`ClientboundLevelChunkWithLightPacket` 用当前 chunk 键编码，`handlePlayerAction` 直接消费客户端包里的旧 `BlockPos`。服务端直接发布新帧缺少同步边界。目标日志为 `[Frame] switch epoch=N delta=(dx,0,dz) ms=T chunks=C be=B poi=P entities=E ticks=X deferred=D ok=true/false`。
- 结果：全量重标记暂停。本轮仅记录字节码证据，未接入静止门、迁移、回滚、自检或日志。未修改运行时代码、未清理数据、未运行 Gradle 或游戏。

## B3a · 08：按实施规格复核（`66a749d`，2026-12-01）

- 完成条件与预期：同 tick 完成 §2–§5 后发布 X/Z 新帧，失败时逆序恢复；成功后保存重进仍保留方块实体、POI 和计划 tick。共享状态：运行时帧固定为零，区块适配只换算顶层 `xPos/zPos`，帧 ACK 表示收包。静态核对使用本工作区的 26.3 Loom JAR（`hash.452767092-v2`）和 JDK 25 `javap -p -c`。
- 第 7 步保存边界：`SerializableChunkData.parse` 在偏移 193、217 调用 `SavedTick.filterTickListForChunk`。后者按 tick 的 `BlockPos` 打包列键并与读档区块键比较。例：绝对列 X=10，帧原点 X=1，方块 X=160 的 tick 迁移到局部 X=144。当前写入路径恢复顶层 X=10，嵌套 tick 仍以 X=144 保存。重进时运行时帧为零，解析按列 X=10 过滤并丢弃列 X=9 的 tick。停服保存和普通保存都可能走这条路径。
- 第 3、6 步关联边界：`ClientboundLevelChunkWithLightPacket(LevelChunk,...)` 在偏移 1–14 直接读取迁移后的区块键，`ServerGamePacketListenerImpl.handlePlayerAction` 在偏移 21 读取客户端位置，在 299 将其传入方块操作。现有客户端处理器只记录帧并回 ACK。`SectionStorage.tryRead/writeChunk` 仍用局部列请求 POI region，`lambda$unpackChunk$1` 绑定创建时的 section 键供脏回调使用。
- 最小解阻：在现有区块 I/O 边界随快照捕获帧，对嵌套持久坐标做双向转换，读档过滤前还原到读取帧。为 POI 提供独立 I/O 换算并重绑脏回调。发布前还需要一个让客户端区块缓存和入站坐标同时换帧的同步边界。验收用不同帧下的同一列往返，并注入迁移失败核对停服保存路径。
- 结果：保持暂停。本轮只更新本台账，未接入迁移、回滚、自检或切帧日志，未运行 Gradle 或游戏。

## B3a · 10：干净超平坦区域切帧

- 完成条件与预期：单人房主、超平坦、静止门通过后，同 tick 完成四步迁移。发布前对实际索引检查三列、一段、一票据的逐轴逆算；失败逆序恢复并抛错，旧帧与 epoch 保持原值。验收证据为 JDK 25 独立编译、Gradle 编译和用户后续实机日志。
- 共享状态：HEAD `66a749d`，既有未提交的存档适配与静止门继续保留。当前运行时帧为零，B1 客户端记录与 ACK 已接入。

- 实现：现有门控检查已加载区块的实时及待解包方块实体、POI 记录和脏列及待加载项，以及两类计划 tick 容器。房主跨列时，不满足门控或缺少自检样本则累计推迟。通过后先准备迁移和恢复数据，依次迁移房主、实体段、区块身份、票据。三列、一段、一票据的实际索引逆算通过后发布 X/Z 和 epoch。异常逐项逆序回滚后抛出，记录 `[Frame] switch` 结果。
- 26.3 字节码：`PersistentEntitySectionManager$Callback.onMove` 在偏移 17、66、90 使用缓存段键，130 更新它。`ChunkMap.move` 在 65 读取房主的 `lastSectionPos`。这两份同域字段与实体段一起换帧。剩余边界包括 `ServerChunkCache.getChunk` 在 69 读取旧键快取、`DistanceManager.inBlockTickingRange` 在 1 读取模拟传播索引，以及 `LevelTicks.schedule` 在 9 读取旧列注册。B3b 的 `ServerGamePacketListenerImpl.handlePlayerAction` 在 21 和 299 读取并使用客户端旧帧位置。
- 验证：JDK 25 编译器对三处变更源码和 `FrameCoordinates.java` 独立编译通过。临时离线夹具通过有符号 X/Z 偏移、负 Y 段键、列映射顺序和故障注入后的逆序恢复。Gradle 与游戏内验收待跑。实验路径默认关闭。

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

## B3a · 09（HEAD `66a749d`）

- 本轮完成条件：门控放行后，同 tick 迁移并在发布前自检。失败按逆序恢复；区块与 POI 写盘用绝对坐标，读档先还原到读取帧。预期固定 Y，保留计划 tick、方块实体及 POI 脏记录。
- 共享状态：运行时帧为零，现有区块地址适配与 B1 通道已接入。保留工作树原有的台账改动；不启动游戏、不运行 Gradle、不提交。

- 结果：存档转换和静止门检查已实现。JDK 25 对全部改动 Java 文件以 `--release 21 -proc:none` 编译通过。离线夹具用两个非零 X/Z 帧覆盖超出 int 的绝对方块坐标，经原版 SavedTick codec 和列过滤保留两类 tick，POI 位置经 BlockPos codec 恢复。夹具已清理。
- 26.3 javap：`SerializableChunkData.copyOf` 在 25 读取区块位置，在 310 读取方块实体 NBT，在 593 返回；`parse` 在 193、217 过滤 tick。`SectionStorage.tryRead` 在 18 调 region read，`writeChunk(ChunkPos)` 在 51 调 write；`getOrCreate` 49/54 和 `lambda$unpackChunk$1` 7/12 捕获段键并传给回调工厂。
- 暂停边界：九步迁移、逆序回滚、自检、切帧日志未接入。客户端区块缓存和服务端交互坐标仍需同步。区块包构造器在 1/9/14 直接取服务端区块 X/Z；`ServerGamePacketListenerImpl.handlePlayerAction` 在 21 取客户端 BlockPos，在 299 直接用于破坏方块。

## B3b · 01：客户端应用帧

- 实施前共享状态（HEAD `b5826e4`）：FrameChange 由服务端作为独立包发送，FrameAck 只记日志；客户端无已应用帧，旧区块仍用旧键。仓库有用户的未跟踪提示文档。
- 预期：之前的包及其延迟光照仅在旧帧执行，之后的包保留在同一 FIFO；缓存按 X/Z 平移，已有可见区块保留，旧网格任务隔离；应用失败时记录并抛错，不发送 ACK。
- 26.3 ABI：`Minecraft.runTick(Z)V` 在偏移 124 清理客户端包队列，先于偏移 258 的客户端 tick。`PacketProcessor.processQueuedPackets()V` 在 23/31 依次取包/处理。`ClientLevel.entitiesForRendering()` 走实体 getter 的 `getAll()`；`unload(LevelChunk)` 与 `onChunkLoaded(ChunkPos)` 重建列的实体 tick 状态。`ClientChunkCache` 使用 `updateViewCenter(II)V`、`Storage.getIndex(II)I` 和 `Storage.replace(ILnet/minecraft/world/level/chunk/LevelChunk;)V`。
- 渲染：`resetLevelRenderData()` 依次调用 `ViewArea.releaseAllBuffers()`、dispatcher `dispose()` 和 graph `waitAndReset(null)`。新 dispatcher 注册带代数检查的网格回调，旧 worker 的迟到回调不进入新图。`LevelExtractor.allChanged()` 重置提取器，正常渲染路径构建 `ViewArea` 并以 `repositionCamera(SectionPos)` 对齐；网格编译随后异步完成。
- 离线验收：两份本机 26.3 Loom JAR（hash.452767092-v2）的七个变更类均通过 JDK 25 `javac --release 21 -proc:none`。临时槽位探针使用真实 `Storage.inRange/getIndex`，分别检查 ±X、±Z 及两轴组合，共 1125 列/份，槽位唯一、绝对列往返一致且 Y 不变。探针移除。Gradle、运行时 Mixin 注入、光照与 GPU 重建仍需验收。
- 余项：ACK 在服务端仅记日志。客户端 FIFO 以服务端发送的独立 FrameChange 为界，标记后误发的旧域服务端数据没有 epoch 可辨认，切帧通知前已发出的客户端移动包也无法撤回。含块实体的有效缓存列会在发布客户端帧前失败退出。

## B3b · 02：切帧光照与可见列重发

- 完成条件与预期：固定种子新超平坦世界，记录运行版本标记及固定绝对坐标的切帧前后光照。服务端同一绝对列的光照保持一致，帧标记后同 tick 发出已发送且仍可发送的可见列完整区块包。两个现有开关都开启时生效。离线验收为 26.3 javap 与编译，实机验收为日志顺序、暗区与日光燃烧行为。
- 共享状态（HEAD 2291458）：holder 和列坐标已迁移，服务端光照段和天光列索引仍在旧帧。客户端重建缓存时逐段复制已有光照。26.3 以追踪视图和待发集合推导已发送状态，普通追踪差分只处理进出视图的列。
- 实现：在光照执行器空闲时，将服务端两层光照索引和天光列元数据纳入原有切帧事务，同时平移玩家追踪视图和待发键。帧标记之后同 tick 对已发送且可发送的可见列发完整 chunk+light 包，原版继续处理待发列。
- 离线证据：两份 26.3 Loom JAR 上三份变更 Java 源文件通过 JDK 25 编译。离线夹具以 (dx,dz)=(1,-1) 迁移两个共享新旧键的列，天光/方块光分别为 7/1 与 8/2，迁移前后服务端查询与 26.3 光照包字节一致，回滚恢复。夹具仅供验证，已清理。
- 实机验收仍待进行：确认同一 epoch 的 `[Frame] send` 和 `[Frame] resend epoch=N chunks=C` 顺序、客户端应用及日光行为。

## B3b · 03：窗口半径、切帧滞回与重发预算

- 完成条件与预期：视距 12 时半径为 16，视距变化后下一 tick 重建窗口。任一适用轴偏离原点超过 2 段才切帧，原点一次对齐玩家当前段。每 tick 最多重发 8 列，日志可追踪待发数量。验收证据为 26.3 ABI、编译和实机日志。Gradle 与实机由用户验收。
- 修改前共享状态：HEAD `322bed6`，受跟踪文件无本地改动。普通路径的窗口为半径 8 的 section 球；超平坦运行时帧按 X/Z 切换，无独立列票据窗口。切换后同 tick 重发所有已发送可见列。
- 实现：每 tick 根据服务端视距取 `max(8, viewDistance + 4)`；半径变化时释放旧窗口列票据并重建窗口。窗口跟踪按 X/Y/Z、超平坦运行时帧按 X/Z 应用两段滞回。选用 8 列/tick 的补发预算，续切时平移、筛选并优先保留旧队列，发送时重新核对追踪与区块可用性。
- 字节码：26.3 的 `PlayerList.getViewDistance()I` 提供服务端视距。`ChunkMap.isChunkTracked` 在偏移 6 检查追踪视图，在偏移 26 排除原版待发列。`getChunkToSend(J)` 提供可发区块。两份 26.3 Loom JAR 上改动类均通过 JDK 25 `javac --release 21 -proc:none`，现有 `MovingOriginTest` 通过。
- 实机验收：先核对运行版本；视距 12 时日志预期 `radius=16`，同轴偏离 2 段不切、达到 3 段后静止门放行即切。每条补发日志的 `chunks` 不超过 8，队列无新增时 `resendRemaining` 降至 0。高速飞行体感和视野边角覆盖待实机检查。

## B3b · 04：高速飞行切帧连续性

- 共享状态：HEAD `f18a3cd`，已有客户端替换缓存路径、服务端平移视图和每 tick 八列补发；工作区有既存未跟踪提示文档。
- 完成条件与预期：现有缓存、槽位数组与可迁移区块保持身份，客户端与服务端追踪中心使用同一坐标帧；切帧把全部已追踪列入队，跨 tick 按时间预算消化。验收证据为 26.3 字节码、离线编译，以及用户在版本标记确认后进行的高速飞行日志与已加载列数记录。本轮无游戏运行。
- 26.3 证据：`ClientChunkCache$Storage.getIndex(II)` @0–22 以 floorMod 计算环槽。`Storage.replace` @13–40 会卸载旧对象，切帧改为直接写槽。`ChunkMap.move` @91–119 比较 section/ignore 状态后可跳过 @191–193 的更新。`updateChunkTracking` @54–61 调用 `applyChunkTrackingView`，其中 @89–109 对同帧视图取差集并保存。
- 离线结果：两份 26.3 Loom JAR 上五个变更类通过 JDK 25 独立编译。环槽公式检查 16788 个目标槽，覆盖正负 X/Z 和跨环位移。Gradle 和实机待验。服务器补发日志的 `clientChunks` 是同服同维度最近一次客户端采样，尚无样本时为 -1。
- 预期实机证据：正常迁移 `discarded=0`，重叠列保留。若没有下一次切帧且仍追踪的列变为可发送，`remaining` 降至 0。另记录持续飞行时 `clientChunks` 是否稳定。

## 门槛① · 客户端重键与切帧计时

- 完成条件：客户端先快照、再清空全部槽位、最后按新键回填；同一引用只保留一次，未迁移列需登记补发。静止切帧应记录客户端 `dropped=0` 和服务端四段耗时之和，补发单独计时。验收证据为编译及固定种子新世界中的版本标记和两条切帧日志。
- 共享状态（HEAD `1135443`）：客户端在 FrameChange 包边界重键，服务端按 epoch 管理跟踪列补发，每 tick 按预算排队发送。工作区已有未跟踪的提示文档。
- 状态：**paused**。三个变更类在两份 26.3 Loom JAR 上通过 JDK 25 独立编译。重启条件：用户运行 Gradle，并在固定种子新世界静止触发切帧，按同一 epoch 核对耗时与 `dropped=0`。

## 门槛② · 补发收敛与传送切帧

- 状态：**paused**。边界为补发实现、传送确认屏障与两端 Y 断言。重启条件为用户运行 Gradle，并提交固定种子超平坦新世界的完整传送命令和前后 Y 值。门槛①保持暂停。本轮从 HEAD `91a692a` 开始，工作树仅有既存未跟踪提示文档。共享状态：补发队列由服务端线程独占，旧帧待确认传送坐标保存在房主连接中。
- 完成条件：停止新增后，失踪列立即丢弃，仍追踪但无法发送的列第三次尝试后退出，日志按数量变化输出；积压满 10 秒仅告警一次。传送确认先于切帧，服务端发布帧前和客户端应用帧后逐次断言房主 Y 值不变。
- 验收证据：离线检查 26.3 传送调用及编译；用户运行 Gradle，并在固定种子超平坦新世界记录运行版本、完整 /tp 命令、玩家 Y、同 epoch 切帧和补发归零日志。

- 离线结果：两份 26.3 Loom JAR 上三处 Java 改动通过 JDK 25 `javac --release 21 -proc:none`。临时夹具检查补发成功、失踪丢弃、第三次失败丢弃、跨帧保留次数、无变化静默、10 秒单次告警和归零，均通过。
- 传送路径：26.3 `TeleportCommand.performTeleport` @187 调用带维度参数的重载。Y 在相对传送时使用原版减法，运行时切帧的 Y 原点为 0。原版 `handleAcceptTeleportPacket` @106 会重新应用切帧前缓存的目标，已通过等待确认消除该交错。实机报告的固定 Y 偏移仍需依据完整命令和实际 Y 值定位。

## 传送 · 01：命令目标坐标边界

- 状态：**paused**。边界为命令目标转换和服务端断言。重启条件为用户运行 Gradle，并用运行 JAR 版本标记、完整命令、目标日志和 F3 三轴值核对。共享状态为 HEAD `294f9f7`，受跟踪文件无改动。运行时切帧原点仅有 X/Z，Y 固定为 0。连接保存局部待确认位置，确认屏障先于切帧。
- 完成条件：数字目标使用目标维度的运行时帧，实体目标保留已有局部坐标。预期 `/tp 110 8 0` 解析为绝对 `(110.5,8,0.5)`，每个成功传送的玩家输出一条日志，三轴绝对误差均小于 `1e-6`。验收证据为 26.3 字节码、独立编译及用户的 Gradle 和实机日志。本轮不启动游戏。
- 离线结果：两份 26.3 Loom JAR 上 JDK 25 `javac --release 21 -proc:none` 均通过。`javap` 核对了位置分支的两个调用点、实体分支的一个调用点，以及 `performTeleport` @187 的维度重载。连接层沿用原版局部位置写入与发包，客户端切帧以旧帧到新帧的差量平移。
- 范围：覆盖 `/tp` / `/teleport` 的位置、实体及坐标朝向分支，和 `/execute … run tp` 的相同入口。相对坐标基于命令源位置，`execute positioned` 自身的坐标解析不在此边界。旁观者传送包只含实体标识，末地和重生是独立路径，出生点设置不移动当前玩家。
- 当前源码可解释未减目标帧的 X/Z 原点，Y 原点固定为 0，尚无证据将实机 Y=8000 归因于二次原点换算。

## B3b · 05：切帧重发失败与距离传播

- 状态：**paused**。边界为距离状态迁移、失败诊断与滞回；重启条件为用户运行 Gradle，并在带 `repair=distance-v1` 标记的固定种子新超平坦世界复测飞行。共享状态为 HEAD `b27cb08`，受跟踪文件无改动，保留既有未跟踪文件。切帧事务重键 holder、票据和玩家列，但距离图仍持旧键。重发在服务端线程执行。
- 完成条件与预期：距离缓存、待传播层级与队列按同一列差迁移，原优先级、队内顺序和回滚状态保持一致。固定种子新超平坦世界中，切帧前可发的在追踪列在迁移后仍可发。同一列偶发失败时，按 epoch 比较切前、切后、重发字段，每帧最多五个失败列。独立验证 Java 编译、距离队列迁移及回滚、±4 不切且 ±5 越过阈值；Gradle 和带版本标记的实机飞行由用户验收。
- 26.3 字节码：`ChunkMap.getChunkToSend` 从 `visibleChunkMap` 查 holder，经 `sendSync.isDone()` 后读取 `tickingChunkFuture.getNow(UNLOADED_LEVEL_CHUNK)`。票据级别经 `ChunkHolder.updateFutures` 的 `BLOCK_TICKING` 门槛间接决定 ticking future，`wasAccessibleSinceLastSave` 是保存使用的历史标志。加载图从 updating holder 取级别并检查 `toDrop`，传播提交后通过 `chunksToUpdateFutures` 刷新 future。既有汇总日志只能确认 null，具体失败分支待实机采样。
- 实现：同一事务迁移玩家列、加载/模拟/自然生成/玩家票据图的 `computedLevels` 和优先级队列、距离缓存、玩家票据队列级别和待处理键，以及加载图依赖的 `toDrop`。已有 holder 和对象引用队列保留身份。静止门等待旧键票据回调排空。失败日志以新帧键关联切帧前后快照，每 epoch 仅输出前五个不同失败列。滞回为大于 4 段，保留 `delta`。
- 离线验收：本地 26.3 Loom JAR 上三处源码通过 JDK 25 `javac --release 21 -proc:none`。临时夹具使用原版传播图核对跨零位移、重叠键、优先级、同级 FIFO 和回滚，覆盖三轴 ±4／±5 边界。夹具已清理。Gradle、实机掉列及门控推迟量待验收。

## B3a · 12：全实体切帧

- 状态：**paused**。边界为服务端已加载实体事务及推迟日志。重启条件：用户运行 Gradle，并在带 `repair=entities-v1` 标记的固定种子新世界复核切帧。。共享状态为 HEAD `8557f70`，受跟踪文件无本地改动。已有未跟踪提示文档和离线夹具。实体段、追踪索引及切帧事务由服务端线程管理。用户报告正常地形行进 500 格期间切帧 0 次。
- 完成条件与预期：遍历全部已加载实体段，按同一 X/Z 差值迁移实体、索引和插值，保留乘骑引用。发布前抽查房主及一个非房主（若存在），失败逆序恢复。门控每 100 个服务端 tick 汇总推迟原因。验收证据为本地 26.3 ABI 和独立编译，以及后续用户在固定种子新世界记录版本、固定绝对坐标、地形基线和切帧日志。
- 实现：遍历实体段，包括未 tick 和不可见实体。平移位置、碰撞盒、插值目标与历史、段键、回调键和实体追踪基准。按实体 ID 索引的映射保留原条目。既有事务在位置、段键或乘骑关系断言失败时逐项逆序回滚。
- 门控：拆分区块卸载、生成、写入等原因。传送待确认、跨维度玩家及旧帧实体加载待处理时推迟。每 100 个服务端 tick 输出各原因的区间计数和本维度累计总数。
- 离线结果：三个变更类在两份本机 26.3 Loom JAR 上通过 JDK 25 `javac --release 21 -proc:none`；核对实体段回调、追踪和插值反射字段。Gradle、游戏内断言、连续切帧及实体存档重载仍待验收。本轮限于已加载实体及其运行时索引。

## 切帧性能与列吞吐 · 01

- **paused**。边界：实现、构建、覆盖安装和离线验收已完成。重启条件：使用 `perf=frame-budget-v1` 启动种子 1729 的全新普通地形世界，固定飞行路线、视距与速度，先记录零帧地形指纹，再采集首帧及稳态分段计时、加载前沿、列补发积压和 defer 原因。完成条件为首帧 <40 ms，后续 <20 ms，全速飞行进入的列在客户端已经加载。
- 共享基线 HEAD `9c9ab92`，2601 列。旧包首帧 274.31 ms、后续样本 88.46 ms，累计 `droppedUnsendable=34`。日志样本在切帧前后可发送，补发时仍在追踪视野内，但票据等级从 31 降到 33–37，`sendSync:done,ticking:unloaded`。原版发送要求 ticking chunk，追踪谓词只检查视野及原版 pending 标记。移除三次失败后丢弃，等待就绪并保留轮转，移出视野或进入原版发送队列时从补发队列移除。
- POI 保留记录身份，切帧更新记录坐标、列键和距离图状态。类型哈希索引延迟到查询或修改时重建。待读 future 保持身份，解包时按读取帧和当前帧换算。距离图在 tick、加载和脏写时都会消耗有效状态，保留其已传播距离和待处理优先级，只迁移键。光照用原生键表重键，保留 `DataLayer` 与底层数组身份，迁移 section 状态和天空光顶部索引。实体段遍历同时迁移发送跟踪状态并校验覆盖。
- 窗口票据新增请求从 8 列变为 3 ms 或 32 列，补发从已有的 2 ms 调整为 3 ms 或 32 次发送。时间在操作之间检查。普通切帧分支由原版玩家区块调度加载，窗口票据预算只影响显式窗口加载分支。旧实机日志中 `ticketDispatcher` 多次主导 defer，实机需要复核生成与发送吞吐。
- 验收探针位于仓库外。26.3 fork 上 Fabric 加载构建 JAR，POI、待读换算、回滚与两个光照层键及数据身份共 17 项断言通过。补发逻辑夹具 5 项断言通过，覆盖持续等待、跨帧保留、恢复发送、过期和 32 列上限。结构夹具 25 项断言通过，Beardifier 指纹 `bec45f75`。独立光照夹具以 2601 列、每列 26 段、4 张数据表计，首轮 269.29 → 51.76 ms，后 19 轮中位数 98.08 → 18.99 ms。该结果只反映合成表重键。
- `gradlew.bat :mod:build` 成功。新版 JAR 已覆盖目标游戏目录，构建和安装的 SHA-256 均为 `3367f17828ff59fb3db8456d8db621d32c28371f80d54082ada458886fe790ea`。端到端时延、满速飞行和近域整列指纹待实机验收。

## 零帧存档与加载界面 01

- 起点 HEAD 777f738，安装件 SHA-256 50232B3DC974061A751D02310B4F4C439765F008F712CD86E9DBFD675B676FE4，已有未跟踪文件保留。
- 验收预期：零帧 region 读写在坐标适配及 NBT 重写之前走原版路径，非零帧保留换算。固定种子 1729 各开新世界、零帧、(50, -29) 高度 63，从关服首条 Saving chunks 到全部维度保存完成，目标 1 秒内。加载界面存在 ClientLevel 时也跳过渲染平移。构建成功、核对安装件及运行标记、中文提交。
- 01A **closed**（实现与轻载无界面验收）。同一 26.3 fork、种子 1729、视距与模拟距离 4、零帧、串行生成，分别新建世界。固定点 (50, -29) 高度均 63，关服产出 region 文件。首条关服 Saving chunks 到 RCON 监听退出的轮询计时为基线 0.603 秒、候选 0.651 秒，均低于 1 秒，未复现重载实机耗时。候选运行标记 `save=zero-frame-v1`，JAR SHA-256 `f9593f0935b914673647d260fdcf54fd0097f36cfcf81b3eb1ee919a4059f195`。超远列沿用现有 sidecar 路由和格式，零帧不做坐标换算。
- 01B **paused**（实现、构建和安装完成，图形验收待做）。预期在 ClientLevel 为空或进入加载、创建、进度界面时跳过平移。检查 26.3 当前界面和加载覆盖层的类名，检查构建产物；画面验收为新建和重进世界时进度界面显示正常。
- 01B 类名探针已用最终 JAR 核对 10 个 fork 界面/覆盖层类，覆盖加载、进度、创建、连接和普通界面。同时验证 XYZ 零帧、零帧 NBT 对象不复制、非零帧坐标往返。客户端以 `minecraft.gui.screen()` 和 `minecraft.gui.overlay()` 读取当前界面，按类名及父类名拦截平移。暂停边界是图形显示，恢复条件是在此安装件上实测新建与重进世界的进度画面。
- JDK 25 `gradlew.bat --offline :mod:build` 成功。覆盖安装到 `26.3-A FarLands/mods/farlands-g1-mod-1.0.3.jar`，与构建件同为 SHA-256 `C6D76C4AEA87ABD5743ABBFF3C66C0012E8E45E5CC7AEAD3C9FDA1C90E7FFB2A`。安装件副本按 01A 相同参数新建零帧世界，运行标记命中、固定点高度 63、关服写出 region，耗时 0.587 秒。

## 坐标宽化 · 67（closed）

- **closed**。绝对区块、绝对方块、绝对区段坐标全链路 `BigInteger`；运行期局部坐标保持 `int`。region 与 sidecar 按 `BigInteger` 选路，sidecar 用 `scalarwide` 的 `WideChunkPos`；越界结构列走 `BigInteger` 宽键旁路；结构起点存档新增 `FarlandsChunkX/Z`（大端补码字节数组）与 `FarlandsLocalChunk`，旧存档回退窄字段。
- 验收：超 2^63 正负坐标精确往返；低 64 位相同的两个远列独立写读；结构存档 17 项夹具断言；零帧存档移除新增标签后与基线逐字节一致。
- 已知边界：非零帧下 `ChunkX/Z` 写绝对列（旧版写局部列），旧版读取这类存档会串位；由支持新增标签的版本读取。
- 下一步：`docs/PRECISION-SAMPLING.md`（格点哈希 + BigInteger 采样）。

## 远距传送 · 68

- **closed**。本轮按 `docs/TASK.md` 验收空帧路径，五项均通过。开工时工作树只有用户预置的清单及本段基线改动。共享状态为目标维度的票据、区块与实体索引、POI、光照和 I/O worker。现装 mod 和实际 fork 与下列基线哈希一致。
- 基线 `45ee46f`，26.3-A，固定种子 1729，全新世界，串行地形生成，视距和模拟距离均为 4。`baseline-06` 确认 `tp-far-v1` 和 `a2-v1 parallel=false`，从零帧出生区执行控制台命令。入队 `0.052 s`，旧帧卸载开始 `0.714 s`，服务端落点 `1.827 s`，传送确认 `2.536 s`，目的列下发 `2.548 s`，首次有效移动 `2.550 s`。绝对目标为原版居中后的 `(2147483600.5,70,0.5)`，落点三轴误差均为 0。同世界回零帧后可移动，回程约 `5.028 s`。先等生成、票据调度和写入静止约 `2.809 s`，再经过旧帧卸载到落点 `2.154 s`，落点至可移动 `0.065 s`。该数据采用内存连接和真实服务端移动处理，未包含实际客户端应用帧及渲染。
- `audit-03` 直接调用现有切帧事务，`delta=(134217725,0,0)`。`ent=25.82 ms`，`maps=8.58 ms`，`FrameStructureGeometry` 的接合点 int 加法溢出后在 `34.40 ms` 报 `ok=false`，原点和玩家位置校验保持原值，发布回调未调用。实测 `SectionPos` 横轴 28 位，旧区段 `-4` 移到 `-134217729` 后会解成 `134217727`。`BlockPos` 会话键能往返较远 int 坐标，仍受 int 坐标域约束。样本两端无法同时位于 ±30,000,000 方块的运行域。
- `seam-01` 使用任务指定参数，输出 `testgen-seam-v3` 和 `done chunks=5 pathInterp=41`，五列地表均为 Y=62，退出码 0。JDK 25 `gradlew.bat --offline :mod:build` 成功。基线构建件与现装 mod 的 SHA-256 同为 `E1BC6D6A1D9F167BC649D8FC914444C42FF04277D1654A922317D43C3CDBF7CD`，测试和现装 fork 同为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。
- `baseline-06` 和 `audit-03` 的 `FrameProbe` 为临时探针，源码、JAR 和日志保存在 `%TEMP%/g1-fartp-68`。`seam-01` 使用现有接缝探针。测试目录存档已刷新。两套探针保留在临时目录。
- 68.1 仅加测量，去程外部 2.530 秒，进程内 2.475 秒，回程 6.407 秒。两个方向卸载分别提交 1085 / 1076 列，跳过 140 / 149 列，保存提交耗时 60.7 / 47.8 ms。运行标记为 `tp68-v1`，两程落点和移动通过并刷新停服。
- 68.2 唯一变量为远距空帧门控不再等待已提交的区块写回，预期落点提前。去程外部 2.043 秒（进程内 1.970），回程 4.753 秒（进程内 4.750）。去程进程内落点 0.964 秒，余下 1.004 秒主要为目的列下发。
- 68.3 唯一变量为绝对地址目的区预取，预期回程命中已有存档且缩短落点至下发；当目的列从未生成时只预取出空结果。去程外部 2.165 秒（进程内 2.122），回程约 3.141 秒（进程内 3.138）；回程落点至下发降至 40 ms。两程坐标准确，源区出生位置由 vanilla 选择，零帧固定地表为 Y=63。
- 68.4 运行前预期：唯一变量为把旧帧撤票起点移到玩家与脚下区块可用时，仍等待旧帧的生成、卸载、POI 与光照全部收敛才发布。预期缩短入队到卸载，保留原版异步卸载和保存。
- 68.4 首次早撤票在 35 秒内未发布，主区块表、票据、卸载表和实体表均已空，探针最后以存档命令取消请求，仍在原帧并正常停服。该次不计为通过。
- 68.5 唯一变量为拆开门控日志，预期确定 68.4 的具体卡点。两次复测分别为去程 1.480 / 1.461 秒，并观察到两程成功；第一次回程 1.607 秒。构建曾在 Windows 临时目录清理报 `DirectoryNotEmptyException`，原样重试通过，失败件未用于运行。
- 68.6 运行前预期：唯一变量为在新帧建立短时目标票据，让目标 3×3 列先达到 FULL 再加入玩家；预计首列只依赖中心附近的生成，日志新增 ready。原版区块循环仍负责目标 I/O 与生成。
- 68.6 目标 3×3 就绪后再落点实测去程 1.195 秒、回程 1.335 秒，去程进程内 ready 1.080 秒、落点 1.090 秒、下发 1.125 秒。
- 68.7 由原版玩家票据跟踪器撤除 PLAYER_LOADING，并围绕发布清理旧局部缓存和预取生命周期。在 68.4 中途发给已摘除玩家的临时近传送也暴露了竞态，现拒绝此类二次请求。首测两程 1.092 / 1.188 秒，重复跑图约 1.000 / 1.470 秒。首次补充脏列验证在绝对列 (0,0) 与 (134217725,0) 写不同标记，回程读回金块，flush 后核对两个不同 region 文件的原始 NBT 均含对应标记。
- 68.10 最终候选增加保存待完成计数及摘除期间的玩家保存坐标保护。固定种子和目标沿用基线，vanilla 出生散布使初始玩家位置在各次全新世界间变化。下列部署证据采用普通性能跑图，写标记和回滚另测。
- 68.10 无界面性能验收：控制台输入至首次有效移动去程 **1.042 s**（基线 2.550 s），回程 **1.186 s**（基线 5.028 s）。去程外部累计入队/卸载/发布/落点/下发分别为 0.064 / 0.083 / 0.399 / 1.011 / 1.039 s。两程均使用真实服务端移动处理并通过绝对坐标三轴零误差校验。去程发布至目的区 FULL 约 0.606 s，落点到下发约 0.028 s。无图形渲染。
- 68.10 进程内原始证据（毫秒）：
  - 去程 `[Tp68] enqueue=1.4349 unloadStart=20.541 frameReady=336.6182 ready=942.8756 landed=948.8449 sent=977.177 firstMove=978.97 total=979.1318 ok=true`
  - 回程 `[Tp68] enqueue=0.0677 unloadStart=1.0407 frameReady=188.9509 ready=1151.4264 landed=1154.656 sent=1182.4751 firstMove=1183.3813 total=1183.7191 ok=true`
  - 去程 `[Tp68] save dirty=1141 skipped=84 ms=83.7344 pending=1115`。回程 `[Tp68] save dirty=722 skipped=89 ms=15.8025 pending=707`。计时从命令在服务端执行开始。pending 是发布前仍未完成的区块写入数。
- 68.11 最终候选新世界加写标记后，去程 0.977 s、回程 1.233 s。零帧回程读回金块，flush 停服后绝对列 (0,0) 与 (134217725,0) 对应的磁盘 NBT 分别含金块与钻石块。两列的 NBT SHA-256 为 `5e6e8ca07fd1a40009cd3bd398afd758dcfe55e7a9cd4042d8ebc2ebf3bb32f2` 和 `2ef47d567ce3648a37ee61f13020c1140aa7ad67fbc7e540a4eee9bf1c154241`。
- 68.12 旧帧卸载中主动 flush，探针输出 `ROLLBACK origin=zero positionUnchanged=true playerRegistered=true`。随后刷新和停服成功。
- 68.13 JDK 25 `gradlew.bat --offline :mod:build` 成功，`frameCoordinateCheck` 通过。覆盖安装 26.3-A FarLands，构建件、性能测试件和安装件 SHA-256 均为 `97CCAFBA85108655F849B1BAA08FD271394F57A48BBCA80E2AAB2AD2933AAC00`，fork 为 `EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371`。旧 mod 原地备份为 `farlands-g1-mod-1.0.3.jar.before-tp68-45ee46f`。用安装件跑 `testgen-seam-v3`，5 个 FULL 列、41 次插值、四条边界最大差为 0，正常停服。无界面探针、运行日志、构建与安装记录保存在 `%TEMP%/g1-fartp-68`。
