# 单人滑动原点迁移

## 基线

- 交接时 main 为 `5f73abd`，回退标签 `pre-arch-migration-20261201` 解析为 `1103182`。
- `87ed041` 首次将 getter 的 JVM 描述符从 int 改成 long。父提交 `d88fc9f` 仍有 W2 的宽字段和源码覆盖。
- `2cd422f` 在 W2 之前，已经实测 1.2e9 的渲染和交互，可作为 int ABI 下的 W1 对照。要复用原版玩家体验代码，仍须单独审计该提交的身份和打包补丁。
- `0bd674d^` 留有旧 epoch 实现，可用于审计采样入口。旧局部身份、存档平移和停服重定位留在历史里。
- 实验分支基于交接时的 main，便于保留现有修复并比较两条构建路线。窗口核心只依赖 JDK，之后可以在 int ABI 构建中使用。

## 第一步：局部窗口核心

预期：同段更新触及零个槽位。半径 8 的球沿一轴跨一段只进出各 197 个槽位，原点和极远处处理数量相同。冷跳转当次提交目的地址，只请求目的地 2109 段。离开窗口的请求即使晚返回，也不能写入新窗口或覆盖同一地址的新请求。

阶段闸门：先跑独立窗口检查。游戏接入后，用固定地形验证三轴跨段、同局部坐标的远端往返、放置和重载，再验证默认地形指纹 `topY=62 surf=b9216bad2029 floor=8936c275d063 biome=4bf4e2ea5526`。W2 继续按交接边界暂停。

改动：`MovingOrigin<S>` 以三轴永久地址描述请求。滑动时重叠段保留句柄，离开段连同地址交还存储层，未完成请求进入取消列表。完成时核验请求对象，避免离开后再次进入同一地址时安装旧结果。读取只访问局部槽位。载入、存盘和落点碰撞就绪由调用者负责。

复现独立检查（Java 21 或更高）：

```sh
classes=$(mktemp -d)
javac -Xlint:all -d "$classes" mod/src/main/java/com/farlands/g1/window/MovingOrigin.java tools/window/MovingOriginTest.java
java -cp "$classes" MovingOriginTest
```

结果：以上预期全部通过。另以集合差集核对 X/Y/Z、对角移动和跨越无重叠球的增删，以及逐槽查询结果。此检查只计处理数量，游戏帧时间仍待测。

接入前核对：现有 `ServerTickMixin` 改的是 `ServerLevel.shouldTickBlocksAt`，因此需另找集成服务端的 tick 边界。`ServerChunkCache.getChunk(int,int,...)` 及 `getChunkNow(int,int)` 是列级查询入口。三维窗口需要在 section 读取处适配 Y，并审计跨 tick 使用的局部键。其余待实际 26.3 构建检查目标描述符和 Mixin 应用。

构建状态：`bash gradlew :mod:compileJava --offline --no-daemon` 在 wrapper 下载 Gradle 9.5.0 时因网络不可达退出。当前环境只提供 Java 21。尚未安装或启动游戏。

## 第二步：接入真实服务端 tick 边界（`6e8843b`）

选点：`ServerLevel.tick(BooleanSupplier)` 的 HEAD。javap 确认调用链
`IntegratedServer.tickServer → MinecraftServer.tickServer → tickChildren → ServerLevel.tick`；
原 `ServerTickMixin` 注入的 `shouldTickBlocksAt(long)` 是单区块查询、每 tick 多次调用，不适合作为提交点。

实现：`MovingOriginTickMixin` 在单人且未开放局域网时，为房主所在 level 懒创建半径 8 的窗口，
每 tick 用其方块坐标 `commit`；跨段时输出 `[MovingOrigin]`，中心自检失败记录一次错误。
本轮不改区块加载/生成/渲染/存档，`landingReady` 固定 `false`。

实机验证（26.3 单人世界，2026-12-01）：

| 场景 | 实测 |
| --- | --- |
| 首次进入 | `entered=2109 left=0` |
| 沿轴跨一段 | `entered=197 left=197` |
| 对角跨段 | `entered=279 left=279` |
| 同段内移动 | 无日志（共 12 行，均对应实际跨段） |

无 `MixinApplyError`、无异常。构建：JDK 25 `.\gradlew.bat :mod:compileJava` → `BUILD SUCCESSFUL`。
