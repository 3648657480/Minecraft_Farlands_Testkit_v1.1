# 本轮任务清单（R13）— 编译积压时间序列（第七批）

> 第六轮结论：暗圈 = 网格缺失带（`surface=600 noMesh=349 darkMesh=0 okMesh=251`），不是光照。
> 怀疑来源：`ClientRenderShift` 切帧时取消所有在途编译并重新标脏，造成一次编译积压。

## 目标

用**时间序列**判断 `noMesh` 是切帧特有的尖峰，还是稳态飞行本来就追不上。

- [x] **1. 自动 survey**
      每 100 客户端 tick（约 5 秒）自动输出一行（复用第六轮的统计逻辑，不再需要按键）：
      ```
      [RingAuto] t=<ms> epoch=<n> surface=… noMesh=… darkMesh=… okMesh=… compileQueue=…
      ```
      `compileQueue` 取渲染调度器待编任务数（字段名以 javap 为准；取不到写 -1）。
      只在玩家移动或切帧后 10 秒内输出，静止时静默。

- [x] **2. 切帧标记**
      切帧发生时额外打一行 `[RingAuto] switch epoch=… sections=… reDirtied=…`，
      便于把尖峰与切帧对齐。

- [x] **3. 构建 + 安装 + 提交**
      `:mod:build` 成功、覆盖安装、中文提交、`docs/STATUS.md` 追加“编译积压时间序列 · 61”。

## 验收

- 一次飞行即可看出：切帧后 `noMesh` 是否突然抬升并在若干秒内回落；
- 若稳态 `noMesh` 也维持高位，则问题在编译吞吐，不在切帧。

## 阻塞记录

（无）
