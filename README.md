# Minecraft_Farlands_Testkit_v1.1
> [中文说明](README.zh-CN.md) | **English**
> Version: see repo-root `VERSION` (the single authority)

> **1.0.0 has a fatal far-domain crash - upgrade to the latest version** (see
> [CHANGELOG.md](CHANGELOG.md)). If your startup banner shows `1.0.0`, update.

> **Status**: the **epoch architecture is retired** (local domain / real origin /
> archive relocation removed). The current stage is **wide identity, opt-in**:
> the engine follows the wide-coordinate direction, and real-coordinate
> teleport/injection is deferred to P2.

A **26.3 port** of the Far Lands toolset, aimed at wide coordinates (wide
identity): no scaling, no fake coordinates, real terrain. The mod exists to
make the 26.3 pipeline behave like the 26.2 G1 line at normal coordinates, then
extend coordinate identity and storage toward the far domain.

**Player guides**: [English](docs/USAGE.en.md) | [中文](docs/USAGE.md)

## What this project is (and is not)

This repository contains **only original code**: an ASM patcher library, a
standalone CLI, and a Fabric mod with runtime support (mixins + helpers). It
contains **no Minecraft source code, no decompiled output, and no game files**.

The patcher reads class bytes from a Minecraft client jar **you supply
yourself** (your own legitimately obtained copy, downloaded from Mojang) and
rewrites them in place on your machine.

## Features

- **26.3 port toolchain**: an ASM patcher library, a standalone CLI and a
  Fabric mod (mixins + helpers). The fork jar is identity-patched (wide +
  continuity); the epoch marker patch was retired.
- **Three-state switch** (`mode=vanilla|native|aligned`): plain 26.3
  generator, the official debug "far-lands-like" reference (coordinate fold
  skipped + fluids off), or our engine (wide-identity direction). An invalid
  value aborts the world load.
- **Configuration with fail-fast policy**: seven keys (`mode`,
  `fluid_tick_limit`, `debug`, `testgen`, `testgen_stop`, `testgen_settle`,
  `testspawn`). A world config that still carries a retired epoch key is
  rejected (`POLICY VIOLATION` -> `FarConfig.ConfigException`); old worlds are
  not migrated.
- **Fluid tick rate limit**: guards against the recursive fluid-tick explosion
  found by stress testing.
- **Opt-in wide identity (experimental, default off)**: 2560-bit identity
  (`-Dfarlands.wide2560`) and far-segment sidecar storage
  (`-Dfarlands.y.window`). These are experimental switches, not a user manual.

## Requirements

- **Java 21 or newer (25 recommended)**. If `java -version` shows `1.8`, `java -jar` fails with
  `UnsupportedClassVersionError` - the bundled `patch.bat` auto-picks Java 21+.
- Your own legitimately obtained **Minecraft 26.2 client jar** (a named/mojmap version jar, e.g. the
  Fabric `...\versions\26.2-Fabric 0.19.3\26.2-Fabric 0.19.3.jar`).

## Download (recommended - one file, no build needed)

