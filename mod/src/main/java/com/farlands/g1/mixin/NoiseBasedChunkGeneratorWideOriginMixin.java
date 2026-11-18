package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.WideIdentity;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * P2: publishes the real block origin of the chunk for the duration of its
 * generation task.
 *
 * <p>26.3's {@code buildTerrain} runs the actual fill in
 * {@code lambda$buildTerrain$0} on a worker thread (via
 * {@code CompletableFuture.supplyAsync}), so the origin is published inside that
 * lambda, not around {@code buildTerrain}. With
 * {@code -Dfarlands.sample_wide=true} and the wide2560 identity patch, the
 * origin is the chunk's real min block corner; otherwise nothing is published
 * and the sampler helpers stay the identity.</p>
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorWideOriginMixin {

    @Inject(method = "lambda$buildTerrain$0", at = @At("HEAD"))
    private void farlands$publishOrigin(ChunkAccess chunk, StructureManager structureManager,
        Blender blender, RandomState randomState, NoiseSettings noiseSettings,
        BiomeManager biomeManager, Set<?> biomes, WorldGenRegion region,
        CallbackInfoReturnable<ChunkAccess> cir) {
        if (!Boolean.getBoolean("farlands.sample_wide") || !WideIdentity.available()) {
            return;
        }
        ChunkPos pos = chunk.getPos();
        long originX = WideIdentity.widePos(pos).x().toBigInteger().shiftLeft(4).longValue();
        long originZ = WideIdentity.widePos(pos).z().toBigInteger().shiftLeft(4).longValue();
        FarProjection.setGenerationOrigin(originX, originZ);
    }

    @Inject(method = "lambda$buildTerrain$0", at = @At("RETURN"))
    private void farlands$clearOrigin(ChunkAccess chunk, StructureManager structureManager,
        Blender blender, RandomState randomState, NoiseSettings noiseSettings,
        BiomeManager biomeManager, Set<?> biomes, WorldGenRegion region,
        CallbackInfoReturnable<ChunkAccess> cir) {
        FarProjection.clearGenerationOrigin();
    }
}
