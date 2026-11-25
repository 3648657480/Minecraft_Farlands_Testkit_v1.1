# widesrc — 源码级坐标迁移（W2）

> 目的：把 `BlockPos/Vec3i/ChunkPos/SectionPos/Mth` 及其消费者从 int API 迁到 long。
> ASM 逐点改无法解决 int→long 的描述符/类型传播，所以核心类改为“反编译 → 改源码 → 编译替换”。

## 管线

```
26.3-A FarLands.jar.bak  (pristine, Mojang mappings)
        │  jar xf 选定类
        ▼
  out2/  (反编译源, Vineflower 1.12)
        │  手工修改（long API）
        ▼
  src/   (受控源码，提交进仓库)
        │  javac -cp <jar>;<gradle libs>  → out/classes
        ▼
  patched jar  (jar uf 覆盖同名 class)
```

## 工具

`tools/widesrc.ps1`：

```powershell
# 1) 反编译初始快照（只在 src/ 为空时做一次）
.\tools\widesrc.ps1 -Decompile

# 2) 编译 src/ 并覆盖到已打补丁的 jar
.\tools\widesrc.ps1 -Compile -Jar "D:\...\26.3-A FarLands.jar"
```

## 迁移顺序（每个都是一个可回归的切片）

1. **W2a-1** `Vec3i/BlockPos`：long 构造器 + `getLongX/Y/Z` 已由 `Vec3iWidePatch` 提供；
   源码版接管后补齐 `BlockPos` 的 long 构造与 `containing(double)` long 版本。
2. **W2a-2** `ChunkPos`：`isValid` 域改 long；`containing(double)` 用 long；`pack()` 保留给旧 API。
3. **W2a-3** `SectionPos`：`blockToSectionCoord(long)` 等 long 入口。
4. **W2a-4** 消费者：`Level.getChunk/getBlockState`、`ServerChunkCache`、`BlockCollisions`、
   `ServerGamePacketListenerImpl`（传送/移动）、`ChunkMap` ticket。
5. **W2a-5** 渲染：section 原点改用 `(long)origin - (long)camera` 再转 int；模型视图只放旋转。
6. **W2a-6** 网络/存档：BlockPos/ChunkPos 载荷改 long；region 文件名 long。

## 约束

- 每次只替换少量类，替换后必须能启动 + 默认指纹不变；
- 被替换类与 `Vec3iWidePatch` 不能重复 widen（源码版自己负责字段类型）；
- 不允许半宽半窄混跑：同一调用链要么全 long，要么在边界显式 `Math.toIntExact` 并记录。
