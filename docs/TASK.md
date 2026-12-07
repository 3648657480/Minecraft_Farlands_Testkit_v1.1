# 本轮任务清单（R13）

> 规则：全部勾完才算交付；中途只在“需要人类决策 / 被外部阻塞”时停止。
> 每轮覆盖本文件内容，历史留在 git 里。

## 任务：远距传送 ≤ 2 秒（方案 A：复用常规切帧事务）

参考：`docs/HANDOFF-FARTP-2026-12-03.md`

- [ ] **A1 审计 delta 假设**：确认 `FrameSwitch.migrate` 及其迁移的各容器在
      `|delta|` 达百万 section 时不依赖 int/28 位打包假设（票据、距离索引、实体段、
      结构包围盒、光照索引）。证据：文件:行 + 结论。
- [ ] **A2 实现跨帧传送**：`/tp` 目标超出当前帧安全域时，直接走常规切帧事务
      （不要求空帧、不等卸载），随后落到目标局部坐标并发送 `FrameChange`。
      保留现有断言：`|absolute − target| < 1e-6`。
- [ ] **A3 去掉空帧路径**：`EmptyFrameSwitch` 与 `FarTeleport` 的等待/超时/保存打断
      逻辑退役；若保留则标注为 probe 并在 `docs/STATUS.md` 记录。
- [ ] **A4 日志**：`[Frame] tp-far from=… to=… origin=… delta=… ms=…`
- [ ] **A5 无界面验证**：控制台 `tp` 到 2^31 附近，服务端不崩、不超时，落点误差 < 1e-6；
      复跑 `-Dfarlands.testgen=134217727,0 -Dfarlands.testgen.seam=2` 无 `Size must be positive`。
- [ ] **A6 构建 + 安装 + 提交**：`:mod:build` 成功，覆盖安装到 `26.3-A FarLands`，
      中文提交，`docs/STATUS.md` 记录验收数据。
- [ ] **A7 实机计时**：用户侧 `/tp` 到 2^31，从输入命令到能自由行动的耗时 ≤ 2 秒
      （若超过，给出分段：服务端事务 / 客户端应用帧 / 区块就绪）。

## 阻塞记录

（无）
