# 迁移 / 换机开发指南（Project-G1.1）

> 目的：换电脑后能继续开发（含三状态部署、测试台、26.2-G1 参照对照）。
> 把整个 `C:\Project-G1.1` 文件夹带走即可（`G1-26.3-port\` 是备用便携payload）。
>
> **架构现状**：epoch（本地域 / 真实原点 / 归档重定位）已整体退役。配置只剩 7 个键；
> **世界文件里出现任何旧 epoch 键 → `POLICY VIOLATION` → 世界加载中止**；旧世界不迁移。

## 一、目录里有什么

- **仓库本体**（git）：`mod/` `patcher-core/` `patcher-cli/` `vanilla-rig/` `tools/` `docs/` `mappings.tiny` …
- **`portable\`**（随文件夹带走；已 gitignore）：
  - `deploy\26.3-Fabric 0.19.5\` = **C 状态**部署（打过补丁的 jar + mod + 世界存档 + 配置 + options）
  - `deploy\26.3-A 原版\` = **A 状态**纯原版对照（干净 jar、无 mod；启动参数已清空）
  - `artifacts\` = 原版 client jar（pristine）+ 当前 patched jar + 已构建 mod jar
  - `refs\g1-26.2-src\` = **26.2-G1 参照源码**（对照实验用；已排除 .git/.gradle/build/run）
  - `rigs\mod-run\`、`rigs\vanilla-run\` = 测试台运行目录所需的 `server.properties`/`eula.txt`
  - `saves-backup\` = 两个测试世界的额外备份（`新世界`、`新世界 (1)`）
    > 这些是 epoch 时期的存档，**不迁移**：升级后其 `farlands.properties` 里的旧键会让加载中止。

## 二、新电脑要准备

1. **JDK 25**（Adoptium；只有个别带绝对路径的脚本需要改，见下）
2. **26.3-Fabric 0.19.5**：用 PCL 下载，或直接使用 `portable\deploy\` 里的现成版本目录
3. 网络（gradle 依赖走仓库源；本仓库 build.gradle 用了 aliyun 镜像）
4. （可选）git —— 不克隆也可以，直接拷贝文件夹

## 三、脚本路径说明（已尽量改为相对/环境变量）

- `tools/exp-run.ps1`、`tools/server-test.ps1`：`$root` 已改为**脚本所在目录的父目录**（自动定位仓库）；
  日志写到 `%TEMP%\opencode\`（自动创建）。**因此换机无需修改**（若放过深路径，注意 Windows 路径长度）。
- `tools/server-test-nodel.ps1`、`tools/vanilla-run.ps1`：`$root` 同样为**脚本所在目录的父目录**
  （自动定位仓库）；日志路径仍是 `C:\Users\EASON\AppData\Local\Temp\opencode\`（换机需改，在文件开头）。
- 其它脚本（`gen-mc-sources.ps1`、`patch.ps1` 等）如含绝对路径，按需修改（在文件开头集中）。

## 四、从零复现（新机）

1. 取仓库（复制文件夹或 git clone）到任意路径。
2. 构建：
   ```powershell
   .\gradlew.bat "-Dfarlands.wide=true" "-Dfarlands.continuity=true" :mod:build :patcher-cli:build --no-daemon
   ```
   （epoch 标记已退役，构建/打补丁都不再需要 `-Dfarlands.epoch=true`。）
3. 打补丁（原版 client jar → fork jar）：
   ```powershell
   java -jar patcher-cli\build\libs\patcher-cli-1.0.3.jar --in <原版client.jar> --out <输出.jar>
   ```
   （或参考 `tools/patch.ps1`；看 patch 报告是否覆盖 wide + continuity 补丁集，出现关键补丁 SKIP 就不要部署。）
4. 部署到 `.minecraft\versions\26.3-Fabric 0.19.5\`：
   - 替换版本 jar（**保留 `.jar.bak` 原版**）；
   - `mods\farlands-g1-mod-1.0.3.jar`；
   - 三状态切换：世界 `farlands.properties` 的 `mode=vanilla|native|aligned`（或 `-Dfarlands.mode`）。
   - **旧世界**：不迁移。升级后首次加载 epoch 时代的世界会因配置里的旧键中止（`POLICY VIOLATION`）；
     请新建世界。删掉旧键也不能恢复 epoch 语义。
5. 无头测试台：
   - `mod\run\` 需有 `server.properties`（`level-seed=12345`、`online-mode=false`）与 `eula.txt`
     （可从 `portable\rigs\mod-run\` 拷）；
   - 例：
     ```powershell
     .\tools\exp-run.ps1 -Tag x -OutDir "$env:TEMP\opencode\worlds\x" -TestGen "0,0" -Rig mod -Settle 30 `
       -Extra "-Dfarlands.mode=aligned"
     ```
   - 判据 = 日志里 `gen OK region` 行的 `topY/floor/biome/sections/surfWG/floorWG/mat`（见 `docs/PORT-26.3.md`）。
6. **26.2-G1 参照**（对照实验）：
   - 把 `portable\refs\g1-26.2-src\` 复制到临时目录（例 `%TEMP%\opencode\g1ref2`）构建运行；
   - 将其 `tools\exp-run.ps1` 的 `$root` 改成该临时目录；
   - `mod\run\` 同样放 server.properties/eula.txt；
   - 坐标设定走 26.2 线自己的旧配置接口（仅该参照版本可用；26.3 本仓库已无这些键）。

## 五、当前进度 / 下一步（详见 `docs/PORT-26.3.md`）

- **epoch 架构整体退役** ✓：本地域 / 真实原点 / 归档重定位 / `/realtp` / 旧配置键全部移除；
  旧键 fail-fast（`POLICY VIOLATION`），旧世界不迁移。
- **三态保留** ✓：`mode=vanilla|native|aligned`；`aligned` = 本引擎（宽身份方向，真实坐标注入通道待 P2）；
  官方旗标 × 非 native 模式仍直接中止。
- **宽身份 opt-in** ✓（默认关）：`-Dfarlands.wide2560`（2560 身份补丁集，M1）/ `-Dfarlands.y.window`
  （远段 sidecar 存储，M2）。
- **下一步（主线）**：P2 宽坐标传送 + 真实坐标注入通道；在此之前，`aligned` 不承诺 int 范围之外的可达性。
- epoch 时期的 k0 / 折返 / 坐标注入审计记录保留在 `docs/PORT-26.3.md` 与
  `docs/EXPERIMENTS.md`（含 epoch 时期记录，不是当前可执行步骤）。

## 六、红线提醒（AGENTS.md）

- 一次一个变量；先写预期再跑；只用新世界；记录编号化；不夸大结论（R7-R10 与五条铁律）。
- `C:\Project-G1`（26.2 已发布版）**只读**，勿改。
