# 三状态（A/B/C）交付说明

> 版本：见仓库根 `VERSION`（唯一权威）。
> 三种状态的**区别仅在地形生成器等关键部分**；三者可切换、随交付。
> 方向依据：用户 2026-09-30 决定（可切换并交付；C 采用**代码行为对齐/机制对齐**）。

## 定义

| 状态 | PCL 版本条目 | 内容 | 用途 |
|---|---|---|---|
| **A** | `26.3-A 原版` | 干净 jar（原版 26.3 client，即 C 的 `.jar.bak`）、无 mod、无参数 | 正常游玩基线；**若 A 在远域出现边境现象 = 需排查的我方信号** |
| **B** | `26.3-B 原生调试` | 干净 jar、无 mod、版本 json `"jvm"` 注入 4 个旗标 | 官方"边境之地-Like"参照态（编年史素材） |
| **C** | `26.3-Fabric 0.19.5`（现部署，未改名） | fork jar（patched）+ farlands-g1 mod（无参数） | **交付本体**；目标 = 机制对齐 26.2（折返误舍入 @k0） |

## 生成 / 更新

```
powershell -ExecutionPolicy Bypass -File tools\make-abc.ps1 [-Force]
```

- 从 C 目录复制出 A/B（排除 `saves`/`logs`/`crash-reports`/`mods`；其余环境一致）；
- A/B 自动换干净 jar、清 mods、改 json `id`/文件名、`PCL\Setup.ini` 标注；
- B 自动注入 4 旗标（见下）；
- **永不改动 C**；`-Force` 才允许重建 A/B。

## 切换

- PCL 版本列表直接选 A / B / C 三个条目（各自独立目录、独立配置、独立存档）。
- 若 PCL 未立即刷新，重启 PCL。

## 隔离规则（红线）

1. **A↔C 正常坐标必须逐位一致**（oracle 回归；每次改 C 后重跑）。
2. **B 不与 C 混用**（除专门实验，且必须记录）。
3. B 的旗标是**启动时读取**（`SharedConstants` 静态初始化），不可运行中切换。

## B 的旗标（原样 4 个）

```
-DMC_DEBUG_ENABLED=true
-DMC_DEBUG_ENABLE_FARLANDS=true
-DMC_DEBUG_DISABLE_LIQUID_SPREADING=true
-DMC_DEBUG_DISABLE_FLUID_GENERATION=true
```

作用（本地反编译证据，见 `docs/PORT-26.3.md` §17.4）：
`GradientNoise.wrap` 在旗标下**跳过折返**（`return x`）；流体两旗标仅用于远域稳定。

## 验收清单

- [ ] **A**：远域（2^53 起各档 + 1.8e24 附近）**无**边境现象（若有 → 立即报告排查）
- [ ] **A ↔ C**：正常坐标逐位一致（epoch 休眠回归）
- [ ] **B**：远域出现官方 Like 塌缩（无头参照数据见 `docs/PORT-26.3.md` §17.5）
- [ ] **C**：机制对齐 26.2 —— 折返"误舍入"onset `k0 = 1,808,764,368,955,220,493,860,864`（进行中）
