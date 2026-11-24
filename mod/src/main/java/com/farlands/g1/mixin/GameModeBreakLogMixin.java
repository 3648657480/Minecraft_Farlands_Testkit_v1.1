package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logs player block-break server path and tracks the other door half. */
@Mixin(ServerPlayerGameMode.class)
public class GameModeBreakLogMixin {

    @Shadow @Final private ServerLevel level;

    @Unique private static BlockPos farlands$partnerHalf;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void farlands$logDestroy(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()) {
            return;
        }
        BlockState state = this.level.getBlockState(pos);
        farlands$partnerHalf = null;
        if (state.getBlock() instanceof DoorBlock) {
            boolean lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
            farlands$partnerHalf = lower ? pos.above() : pos.below();
        }
        System.out.println("[PLAYER] destroyBlock pos=" + pos + " block=" + state.getBlock()
            + " partner=" + farlands$partnerHalf);
        System.out.flush();
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void farlands$logDestroyResult(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()) {
            return;
        }
        System.out.println("[PLAYER] destroyBlockResult pos=" + pos + " result=" + cir.getReturnValue());
        System.out.flush();
        if (com.farlands.g1.util.NeighborLogGate.enabled()) {
            System.out.println("[EDITPROBE] immediate pos=" + pos + " state="
                + this.level.getBlockState(pos).getBlock() + " chunk="
                + System.identityHashCode(this.level.getChunkAt(pos))
                + " unsaved=" + this.level.getChunkAt(pos).isUnsaved());
            com.farlands.g1.util.FarEditProbe.schedule(pos);
            if (farlands$partnerHalf != null) {
                System.out.println("[EDITPROBE] partner=" + farlands$partnerHalf + " state="
                    + this.level.getBlockState(farlands$partnerHalf).getBlock());
                com.farlands.g1.util.FarEditProbe.schedule(farlands$partnerHalf);
            }
            System.out.flush();
        }
    }
}
