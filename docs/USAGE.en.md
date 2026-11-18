# FarLands G1 Manual

> Version: see repo-root `VERSION` (the single authority)
> **1.0.0 has a fatal far-domain crash - upgrade to the latest version** (see CHANGELOG.md).
> Style: Strict Respect Style.
> Directive, but explains why; zero-tolerance, but consequences are verified;
> gives freedom, but does not indulge ignorance.
> Every consequence below carries a verification status. Unverified items are
> treated as red lines by default.
>
> **Current stage**: the epoch architecture (local domain / real origin /
> archive relocation) is fully retired. Configuration has only `mode`,
> `fluid_tick_limit`, `debug` and the test-harness keys; a retired epoch key
> aborts the world load.

---

## 1. Instructions

### 1.1 Install

First download the **latest** bundle `FarLands-G1-<version>.zip` from
[Releases](https://github.com/3648657480/Minecraft_Farlands_Testkit/releases). **One file**; unzip to get
`patcher-cli-<version>.jar`, `farlands-g1-mod-<version>.jar` and `docs/`
(`<version>` = the release page / repo-root `VERSION`; **you do not need to build the project**).

**Prerequisite**: Java **21 or newer (25 recommended)**. If `java -version` shows `1.8`, `java -jar`
fails with `UnsupportedClassVersionError` - use the bundled `patch.bat` (auto-picks Java 21+), or point
at a Java 21+ `java.exe` explicitly. The input jar must be a **named (mojmap)** 26.2 version jar (e.g.
the Fabric `...\versions\26.2-Fabric 0.19.3\26.2-Fabric 0.19.3.jar`).

Execute:

1. Back up the original jar (copy it to `26.2.jar.bak`)
2. Patch - **Option A (recommended)**: drag your client jar onto **`patch.bat`** (auto-picks Java 21+,
   writes `..._fork.jar` next to it).
   **Option B (manual)**: `cd` into the bundle folder and use full paths:

```powershell
java "-Dfarlands.wide=true" "-Dfarlands.continuity=true" `
  -jar patcher-cli-<version>.jar `
  --in  "<full path to your 26.2 client jar>" `
  --out "<full path to the fork jar>"
```

   (If your default `java` is 1.8, replace `java` with a Java 21+ path such as
   `C:\Program Files\Java\jdk-21\bin\java.exe`. The `--out` file must not already exist. The epoch-marker
   patch was retired with the architecture - **do not pass `-Dfarlands.epoch=true` any more**.)

3. Replace the same-named jar in the versions folder with the fork jar
4. Put `farlands-g1-mod-<version>.jar` into `mods\`
5. Launch (the banner `[FarLands-G1] <version> no-epoch build (wide identity)` means success)

### 1.2 Configuration entry points

Configuration is set **before world creation**, or edited in a file **after
leaving the world** - **never from inside a running world**:

1. **Create-world screen**: three tabs (**FarLands** for `debug` / `fluid_tick_limit`,
   **Terrain** for `mode`, **Test** for the test-harness keys) are written
   to `farlands.properties` before generation.
2. **Global template**: `config\farlands-g1.properties` (auto-created at mod
   init) - the defaults for new worlds.
3. **World file**: `<world folder>\farlands.properties` - edit it **outside**
   the world; it applies when you re-enter.

Per-key details: [configuration guide](CONFIG.en.md) section 0. A retired epoch key
(`epoch_x` etc.) triggers `POLICY VIOLATION` and aborts the world load; old worlds
are not migrated.

---

## 2. Parameters

Config file: `world\farlands.properties` (auto-created). Re-enter the world
after editing.

| Parameter | Meaning | Range | Wrong-value consequence | Why this limit |
|---|---|---|---|---|
| `mode` | Terrain-generator state | `vanilla` / `native` / `aligned` | Invalid -> **world-load aborted** | Three fixed semantics; a typo must not silently fall back |
| `fluid_tick_limit` | Fluid ticks per game tick | >= 0 (0 = unlimited) | Negative -> **world-load aborted**; too large -> CPU saturation in anomalous terrain (see R4) | 0 is valid semantics (off); negative is an error |
| `debug` | Log level | `0`-`3` | Out of range -> **world-load aborted**; `3` -> large output (see R3) | Four fixed levels; out-of-range is an error |

Test-harness keys (`testgen` / `testgen_stop` / `testgen_settle` / `testspawn`) are for headless test
worlds only - see [configuration guide](CONFIG.en.md) section 1.4.

JVM flags override: `-Dfarlands.<key>=<value>`. Priority JVM > world file >
global template; JVM flags are not persisted. See [configuration
guide](CONFIG.en.md) section 3. Retired epoch JVM keys are no longer read.

---

## 3. Red lines

### R1: Keeping epoch semantics on an old world / old config

Prohibited: loading an old world or old config that still carries epoch keys,
or writing the old keys back into `farlands.properties` by hand.

Reason: epoch-era worlds were stored against a local domain + real origin. The
current engine no longer has that architecture, and old worlds are **not
migrated**; running with the old values would make the engine interpret old
saves against wrong assumptions.

Verification: implemented (code path) - any retired key -> `POLICY VIOLATION` ->
`FarConfig.ConfigException` -> world load aborted.

Disposition: create a fresh world. Deleting the old keys cannot restore epoch
semantics; a correct interpretation path for old saves does not exist.

### R2: Malformed configuration

Prohibited: launching with invalid values.

Reason: an old key or an out-of-range value aborts the world load; a silent
fallback hides the mistake.

Verification: tested (`debug=5` -> `POLICY VIOLATION` + world load aborted).

Disposition: `POLICY VIOLATION` -> throws `FarConfig.ConfigException`; the
world load aborts into a normal crash report and the shutdown sequence (hooks
included) runs. **The system will not let you run with a broken config.**

### R3: `debug=3` for normal play

Prohibited: `debug=3` outside short diagnostic sessions.

Reason: large trace output; disk and performance pressure.

Verification: simulated (log-volume reasoning). **Not measured - treated as a
red line.**

Disposition: none (user responsibility). Short diagnostics only.

### R4: Disabling the fluid limit in anomalous terrain

Prohibited: `fluid_tick_limit=0` in a water-column world.

Reason: every fluid block runs a recursive slope search; anomalous terrain
surges the fluid tick count and keeps the server thread busy in RUNNABLE
(watchdog-confirmed stack).

Verification: tested (2026-09 stress test: `Can't keep up! 95 ticks behind`,
ending in AppHang).

