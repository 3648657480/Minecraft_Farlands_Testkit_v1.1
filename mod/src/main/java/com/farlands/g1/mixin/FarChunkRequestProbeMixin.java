package com.farlands.g1.mixin;

import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Temporary probe: shows whether far chunk requests ever reach the chunk source. */
@Mixin(ServerChunkCache.class)
public class FarChunkRequestProbeMixin {

    private static final AtomicLong FARLANDS$COUNT = new AtomicLong();

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
        at = @At("HEAD"))
    private void farlands$logFarRequest(int x, int z, ChunkStatus status, boolean load,
                                        CallbackInfoReturnable<ChunkAccess> cir) {
        if (Math.abs((long) x) < 1_000_000L && Math.abs((long) z) < 1_000_000L) {
            return;
        }
        long n = FARLANDS$COUNT.incrementAndGet();
        if (n <= 20L) {
            System.out.println("[FarProbe] chunk request x=" + x + " z=" + z
                + " status=" + status + " load=" + load + " n=" + n);
            System.out.flush();
        }
    }
}
