# Minecraft_Farlands_Testkit_v1.1
> **中文** | [English](README.md)
> 版本：见仓库根目录 `VERSION`（唯一权威）

> **1.0.0 有致命远域崩溃，请升级到最新版**（见 [CHANGELOG.md](CHANGELOG.md)）。
> 启动横幅显示 `1.0.0` 的话就更新。

> **状态**：**epoch 架构已退役**（本地域 / 真实原点 / 归档重定位全部移除）。
> 当前阶段是**宽身份 opt-in**：引擎走宽坐标方向，真实坐标传送/注入通道留待 P2。

一个 **26.3 移植**的边境之地工具集，方向是**宽坐标（宽身份）**——
不缩放、不假坐标、地形真实。模组的目标是让 26.3 管线在正常坐标下与 26.2 G1 线行为一致，
再把坐标身份与存储向远域推进。

**玩家指南**：[中文](docs/USAGE.md) | [English](docs/USAGE.en.md)

## 这个仓库是什么（以及不是什么）

本仓库**只包含原创代码**：ASM 补丁库、独立 CLI、Fabric 模组（mixins + 工具类）。
**不包含任何 Minecraft 源码、反编译产物或游戏文件**。

补丁工具读取**你自己提供**的 Minecraft 客户端 jar（你从 Mojang 合法获取的副本），
在你的机器上就地改写字节码。

## 功能

- **26.3 移植工具链**：ASM 补丁库 + 独立 CLI + Fabric 模组（mixins + 工具类）；
  fork jar 按身份补丁（wide + continuity）打，epoch 标记补丁已退役。
- **三态切换**（`mode=vanilla|native|aligned`）：原版 26.3 生成器、官方调试
  "边境之地-Like"参照（跳过坐标折返 + 关流体）、或本引擎（宽身份方向）。
  非法值会中止世界加载。
- **配置 fail-fast**：7 个键（`mode`、`fluid_tick_limit`、`debug`、`testgen`、
  `testgen_stop`、`testgen_settle`、`testspawn`）。世界配置里出现任何旧 epoch 键
  即被拒（`POLICY VIOLATION` → `FarConfig.ConfigException`）；旧世界不迁移。
- **流体 tick 限流**：压力测试发现的递归流体 tick 爆炸守卫。
- **宽身份 opt-in（实验性，默认关）**：2560 身份（`-Dfarlands.wide2560`）与
  远段 sidecar 存储（`-Dfarlands.y.window`）。属实验开关，不是用户手册。

## 环境要求

- **Java 21 或更新（推荐 25）**。⚠️ 若 `java -version` 显示 `1.8`，直接 `java -jar` 会报
  `UnsupportedClassVersionError`——用分发包里的 `patch.bat` 会自动挑 Java 21+。
- 你自己合法获取的 **Minecraft 26.2 客户端 jar**（需为命名/mojmap 的版本 jar，例如 Fabric 的
  `...\versions\26.2-Fabric 0.19.3\26.2-Fabric 0.19.3.jar`）。

## 下载（推荐，一次搞定，无需编译）

