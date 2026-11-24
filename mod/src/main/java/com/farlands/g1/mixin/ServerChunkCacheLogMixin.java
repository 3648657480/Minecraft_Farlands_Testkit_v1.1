package com.farlands.g1.mixin;

import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs the deferred-broadcast queue on ServerChunkCache at far coordinates. */
@Mixin(ServerChunkCache.class)
public class ServerChunkCacheLogMixin {

    @Shadow @Final private Set<ChunkHolder> chunkHoldersToBroadcast;

    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void farlands$logBlockChanged(BlockPos pos, CallbackInfo ci) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()
            || Math.abs((long) pos.getX()) <= 30_000_000L) {
            return;
        }
        System.out.println("[CHUNKCACHE] blockChanged pos=" + pos
            + " toBroadcast=" + this.chunkHoldersToBroadcast.size());
        System.out.flush();
    }

    @Inject(method = "broadcastChangedChunks", at = @At("HEAD"))
    private void farlands$logBroadcast(ProfilerFiller profiler, CallbackInfo ci) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()) {
            return;
        }
        System.out.println("[CHUNKCACHE] broadcastChangedChunks size="
            + this.chunkHoldersToBroadcast.size());
        System.out.flush();
    }
}
