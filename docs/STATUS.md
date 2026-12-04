# 战线状态账本（唯一来源）

> 规则见 `AGENTS.md` R11：每条战线只能是 **closed / paused / in progress** 之一；
> 状态变更与代码同一次提交；探针/调试渲染不是交付物。

更新：2026-12-02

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

## 远 TP 切帧等待 · 18

- **closed**。TP 等待计数已通过实机验收。基线 957749e，17 保持暂停。在 24/20 实机日志中命中 chunk-timing-v1，TP 入队 9.27 秒后被暂停存档取消，staged=false。常规切帧记录包含 genTasks、writes 和 ticketDispatcher。
- 18.1 预期：只加 TP 请求自身的首个阻塞条件计数。固定种子 12345 新世界，24/20，固定路线飞行后向固定远坐标 TP。预期在等待期间和结束等待时记录 tp-gate-v1，保持切帧、存档及取消行为。验收需构建通过及实机取得等待和结尾记录。

- 18.1 实测：离线构建通过。种子 1729，远帧 [134217727,0,0]，3×3 完成 9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，loadColumns=false，正常停服。26.3 A 已部署并校验构建件。服务端冒烟未触发 TP。

- 18.2 实测：26.3 A，24/20 飞行后远 TP 到 (1200000000.5,100,0.5)，命中 tp-gate-v1。入队后 20.42 秒开始准备，约 23 秒完成传送。首阻塞条件累计 genTasks=156、writes=150、ticketDispatcher=102，计数仅包含每 tick 首项。02:42:40 客户端已加载 224 块。

## 客户端区块慢帧采样 · 17

- **paused**。边界为计时版构建、服务端冒烟与客户端部署。恢复条件为开始区块交付分段测量。干净基线 dc17a97，16 暂停。只测量，保留发送、生成及上传调度。每两秒汇总客户端已加载、区块包应用耗时、网格编译队列、上传方法的 CPU 耗时和最慢帧内的对应耗时。客户端候选默认采样，可用 farlands.client.chunkTiming=false 关闭。
- 17.1 预期：JDK 25 离线构建通过。固定种子和远帧的独立服务端冒烟仍完成 9 FULL 并关闭预加载。图形客户端 24/20 固定路线应能输出 chunk-timing-v1 及慢帧数据，之后才能判断上传预算是否值得做。

- 17.1 实测：离线构建通过。沙箱阻止 Netty 回环，服务端未生成。
- 17.2 实测：允许回环后，种子 1729，远帧 [134217727,0,0]，3×3 完成 9 FULL，49 次插值，中心 Y=62，gridHash=baedd782，loadColumns=false，正常停服。计时版已部署，SHA256=758F8B75F71BBBCD669106159D231BAEB5124AC2B95A7E487C56D0F1048CA9A9。待客户端验证注入和采样。

## 登录后再放行方向预加载 · 16

- **paused**。边界为登录门槛实现、离线构建和服务端冒烟。恢复条件为其他优化叠完后重新立项，再在固定路线的新世界验证。基线 d32bb73，15 复现与回退保持暂停。24/20、并行上限 2 的新世界实机中，预加载开启组登录约 20 秒仍 25 块，强制关闭组约 15 秒 499 块。世界与起点未完全配对，结论限于本次对照。
- 16.1 预期：重用 9de70c1 的运行入口，只加登录门槛。等待期间不投递外围预加载，要求原版追踪的近处区块可发送，并有足够的本地客户端收块样本；放行一次后恢复原预加载策略。独立服务端冒烟应仍为固定远帧 9 FULL。客户端 24/20 固定种子 12345 新世界验收：先捕获等待、后捕获放行，登录后首批补块不出现此前的 25 块长平台，再测飞行。

- 16.1 实测：JDK 25 离线构建通过，远帧冒烟命中 prefetchLoginGate=v1，完成 9 FULL、49 次插值、中心 Y=62，指纹与先前 3×3 基线相同，正常保存停服。门槛运行仅适用单人房主，服务端冒烟未执行此路径。

- 16.2 客户端门槛于 01:22:17 放行，tracked=49、sendable=49、clientChunks=49。用户报告效果依然极差，决定暂停方向预加载，后续优化完成后再评估。预期本轮在代码内固定停用预加载，保留切帧及并行设置。服务端使用旧 JVM true 参数仍应显示 loadColumns=false，正常生成及退出。实机日志位于 build/inflight-experiment/16.2-client-gate-regression.log。