从 [Releases](https://github.com/3648657480/Minecraft_Farlands_Testkit_v1.1/releases) 下载**最新版分发包**
`FarLands-G1-<版本>.zip`。**一个文件，解压即含**：

- `patcher-cli-<版本>.jar` —— 给你自己的客户端 jar 打补丁的命令行工具
- `farlands-g1-mod-<版本>.jar` —— Fabric 模组
- `docs/`（玩家指南）+ `INSTALL.md`（一页安装说明）+ `README` + `LICENSE`

解压后照其中的 `INSTALL.md` 走即可。**你不需要编译本项目。**

## 重要提示（务必先看）

1. **必须移除 / 禁用 Fabric API**（`mods\fabric-api-*.jar`）：本项目自带所需功能，且其 mixin 与 Fabric API
   冲突——`mods\` 里只放 `farlands-g1-mod-*.jar`，否则标签页 / 配置可能不生效。
2. **版本必须对上**：补丁针对 **Minecraft 26.2 + Fabric Loader 0.19.3**；请用 `26.2-Fabric 0.19.3`。
3. **替换的是版本 jar**：把 patch 出来的 `..._fork.jar` 改名为原来的版本 jar 名来**替代原 jar**（原版先备份）。
4. **关闭启动器的「文件校验 / 完整性校验」**：jar 已被改写、不再是 Mojang 签名，开着校验会被判损坏或被自动修复覆盖。
5. **建议用离线账号启动（不要用正版登录）**：改过的客户端与正版鉴权/完整性流程不兼容。（请自备合法游戏副本。）
6. **正常现象**：patcher 会丢弃 2 个 jar 签名文件，故输出比输入少 2 项；语言/材质/目录等其余条目**原样保留**。

## 安装

1. **备份**：把版本目录里的 `26.2.jar` 复制成 `26.2.jar.bak`。
2. **打补丁**：运行分发包里的 **`patch.bat`**（把客户端 jar 拖上去即可；它会自动挑 Java 21+ 并处理
   路径），或手动运行 `patcher-cli-<版本>.jar`——命令与路径注意事项见 [docs/USAGE.md](docs/USAGE.md) §1.1。
3. **替换**：用 fork jar 作为该版本的 jar。
4. **放模组**：把 `farlands-g1-mod-<版本>.jar` 放进 `mods/`。
5. **启动**：横幅显示 `[FarLands-G1] <版本> no-epoch build (wide identity)` 即成功。
6. **建世界**：在 FarLands 标签页选择 `mode` / 调试 / 流体 / 测试选项。

完整流程见 [docs/USAGE.md](docs/USAGE.md)。

## 从源码构建（仅开发者）

```
gradlew clean build
```

产物在 `patcher-cli/build/libs/` 与 `mod/build/libs/`。只有想改代码或自己编译时才需要。

## 游戏内

当前版本**没有传送命令**：`/realtp` 已随归档重定位一起移除，玩家无法到 int 范围之外。
宽坐标传送属后续 P2 / 宽身份工作。

## 距离现象（历史记录）

2^53 起的远域阈值、k0 / 「奶酪墙」与 double 精度极限记录保留在
[docs/EXPERIMENTS.md](docs/EXPERIMENTS.md) 与 [docs/PORT-26.3.md](docs/PORT-26.3.md)。
它们是在已退役的 epoch 架构下取得的**特定实验条件下的特定结果**，不构成对外部记录的更正
（R10）。当前版本无法传送到那里，不要把历史坐标当成当前可执行步骤。

## 文档

- [docs/USAGE.md](docs/USAGE.md) / [docs/USAGE.en.md](docs/USAGE.en.md) - 玩家指南（安装、配置入口、安全）
- [docs/CONFIG.md](docs/CONFIG.md) / [docs/CONFIG.en.md](docs/CONFIG.en.md) - 配置参考 + 预设组合
- [docs/THREE-STATES.md](docs/THREE-STATES.md) - 三态（vanilla / native / aligned）
- [docs/MIGRATION.md](docs/MIGRATION.md) - 迁移 / 换机 / 部署指南
- [docs/EXPERIMENTS.md](docs/EXPERIMENTS.md) - 实验协议、F0 结果、远域现象表
- [docs/REVIEW.md](docs/REVIEW.md) - 架构复习（坐标域、机制）
- [docs/ROADMAP.md](docs/ROADMAP.md) - 里程碑与教训
- [docs/WORKFLOW.md](docs/WORKFLOW.md) - 构建/测试/部署工作流
- [docs/UNLOCK-DESIGN.md](docs/UNLOCK-DESIGN.md) - 解限模式设计稿（opt-in 实验室工具，不并入默认构建）
- [AGENTS.md](AGENTS.md) - 约束性红线（R7-R10）与五条铁律
- [docs/archive/](docs/archive/) - 历史设计文档（E 线、宽化容器）

## 许可

MIT。本项目不分发任何 Minecraft 资产；所有 Minecraft 代码均由用户在自己机器上
从自己的副本就地打补丁。