Grab the **latest** bundle `FarLands-G1-<version>.zip` from
[Releases](https://github.com/3648657480/Minecraft_Farlands_Testkit_v1.1/releases). **One download, it contains**:

- `patcher-cli-<version>.jar` - the command-line patcher for your own client jar
- `farlands-g1-mod-<version>.jar` - the Fabric mod
- `docs/` (player guides) + `INSTALL.md` (one-page install) + `README` + `LICENSE`

Unzip and follow `INSTALL.md`. **You do not need to build this project.**

## Before you start (read this)

1. **Remove / disable Fabric API** (`mods\fabric-api-*.jar`): this project is self-contained, and its mixins
   conflict with Fabric API - keep **only** `farlands-g1-mod-*.jar` in `mods\`, otherwise the FarLands mixins may
   not apply (e.g. no FarLands tabs on the create-world screen / no `farlands.properties`).
2. **Version must match**: the patch targets **Minecraft 26.2 + Fabric Loader 0.19.3**; use `26.2-Fabric 0.19.3`.
3. **You replace the version jar**: rename the patched `..._fork.jar` to the original version jar's name and
   **replace the original** (back the original up first).
4. **Disable your launcher's "file/integrity verification"**: the jar is rewritten and no longer Mojang-signed;
   with verification on it is flagged as corrupt or auto-"repaired" (wiping the patch).
5. **Prefer launching offline (do not sign in with a premium account)**: a modified client is incompatible with
   the premium auth/integrity flow. (Supply your own legitimate game copy.)
6. **Expected**: the patcher drops the 2 jar signature files, so the output has 2 fewer entries; all other entries
   (lang, textures, directories) are preserved as-is.

## Install

1. **Back up**: copy the version's `26.2.jar` to `26.2.jar.bak`.
2. **Patch**: run the bundled **`patch.bat`** (drag your client jar onto it; it auto-picks Java 21+ and
   handles paths), or run `patcher-cli-<version>.jar` manually - see
   [docs/USAGE.en.md](docs/USAGE.en.md) §1.1 for the command and path notes.
3. **Replace**: use the fork jar as that version's jar.
4. **Mod**: put `farlands-g1-mod-<version>.jar` into `mods/`.
5. **Launch**: the banner `[FarLands-G1] <version> no-epoch build (wide identity)` means success.
6. **Create world**: choose `mode` / debug / fluid / test options on the FarLands tabs.

Full walkthrough: [docs/USAGE.en.md](docs/USAGE.en.md).

## Build from source (developers only)

```
gradlew clean build
```

Artifacts land in `patcher-cli/build/libs/` and `mod/build/libs/`. Only needed if you
want to change the code or compile it yourself.

## In-game

This build has **no teleport command**: `/realtp` was removed together with
archive relocation, so players cannot travel beyond the int range.
Wide-coordinate teleport belongs to the later P2 / wide-identity work.

## Distance phenomena (historical records)

The far-domain thresholds (2^53 onward), k0 / "cheese wall" and the
double-precision limit live in [docs/EXPERIMENTS.md](docs/EXPERIMENTS.md) and
[docs/PORT-26.3.md](docs/PORT-26.3.md). They were measured under the retired
epoch architecture; they are specific results under specific experimental
conditions and do not correct any external record - see the red lines in
[AGENTS.md](AGENTS.md) (R10). This build cannot teleport there, so do not treat
the historical coordinates as current executable steps.

## Documentation

- [docs/USAGE.en.md](docs/USAGE.en.md) / [docs/USAGE.md](docs/USAGE.md) - player guides (install, configuration entry point, safety)
- [docs/CONFIG.en.md](docs/CONFIG.en.md) / [docs/CONFIG.md](docs/CONFIG.md) - configuration reference + presets
- [docs/THREE-STATES.md](docs/THREE-STATES.md) - the three states (vanilla / native / aligned)
- [docs/MIGRATION.md](docs/MIGRATION.md) - migration / new-machine / deployment guide
- [docs/EXPERIMENTS.md](docs/EXPERIMENTS.md) - experiment protocol, F0 results, far-domain phenomenon table
- [docs/REVIEW.md](docs/REVIEW.md) - architecture review (coordinate domains, mechanisms)
- [docs/ROADMAP.md](docs/ROADMAP.md) - milestones and lessons
- [docs/WORKFLOW.md](docs/WORKFLOW.md) - build/test/deploy workflow
- [docs/UNLOCK-DESIGN.md](docs/UNLOCK-DESIGN.md) - unlock-mode design note (opt-in lab tool, not in the default build)
- [AGENTS.md](AGENTS.md) - binding red lines (R7-R10) and the five iron rules
- [docs/archive/](docs/archive/) - historical design notes (E line, wide containers)

## License

MIT. This project ships no Minecraft assets; all Minecraft code is patched
locally on the user's machine from the user's own copy.
