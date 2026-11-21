package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs server block-update broadcasts at far coordinates. */
@Mixin(ServerLevel.class)
public class ServerBlockUpdateLogMixin {

    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void farlands$logSendBlockUpdated(BlockPos pos, BlockState oldState,
            BlockState newState, int flags, CallbackInfo ci) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()) {
            return;
        }
        if (Math.abs((long) pos.getX()) <= 30_000_000L
            && Math.abs((long) pos.getZ()) <= 30_000_000L) {
            return;
        }
        ServerLevel self = (ServerLevel) (Object) this;
        System.out.println("[SENDBLOCK] pos=" + pos + " " + oldState.getBlock() + " -> "
            + newState.getBlock() + " flags=" + flags + " players=" + self.players().size()
            + " chunkStatus=" + self.getChunkAt(pos).getFullStatus());
        System.out.flush();
    }
}
