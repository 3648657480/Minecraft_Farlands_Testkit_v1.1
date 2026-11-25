package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logs whether a far-coordinate block change is queued on its ChunkHolder. */
@Mixin(ChunkHolder.class)
public class ChunkHolderProbeMixin {

    @Inject(method = "blockChanged", at = @At("RETURN"))
    private void farlands$probeHolder(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (Math.abs((long) pos.getX()) <= 30_000_000L
            && Math.abs((long) pos.getZ()) <= 30_000_000L) {
            return;
        }
        if (com.farlands.g1.util.ProbeCounter.holderChanged()) {
            System.out.println("[BUPDATE] holder.blockChanged pos=" + pos + " accepted="
                + cir.getReturnValue());
            System.out.flush();
        }
    }
}
