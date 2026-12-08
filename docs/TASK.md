# 本轮任务清单（R13）— 暗圈现场快照（第五批）

> 已排除：光照数据缺失（`noSky=0`、`missing=0`）、编译时天光层不存在（`beforeSky=0`）。
> 但 `F3+A` 仍能消除暗圈 → 网格内容与之后的光照状态不一致。

## 目标

在**暗圈出现的那一刻**，把现场倒出来：哪些 section 是暗的、它们的网格/光照/dirty 状态是什么。

- [x] **1. 现场快照按键**
      监听 F9（`InputConstants.isKeyDown`，不需要注册 KeyMapping，避免配置持久化）：
      按下时输出一次快照，内容：
      - 玩家绝对坐标、当前 `epoch`、帧原点；
      - 取玩家周围**最远的 32 个已加载 section**（按水平距离排序）；
      - 每个 section 输出：`pos`、`hasMesh`（是否已编译）、`sky`（中心点 sky light）、
        `block`（中心点 block light）、`dirty`（是否在待编队列）、`compiledAgoMs`（距上次编译毫秒）；
      - 一行汇总：`[RingDump] epoch=… player=… sections=32 dark=N skyZero=M noMesh=K`
      其中 `dark` = sky 与 block 都为 0 的段数。

- [x] **2. 自动报告**
      若一次快照里 `dark > 0` 且 `noMesh == 0`，额外打印这 32 段的 `sky` 分布直方图
      （0..15），用来判断是“整段全 0”还是“渐变边缘”。

- [x] **3. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“暗圈现场快照 · 59”。

## 验收

- 按 F9 只打印，不影响游戏；
- 快照能在暗圈出现时提供可判断的数据。

## 执行结果

- 隔离新世界中按下和重新按下各输出一次。重复和松开均无输出。原始采样与受控直方图的验收见 `docs/STATUS.md` 第 59 节。
- JDK 25 构建成功，已覆盖安装并核对哈希。原路线暗圈仍待同现场采样。

## 阻塞记录

（无）
