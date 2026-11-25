package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs whether the server queues a far-coordinate block change for broadcast. */
@Mixin(ServerChunkCache.class)
public class ServerChunkCacheProbeMixin {

    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void farlands$probeChanged(BlockPos pos, CallbackInfo ci) {
        if (Math.abs((long) pos.getX()) <= 30_000_000L
            && Math.abs((long) pos.getZ()) <= 30_000_000L) {
            return;
        }
        if (com.farlands.g1.util.ProbeCounter.serverChanged()) {
            System.out.println("[BUPDATE] chunkSource.blockChanged pos=" + pos);
            System.out.flush();
        }
    }
}
