package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Diagnostic: log {@code LevelChunk.setBlockState} results at the 1e8 probe
 * position. Opt-in with {@code -Dfarlands.testgen.nblog=true}.
 */
@Mixin(LevelChunk.class)
public class ChunkSetBlockLogMixin {

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void farlands$logSetBlockState(BlockPos pos, BlockState state, int flags,
            CallbackInfoReturnable<BlockState> cir) {
        if (!Boolean.getBoolean("farlands.testgen.nblog")) {
            return;
        }
        if (Math.abs((long) pos.getX() - 100000008L) <= 8
            && Math.abs((long) pos.getZ() - 8L) <= 8) {
            System.out.println("[NB] chunkSetBlockState pos=" + pos + " to=" + state.getBlock()
                + " flags=" + flags + " old=" + (cir.getReturnValue() == null ? "null"
                    : cir.getReturnValue().getBlock()));
            System.out.flush();
        }
    }
}
