# 上游回馈：MixinTypeAnalysis 返回类型迁移

来源：`https://github.com/AxorBisInfinitive/MixinTypeAnalysis`（MIT）。
我们在 W2（跨 int 坐标）中使用该项目，并把缺失的**原始类型返回类型迁移**补成可直接合并的补丁。

## 0. 规模

补丁只动 3 个文件、64 行，不含我们的构建工具与权宜实现：

| 文件 | 行数 |
|---|---|
| `analysis/TypedOverwriteAnalyzer.java` | +4 / -1 |
| `analysis/TransformationPlan.java` | +9 |
| `analysis/ReturnTypeMigrationTest.java`（新增） | +52 |

已在提交前的干净树上验证：`git apply --check` 通过、`git am` 通过。

## 1. 本地操作（你的 fork）

```powershell
git clone https://github.com/3648657480/MixinTypeAnalysis C:\MTA-PR
cd C:\MTA-PR
git checkout -b feat/return-type-migration
git am "C:\Project-G1.1\docs\upstream\return-type-migration.patch"
git push -u origin feat/return-type-migration
```

打开：
`https://github.com/AxorBisInfinitive/MixinTypeAnalysis/compare/master...3648657480:feat/return-type-migration?expand=1`

## 2. PR（中文，可直接粘）

**标题**

```
feat: 支持原始类型返回值迁移（@TypedOverwrite）
```

**正文**

```
目前 @TypedOverwrite 只支持参数迁移，返回值类型不同会直接报
RETURN_TYPE_NOT_IMPLEMENTED。这个 PR 补上最小可用的一层：

- TypedOverwriteAnalyzer.validateMigration：返回值不同时，若
  PrimitiveConversions.isSupported(newReturn, oldReturn)（如 long -> int）
  则放行；
- TransformationPlan.adaptCall：改写调用点描述符后，在调用之后插入
  新返回值→旧返回值的转换；未迁移的调用点保持旧静态类型，仍能通过校验；
- 新增 ReturnTypeMigrationTest：int getX() -> long getX()，验证旧 ()I 消失、
  调用点变成 ()J、并插入一个 L2I。

不是纸面改动：我在真实客户端（26.3 + Fabric）上做了构建期离线分析，
整 jar 11383 个类、888 个调用点，客户端可以正常启动。

测试：
gradlew test --tests love.crysh.mixinta.analysis.ReturnTypeMigrationTest
通过。

另外两个点我暂时在自己的构建工具里绕过了，可能值得上游考虑（不阻塞本 PR）：
1. 方法句柄未迁移：Vec3i::getX 这类 method handle 会报
   METHOD_HANDLE_NOT_IMPLEMENTED，我用静态桥绕过了；
2. 继承 owner 未解析：BlockPos.getX()（声明在 Vec3i）不会被识别为调用点，
   我在分析前把 owner 归一化到声明类。

如果方向合适，我可以继续把这两块也做成上游实现。
```

## 3. 两个 Issue（可选，不混进 PR）

**Issue A — method handles 未迁移**

> 被迁移的方法作为方法引用（如 `Vec3i::getX` 出现在 Codec/StreamCodec）时会报
> `METHOD_HANDLE_NOT_IMPLEMENTED`。我目前把它改写成同签名的静态桥。
> 如果分析器能自动生成桥并重写句柄，会更完整。

**Issue B — 继承 owner 未被识别为调用点**

> `BlockPos.getX()`（方法声明在 `Vec3i`）不会被识别为目标调用点，迁移后旧描述符
> 调用会 `NoSuchMethodError`。我在分析前把 owner 归一化到声明类；
> 放进 `CallSite` 解析会更稳。

## 4. 署名

`docs/W2-SOURCE-FORK.md` 与 `docs/STATUS.md` 注明：构建期类型迁移基于
AxorBisInfinitive 的 MixinTypeAnalysis（MIT），并回链上游仓库。