Disposition: none (user responsibility). Keep the default 2000.

### R5: Switching `mode` in an irreplaceable world

Prohibited: experimenting with the three `mode` generators in a world you
cannot replace.

Reason: the three modes use different terrain generators; switching affects
**newly generated** chunks only and makes new terrain discontinuous with the
old terrain.

Verification: three modes generate without crashing: **tested** (epoch-era
headless rig); terrain discontinuity: **unverified - treated as a red line.**

Disposition: none (user responsibility). Experiment in a fresh world.

### R6: Long sessions in phenomenon zones

Prohibited: long play beyond 2^53.

Reason: phenomenon geometry is extremely heavy. At 32 render distance the
vertex count reaches hundreds of millions (8GB of vertex buffers, ~3fps on an
iGPU); once virtual memory runs out the main thread starves (input dies while
the render thread keeps drawing).

Verification: tested (2026-09 stress test: AppHangB1, killed via Task Manager).

Disposition: none (user responsibility). Short visits/screenshots are fine;
leave the area for long play.
Note: this build has no teleport command (`/realtp` was removed with archive
relocation), so players cannot reach beyond the int range; this red line takes
effect again once wide-coordinate teleport (P2 / wide identity) lands.

### R7-R10: project working rules

R7 (factual consequence descriptions), R8 (be rigorous and strict), R9 (deep
terrain-generator debugging domain) and R10 (respect external records) are
project working rules. Their single authoritative text is
[AGENTS.md](../AGENTS.md); it is not duplicated here.

