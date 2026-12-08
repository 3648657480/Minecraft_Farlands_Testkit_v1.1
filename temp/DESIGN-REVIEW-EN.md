**Widen absolute X/Z through world generation. Keep volume sizes, loop offsets, and array indices as `int`.** The W2 ha
ndoff also records `int` semantics in rendering, networking, and storage. A successful `fillFromNoise` gets you terrain
 generation at 3e9. Playability requires a separate end-to-end result.

### 1. Is widening realistic?

Yes, if you widen coordinate-bearing values and leave bounded sizes alone. `NoiseBasedChunkGenerator.chunkVolume` curre
ntly casts the actual origin to `int`. `Aquifer` also constructs a surface-sampling `DensityVolume` from a clamped orig
in, and `computeSubstance` still takes `int` X/Z. Fixing only `chunkVolume` leaves those paths broken. [Generator sourc
e](C:/Project-G1.1/widesrc-typed/src/net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator.java:116), [aquifer so
urce](C:/Project-G1.1/widesrc-typed/src/net/minecraft/world/level/levelgen/Aquifer.java:200)

Feeding local coordinates directly to vanilla density functions preserves nominal noise frequency within an anchor’s do
main but shifts the phase. Per-chunk anchors can repeat the same samples each chunk. Per-region anchors move the discon
tinuity to region borders. Local structure seeds repeat or change placement, biome zoom picks different quart corners w
hen its coordinate hash changes, aquifer cells get different randomized centers, and `Blender` queries the wrong neighb
ors. Restoring absolute coordinates at every such consumer brings back much of the widening work.

### 2. Where should an anchor live?

If you need local coordinates for storage, use the `DensityVolume` origin as the `NoiseChunk` anchor. Let `SamplerConte
xt` carry it explicitly through nested and batched sampling. `NoiseBasedChunkGenerator.chunkVolume` and the one-column 
sampling path construct it. `Aquifer` derives its own grid minimum from the absolute volume bounds and subtracts that m
inimum at cache indexing.

**Invariant:** The same world sample must resolve to the same absolute X/Z, lattice cell, hash inputs, and neighbor dat
a from either side of a chunk boundary, including halo samples and negative coordinates. Density leaves receive absolut
e coordinates before scaling or hashing. `Blender` uses absolute lookup coordinates. `Beardifier` subtracts absolute sa
mple and piece coordinates before narrowing bounded deltas. Structure placement, structure seeding, and `BiomeManager.g
etBiome` stay in world coordinates. They need wide inputs wherever they still narrow, and they need no anchor of their 
own.

### 3. What is the minimum wide change?

Change `DensityVolume.originX/originZ` to `long`, preserve `int` dimensions and Y, and carry `(long x, int y, long z)` 
through `DensityFunction.sampleValue`, its implementations, and `SamplerContext` coordinate and cache paths. Start in `
NoiseChunk` and `NoiseBasedChunkGenerator`, then follow the values into aquifer, material, and biome sampling. Audit pa
cked cache keys and randomized aquifer center storage explicitly. For `Aquifer.getIndex`, subtract the grid minimum in 
`long`, check the delta against the axis size, then narrow.

Budget **tens to low hundreds of affected density-stack sites** as a planning estimate. Count actual invokes, overrides
, handles, and cache-key consumers in the target jar before scheduling. Fail the build on unresolved narrowing in this 
path.

First milestone: one fixed-seed fresh-world chunk at the failing boundary completes density and aquifer generation, wit
h the patched jar marker visible, the exact absolute origin logged, and grid dimensions and every queried index within 
the expected bounds. Compare fixed vanilla-range density bits and block/biome hashes against the baseline.

### 4. What would I ship first?

I’d pick targeted widening. I’d make these three commits, with fixed coordinates and expected results recorded before e
ach run in `docs/STATUS.md`.

1. **Widen density sampling.** Patch `DensityVolume`, `SamplerContext`, `DensityFunction`, and `NoiseChunk`. Exercise c
hunk and single-column sampling, including the interpolation halo. Expect shared samples to agree across callers and va
nilla-range density hashes to match.
2. **Widen the aquifer path.** Patch `Aquifer.computeSubstance`, its surface-sampling volume, cell RNG inputs, center s
torage, and cache indexing. Remove clamping. Expect bounded allocations and deterministic block, fluid, and biome resul
ts across fresh runs at both signs of `2^31` and `3e9`, on both axes and at a corner.
3. **Close the playable path.** Trace the first narrowing through chunk delivery, client rendering and collision, and c
hunk save/load. Fix each observed failure in its own verification round. Require walking across a chunk boundary, editi
ng a block, and finding it after restart at both target distances. The handoff makes this the schedule risk. [W2 handof
f](C:/Project-G1.1/docs/HANDOFF-W2.md)

### 5. One likely wrong assumption

