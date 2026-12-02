package com.farlands.g1.mixin;

import com.farlands.g1.runtime.RawStructureTerrain;
import com.farlands.g1.runtime.SurfaceWide;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.FarProjection.RawOrigin;
import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.window.FrameCoordinates;
import java.math.BigInteger;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Carries the absolute X/Z input into the terrain worker with the original local chunk. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorWideOriginMixin {

    @Redirect(method = "buildTerrain", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;"
                    + "Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<ChunkAccess> farlands$submitTerrain(
            Supplier<ChunkAccess> task, Executor executor, ChunkAccess chunk, Blender blender,
            RandomState randomState, StructureManager structureManager, BiomeManager biomeManager,
            WorldGenRegion region, Set<Holder<Biome>> biomes) {
        ChunkPos local = chunk.getPos();
        var frame = FrameCoordinates.of(region.getLevel());
        var absolute = frame.absoluteChunk(local.x(), local.z());
        if (FarProjection.RAW_GENERATION) {
            boolean identityFrame = frame.isIdentity();
            long x = farlands$minBlock(identityFrame ? WideIdentity.chunkX(local) : absolute.x(), "X");
            long z = farlands$minBlock(identityFrame ? WideIdentity.chunkZ(local) : absolute.z(), "Z");
            if (!identityFrame || FarProjection.outsideGenerationDomain(x)
                    || FarProjection.outsideGenerationDomain(z)) {
                var origin = new RawOrigin(local.getMinBlockX(), local.getMinBlockZ(), x, z);
                return CompletableFuture.supplyAsync(() -> FarProjection.generateRaw(origin, task), executor);
            }
        }
        if (absolute.x() == local.x() && absolute.z() == local.z()) {
            if (!Boolean.getBoolean("farlands.sample_wide") || !WideIdentity.available()) {
                return CompletableFuture.supplyAsync(task, executor);
            }

            // Preserve P2's wide-identity projection in the zero runtime frame.
            var wide = WideIdentity.widePos(local);
            BigInteger sectionSize = BigInteger.valueOf(SectionPos.SECTION_SIZE);
            long blockX = wide.x().toBigInteger().multiply(sectionSize).longValue();
            long blockZ = wide.z().toBigInteger().multiply(sectionSize).longValue();
            return CompletableFuture.supplyAsync(() -> FarProjection.withGenerationOrigin(
                    (int) blockX, (int) blockZ, blockX, blockZ, task), executor);
        }

        int localBlockX = local.getMinBlockX();
        int localBlockZ = local.getMinBlockZ();
        long blockX = farlands$minBlock(absolute.x(), "X");
        long blockZ = farlands$minBlock(absolute.z(), "Z");
        return CompletableFuture.supplyAsync(() -> FarProjection.withGenerationOrigin(
                localBlockX, localBlockZ, blockX, blockZ, task), executor);
    }

    @Redirect(method = "createNoiseChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/Beardifier;forStructuresInChunk("
                    + "Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/ChunkPos;)"
                    + "Lnet/minecraft/world/level/levelgen/Beardifier;"))
    private Beardifier farlands$structureTerrain(StructureManager structures, ChunkPos pos) {
        return RawStructureTerrain.beardifier(structures, pos);
    }

    @Redirect(method = "lambda$applyCarvingMask$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/material/MaterialSystem;topMaterial("
                    + "Lnet/minecraft/world/level/levelgen/material/rule/MaterialRule;"
                    + "Lnet/minecraft/world/level/levelgen/RandomState;"
                    + "Lnet/minecraft/world/level/levelgen/WorldGenerationContext;Ljava/util/function/Function;"
                    + "Lnet/minecraft/world/level/chunk/ChunkAccess;"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySamplerSet;"
                    + "Lnet/minecraft/core/BlockPos;Z)Ljava/util/Optional;"))
    private static Optional<BlockState> farlands$topMaterial(MaterialSystem system, MaterialRule rule,
            RandomState randomState, WorldGenerationContext context, Function<BlockPos, Holder<Biome>> biomes,
            ChunkAccess chunk, DensitySamplerSet samplers, BlockPos pos, boolean underFluid) {
        if (FarProjection.rawOrigin() == null) {
            return system.topMaterial(rule, randomState, context, biomes, chunk, samplers, pos, underFluid);
        }
        return SurfaceWide.withColumn(pos.getX(), pos.getZ(),
                () -> system.topMaterial(rule, randomState, context, biomes, chunk, samplers, pos, underFluid));
    }

    @Unique
    private static long farlands$minBlock(long absoluteChunk, String axis) {
        try {
            return Math.multiplyExact(absoluteChunk, SectionPos.SECTION_SIZE);
        } catch (ArithmeticException cause) {
            throw new IllegalArgumentException("[Frame] absolute block corner outside long range: axis=" + axis
                    + ", absoluteChunk=" + absoluteChunk + ", sectionSize=" + SectionPos.SECTION_SIZE, cause);
        }
    }
}
