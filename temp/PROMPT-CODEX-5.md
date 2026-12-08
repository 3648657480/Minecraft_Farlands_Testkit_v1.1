你在 `C:\Project-G1.1` 工作。用户已授权你修改仓库（workspace-write）。不要安装到游戏目录、不要启动游戏、不要联网。

## 任务

实现一个**构建期字节码变换器** `tools/typed/WidenParams.java`，把指定方法签名里的两个 `int` 参数（X、Z）加宽为 `long`，并让整条调用链继续可验证。

背景：Minecraft 26.3 的密度采样接口是
`F sampleValue(SamplerContext ctx, int x, int y, int z)`，
在 |x|,|z| ≥ 2^31 时无法表达绝对坐标。目标签名：
`F sampleValue(SamplerContext ctx, long x, int y, long z)`
以及 `void sampleVolume(SamplerContext ctx, DensityBuffer buf, DensityVolume vol)`（这个只改 `DensityVolume` 的原点字段，不改签名）。

jar 里声明 `sampleValue(SamplerContext;III)F` 的实现方法共 **120 个**（可用 `tools/typed/CountSamplers.java` 复现）。

## 必须满足的不变量

1. **默认域行为逐位不变**：|x|,|z| < 2^31 时，变换后计算结果与原 jar 完全一致。
2. 方法体内部的格点/数组下标运算继续用 **int**：加宽后的 long 参数在方法入口转成 int 局部变量，原有指令继续引用这些 int 局部变量。
3. 为每个被加宽的方法保留一个**旧描述符的桥方法**，内部调用新方法并做 `I2L`、返回原值，保证未迁移调用点仍能链接。
4. 调用点：调用被加宽方法时改写描述符并插入 `I2L`（参数本来就是 long 时不插）。
5. 方法句柄（`LDC Handle`、`invokedynamic` 的 bootstrap 参数）同样要指向新方法或桥方法，不能留悬空引用。
6. 变换后每个类必须能通过 `ClassReader` 重新读取，且 `ClassWriter.COMPUTE_FRAMES` 不依赖不可加载的类（用自定义 writer，`getCommonSuperClass` 失败时回退 `java/lang/Object`）。

## 关键难点（请明确给出你的做法）

- 参数加宽后**局部变量槽位会移位**（long 占两个槽）。请选择一种实现并说明理由：
  (a) 在方法末尾新增 int 局部变量，入口 `LLOAD` + `L2I` + `ISTORE`，然后把方法体内对原参数槽的 `ILOAD/ISTORE` 全部重写到新槽；
  (b) 其它方案。
  注意 `this`（非静态）和 `SamplerContext` 参数会占据前面的槽位，必须按描述符正确计算。
- 方法体里可能存在对参数的 `ISTORE`（覆盖写）；重写时要保证语义一致。

## 交付

1. `tools/typed/WidenParams.java`：CLI `WidenParams in.jar out.jar`，规格（owner 前缀、方法名、参数位置）写在常量里，先只处理 `sampleValue`。
2. 一个自包含的测试夹具：用 `javac` 生成几个类（接口 + 两个实现 + 一个调用方，包含 int 运算、long 参数调用、方法句柄），跑变换，再用 `java` 执行变换后的类，断言：
   - 默认域结果与变换前一致；
   - 边界值（x=3_000_000_000）在变换后调用新方法时参数没有被截断；
   - 旧描述符桥仍可被 int 调用方调用。
3. 运行测试并把输出贴出来；不要动 `mod/`、`widesrc-typed/` 之外的业务代码。

如果实现过程中发现上述不变量无法同时满足，停下来说明冲突点，不要硬改。
