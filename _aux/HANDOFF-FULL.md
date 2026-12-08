# 完整交接：远域 XZ（W 线）开发经验

> 交接对象：接手初步架构改造的人/模型。本文只写**可复现的事实、命令、失败原因**，不写愿景。
> 基线 commit：`1103182`，tag：`pre-arch-migration-20261201`。

## 1. 目标与硬约束

- 目标：玩家能在远 XZ（先 2^31−1，再 3e9）生成、行走、放方块、存档重载。
- 默认（原版范围）世界必须**逐位不变**，指纹：
  `topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526`
- Y 轴保持 320，不改。
- 一个人维护；不接受长期没有可玩版本。

## 2. 环境

| 项 | 值 |
| --- | --- |
| 仓库 | `C:\Project-G1.1` |
| 游戏版本目录 | `D:\Minecraft\.minecraft\versions\26.3-A FarLands\` |
| JDK | `C:\Program Files\Eclipse Adoptium\jdk-25.0.3.9-hotspot` |
| 纯净 jar | 同目录 `26.3-A FarLands.jar.bak` |
| 已打补丁/未迁移基座 | `26.3-A FarLands.patched-prev.jar` |
| 基线产物备份 | `C:\Project-G1.1_artifacts\20261201-pre-arch\`（game.jar / patched-prev.jar / mod.jar） |
| 日志 | `...\logs\latest.log`；崩溃报告 `...\crash-reports\` |
| 代理 | 用户控制，端口 `127.0.0.1:17891`；git 读 `HTTPS_PROXY`，Maven 要 `-Dhttps.proxyHost` |

## 3. 构建链（顺序不能反）

```
纯净 .bak
  └─(1) tools/patch.ps1（ASM 补丁，-Dfarlands.wide=true -Dfarlands.continuity=true）
        └ patched.jar = 当前的 patched-prev.jar
  └(2) tools/widesrc.ps1 -Compile -Jar patched.jar
        └ 覆盖 widesrc/src（Vec3i/BlockPos/BlockCollisions 源码）
  └(3) TypedJarTransform patched.jar typed.jar
        └ 类型迁移（getX/Y/Z、ChunkPos.x/z、块坐标 getter → long），3088 调用点
  └(4) tools/typedcomp.ps1 -CompileOnly -Jar typed.jar
        └ 覆盖 widesrc-typed/src（13 个类，见 §4）
  └(5) 复制到版本目录作为 26.3-A FarLands.jar
  └(6) mod：gradlew :mod:build → tools/typed/AdaptModJar → 复制到 mods\
