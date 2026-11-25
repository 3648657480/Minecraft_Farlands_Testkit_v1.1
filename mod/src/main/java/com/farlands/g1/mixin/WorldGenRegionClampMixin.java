package com.farlands.g1.mixin;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents "Requested chunk unavailable during world generation" from aborting
 * generation at far coordinates.
 *
 * <p>Out-of-region lookups (currently seen from structure biome checks beyond
 * 1.07e9 blocks) fall back to the centre chunk instead of throwing, so the
 * server never waits on a chunk future that can never complete.</p>
 */
@Mixin(WorldGenRegion.class)
public class WorldGenRegionClampMixin {

    @Shadow @Final private ChunkAccess center;
    @Shadow @Final private net.minecraft.world.level.chunk.status.ChunkStep generatingStep;

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
        at = @At("HEAD"), cancellable = true)
    private void farlands$clamp(int x, int z, ChunkStatus status, boolean load,
            CallbackInfoReturnable<ChunkAccess> cir) {
        int dist = center.getPos().getChessboardDistance(x, z);
        int deps = generatingStep.directDependencies().size();
        if (dist >= deps) {
            cir.setReturnValue(center);
        }
    }
}
