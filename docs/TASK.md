# 绝对坐标 BigInteger 迁移

- [x] 核对工作树与安装基线。分支 migration/moving-origin-int，HEAD 7f8732c，工作树干净，旧 JAR SHA-256 为 E1A6F9B5ACCBA61D815F97544092D61DB298FE067D1944FAF62BE3489C9E1644。
- [x] 迁移坐标和调用点。局部坐标保持 int，结构和客户端帧消息窄化异常含原值，`:mod:compileJava` 通过。
- [x] 验证坐标与存储。零帧和超过 2^63 的正负轴往返、±2^27 路由边界、重新打开临时目录后的远端独立列及旧 long NBT 均通过，见 `PASS frame-bigint-v1`。
- [x] 构建与安装。`:mod:build` 通过，`javap` 核对新签名，构建与安装的 JAR SHA-256 一致，已使用安装路径下的 JAR 运行自检。
- [x] 在 STATUS 留证并中文提交。验收结果与代码在同一提交。