```

关键命令：

```powershell
.\tools\widesrc.ps1 -Compile -Jar $jar
java -Xmx10G -cp "<mixinta classes>;<asm jars>" tools.typed.TypedJarTransform $in $out
.\tools\typedcomp.ps1 -CompileOnly -Jar $jar
.\gradlew.bat :mod:build -q
java -cp "<asm jars>" tools.typed.AdaptModJar mod.jar mod-adapted.jar
```

## 4. 现有架构

### 4.1 ASM 补丁（`patcher-core/.../patch/*.java`，29 个）

身份层关键项：

- `Vec3iPatch` / `Vec3iWidePatch`：`Vec3i` 字段 int→long，新增 `getLongX/Y/Z`、`setLongX/Y/Z`。
- `BlockPosPatch` / `BlockPosPackingPatch` / `BlockPosCodecPatch`：long 构造、long floor 的 `containing`、`BlockPos.asLong` 与 3×int 编解码。
- `SectionPosPatch`：28+28+8 打包、`blockToSectionCoordLong`。
- `ChunkPosPatch` / `ChunkPosWideIdentityPatch`：`ChunkPos` 字段 long、`xLong()/zLong()`、`(J J)` 构造。
- `LongCoordLookupPatch`：`Level` / `WorldGenRegion` / `SectionPos` 的查找改 long。
- `HorizontalLimitPatch` / `WorldBoundsPatch`：世界边界（当前 `NEW_MAX_CHUNK = 134_217_720`）。
- `AquiferContextPatch` / `AquiferLatticePatch`：Aquifer 的上下文与格点（引用了 mod 侧 `FarAquiferHelper`）。

### 4.2 构建期类型迁移（`tools/typed/TypedJarTransform.java`）

- 基于 vendored MixinTA（`third_party/mixinta`），把 `@TypedOverwrite` 合成 Mixin 合并进目标类，分析调用点，统一改写。
- 迁移表 `SPECS`：`Vec3i.getX/Y/Z`、`ChunkPos.x/z`、`ChunkPos.getMinBlockX/getMaxBlockX/getMinBlockZ/getMaxBlockZ`。
- 未迁移调用点自动插入 `L2I`（**静默截断**，这是当前最大的隐性风险）。
- 每个迁移方法生成 `farlands$<name>Int` 静态桥，供方法句柄使用。
- 方法句柄（`LDC Handle`、`invokedynamic` bootstrap 参数）必须同步改写，否则运行期 `NoSuchMethodError`。

### 4.3 源码覆盖（`widesrc-typed/src`，13 个类）

`SectionPos`、`Level`、`Entity`、`ServerChunkCache`、`ChunkMap`、`ServerLevel`、`ChunkGenerator`、`NoiseBasedChunkGenerator`、`NoiseChunk`、`Aquifer`、`MaterialSystem`、`MaterialRuleContext`、`BiomeManager`。

当前改动要点：

- `SectionPos`：打包 29+29+6（X 位 35..63，Z 位 6..34，Y 位 0..5）。
- `Entity.setPosRaw`：`long` floor + `(long,long,long)` 的 `BlockPos` + `blockToSectionCoordLong`。
- `MaterialSystem`：long 列坐标、`setLongX/setLongZ`、`biomeManager.getBiome(long,int,long)`。
- `MaterialRuleContext`：保存 `blockXLong/blockZLong`，`getBiome()` 用 `setLongX/Y/Z`。
- `BiomeManager`：新增 `getBiome(long,int,long)`，内部 `getBiomeFromZoomOrigin(long,int,long)`。
- `Aquifer`：网格用 long 计算并限幅 1..64；`getIndex` 改相对量且越界返回 -1，`computeSubstance` 越界回退全局流体。

### 4.4 mod 适配（`tools/typed/AdaptModJar.java`）

mod 仍按旧 int API 编译，安装前必须把 `()I` 调用改 `()J` + `L2I`、句柄改指桥。
**这是手工步骤**：`gradlew :mod:build` 的产物直接装会 `NoSuchMethodError`。

## 5. 验证协议（每次改动都要）

1. 构建前写下预期（坐标、期望现象）。
2. 装机后先确认启动日志里有版本/探针标记，再进世界。
3. 正常世界跑一次指纹；远域跑目标坐标。
4. 崩了先 `jstack`（找 `KnotClient` 进程），再看 `latest.log` 的 `Caused by`，最后看 `crash-reports`。
5. 只改一个变量；一轮一结论。

## 6. 失败案例库（按出现顺序）

| 现象 | 根因 | 修复 / 教训 |
| --- | --- | --- |
| 运行时 agent 报 `MixinTA batch initialization failed` | 目标方法被覆盖、虚拟派发 | 把 getter 改 final；后来放弃运行时 agent，改构建期 |
| agent attach 失败 | 缺 `Agent-Class` / `Can-Retransform-Classes` | 补 manifest；仍不稳定，最终弃用 |
| `ClassFormatError: Truncated class file` | agent 失败时返回空字节 | 失败必须显式抛错，不能返回空数组 |
| `MISSING_MIXIN_TARGET` | 合成 Mixin 的 `value` 必须是 `List<Type>` | 修正注解结构 |
| `IMPLEMENTATION_MISSING` | 只合并了第一个 typed 方法 | 合并全部 |
| `MISSING_HIERARCHY` | 分析器 classpath 不全 | 用 URLClassLoader 覆盖全部 Gradle 缓存 jar |
| `METHOD_HANDLE_NOT_IMPLEMENTED` | 方法句柄未改写 | 生成 `farlands$*Int` 静态桥 |
| `NoSuchMethodError: int Vec3i.farlands$getXInt` | 用的是旧 `targetBytes` | merge 后重新取类节点 |
| `NoSuchMethodError: int ChunkPos.x()` | **mod jar 未适配** | 装 mod 前跑 `AdaptModJar` |
| `NoSuchMethodError: long ChunkPos.xLong()` | widesrc 的旧 class 覆盖了补丁版 | `widesrc.ps1` 编译前清空 `widesrc/out` |
| 新建世界卡死 → `emergencySave` 死锁 | 生成异常后服务端与渲染线程互等 | 先 `jstack` 再读 `Caused by`，不要等 |
| `Size must be positive, was: -1073741817x1x7` | `Aquifer` 网格表达式 int 溢出 | long 计算 + 限幅 |
| `Index 268435573 out of bounds for length 459` | 索引用绝对坐标、网格被限幅 | index 改相对量 + 越界回退 |
| `OutOfMemoryError`（Aquifer 构造） | `minBlockX + (-5)` 回绕导致巨大数组 | 网格尺寸上限 |
| 出生点附近请求 `chunk=134217727 center=-134217729` | 28 位 section 键回绕（当时尚未加宽） | SectionPos 改 29+29+6 |
| `MaterialRuleContext` 仍用截断坐标 | 规则回调 `getBiome()` 用 int | 保存 long 列坐标 |
| Mixin 注入失败 `Invalid descriptor ... lambda$buildTerrain$0` | 我们重构了 lambda，捕获变量变了 | 删除失效的 opt-in mixin；**改源码后必须检查所有 mixin 目标签名** |
| `WGR` 请求风暴 | 折返坐标触发跨区请求 | 拒绝/记录远距离查询（注意：返回 null 会让生成静默挂住） |
| F3 显示 `-2147483648` 但世界正确 | mod 经 `AdaptModJar` 的 `L2I` 打印成 int | 用 `Vec3iLongAccessor` 取 long 显示 |
| 2^31 处能站、有碰撞，但区块不渲染、`已加载区块` 恒为 637 | 客户端渲染链路失败 | **未解决**（见 §7） |
| 渲染线程 100% CPU 卡在 `EntityRenderer.extractShadowPiece` | 阴影盒用 `Mth.floor` 在绝对坐标上构建 | 已加远域跳过阴影守卫，**未验证是否生效** |

## 7. 未解决问题（按优先级）

1. **客户端渲染**：2^31 处服务端有碰撞、客户端区块不渲染，`已加载区块` 恒定 637。下一步要在渲染/区块投递链路加探针，确认是“客户端没收到区块数据”还是“收到但不提交”。
2. **实体阴影卡死**：已加守卫（`EntityShadowFarGuardMixin`），未验证；若 `state.x` 是相机相对值则守卫不生效，需要换判据。
3. **密度栈 long 化**：`DensityFunction.sampleValue(SamplerContext;III)F` 120 个实现，`DensityVolume` 原点仍是 int；`tools/typed/DensityParameters.java` 是 Codex 写的参数加宽原型（编译通过、未实机）。
4. **网络/存档**：`BlockPos` 3×int 编解码只覆盖 int 域；3e9 需要更宽；2048/2560 完全未接入。
5. **自动 `L2I` 的静默截断**：构建期应把密度/身份路径上的收窄变成编译错误，而不是自动插入。

## 8. 给接手者的建议

- 先读 `docs/SCOPE-DECISION.md`，**把射程定死**（3e9 封顶 vs 2^53），否则会重复劳动。
- 不要同时改 long 与键宽；G2 的教训是半成品堆积。
- 任何“能启动”都不算证据；证据是：指定坐标可站、可拆放、重载后仍在、默认指纹不变。
- 改 `widesrc-typed` 源码后，必须检查所有 mixin 目标签名（`lambda$...` 尤其脆弱）。
- 装 mod 前必须适配；重建 jar 必须按 §3 顺序。

## 9. 文件地图

```
docs/STATUS.md              唯一状态账本
docs/SCOPE-DECISION.md      射程决策（待外部评审）
docs/HANDOFF-W2.md          W2 早期交接
docs/PLAN-DENSITY-WIDE.md   密度栈加宽计划
docs/DESIGN-REVIEW-EN.md    英文架构评审
docs/REVIEW-2048-2560-EN.md 2048/2560 与 W2 共存方案
tools/widesrc.ps1           纯净基座的源码覆盖
tools/typedcomp.ps1         typed 基座的源码覆盖
tools/typed/*.java          类型迁移、mod 适配、统计/探针
widesrc/src                 身份层源码（Vec3i/BlockPos/BlockCollisions）
widesrc-typed/src           消费者源码覆盖（13 类）
patcher-core/.../patch      29 个 ASM 补丁
```
