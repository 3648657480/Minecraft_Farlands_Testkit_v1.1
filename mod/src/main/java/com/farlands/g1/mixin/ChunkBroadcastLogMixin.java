package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logs the deferred block-change queue and its broadcast at far coordinates. */
@Mixin(ChunkHolder.class)
public class ChunkBroadcastLogMixin {

    @Inject(method = "blockChanged", at = @At("RETURN"))
    private void farlands$logBlockChanged(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()
            || Math.abs((long) pos.getX()) <= 30_000_000L) {
            return;
        }
        System.out.println("[CHUNKHOLDER] blockChanged pos=" + pos + " accepted=" + cir.getReturnValue());
        System.out.flush();
    }

    @Inject(method = "broadcastChanges", at = @At("HEAD"))
    private void farlands$logBroadcast(LevelChunk chunk, CallbackInfo ci) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()
            || Math.abs((long) chunk.getPos().x()) <= 1_875_000L) {
            return;
        }
        System.out.println("[CHUNKHOLDER] broadcastChanges chunk=" + chunk.getPos().x()
            + "," + chunk.getPos().z());
        System.out.flush();
    }
}