- 16.3 实测：JDK 25 离线构建通过，带旧 JVM true 参数仍记录 loadColumns=false，远帧 9 FULL、49 次插值、中心 Y=62、指纹与前一轮一致，正常停服。方向预加载保留实现并暂停，切帧入口保留。

## 恢复移动原点与方向预加载 tick · 15

- **paused**。边界为恢复 tick 入口、验证实际注入与服务端冒烟。恢复条件为固定种子 24/20 图形客户端持续飞行，核对房主 [Load] driver=tick-v2、采样、切帧与前方余量。干净基线 bd77a71。用户反馈 16/12 毫无压力，24/20 可玩、加载稍慢，持续飞行可追上边缘。客户端日志核实同一次会话先后采用 16/12 与 24/20，并行开启且在途上限 2。会话缺少 [Load] 记录，源码及 3705c49 差异确认 tick 注解从移动原点入口移到了健康度采样，原方法无调用者。14 配置入口验收关闭；24/20 持续飞行仍待测。
- 15.1 预期：恢复原移动原点入口，在健康度采样之后调用一次，保留原单人房主/非公开判断。添加 loadDriver=tick-v2 运行标记和房主实际进入预加载路径的一次性日志。离线构建后用独立的固定种子新世界核对注入、标记、远帧生成与正常保存。服务端冒烟不能验收单人切帧。

- 15.1 实测：JDK 25 离线构建通过。运行导出的 ServerLevel 字节码显示 tick 调用采样注入，采样尾部调用移动原点入口一次。独立新世界三维度均命中 loadDriver=tick-v2，远帧 9 FULL、49 次插值，中心 Y=62，保存停服。服务端无单人房主，未实测方向预加载或切帧。日志见 build/inflight-experiment/15.1-restored-tick。

- 15.2 客户端回退：日志确认主世界执行 [Load] driver=tick-v2，并行上限 2。用户报告进入与保存显著变慢，进入后仅零星区块出现。日志显示退出时完成保存并停止，尚无分段证据可归因。恢复安装模组 bd77a71，SHA-256 AB18472E518E7C9379ACC9B61DA73EE90EA168C395C61315A8A7859D5F547561，保留 24/20 和并行上限 2。测试分支撤回运行入口修改，15 保持暂停，恢复条件为在单人隔离新世界测量投递、首次可玩区块及保存队列后再分别启用入口组成部分。日志在 build/inflight-experiment/15.2-client-regression-20261203-163821.log。

## 实例并行设置 · 14

- **paused**。边界为实例配置和 JVM 覆盖通过服务端验收；恢复条件为确认 16/12 客户端日志实际显示 parallel=true，并复跑同路线。基线为干净的 1d5bc6a。客户端 16/12 的日志显示 parallel=false，用户报告可疾跑但余量很小。13 保持暂停。
- 14.1 验收预期：只增加实例全局配置入口，保留 JVM 参数优先。相同 26.3-A fork，新种子 1729 世界、远帧 (134217727,0,0)、固定 3×3 FULL。仅以实例文件开启并行、上限 2，应输出 a2-v2 parallel=true maxBatches=2、完成 9 FULL、正常停服。相同配置下显式 JVM false 应覆盖实例设置。

- 14.1 实测：JDK 25 离线构建通过。全局配置单独开启时日志显示 parallel=true maxBatches=2；相同文件配合 JVM 显式 false 显示 parallel=false。两次 9 FULL、49 次插值、中心 Y=62、网格和中心指纹一致，正常停服。日志在 build/inflight-experiment/14.3-*。

## 并行生成派发背压 · 13

- **paused**。边界为可选并行派发限额、构建和服务端三组对照。恢复条件为出现可复现的并发队列争用或安排实机多轮帧时间对照。基线为干净的 d5b7421，配套安装件已核对。用户报告 12 视距及模拟距离下可跟上疾跑；日志确认运行时 worldgen parallel=false。尚无受控帧时间及补发开关对照，12 保持暂停。
- 13.1 预期：仅在已有 farlands.worldgen.parallel=true 路径限制派发在途数。队列满时保留原队列优先级，腾出一个名额后恢复派发。JDK 25 构建通过；同一 JAR、固定种子 1729、远帧 (134217727,0,0)、全新世界、7×7 FULL、每批八请求，仅比较 farlands.worldgen.maxBatches 取 1 和 4。预期两个设置都到达上限、出现恢复标记、完成 49 FULL 正常停服。性能和指纹只按本轮配置报告。实验默认关闭现有并行派发总开关。

