package com.farlands.g1.mixin;

import com.farlands.g1.runtime.RawStructureTerrain;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionRawStructureMixin {
    @Shadow @Final private StaticCache2D<ChunkAccess> cache;
    @Shadow @Final private ChunkStep generatingStep;
    @Shadow public abstract ChunkPos getCenter();

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)"
            + "Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"))
    private void farlands$checkRawStructureStart(int x, int z, ChunkStatus status, boolean loadOrGenerate,
            CallbackInfoReturnable<ChunkAccess> info) {
        if (status != ChunkStatus.STRUCTURE_STARTS || !RawStructureTerrain.checkingStarts()) {
            return;
        }

        ChunkPos center = getCenter();
        var dependencies = generatingStep.directDependencies();
        long distance = Math.max(Math.abs((long) x - center.x()), Math.abs((long) z - center.z()));
        if (distance >= dependencies.size() || !status.isOrBefore(dependencies.get((int) distance))
                || !cache.contains(x, z) || cache.get(x, z) == null) {
            RawStructureTerrain.unavailable(center, generatingStep, x, z, distance);
        }
    }
}
