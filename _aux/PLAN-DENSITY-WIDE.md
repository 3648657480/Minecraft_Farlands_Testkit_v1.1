# 密度栈加宽（W2 第 1 步）实施计划

> 依据：`docs/DESIGN-REVIEW-EN.md`、`docs/REVIEW-2048-2560-EN.md`。
> 目标：让 `+3e9` 的区块能真正生成地形，而不是“显式失败”。

## 改动面（实测，`tools/typed/CountDensity`）

在已安装 jar 上统计密度栈携带坐标的调用点：**344 处**，主要分布：

| 调用点 | 次数 |
| --- | --- |
| `DensitySampler.sampleValue(SamplerContext;III)F` | 77 |
| `DensitySampler.sampleVolume(SamplerContext;DensityBuffer;DensityVolume)V` | 75 |
| `new DensityVolume` | 15 |
| `DensityVolume.blockX/indexOfBlock` | 30 |
| `DensitySampler$Bound.sampleValue(III)F` | 16 |

## 第 1 步：加宽采样签名

1. 扩展 `tools/typed/TypedJarTransform.java`：目前只支持**返回类型**迁移；需要新增**参数迁移**（MixinTA 已有 `@ParameterMigration`）。
   - 先把 `DensityFunction.sampleValue(int,int,int)` 的 x/z 参数迁到 `long`；
   - 调用点自动插入 `I2L`（宽化无需损失），实现类由分析器统一改写；
   - 方法句柄走同一套桥接。
2. `DensityVolume` 的 `originX/originZ` 改 `long`，尺寸/Y 保持 `int`；`blockX/blockZ/indexOfBlock` 内部用 long 相对量。
3. `NoiseChunk` 把 long 原点通过 `SamplerContext` 传下去；删除现有的“原点折返即抛异常”路径（它只应在未迁移的中间态存在）。
4. 验收：
   - 正常域：固定种子密度哈希与基线逐位一致；
   - `+2^31−1` / `+3e9`：区块完成 `fillFromNoise`，无 OOM、无 AIOOBE、无跨区请求；
   - 日志记录真实原点、体积原点、网格尺寸与最大索引。

## 风险

- 参数迁移会让整条密度链的**所有实现类**一起改签名，任何漏改的类都会在运行期 `NoSuchMethodError`；必须先让静态扫描（`CountDensity` + 描述符扫描）归零再实机。
- 自动 `L2I` 是静默截断：密度路径上不允许出现，构建期应当对这种收窄直接报错。

## 与 2048/2560 的关系

- W2 的 `long` 打包键是**运行时快路径**，2048/2560 是**存档/线协议的规范身份**；
- 转换点只在 save/load 与 packet 编解码；
- 顺序：W2 到 3e9 可玩 → 版本化宽存档边界 → 宽运行时 → 2^53；
- 在 W2 关闭前不启动宽运行时迁移（避免 G2 式半成品堆积）。