- 13.2 对照预期：沿用同一构建、种子、坐标、全新世界及一批八请求，仅将已有并行派发总开关设为 false。应无饱和或恢复标记，仍完成 49 FULL，记录首块与批量耗时。

- 13.1/13.2 实测：JDK 25 离线构建通过，三个新世界均命中 a2-v2，完成 49 FULL、111 次插值、中心 Y=62、中心指纹一致并正常保存退出。关并行 2405.082 ms／20.374 块每秒，首块 1107.289 ms；并行上限 1 为 2721.349 ms／18.006 块每秒，首块 1367.972 ms；上限 4 为 3211.796 ms／15.256 块每秒，首块 1483.170 ms。两组启用时均记录饱和及恢复；默认组无该标记。三组网格指纹不同，09 已记录串行基线波动。此次未观察到并行派发收益，继续默认关闭，并保留用户已测试的安装件。客户端 options.txt 核对为渲染及模拟距离均 12，启动日志 parallel=false；疾跑表现来源为用户报告。日志位于 build/inflight-experiment/13.*。

## 切帧补发近处优先 · 12

- **paused**。边界为可选队列排序、离线构建与排序夹具已通过。恢复条件为固定种子新世界的图形客户端切帧对照，记录首批补发、队列归零和画面帧时间。基线为干净的 6b6b84e。11 默认开关验收已关闭，FULL 剩余差异单独暂停；09/10 保持暂停。
- 12.1 预期：只改切帧补发队列优先级。开启 farlands.frame.resendNearFirst 后，新积压在发送前按与玩家的区块距离排序，等距保留原顺序。未就绪区块仍回队尾，现有每 tick 的预算照常计。JDK 25 构建通过；固定离线排序夹具验证近处优先、等距稳定、重复请求集合语义和远坐标。真实客户端首批补发与切帧卡顿另测。

- 12.1 实测：JDK 25 离线构建通过。用打包候选里的排序实现验证了近处优先、等距稳定、去重、保留原输入和 int 两端坐标。夹具为 build/inflight-experiment/ResendOrderCheck.java。补发排序开关默认关闭，尚未进行图形客户端验收。

## 地表密度 getter 复用 · 11

- **paused**。边界为可选缓存实现与四次远帧跑测。恢复条件为采集同一计时窗口内命中率及地表采样成本，验证稳定收益和可重复地形指纹后再考虑默认开启。基线为干净的测试分支 e63ad3d，09/10 保持暂停。只在相同 MaterialRuleContext 内复用已完整计算的 eager 结果，开关 farlands.gen.surfaceDensityCache 默认关闭。
- 11.1 预期：JDK 25 构建通过，同一候选 JAR、种子 1729、新世界、视距/模拟距离 4、远帧 (134217727,0,0)、主世界绝对列 (134217727,0)，grid=7、在途上限 1，只切换缓存开关。均应完成 49 FULL、111 次插值、中心 Y=62，中心指纹一致，正常停服。开启时日志至少证明 eager 入口和首次命中是否实际发生。09 已发现网格指纹基线不稳定，网格差异如实记录。

- 11.2 复测预期：同一构建和条件，反转开关顺序为先开后关，均用新世界。若效果稳定，开启组应再次降低总耗时，中心指纹不变。

- 11 实测：JDK 25 离线构建通过，候选 SHA-256 80CF21145786B353BB2B16CB6F5783BC9FD6905709240611278EB58FAA4F42F6。当前 fork 方法名为 getDensitiesInChunk，返回 DensityGetter。四次 49 FULL、111 次插值，中心 Y=62、中心指纹一致，正常保存停服。开启组均在启动阶段记录 eager computed 和 eager hit，计时窗口内命中率未统计。第一组关 3008.394 ms、开 2816.292 ms，第二组开 3090.593 ms、关 3145.859 ms。关组网格指纹分别为 8be46b37 和 0b5fbd02，开组均为 0b5fbd02。两组总耗时都略降，但两组差幅不同，尚不能确认稳定收益。日志位于 build/inflight-experiment/11.*。无客户端 FPS 或传送测试。

