# MixinTA 上手文档（用于接手 / 辅助开发）

> 本文只讲 **MixinTA 本身**。G1.1 / G2 / FarLands 的具体坐标、patcher、构建 jar 流程一律不写进来；那些是使用者，不是这个库的一部分。
> 维护者：AxorBisInfinitive（上游 `AxorBisInfinitive/MixinTypeAnalysis`）。

## 1. 一句话定位

MixinTA 是一个 Fabric 模组：在 Sponge Mixin 应用之后、类定义之前，分析并改写字节码，使 `@Overwrite` 可以**改变参数/返回的表示类型**，并把这种变化安全地传播到已知调用点、局部变量和容器里。

它解决的不是"改一个方法"，而是"改一个类型表示，同时证明整批代码仍然自洽"。

## 2. 现实坐标

| 项 | 值 |
| --- | --- |
| Mod ID | `mixinta` |
| 坐标 | `love.crysh:mixin-type-analysis:0.1.0-Snapshot` |
| Java | JDK 25（classfile 69） |
| Fabric Loader | 0.20.1（我们本地测试用 0.19.5，差异见 §11） |
| Mixin | 0.8.7（`0.17.4+mixin.0.8.7`） |
| 上游构建 | **Maven**：`mvn clean verify` |
| 本地自测 | 我们额外放了 Gradle 构建，只用于在没有 Maven 环境时跑单测；**不要把它混进上游 PR** |

测试：`src/test` 下 15 个 `*Test.java` + `BytecodeFixtures`；端到端在 `exp` / `exp-fabric` / `exp-fabric-testmod`（上游仓库才有，本地 vendored 副本没有）。

## 3. 执行流（必须记住的顺序）

```
Mixin 应用 → 取固定类快照 → MixinTA 分析 → 一次性发布改写 → 类定义
```

分段看：

1. `TypedOverwriteRuntime.initialize()`：附加 Java agent（`RuntimeAgent`，`Agent-Class` + `Can-Retransform-Classes`）。
2. agent 挂 `MixinInfo.loadMixinClass`（拿 Mixin 处理后的目标类）和 `MixinTransformer.transformClassBytes`（在定义前替换字节码）。
3. `TypedOverwriteAnalyzer.prepare(originals, mixins)`：解析 `@TypedOverwrite` / `@ParameterMigration` / `@TypeRule` / `@ContainerRule`，建立目标方法与实现方法的对应。
4. `PreparedOverwrites.analyze(afterMixins)`：在**固定类集合**上做表示传播与约束求解，产出 `TransformationPlan`。
5. `plan.apply()`：统一改写（改描述符、插转换、改局部变量泛型签名），返回 `Map<类名, 字节码>`；有未解决约束就抛 `TypedOverwriteException`，**不发布部分结果**。

## 4. 核心概念

| 概念 | 含义 | 代码位置 |
| --- | --- | --- |
| `@TypedOverwrite` | 声明目标方法（`方法名+完整 JVM 描述符`）与替换实现 | `anno/TypedOverwrite.java` |
| `@ParameterMigration` | 指定哪个参数换了表示、规则类是谁、迁移身份 `id` | `anno/ParameterMigration.java` |
| `@TypeRule` | `SOURCE`（旧表示从哪来）、`READ`（读出时的空值/异常契约）、`ENCODE`（新表示如何编码回 long） | `anno/TypeRule.java` |
| `@ContainerRule` | 自定义容器的分配/读写/视图行为契约（`ALLOCATE/WRITE/READ/READ_REMOVE/CLEAR/VIEW`） | `anno/ContainerRule.java` |
| 表示（Representation） | 同一个语义值的不同 Java 类型，例如 `long` 与 `BlockPos` | `analysis/Representation*.java` |
| 约束图 | 把调用点、局部变量、容器槽位连成约束，求一致解 | `analysis/ConstraintGraph.java` |
| 容器摘要 | 内置 `List/Map/Deque/Iterator/视图` 的行为模型 | `analysis/Container*.java` |
| 诊断 | 结构化失败原因（code + 方法 + 指令下标 + 传播路径 + 候选规则） | `diagnostic/*` |

