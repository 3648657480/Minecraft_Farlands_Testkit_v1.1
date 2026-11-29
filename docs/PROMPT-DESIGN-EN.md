You are reviewing a from-scratch attempt to remove Minecraft 26.3's horizontal coordinate limit. Be blunt and concrete; no generic advice.

## Target
- Playable terrain at |X|,|Z| up to 2^31-1 blocks now, and ideally 3e9 soon; 2^53 is the long-term aspiration.
- Y stays 320 for now. Default (vanilla-range) worlds must stay bit-identical.

## What we built (all working today)
1. ASM patcher over the Mojang client jar (build time): `Vec3i` int->long fields, `BlockPos` long ctor, `SectionPos` pack widened from 28+28+8 to 29+29+6 (covers ±4.29e9 blocks, Y ±32 sections), `BlockCollisions` rewritten with long iteration, `Level` lookups use long section coords.
2. Build-time type migration (custom, based on MixinTypeAnalysis): `Vec3i.getX/Y/Z`, `ChunkPos.x()/z()`, `ChunkPos.getMinBlockX/getMaxBlockX/getMinBlockZ/getMaxBlockZ` changed to return `long` across all 11383 classes (~3088 call sites). Unmigrated call sites get an automatic `L2I`. Every migrated class also gets `farlands$*Int` static bridges for method handles.
3. Source-level overlay: we decompile specific classes and recompile them against the migrated jar, iterating: `Level`, `Entity`, `ServerChunkCache`, `ChunkMap`, `ServerLevel`, `ChunkGenerator`, `NoiseBasedChunkGenerator`, `NoiseChunk`, `Aquifer`, `MaterialSystem`, `MaterialRuleContext`, `BiomeManager`, `SectionPos`. Changes so far: long column coords in `MaterialSystem`, `BiomeManager.getBiome(long,int,long)`, `MaterialRuleContext` keeps long X/Z and builds `BlockPos` with `setLongX/Y/Z`, `Aquifer` grid math in long.
4. The mod jar is bytecode-adapted before install (call sites `()I` -> `()J` + `L2I`).

## Where it breaks
`DensityFunction.sampleValue(int x,int y,int z)`, `SamplerContext` and `DensityVolume` (record with int size/origin) are still int. At |block| >= 2^31-16 the `DensityVolume` origin wraps, and:
- with clamping: `Aquifer.computeSubstance` indexes a small cache with absolute coordinates -> ArrayIndexOutOfBounds;
- without clamping: grid size explodes -> OOM.
We currently fail fast: `NoiseBasedChunkGenerator` throws when the volume origin != real chunk origin.

## Questions (answer each directly)
1. Given the int ABI of the density stack, is the "migrate everything to long" path realistic at all, or is a **local rebasing / translation-invariant** scheme (evaluate generation in coordinates relative to a per-chunk or per-region anchor, then translate) strictly better? Explain the tradeoff in terms of how much vanilla code must change and what breaks (noise frequency, structure seeds, biome zoom, aquifers, blending).
2. If rebasing: where exactly should the anchor live so that `DensityFunction`, `Aquifer`, `NoiseChunk`, `Blender`, `Beardifier`, structure placement and biome zoom all stay self-consistent? Give the smallest set of classes/methods that must know the anchor, and the invariant that must hold.
3. If full long: what is the minimum invasive representation change (e.g., a wide `DensityVolume` plus a long `SamplerContext`), how many call sites roughly, and what is the first verifiable milestone?
4. Which of the two would you pick for "2^31 and 3e9 playable in weeks, not months", and what are the first three concrete commits?
5. Name one assumption in the above that is likely wrong.

Keep it under 900 words. Concrete class/method names, not principles.
