# Y-C 设计（自有实现，不从 G2 搬策略）

> 状态：设计稿 v0.1（2026-11-18），**未实现**。
> 前置：epoch 已退役（`0bd674d`）；2560 身份 M1（`c862864`）、段容器/存储 M2（`afe2033`）已 opt-in。
> 约束：不参考/不复制 G2 的 `WindowFollower`/`WindowRegenerator` 等策略代码；机制层事实以 26.3 本机 jar 为准。

## 0. 目标与非目标

**目标（Y-C）**：让一个区块可以在**远离原版高度带**的 Y 区间生成/保存/加载地形，Y 的权威身份是 512 位 section 坐标，运行时视图仍是 int。

**非目标（本阶段不做）**：
- 玩家跨 Y 带自动跟随（不做 follower；band 移动只由显式 API/测试命令触发）；
- 远 Y 的实体/POI/光照完全正确（先给可用降级，单独列阶段）；
- 客户端渲染（依赖客户端补丁组，另线）；
- 旧存档迁移（沿用 epoch 退役后的"不迁移"策略）。

## 1. 域账本

| 域 | 类型/范围 | 谁在用 | 规则 |
|---|---|---|---|
| 块 Y（block Y） | `int`，原版带 −64..319；运行时可到 ±(2^31−17) | 生成器、碰撞、实体、光照、F3 | 仅在"带内"按原版语义；带外由窗口视图给出 |
| 截面 Y（section Y） | `int`，±(2^27−2)（`section<<4` 仍在 int 内） | `sections[]` 索引、`getSection`、heightmap | **只是视图**；不是持久身份 |
| 宽 Y | `WideSectionCoord512`（512 位） | 段存储 key（`WideSectionKey2560` 的 Y 部分） | 唯一持久身份；sidecar 与内存 map 都用它 |
| 窗口（band） | `int startSectionY` + 固定长度 `N`（= 维度带段数，主世界 24） | `ChunkAccess.sections[]`、`getMinY/getHeight` | 窗口是**视图**；移动窗口不改身份 |

不变量：
1. `getSection(i)` → 绝对 `start+i`；越界读返回空段视图，不插入；
2. `getMinY = start*16`，`getHeight = N*16`（对 `LevelHeightAccessor` 的默认方法保持一致，否则 `isInsideBuildHeight`/索引换算会错）；
3. 任何持久化路径只能写 2560 键，不能写 `start+i` 的 int 视图（int 只做读缓存）。

### 1.1 术语：本文的"窗口"指什么

**窗口 = 一个 chunk 当前通过 `sections[]` / `getMinY()` 暴露的绝对 Y 区间**，是视图，不是身份。

具体例子（主世界）：维度带是 section −4..19（block −64..319）。窗口可以被放在任意 `start`，例如 `start=1000`：

- `sections` 数组长度仍是 24（不重分配）；
- `sections[0]` 代表绝对 section 1000（block 16000），`sections[23]` 代表 section 1023；
- `getMinY()` 返回 16000，`getHeight()` 返回 384；
- 段数据本身按 2560 键（chunk X/Z + 绝对 section Y）存在 map 里，窗口只是"当前映射到数组的是哪 24 段"。

"移动窗口"= 把同一个 chunk 的窗口从 `start=-4` 换到 `start=1000`（或反向）。旧窗口里属于"维度带"的段（玩家建造区）留在 2560 map 中，不丢；新窗口按需从 map / sidecar / 生成填充。

**容易混淆的三个"窗口"**：

| 说法 | 含义 | 谁决定 |
|---|---|---|
| 运行时窗口（band） | 本文 §1 定义，`sections[]` 映射到哪 24 个绝对 section | chunk 构造时按 §3 优先级；之后只能被显式 API 移动 |
| 存档窗口 | NBT 的 `minSectionY`（= 保存时 `getMinSectionY()`） | 保存时自动写入；读取时用来恢复 band |
| 生成窗口 | 传给 `NoiseSettings` 的 `(minY, height)` | 由运行时窗口派生（§4） |

它与 epoch 的"重定位窗口"、2560 身份、P2 的 XZ 宽坐标都**不是一回事**；这里没有跨 chunk 的"滑动原点"，也没有自动跟随。

## 2. 26.3 事实（本机 jar 核对）

