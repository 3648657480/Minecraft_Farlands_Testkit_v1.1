package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs far-coordinate block-update broadcasts from the server. */
@Mixin(ServerLevel.class)
public class ServerBlockUpdateProbeMixin {

    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void farlands$probeSend(BlockPos pos, BlockState oldState, BlockState newState,
            int flags, CallbackInfo ci) {
        if (Math.abs((long) pos.getX()) <= 30_000_000L
            && Math.abs((long) pos.getZ()) <= 30_000_000L) {
            return;
        }
        if (oldState.getBlock() == newState.getBlock()) {
            return;
        }
        ServerLevel level = (ServerLevel) (Object) this;
        if (level.players().isEmpty()
            || level.players().get(0).blockPosition().distSqr(pos) > 64 * 64) {
            return;
        }
        if (com.farlands.g1.util.ProbeCounter.serverSend()) {
            ServerLevel self = (ServerLevel) (Object) this;
            System.out.println("[BUPDATE] sendBlockUpdated pos=" + pos + " "
                + oldState.getBlock() + "->" + newState.getBlock() + " flags=" + flags
                + " status=" + self.getChunkAt(pos).getFullStatus()
                + " players=" + self.players().size());
            System.out.flush();
        }
    }
}
