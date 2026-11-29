# AGENTS.md

> Version 1.0.0 (authority: repo-root VERSION)

Working rules for any agent or contributor on this project.
These are binding. Violations waste time and produce wrong experimental results.

## R7 — Consequence descriptions must be factual

Do not use words more severe than the actual phenomenon (e.g. "CPU burned
up"). Write: CPU saturation / high CPU usage / chunk desync / data
corruption. Exaggeration devalues the real red lines.

## R8 — Be rigorous and strict

- Write expected results before an experiment; check them after.
- Never deploy on a failed build.
- One variable per round.
- Verify the code is actually running first (version marker, flush, logs).
- Switch to measurement after two failed theories.
- Log shared state before touching it.
- Public repo: only usable code is committed.

## R9 — Deep terrain-generator debugging domain (noise / DF level)

Before any experiment: baseline first (fixed seed, fixed coordinates, version
marker, terrain stats); fresh world only; one variable per round; expectation
before run; data-based conclusions; numbered records. Conclusions from
experiments violating any of these are void.

## R10 — Respect external records

Never claim to overturn, correct or refute community or official records
(e.g. the Minecraft Wiki). Every result is "a specific result under specific
experimental conditions" and must state those conditions. No "more accurate"
claims.

## R11 — No half-finished workstreams (the G2 lesson)

G2 rotted because new tracks were opened while old ones were still half-built;
the half-built pieces stacked into a mess. This is binding:

- Every workstream is in exactly one of three states: **closed** (with verified
  acceptance evidence), **paused** (with a written boundary and a restart
  condition), or **in progress** (actively worked this round).
- Before starting or resuming a new workstream, the previous one must be
  **closed** or **paused with its boundary written down**. There is no fourth
  state; "we'll come back to it" without a boundary is a violation.
- There is exactly one status ledger, `docs/STATUS.md`. Any state change is
  committed together with the code change, not in a separate later doc.
- A debug renderer, probe, or one-off harness is **not** a deliverable. It must
  be labeled as a probe in the ledger and either removed or promoted to a real
  path; leaving it as an implied feature is a violation.
- Write the definition of done and the acceptance evidence before starting.
  "Mostly works", "looks plausible", or "code exists" do not close a stream.

## R12 — No external model calls without explicit per-call approval

The user's proxy and node are not guaranteed to be up, and each call spends
their quota. Never call an external model (OpenAI API, Codex CLI, any relay)
on your own initiative. Ask first, for that specific call, and state which
model and what content leaves the machine. Silence is not approval.
Approval for one call does not extend to the next.

## The five iron rules (project history)

1. Establish the domain ledger before touching anything.
2. Verify the code actually runs (flush, no deploy on build failure, version
   line, jar marker).
3. After two failed theories, stop theorising and measure.
4. One variable per round.
5. Log shared state in the first round.

## Key facts

- The epoch / local-domain architecture is retired: no real origin, no archive
  relocation. Terrain sampling is double-domain; wide identity is opt-in
  (`-Dfarlands.wide2560` / `-Dfarlands.y.window`, default off).
- Fork jar must be identity-patched (wide + continuity) and
  kept in sync with the mod's patch set. Mismatch = double conversion.
- Config sources: the global template `config/farlands-g1.properties`
  (auto-created at init) and the per-world `farlands.properties` (set on the
  create-world FarLands tabs, or edited outside the game), with
  `-Dfarlands.<key>=<value>` JVM overrides on top. Invalid or unreadable
  values abort the world load by design (`POLICY VIOLATION` ->
  `FarConfig.ConfigException`, normal crash report + shutdown sequence).
  A world config that still carries a retired epoch key is rejected the same
  way; old worlds are not migrated.
- Push only when the user's proxy is on; the user controls it.
- Chinese files: use read/write/edit tools, never PowerShell
  Get-Content/Set-Content. Fork copies need UTF-8 BOM.

## References

- Player safety red lines R1-R6: `docs/USAGE.md` (zh) / `docs/USAGE.en.md` (en)
- Canonical home of R7-R12 and the five iron rules: this file
- Workstream ledger (single source of status): `docs/STATUS.md`
- Config reference + presets: `docs/CONFIG.md` / `docs/CONFIG.en.md`
- Roadmap and lessons: `docs/ROADMAP.md`
- Review: `docs/REVIEW.md`
