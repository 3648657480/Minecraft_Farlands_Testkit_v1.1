Decision on the conflict you raised: **the sampling computation must see the full absolute coordinate**. Narrowing is allowed only where an instruction genuinely requires an `int`.

Context: this is a Minecraft world-generation density stack. At `x = 3_000_000_000`, terrain generation must be a function of `3_000_000_000`, not of `(int) 3_000_000_000 = -1_294_967_296`. The acceptance test therefore checks the *computed result*, not the parameter slot.

## What that means for the transform

1. Widen the parameter to `long` and keep it as a `long` local. Do **not** blanket-convert at entry.
2. For each use of the parameter inside the body, decide by the consuming instruction:
   - **forwarded to another widened method** (`sampleValue(SamplerContext;JIJ)F`, `sampleVolume` on a widened sampler, etc.) → keep `long`, no conversion;
   - **arithmetic / comparison / array index / int-typed call / `ISTORE` into an int local** → insert `L2I` immediately before that use.
3. `long`-typed consumers (e.g. a method that already takes `long`) get the value unchanged.
4. Old-descriptor bridges stay as you designed: they `I2L` into the new method, so untransformed callers still link (and still truncate, which is expected).

## How to implement the per-use decision

Use ASM's `AnalyzerAdapter` (or `SourceInterpreter` plus your own stack model) to know, for each instruction that pops the X/Z value, whether it expects `int`, `long`, or a reference. Insert the conversion at that instruction. Do not attempt a textual/structural heuristic unless you can prove it covers every instruction shape in the fixture **and** in the real jar.

If the analyzer cannot determine the type for a given use, **fail the transform for that class with a diagnostic** (class, method, instruction index) rather than guessing. We would rather stop than emit silently wrong code.

## Deliverables (same as before, plus)

- The fixture must include: pass-through forwarding, arithmetic, array indexing, a comparison, a `long`-typed consumer, a method handle, and a field store. Assert that at `x = 3_000_000_000` the computed value equals the value computed by a plain-`long` reference implementation, and that in-range results are bit-identical to the untransformed version.
- Report, for the real jar (`D:\Minecraft\.minecraft\versions\26.3-A FarLands\26.3-A FarLands.jar`), the number of `sampleValue` implementations transformed successfully and the number rejected with diagnostics. Do not modify `mod/` or `widesrc-typed/` — the tool and its tests only.