| 事实 | 位置/证据 | 对设计的影响 |
|---|---|---|
| `NoiseSettings` 是 record `(minY, height)`，带 `clampToHeightAccessor` | `javap NoiseSettings` | 生成侧扩界只需按窗口构造/钳制 settings，不必改维度定义 |
| `LevelHeightAccessor` 的 `getHeight/getMinY` 是抽象方法，`getMinSectionY` 等是默认方法 | `javap LevelHeightAccessor` | 覆盖 `getMinY` 即可让整条默认方法族跟随窗口 |
| `SerializableChunkData.copyOf` 调 `ChunkAccess.getMinSectionY()` 写入 `minSectionY` | `javap -c SerializableChunkData`（`copyOf` 内 `invokevirtual ChunkAccess.getMinSectionY`） | 保存时窗口 start 会被写进记录 |
| **但 `parse` 用传入的 `LevelHeightAccessor.getMinSectionY()` 重建记录里的 `minSectionY`** | `javap -c SerializableChunkData`（`parse` 内 `invokeinterface LevelHeightAccessor.getMinSectionY`） | **NBT 的 `yPos` 在读取时被归一成维度带**（实测：窗口 2000000 存进去，读回 -4）→ band 不能依赖原版 NBT，必须由我们自己的 sidecar 持久化 |
| `SerializableChunkData` 有 `minSectionY` 字段，`parse/read` 用它构造 `ProtoChunk` 的 `LevelHeightAccessor` | 同上 | 读取时需要把"存档里的 band"发布给 chunk 构造，先恢复窗口再装段 |
| 原版 `sections[]` 长度 = 维度带段数 | `ChunkAccess` 构造参数 | 窗口长度固定为 N，不重分配；移动窗口只换映射 |
| `ChunkAccess.<init>(ChunkPos, UpgradeData, LevelHeightAccessor, PalettedContainerFactory, long, LevelChunkSection[], BlendingData)` | `javap ChunkAccess` | mixin 锚点；M2 已用同一签名，26.3 上验证过 |

## 3. 数据模型

- 内存：`Map<WideSectionKey2560, LevelChunkSection>` 保存本 chunk 已加载的一切段；`sections[N]` 是当前窗口的镜像；另有一个可选的 `long→section` 缓存（2560 键构造/哈希较贵，M2 已有此缓存）。
- 窗口：`start`（int）、`N`（int，维度带长度）；初始 `start` 取值优先级：
  1. 存档里保存的 band（读取路径）；
  2. 显式覆盖 `-Dfarlands.y.center=<sectionY>`（仅测试）；
  3. 维度带的 `getMinSectionY()`。
- 持久化：主 NBT 负责带内段（原版 `SerializableChunkData`），**band 与带外段都由我们自己的 sidecar 负责**（26.3 读取时会把 NBT `yPos` 归一成维度带，实测）。sidecar 记录：chunk 宽坐标（X/Z BigInteger）、`start`、段数、每段的 2560 键 + 段字节；加载时先按 sidecar 恢复段、再把窗口移动到记录的 `start`。没有 sidecar 的 chunk 就是普通维度带 chunk。
- 格式命名：sidecar magic 改为 `G1S1`（G1.1 自有），version 1；文件名仍用宽坐标的 sha256，避免路径长度/超长坐标。

## 4. 生成侧扩界（最小方案）

1. 在 `NoiseSettings.clampToHeightAccessor(accessor)` 处注入：当 accessor 是窗口化 `ChunkAccess` 且窗口不等于维度带时，返回 `new NoiseSettings(start*16, N*16)`，否则返回原值。
2. `NoiseChunk` 的体积/采样网格由这份 settings 推导，因此密度只在窗口内计算；窗口外不生成。
3. 生成器/特征/结构里假设"维度带"的路径（结构放置、刷怪、矿脉等）**不扩界**：它们看到的是窗口高度，可能跳过或落空；这是本阶段接受的降级，逐项记录。
4. 高度图：窗口变化后从已加载方块重算（WF 高度图不重算，避免指纹变化）；重算逻辑自持，不搬 G2。

## 5. 窗口移动规则（不做 follower）

