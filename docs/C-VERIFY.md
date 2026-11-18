# C 验证步骤（用户机）

> 本机（开发容器）客户端环境不可用：窗口创建后原生崩溃（0xC0000005 / 0xC0000409），空 client mixin 也会崩。
> 视觉验收只能在有正常显示/GPU 会话的机器上做。

## 前置

- 构建：`.\gradlew.bat :mod:build`（或 `runClient`）。
- 世界需要带 sidecar：`<world>/farlands_chunks/*.g1c`（用服务端 `/farlands wide read` 生成过 sidecar 的世界）。
- JVM 参数：`-Dfarlands.wide2560=true -Dfarlands.wide_chunk_save=true -Dfarlands.testgen.widegizmo=true`
- 客户端与服务端必须是同一个打了 wide 补丁的 jar（客户端 `runClient` 自动满足）。

## 一步验证（自动 demo）

1. 世界里已有 sidecar（`<world>/farlands_chunks/*.g1c`）。
2. 启动客户端时加：`-Dfarlands.testgen.clientdemo=true`（宽 chunk 数据从世界目录自动读入，玩家会被固定在目标 chunk，gizmo 自动开启）。
3. 进入单人世界后按 **F3**，预期看到红色线框盒 + 地形点云（每列地表一个点）。
4. 客户端日志应出现：`[CLIENTDEMO] loaded=1 target=<x>,<z>`、`[WIDECLIENT] stored ...`。

无头已验：`[LOADDIR] accepted=1 target=1099511630121,-1099511634565`（目录扫描+解码路径）。
## 最短验证（单人命令版）

1. 启动客户端进入该世界（作弊开启）。
2. 执行：
   - `/farlands wide load 1099511630121 -1099511634565`
   - `/farlands wide send 1099511630121 -1099511634565`
3. 执行传送（把 `<你>` 换成玩家名）：
   - `/tp <你> 1.7592186081944E13 100 -1.7592186153032E13`
4. 按 **F3**（确保 debug 渲染开启）。
5. 预期：在你周围看到该宽 chunk 的红色线框盒（AABB，y −64..320）。

## 预期与已知限制

- 这是**调试渲染**，不是 vanilla chunk 渲染：没有方块贴图、光照、碰撞；只证明宽坐标几何能被正确绘制。
- 传送后服务端的 chunk 跟踪仍走 int 视图，可能出现 chunk 不加载/回拉；本轮只验证渲染几何。
- 若盒子不出现：先确认 `WideClientChunks` 收到了 `send`（客户端日志应有 `[WIDECLIENT] stored ...`），再确认属性是 `=true`（`Boolean.getBoolean` 只认 `true`）。

## 无头可验证的部分（开发容器已做）

- `[PAYLOAD] ok=true / packetOk=true`：载荷与包级编解码；
- `[WIDECLIENT] stored ... / [CLIENTQUERY] match=true checked=36864`：客户端解码与方块查询；
- `[GIZMO] captured=1 match=true minX≈1.7592e13`：宽坐标 AABB 几何精确、无 int 截断。