- 11.3 默认开关验收预期：使用已构建 e63ad3d 后的 956b88d 候选，种子 1729、全新世界、固定两个中心 (80,-80) 与 (134217727,0)，分别显式关、显式开。固定半径 2 的 seam 探针严格比较全部五个区块的地表高度、抽样方块、群系与四条接缝。任一预先选定对照不一致，保留默认关闭并分析差异。若都一致，构建默认开启版本，再验证缺省参数与显式 false。

- 11.3/11.4 实测：同一候选共六套新世界，全部完成五个 FULL、四条接缝并正常停服。远帧开关对照地表高度、群系、接缝一致，(134217726,0) 和 (134217728,0) 的方块抽样指纹不同。近帧开关对照在 (78,-80) 有高度及方块指纹差异，与 (79,-80) 的接缝最大高度差由 0 到 3。仅复跑关组，远帧 (134217728,0) 的方块指纹、近帧 (78,-80) 的高度指纹和接缝也发生同样变化。其余差异无法从本轮归因。按预定验收保持默认关闭，保留 true/false 调试开关；恢复条件是在 TERRAIN 完成、FEATURES 之前比较固定坐标的方块和群系，再复核后续阶段。对照文件在 build/inflight-experiment/surface-fingerprint-comparison.txt。

- 11.5 预期：从标签 surface-density-fingerprint-checkpoint 开始，固定 11.3 的两组坐标和种子，分别开关缓存，在全新世界只请求 TERRAIN。逐列记录全部方块状态、群系及生成高度图指纹，任何区块已进入其他阶段则该组无效。需要全部十列对照一致；原 FULL 差异仍单独记录。

- 11.5 实测：标签 surface-density-fingerprint-checkpoint 指向 10be2f6。JDK 25 离线构建通过，同一候选 SHA-256 50658B42BECB2D1F9A67C51DC96176E4EC3B41D4D2D7C42228A0E5397A71A3E9。四个新世界均命中 testgen-terrain-fingerprint-v1、完成五列且落在 TERRAIN 阶段，每次五次插值。近帧 5/5、远帧 5/5 完全匹配，指纹覆盖全部方块状态、全部群系采样格和两种生成高度图。开启组记录缓存命中。对照见 build/inflight-experiment/terrain-fingerprint-comparison.txt。FULL 方块指纹的剩余差异仍待复核，默认关闭，保留调试开关。恢复条件更新为在 FEATURES 后逐方块对照 11.3 的剩余差异。

- 11.6 运行前预期：从干净的 3b50646 开始，同 11.5 固定坐标、种子及冷世界，仅将请求阶段改为 FEATURES。分别开关缓存，要求十列精确指纹一致，再决定是否过默认开启验收。任一组不一致时，同条件复跑关组以测基线稳定性。

- 11.6 实测：同一构建的四次新世界均命中 FEATURES 状态及五列完成标记，每次 21 次插值，近帧和远帧开关对照各 5/5 完全匹配，覆盖先前差异坐标。对照见 build/inflight-experiment/features-fingerprint-comparison.txt。
- 11.7 验收预期：按 11.5/11.6 地形和特征阶段的精确对照，在测试分支修改默认值。用同一新构建、固定远帧和种子、全新世界，只比较省略属性与显式 false。缺省组应报告缓存命中，false 组没有缓存命中。FEATURES 阶段五列全匹配。11.3 的 FULL 差异继续留档，不据此宣称全部最终世界内容一致。

- 11.7 实测：离线构建通过，默认组有缓存命中，显式 false 组无命中；FEATURES 五列指纹逐列一致，均 21 次插值、正常保存停服。默认值在测试分支开启，保留 farlands.gen.surfaceDensityCache=false。地形及特征阶段的默认开关验收关闭；FULL 剩余差异单独暂停，恢复条件是对同一坐标比对 FEATURES 至 FULL 的变化。

## 实时预加载背压 · 10

- **paused**。边界为预加载上限实现、离线构建与服务端冒烟已完成。恢复条件为安排固定疾跑路线的图形客户端 A/B，验证上限 0 与 8。基线为干净的测试分支 7fdf33f。09 保持暂停。本轮只引入 Paper 式的在途上限，用 JVM 属性 farlands.load.maxPending 选择。默认 0 保持原有调度。
- 10.1 验收预期：JDK 25 离线构建成功。开启上限后，只约束本模组未达到 FULL 的预加载票据，已达到 FULL 或已随窗口移除的票据不计入。设为 8 时预加载未完成数到 8 后停止投递，完成后可继续投递。实机在固定种子和疾跑路线记录 [Load]、前方可玩余量、切帧推迟和客户端帧时间，再决定默认值。服务端固定远帧 testgen 仅作启动及地形基线检查。