- 只在三种时机移动：新 chunk 初始化（按 §3 优先级）、显式 API（测试命令/调试入口）、以及后续 P2 的"按需生成"入口。
- 移动 = 重建 `sections[]` 镜像 + 重算高度图 + 更新缓存；不重新生成已有段，不丢弃带内段（带内段是玩家建造区）。
- 内存上限：窗口 + 至多 `K` 个历史段（`-Dfarlands.y.maxSections`，默认保守），淘汰只针对带外段，带内段永不淘汰。

## 6. 光照 / 实体 / POI（本阶段降级）

- 远 Y 段超出原版光照引擎的垂直范围：本阶段**不为远 Y 段模拟光照**，读侧给固定亮度/透传（具体注入点在 `LayerLightSectionStorage` 与 `LightEngine`，实现前先探针确认 26.3 的边界行为）。
  已落第一步：`ChunkSkyLightSources.fillFrom` 对远窗口 chunk 直接跳过（否则加载即抛 `value ... not in range 0..511`）；天空光在远窗口为暗，属已知降级。
- 实体/POI 的 section 查找仍在 int 视图内；远 Y 段不保证实体 tick/POI 查询正确，文档标注"实验性"。
- 客户端渲染不在本阶段（服务端/无头验收）。

## 7. 阶段与验收

### Y-C1 存储与 band 持久化（不改生成）
- 实现：band 保存用的是原版 `minSectionY`（已自动）；读取侧加 accessor + ThreadLocal 传递；sidecar 改名 `G1S1`；窗口恢复在段装入前完成。
- 验收：
  - 默认（window off）(0,0) 指纹逐位不变；
  - 合成远段（Y=2,000,000）写入 → 保存 → 重载 → `ok=true`，且 `start` 与保存时一致；
  - 带内段在 band 移动后仍可读（不丢玩家建造）。

### Y-C2 生成扩界
- 实现：`clampToHeightAccessor` 注入 + 窗口化 settings；窗口内生成非空地形。
- 验收：
  - 固定种子、固定窗口（如 start=1000），两次运行指纹一致；
  - 窗口内地形非空、heightmap 与方块一致；
  - 窗口边缘外不生成（段为 null/空）。

### Y-C3 光照/实体/POI 降级与守卫
- 实现：远 Y 段的光照读侧降级、实体/POI 越界守卫、日志（一次）。
- 验收：远 Y 区块不崩、不卡死；默认带内行为逐位不变。

### Y-C4 边界与确定性
- 验收：`start = ±(2^27−2)` 的段索引/block Y 不溢出；`getSectionIndex`/`isInsideBuildHeight` 一致；保存/重载往返一致。

## 8. 风险

1. 原版特征/结构/刷怪假设维度带——本阶段只保证"密度地形"，其余可能跳过；需要逐项记录。
2. 光照引擎对垂直范围的假设——先探针，再决定降级注入点；不要在全服范围改成常量光照。
3. 2560 键的开销——保留 long 缓存；窗口移动时重建缓存，避免每 block 访问构造 BigInteger。
4. 客户端未移植——服务端验收通过前不宣称"可玩"。

## 9. 决策与未决问题

已定（2026-11-18）：

1. **远 Y 光照：固定亮度降级**（读侧不模拟光传播）；真实光照另立阶段。
2. **远 Y 特征/结构：需要**，单独排 **Y-D**（本设计只保证密度地形与存储）。
3. **实现顺序：Y-C1 → P2 → Y-C2**（先把存储/band 做稳，再接 XZ 宽采样，最后生成扩界）。

未决：

4. **窗口移动的触发**：初始化（存档 band / `-Dfarlands.y.center`）之外的"运行时移动"，本轮只给测试/调试 API，还是也给玩家一个显式命令？（见 §1.1 的窗口定义；没有自动跟随。）
5. **内存上限 K 的默认值**（建议 24，可调）。

## 10. 与既有工作的关系

- M2 的容器/存储作为过渡实现保留；本设计实现时按"机制可抄、策略自造"原则重写窗口策略（不引 G2 的 follower/regenerator）。
- P2（宽坐标采样）解决 XZ 的真实坐标；Y-C 只解决 Y 窗口，两者在 `NoiseSettings`/`SamplerContext` 处交汇，实现顺序建议 Y-C1 → P2 → Y-C2，避免同时改采样与高度。
