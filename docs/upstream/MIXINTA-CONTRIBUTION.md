# 上游回馈：MixinTypeAnalysis 返回类型迁移

来源：`https://github.com/AxorBisInfinitive/MixinTypeAnalysis`（MIT）。
我们在 W2（跨 int 坐标）中使用了这个项目，并把缺失的**原始类型返回类型迁移**补成了可直接合并的补丁。

## 1. 补丁内容（`return-type-migration.patch`）

两个库文件 + 一个 JUnit 测试：

- `TypedOverwriteAnalyzer.validateMigration`：返回类型不一致时，如果新→旧是受支持的数值转换（如 `long → int`），不再报 `RETURN_TYPE_NOT_IMPLEMENTED`；
- `TransformationPlan.adaptCall`：改调用点描述符后，在调用后插入**新返回值→旧返回值**的转换指令，未迁移的调用点安全截断；
- `src/test/java/.../ReturnTypeMigrationTest.java`：`int getX()` → `long getX()`，验证调用点改写成 `()J`、插入 `L2I`、执行结果正确。

已在本地用 JUnit 5 跑通：

```
gradlew -p third_party/mixinta test --tests love.crysh.mixinta.analysis.ReturnTypeMigrationTest
BUILD SUCCESSFUL
```

## 2. PR 标题与描述（英文，可直接用）

**Title:** `feat: primitive return-type migration for @TypedOverwrite`

**Body:**

> `@TypedOverwrite` currently only supports parameter migrations; a different
> return type is rejected with `RETURN_TYPE_NOT_IMPLEMENTED`.
>
> This patch adds primitive return widening/narrowing:
> - the analyzer accepts a return change when
>   `PrimitiveConversions.isSupported(newReturn, oldReturn)`;
> - `TransformationPlan.adaptCall` rewrites the call-site descriptor and
>   inserts the narrowing/widening instructions after the invocation, so
>   untouched call sites keep the old static type and still verify.
>
> `ReturnTypeMigrationTest` covers `int getX()` → `long getX()`:
> the old `()I` method disappears, the call site invokes `()J` and a single
> `L2I` restores the caller's expectation.
>
> This is the minimal, behaviour-preserving slice: call sites are not yet
> propagated to the new representation — that is the bigger feature.

## 3. 另外两个 Issue（我们没放进 PR，属于设计层）

**Issue A — method handles are not migrated**

> When a migrated method is referenced as a method handle (e.g.
> `Vec3i::getX` in a `Codec`/`StreamCodec` constant), analysis fails with
> `METHOD_HANDLE_NOT_IMPLEMENTED`. We currently work around it by rewriting
> the handle to a synthetic static bridge with the old descriptor. Upstream
> support (rewrite handle + bridge generation) would make this transparent.

**Issue B — inherited call owners are not resolved**

> Calls through a subclass owner (`BlockPos.getX()` where `getX` is declared
> in `Vec3i`) are not recognised as target call sites; after migration they
> fail with `NoSuchMethodError` on the old descriptor. Our build-time tool
> normalises owners to the declaring class before analysis. Doing this in
> `CallSite` resolution would remove a sharp edge.

## 4. 我们这边的署名

在 `docs/W2-SOURCE-FORK.md` 与 `docs/STATUS.md` 中注明：构建期类型迁移基于
AxorBisInfinitive 的 MixinTypeAnalysis（MIT），并回链上游仓库。