关键语义约束：

- `SOURCE` 是**替换调用**的行为契约，不是简单转换；`ENCODE` 必须纯；`READ` 承担原来拆箱时的空值检查。
- 引用类型迁移要求实现与目标**参数个数一致、返回类型一致**（返回类型变化的支持是后来加的，见 §7）。
- 分析范围是调用方给的固定类集合；不在集合里的类不会被改写，跨集合边界的传播会报未解决约束。

## 5. 代码地图

```
anno/         四个声明注解
analysis/     核心：prepare / 传播 / 约束求解 / 改写计划
  TypedOverwriteAnalyzer   入口，解析注解
  PreparedOverwrites       一个批次的上下文
  TransformationPlan       改写的唯一出口
  Container*               容器建模与摘要
  Representation*          表示与迁移身份
bytecode/     ClassFiles（读/写/校验）、ClassHierarchy（层级与 SafeWriter）、PrimitiveConversions（数值转换）
diagnostic/   Diagnostic / TypedOverwriteException / 格式化与详细度
model/        MethodKey / ProgramPoint / PropagationEdge / PlanChange
runtime/      Fabric 接入、agent、config plugin
```

读代码顺序建议：`anno/*` → `TypedOverwriteAnalyzer` → `PreparedOverwrites` → `TransformationPlan` → 再看 `Container*` 与 `Representation*`。

## 6. 诊断与失败模式

失败统一抛 `TypedOverwriteException`，`-Dmixinta.diagnostics=verbose` 打印完整传播路径。

常见 code（看到先查这几类）：

- `TARGET_NOT_FOUND` / `MISSING_MIXIN_TARGET` / `IMPLEMENTATION_MISSING`：注解选择器或实现写错，或目标方法已在当前字节码里不存在（例如已被别的补丁改过）。
- `MISSING_HIERARCHY`：分析需要某个类的父类/接口信息，但 classpath 里没有。**这是最容易误判的一条**：不是逻辑错，是喂给分析器的类不够。
- `RETURN_TYPE_NOT_IMPLEMENTED` / `VIRTUAL_DISPATCH_NOT_IMPLEMENTED` / `METHOD_HANDLE_NOT_IMPLEMENTED`：能力边界，见 §7。
- `CONTAINER_FACT_CONFLICT` / `REPRESENTATION_PLAN_CONFLICT`：同一存储被赋了两种表示，或两个迁移计划互相矛盾。

## 7. 已知限制与可做的方向

按"值得做且边界清楚"排序：

1. **返回类型迁移**：已支持 primitive 返回类型变化（`PrimitiveConversions.isSupported`），调用点插 `新→旧` 转换。**引用类型返回**仍未支持。
2. **虚拟派发**：目标方法被子类覆盖时报 `VIRTUAL_DISPATCH_NOT_IMPLEMENTED`。可选路线：要求方法 `final`（当前规避手段），或枚举已知实现并统一迁移。
3. **方法句柄**：`Foo::getX` 这类 `Handle` 不会被改写。当前只能在调用方加静态桥；库内支持需要在改写时同步替换 `LDC Handle` 与 `invokedynamic` 的 bootstrap 参数。
4. **继承的 owner**：调用点写的是子类（实际方法声明在父类）时，分析器按声明类归一化；未归一时会漏匹配。
5. **Stream / Spliterator / bulk 操作**：容器摘要尚未覆盖，遇到会报未解决约束。
6. **参数迁移的组合**：多个参数同时迁移、迁移身份 `id` 的冲突处理，测试覆盖偏薄。

做任何一条之前，先补一个**最小失败用例**（fixture + 断言当前诊断 code），再改实现。

## 8. 知识点要求

### P0（不补就没法改）