- 10.1 实测：JDK 25 离线构建通过。构建件 SHA-256 2BCF2E49B780463603DA96752211D087070F10F7E1F9FA70FAEEC7F23B4B5477。固定远帧冒烟命中 testgen-inflight-v1，3×3 完成 9 FULL、49 次插值，中心 Y=62，正常保存停服。该模式没有单人房主，未触发预加载上限，不能据此判定疾跑收益。日志在 build/inflight-experiment/10.1-server-smoke。

## 远帧生成并发探针 · 09

- **paused**。测试分支从 c311692 创建，开工时工作树干净。边界为仅在 testgen 显式开启的并发探针。恢复条件为先确定同一生成阶段的可重复指纹，再验证实机疾跑的帧时间、前方余量和切帧推迟。08 在测试分支保持暂停，边界为既有远跳实现及交接文档，恢复条件为安排目标帧交接专项测试。
- 09.1 定义与运行前预期：同一构建、26.3-A 配套 fork、JDK 25、种子 1729、视距/模拟距离 4、主世界绝对区块 (134217727,0)、帧原点 (134217727,0,0)、raw=false。每次全新世界，固定 7×7 FULL，只改变在途请求上限 1、2、4、8。预期运行标记 testgen-inflight-v1、49 个 FULL、中心地表 Y=62、目标网格生成高度/群系指纹一致，正常保存停服。首块及中心完成时间从批次起点计，p95 从单请求提交计。预期并发可能提高吞吐，首块无需同步改善。若指纹变化，单独记录，不能据此验收。仅作为探针，无普通游玩入口变化。
\n- 09.6 补测预期：沿用 09.1 条件、同一 JAR，新世界复跑并发 8。若首轮吞吐收益可重复，两次并发 8 都应明显高于两次串行；分别核对中心和网格指纹。若串行复测自身存在指纹差异，本探针不能单靠指纹归因于并发。

- 09 实测：JDK 25 离线构建通过。六次用构建件 SHA-256 2087EAFFAB2B0CE41A5D3C817309AFE91B2FBF6A13A2B7C527631F50E137F4E9 和 fork SHA-256 EF941C29431416D4BDF76896FEBB3C9C290EC3B9D9DC9A16037D05D5C46C0371，均命中标记、49 FULL、111 次插值、中心 Y=62，保存三维度后停服。下表按执行顺序。并发请求分批提交，批次全部完成后推进到下一批。

| 上限 | 总秒数 | 块/秒 | 首块 ms | 中心 ms | p95 ms | 网格指纹 |
|---:|---:|---:|---:|---:|---:|---|
| 1 | 6.504 | 7.534 | 1249 | 4449 | 192 | 0b5fbd02 |
| 2 | 4.774 | 10.265 | 1222 | 3526 | 384 | 8be46b37 |
| 4 | 4.718 | 10.385 | 1967 | 3702 | 1951 | 8be46b37 |
| 8 | 1.965 | 24.940 | 999 | 1632 | 1056 | 4f6944b2 |
| 1 | 6.668 | 7.348 | 1307 | 4629 | 205 | 8be46b37 |
| 8 | 4.017 | 12.197 | 2050 | 3206 | 2152 | 4f6944b2 |

- 09 判断：并发 8 两次吞吐均高于串行，首块没有稳定变快，p95 上升。六次中心指纹均为 surf=b9216bad2029 floor=7cb4c8e189e1 biome=cd36ea6d0198，串行复测的网格指纹也变了。只读存档比较在 35 对双方都持久化为 FULL 的区块中，串行复测有 13 对 NBT 不同、并发 8 复测有 26 对不同、串行复测与并发 8 复测有 24 对不同。NBT 比较包含区段调色板和索引表示，不能将差异数解释为方块几何差异数。全网格指纹一致性未通过预期，尚未把差异归因于并发，也未用该探针验收疾跑、传送或切帧。日志和存档核对报告位于测试工作树的 build/inflight-experiment。

## 大跨度传送时切换目的帧

- **paused**（08）。共享基线 `9d65715`，受跟踪文件干净，保留未跟踪 `frame-check-9TupJL/`；安装件沿用 07。其余战线维持原有关闭或暂停边界。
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