---

## 4. Rationale

**Why abort on retired epoch keys instead of silently ignoring them?**
Because those keys describe a local-domain / origin / archive model that no
longer exists. Ignoring them would let the engine run with wrong assumptions
while you believe your config is still active. Aborting is protection.

**Why does a bad config abort the JVM instead of falling back to defaults?**
Because an old key or an out-of-range value would hide the real state. Defaults
hide the mistake until you discover the damage hours later. Aborting is protection.

**Why is there no teleport now?**
Because `/realtp` and archive relocation are one mechanism: without an epoch
there is no "archive the current epoch, restore the target epoch" machinery.
Wide-coordinate teleport is left to the later P2 / wide identity rather than
propped up by half a mechanism.

**Why keep these parameters open at all?**
Because you are a hardcore user. Open parameters + documented consequences +
verified red lines = informed freedom. The system does not decide for you, and
does not indulge ignorance.

**Why not forbid entering phenomenon zones?**
Because the phenomena are the project's goal. The system provides warnings and
guards (fluid limit), not prohibitions.

---

## 5. Verification

| Consequence | Status | Test conditions |
|---|---|---|
| Retired epoch key -> world-load abort | implemented (code path) | `FarConfig` retired-key check, throws `ConfigException` |
| `debug=5` -> world-load abort | tested | rig, `POLICY VIOLATION` + ConfigException confirmed |
| 32 render distance in a phenomenon zone -> 3fps + paging | tested | 2026-09 stress test (AppHangB1) |
| Unlimited fluid ticks -> CPU saturation | tested | watchdog stack (`getSlopeDistance` recursion chain) |
| Three `mode` generators generate without crashing | tested (historical) | rig, seed 12345, all gen OK |
| `debug=3` log volume | simulated | log-volume reasoning (not measured) |
| `mode` switching -> terrain discontinuity | unverified | no test conditions - treated as a red line |

---

## 6. Freedom

You may adjust:

- `mode` (three-state generator; newly generated chunks only)
- `fluid_tick_limit` (performance trade-off)
- `debug` (0-2 safe; 3 see R3)
- test-harness keys (test worlds only)

Before adjusting you need to know:

- each parameter's wrong-value consequence (see Parameters)
- which are red lines (see Red lines)
- why (see Rationale)

If you break it, it is on you.
The system will not let you run with a broken config.

---

## 7. Known limitations

- **No teleport command**: `/realtp` was removed with archive relocation, so players cannot go beyond
  the int range; wide-coordinate teleport belongs to the later P2 / wide identity.
- **Real-coordinate injection channel pending P2**: `aligned` follows the wide-identity direction, not
  the old local-domain + origin path.
- Entity positions/rendering stay in the double domain; precision phenomena appear in terrain sampling only.
- Singleplayer only (multiplayer needs protocol-level wide-identity sync, not implemented).
- `> 1.8e308`: double overflow -> sampling returns a fixed value (a sampling phenomenon when a wide
  identity build reaches the far domain, not real terrain).

---

## Appendix: phenomenon-coordinate records

The 2^53 / 2^55 / 2^56 / 2^63 coordinates, k0 and the "cheese wall", 1e306 and
the measurement records live in [EXPERIMENTS.md](EXPERIMENTS.md) and
[PORT-26.3.md](PORT-26.3.md).

> **This page contains epoch-era records**: those coordinates are specific
> results obtained under the old architecture (local domain + `/realtp`). This
> build has no teleport command and cannot reach them directly; do not treat
> historical coordinates as current executable steps. R10: every value is a
> specific result under this project's specific experimental conditions.