- **Java 类型与数值转换**：primitive 宽度、显式/隐式转换、`L2I/I2L` 的语义；泛型擦除（为什么容器里的表示要改签名而非只改值）。
- **JVM 字节码**：方法描述符、`invokevirtual/invokestatic/invokedynamic`、`checkcast`、栈帧与 `COMPUTE_FRAMES`、`maxStack/maxLocals`。
- **ASM tree API**：`ClassNode/MethodNode/InsnList`、`MethodInsnNode`、`Handle`、`AnalyzerAdapter`/`ClassWriter` 的常见坑。
- **Sponge Mixin 基本模型**：`@Mixin`/`@Overwrite`/`@Shadow`、`MixinInfo`、目标类解析、`remap`、config plugin。
- **能读堆栈与诊断**：`VerifyError`、`NoSuchMethodError`、`ClassFormatError` 分别意味着什么。

### P1（决定改动质量）

- **数据流/约束求解基础**：定点迭代、并查集式约束合并、为什么"一次扫描"不够。
- **Fabric Loader 生命周期**：entrypoint 时机、JiJ、`fabric.mod.json` 的 `custom` 段。
- **Java agent 与 Instrumentation**：`agentmain`、retransform 限制、为什么要把分析放在定义前。
- **JUnit 5 + 字节码 fixture**：用真实编译产物做输入，而不是手写 ASM 期望值。

### P2（做深才有用）

- 泛型签名（`Signature` 属性）改写规则；
- `invokedynamic` / lambda metafactory 的 bootstrap 参数结构；
- Minecraft/Fabric 生态里的混淆与 remap（只影响使用者，不影响库本身）。

## 9. 两周上手路径（每天 1–2 小时）

1. **跑通**：`mvn clean verify`（或本地 Gradle 单测），确认 15 个测试类全绿。
2. **读一个完整用例**：`TypedRepresentationTest` + 它用的 fixture，画出"调用点 → 约束 → 改写"的路径。
3. **读失败用例**：`TypedBatchBoundaryTest`、`TypedContainerTest`，理解"为什么不发布部分结果"。
4. **加一个测试**：给 `@TypeRule` 的 `READ` 契约加一个空值用例（应该抛什么、诊断 code 是什么）。
5. **挑一个 §7 的方向**：先写失败用例，再动实现；PR 里必须包含"失败 → 通过"的对照。

## 10. 协作约定

- 上游用 Maven，不要提交本地 Gradle 构建产物。
- 改动尽量小、单一目的；一个 PR 只做一件事，附带测试。
- 提交信息写"为什么"，不要只写"改了什么"。
- PR 描述可以用中文（维护者接受），但代码注释/标识符用英文。
- 不要为了让测试过而放宽诊断；诊断是产品的一部分。
- 破坏性变更（注解语义、诊断 code）要在 PR 里显式列出迁移方式。

## 11. 常见坑（都是实际踩过的）

1. **层级缺失不是逻辑错**：`MISSING_HIERARCHY` 多半是喂给分析器的 classpath 不全（把依赖 jar 都给它）。
2. **方法句柄是漏网之鱼**：`Class.getDeclaredMethod` 式的引用不会走调用点改写，运行期才 `NoSuchMethodError`。
3. **虚拟派发**：目标方法被覆盖时，改父类签名会让子类调用点全部失配；当前策略是要求 `final`。
4. **批次一致性**：一次分析内的类必须来自同一份字节码快照，混用会导致"改写后校验失败"。
5. **SafeWriter**：`ClassWriter.getCommonSuperClass` 在类不可加载时会抛 `TypeNotPresentException`，要用带 `ClassLoader` 的 writer 或在无法解析时回退 `java/lang/Object`。
6. **Loader 版本差异**：0.19.5 与 0.20.1 的 `MixinInfo` 内部结构有差别，hook 点要对版本做兼容，别假定单版本。
7. **不要运行时改字节码失败后继续**：agent 失败要显式抛错，返回空字节数组会造成 `ClassFormatError: Truncated class file`（很难查）。
