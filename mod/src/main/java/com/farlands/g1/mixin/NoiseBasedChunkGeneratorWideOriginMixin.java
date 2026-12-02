package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalGenerationBounds;
import java.math.BigInteger;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Carries the absolute X/Z input into the terrain worker with the original local chunk. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorWideOriginMixin {

    @Inject(method = "getBaseHeight", at = @At("HEAD"))
    private void farlands$checkHeightCoordinates(int x, int z, Heightmap.Types type,
            LevelHeightAccessor level, RandomState randomState, CallbackInfoReturnable<Integer> cir) {
        LocalGenerationBounds.require(x, z, "NoiseBasedChunkGenerator.getBaseHeight");
    }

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
        FarProjection.countTestgenInterpolation();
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
