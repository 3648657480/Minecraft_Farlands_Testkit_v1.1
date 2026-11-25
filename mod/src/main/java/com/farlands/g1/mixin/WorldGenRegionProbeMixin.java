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

/** Logs the out-of-region chunk request that aborts structure generation. */
@Mixin(WorldGenRegion.class)
public class WorldGenRegionProbeMixin {

    @Shadow @Final private ChunkAccess center;
    @Shadow @Final private net.minecraft.world.level.chunk.status.ChunkStep generatingStep;

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
        at = @At("HEAD"))
    private void farlands$probe(int x, int z, ChunkStatus status, boolean load, CallbackInfoReturnable<ChunkAccess> cir) {
        int dist = center.getPos().getChessboardDistance(x, z);
        int deps = generatingStep.directDependencies().size();
        if (dist >= deps) {
            System.out.println("[WGR] out-of-region request chunk=(" + x + "," + z + ")"
                + " center=(" + center.getPos().x() + "," + center.getPos().z() + ")"
                + " dist=" + dist + " deps=" + deps + " status=" + status);
            StackTraceElement[] st = new Throwable().getStackTrace();
            for (int i = 1; i < Math.min(st.length, 9); i++) {
                System.out.println("[WGR]   at " + st[i]);
            }
            System.out.flush();
        }
    }
}
