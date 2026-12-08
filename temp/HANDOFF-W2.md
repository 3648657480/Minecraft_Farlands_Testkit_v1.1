# W2 交接（2026-11-29 暂停）

## 一句话状态

W2 的**机制**已经打通并在实机跑起来：类型迁移（int→long 描述符）+ 消费者源码覆盖编译 + mod 字节码适配。
**远域仍未闭环**：2^31−1 处的崩溃刚加了防崩守卫，尚未实测；渲染/网络/存档仍是 int 语义。

## 已安装产物的真实状态（重要，别被 `mod/build/libs` 骗了）

版本目录：`D:\Minecraft\.minecraft\versions\26.3-A FarLands\`

- `26.3-A FarLands.jar` = 纯净 jar + 身份补丁 + **构建期类型迁移（11383 类、2989 调用点）** + **27 个源码覆盖类**（Level/Entity/ServerChunkCache/ChunkMap/ServerLevel/ChunkGenerator/NoiseBasedChunkGenerator/NoiseChunk/Aquifer + 内部类）。
- `mods\farlands-g1-mod-1.0.3.jar` = **已适配**版本（`AdaptModJar` 改过 `()I`→`()J`+`L2I`、方法句柄改桥）。
  **它不是 `mod\build\libs` 的原始产物**。重编 mod 后必须重新跑适配，否则会 `NoSuchMethodError: int ChunkPos.x()`。

## 工具链

| 工具 | 作用 |
| --- | --- |
| `tools/widesrc.ps1` | 纯净 jar 基座：反编译 → 编译 → `jar uf` 覆盖（Vec3i/BlockPos/BlockCollisions 等身份层） |
| `tools/typedcomp.ps1` | **typed jar 基座**：按类名反编译（含内部类）→ 用 typed jar + Gradle 库编译 `widesrc-typed/src` 全部源码 → 覆盖进 jar |
| `tools/typed/TypedJarTransform.java` | 整 jar 类型迁移（Vec3i.getX/Y/Z、ChunkPos.x/z → long；方法句柄→静态桥） |
| `tools/typed/AdaptModJar.java` | mod jar 适配（调用点 `()J`+`L2I`，句柄→桥）；无需参考 jar |
| `tools/sol_ask.ps1` | 调外部模型（读 `%USERPROFILE%\.dsh-secrets\openai.key`，走本地代理 17891）；当前账户无余额 |

复现消费者迁移：

```powershell
.\tools\typedcomp.ps1 -Classes net.minecraft.world.level.levelgen.Aquifer
.\tools\typedcomp.ps1 -CompileOnly          # 改了 widesrc-typed/src 后重编并覆盖
```

## 本轮实测结论（只认实测）

- 正常世界、60M、1.2e9：可玩。
- 源码迁移后：`Level`、`Entity`、`ServerChunkCache/ChunkMap/ServerLevel`、生成器四类，四批均**实机启动成功**。
- 新建世界曾因 mod 未适配而 `NoSuchMethodError: int ChunkPos.x()`，适配后恢复。
- 2^31−1：`IllegalArgumentException: Size must be positive, was: -1073741817x1x7`（`Aquifer.maxSurfaceLevel` 网格表达式溢出）；已加 long 计算 + 窗口夹紧（字节码确认：`i2l`、`1024l`）。
  **尚未验证是否还崩。**

## 下一步（按优先级）

1. 实机验证 2^31−1：崩/卡/能站但地形异常。若还崩，抓 `latest.log` 的 `Caused by`，别再靠猜。
2. 让外部模型审 `docs/BRIEF-FOR-EXTERNAL-MODEL.md`，要类/方法级清单（第 1、2 条）。
3. worldgen 密度栈 long 化（`DensityFunction`/`DensityVolume`），这是 2^31 之后的核心。
4. 相机相对渲染（未动）。
5. 网络/存档 wide payload、身份键宽度（未动）。

## 纪律提醒

- 默认指纹不能变：`topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526`。
- 每次只动一个变量；改完必须验证字节码/日志，不能只看源码。
- 崩溃后服务端常与 `emergencySave` 死锁：先 `jstack`，再从 `latest.log` 找 `Caused by`。
