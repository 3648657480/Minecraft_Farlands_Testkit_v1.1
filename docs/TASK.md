# 本轮任务清单（R13）— 暗圈第二次定位（第四批）

> 已确认：`F3+A` 能消除暗圈 → stale mesh。
> 上一轮修复了“光照发布后未标脏”（`LayerLightSectionStorage.markNewInconsistencies`），
> 但实机复测**暗圈仍在**，说明还有第二条路径。

## 目标

用计数回答两件事，再决定修哪：

1. 暗圈是否只在**切帧之后**出现（不切帧的纯飞行有没有）；
2. 网格编译时，该 section 的光照是否**尚未就绪**。

- [x] **1. 网格编译时光照就绪性探针**
      在客户端渲染段编译入口（`SectionRenderDispatcher` 的 RebuildTask / `LevelRenderer` 编译路径，
      以 javap 为准）统计：
      - 编译次数；
      - 编译时该 section 的 `skyLight`/`blockLight` 是否为“未初始化/全 0”（区分“真无光”与“尚未就绪”；
        用 `DataLayer` 是否存在/是否 `nonEmpty` 判断，不要用亮度值 0 直接判定）；
      - 计数 `compiledBeforeLight`。
      每秒一行：`[MeshProbe] compiled=N beforeSky=M beforeBlock=K epoch=…`

- [x] **2. 编译后光照到达的补标**
      若探针证实 `beforeSky > 0`：在光照**实际到达**该 section 时，无条件把该 section 标脏
      （不只依赖 `changedSections` 名单），并计数 `[MeshProbe] redirty=N`。

- [x] **3. 切帧前后对照**
      在 `[LightRing] dirty` 行已有字段基础上，增加 `meshCompiled` 与 `redirty` 计数，
      便于区分“切帧期”与“稳态飞行期”的 stale mesh。

- [x] **4. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“暗圈第二次定位 · 58”。

## 执行结果

- 2 的触发条件未成立。固定种子 1729 的隔离客户端样本中，6/5 切帧样本 269 次编译，6/5 稳态飞行 610 次编译，24/20 飞行及停留 5,885 次编译。各样本 `beforeSky=0`、`beforeBlock=0`，本轮补标计数为 0。
- 3 已用 6/5 的 epoch 0→1 验证。切帧行 `meshCompiled=246 redirty=0`，后续 MeshProbe 每秒继续记录。`epochFrom` 与 `epoch` 不同时表示窗口跨帧。

## 验收

- 默认开启（本轮取数需要），一次飞行即可判断；
- 日志能明确回答：`beforeSky` 是否为 0，以及暗圈是否随 `epoch` 变化。

## 阻塞记录

- 隔离飞行截图未确证同一暗圈，24/20 采样期内仍为 epoch 0。暗圈与切帧的实际关系待原路线再次出现暗圈时，以对应画面时刻、F3+A 前后的日志及 epoch 核对。