`farlands$*Int` bridges preserve linkage, but they truncate wide coordinates. Audit reachable bridge and automatic `L2I
` uses on the wide path before treating a clean boot as evidence of coordinate correctness.
tokens used
14,075
**Widen absolute X/Z through world generation. Keep volume sizes, loop offsets, and array indices as `int`.** The W2 handoff also records `int` semantics in rendering, networking, and storage. A successful `fillFromNoise` gets you terrain generation at 3e9. Playability requires a separate end-to-end result.

### 1. Is widening realistic?

Yes, if you widen coordinate-bearing values and leave bounded sizes alone. `NoiseBasedChunkGenerator.chunkVolume` currently casts the actual origin to `int`. `Aquifer` also constructs a surface-sampling `DensityVolume` from a clamped origin, and `computeSubstance` still takes `int` X/Z. Fixing only `chunkVolume` leaves those paths broken. [Generator source](C:/Project-G1.1/widesrc-typed/src/net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator.java:116), [aquifer source](C:/Project-G1.1/widesrc-typed/src/net/minecraft/world/level/levelgen/Aquifer.java:200)

Feeding local coordinates directly to vanilla density functions preserves nominal noise frequency within an anchor’s domain but shifts the phase. Per-chunk anchors can repeat the same samples each chunk. Per-region anchors move the discontinuity to region borders. Local structure seeds repeat or change placement, biome zoom picks different quart corners when its coordinate hash changes, aquifer cells get different randomized centers, and `Blender` queries the wrong neighbors. Restoring absolute coordinates at every such consumer brings back much of the widening work.

### 2. Where should an anchor live?

If you need local coordinates for storage, use the `DensityVolume` origin as the `NoiseChunk` anchor. Let `SamplerContext` carry it explicitly through nested and batched sampling. `NoiseBasedChunkGenerator.chunkVolume` and the one-column sampling path construct it. `Aquifer` derives its own grid minimum from the absolute volume bounds and subtracts that minimum at cache indexing.

**Invariant:** The same world sample must resolve to the same absolute X/Z, lattice cell, hash inputs, and neighbor data from either side of a chunk boundary, including halo samples and negative coordinates. Density leaves receive absolute coordinates before scaling or hashing. `Blender` uses absolute lookup coordinates. `Beardifier` subtracts absolute sample and piece coordinates before narrowing bounded deltas. Structure placement, structure seeding, and `BiomeManager.getBiome` stay in world coordinates. They need wide inputs wherever they still narrow, and they need no anchor of their own.

### 3. What is the minimum wide change?

Change `DensityVolume.originX/originZ` to `long`, preserve `int` dimensions and Y, and carry `(long x, int y, long z)` through `DensityFunction.sampleValue`, its implementations, and `SamplerContext` coordinate and cache paths. Start in `NoiseChunk` and `NoiseBasedChunkGenerator`, then follow the values into aquifer, material, and biome sampling. Audit packed cache keys and randomized aquifer center storage explicitly. For `Aquifer.getIndex`, subtract the grid minimum in `long`, check the delta against the axis size, then narrow.

Budget **tens to low hundreds of affected density-stack sites** as a planning estimate. Count actual invokes, overrides, handles, and cache-key consumers in the target jar before scheduling. Fail the build on unresolved narrowing in this path.

First milestone: one fixed-seed fresh-world chunk at the failing boundary completes density and aquifer generation, with the patched jar marker visible, the exact absolute origin logged, and grid dimensions and every queried index within the expected bounds. Compare fixed vanilla-range density bits and block/biome hashes against the baseline.

### 4. What would I ship first?

I’d pick targeted widening. I’d make these three commits, with fixed coordinates and expected results recorded before each run in `docs/STATUS.md`.

1. **Widen density sampling.** Patch `DensityVolume`, `SamplerContext`, `DensityFunction`, and `NoiseChunk`. Exercise chunk and single-column sampling, including the interpolation halo. Expect shared samples to agree across callers and vanilla-range density hashes to match.
2. **Widen the aquifer path.** Patch `Aquifer.computeSubstance`, its surface-sampling volume, cell RNG inputs, center storage, and cache indexing. Remove clamping. Expect bounded allocations and deterministic block, fluid, and biome results across fresh runs at both signs of `2^31` and `3e9`, on both axes and at a corner.
3. **Close the playable path.** Trace the first narrowing through chunk delivery, client rendering and collision, and chunk save/load. Fix each observed failure in its own verification round. Require walking across a chunk boundary, editing a block, and finding it after restart at both target distances. The handoff makes this the schedule risk. [W2 handoff](C:/Project-G1.1/docs/HANDOFF-W2.md)

### 5. One likely wrong assumption

`farlands$*Int` bridges preserve linkage, but they truncate wide coordinates. Audit reachable bridge and automatic `L2I` uses on the wide path before treating a clean boot as evidence of coordinate correctness.