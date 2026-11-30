package com.farlands.g1.mixin;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rejects far-away optional lookups from regions near or beyond the int block boundary. */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionProbeMixin {

    @Shadow @Final private ChunkAccess center;
    @Shadow @Final private net.minecraft.world.level.chunk.status.ChunkStep generatingStep;

    @Shadow public abstract ServerLevel getLevel();

    @Unique private static final AtomicBoolean farlands$loggedRejectedLookup = new AtomicBoolean();

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
        at = @At("HEAD"))
    private void farlands$rejectDistantLookup(int x, int z, ChunkStatus status, boolean load,
                                             CallbackInfoReturnable<ChunkAccess> cir) {
        if (load) {
            return;
        }

        ChunkPos pos = center.getPos();
        long centerX = pos.x();
        long centerZ = pos.z();
        long radius = (long)getLevel().getServer().getPlayerList().getViewDistance()
            + generatingStep.accumulatedDependencies().getRadius();
        long minIntBlockChunk = Integer.MIN_VALUE >> 4;
        long maxIntBlockChunk = Integer.MAX_VALUE >> 4;
        if (centerX - radius >= minIntBlockChunk && centerX + radius <= maxIntBlockChunk
            && centerZ - radius >= minIntBlockChunk && centerZ + radius <= maxIntBlockChunk) {
            return;
        }

        long distance = Math.max(Math.abs(x - centerX), Math.abs(z - centerZ));
        if (distance <= radius) {
            return;
        }

        if (farlands$loggedRejectedLookup.compareAndSet(false, true)) {
            System.out.println("[WGR] rejected distant lookup"
                + " chunk=(" + x + "," + z + ")"
                + " quartOrigin=(" + ((long)x << 2) + "," + ((long)z << 2) + ")"
                + " blockOrigin=(" + ((long)x << 4) + "," + ((long)z << 4) + ")"
                + " centerChunk=(" + centerX + "," + centerZ + ")"
                + " dist=" + distance + " radius=" + radius + " status=" + status);
            StackTraceElement[] trace = new Throwable().getStackTrace();
            for (int i = 1; i < Math.min(trace.length, 14); i++) {
                System.out.println("[WGR]   at " + trace[i]);
            }
            System.out.flush();
        }
        // Observation only: returning null here silently stalls generation.
    }
}
