package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Neighbor-update diagnostic at far coordinates (server side).
 * Opt-in with {@code -Dfarlands.testgen.nblog=true}; only logs |x| or |z| > 30M.
 */
@Mixin(Level.class)
public class NeighborLogMixin {

    @Inject(method = "setBlock", at = @At("HEAD"))
    private void farlands$logSetBlock(BlockPos pos, BlockState state, int flags, int recursion,
            CallbackInfoReturnable<Boolean> cir) {
        if (far(pos) && Boolean.getBoolean("farlands.testgen.nblog")) {
            Level self = (Level) (Object) this;
            System.out.println("[NB] setBlock pos=" + pos + " state=" + state.getBlock()
                + " flags=" + flags + " inValid=" + self.isInValidBounds(pos)
                + " chunk=" + (self.getChunkAt(pos) == null ? "null" : "ok")
                + " chunkPos=" + self.getChunkAt(pos).getPos().x() + "," + self.getChunkAt(pos).getPos().z());
            System.out.flush();
        }
    }

    @Inject(method = "setBlock", at = @At("RETURN"))
    private void farlands$logSetBlockResult(BlockPos pos, BlockState state, int flags, int recursion,
            CallbackInfoReturnable<Boolean> cir) {
        if (far(pos) && Boolean.getBoolean("farlands.testgen.nblog")) {
            Level self = (Level) (Object) this;
            System.out.println("[NB] setBlockResult pos=" + pos + " state=" + state.getBlock()
                + " result=" + cir.getReturnValue() + " inValid=" + self.isInValidBounds(pos));
            System.out.flush();
        }
    }
    @Inject(method = "updateNeighborsAt", at = @At("HEAD"))
    private void farlands$logNeighbors(BlockPos pos, Block source, Orientation orientation,
            CallbackInfo ci) {
        if (Boolean.getBoolean("farlands.testgen.nblog")
                && NEIGHBOR_LOG_BUDGET.incrementAndGet() <= 40) {
            System.out.println("[NB] updateNeighborsAt pos=" + pos + " source=" + source);
            System.out.flush();
        }
    }

    @Inject(method = "neighborChanged(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/redstone/Orientation;Z)V", at = @At("HEAD"))
    private void farlands$logNeighborChanged(BlockState state, BlockPos pos, Block source,
            Orientation orientation, boolean movedByPiston, CallbackInfo ci) {
        if (far(pos) && Boolean.getBoolean("farlands.testgen.nblog")) {
            System.out.println("[NB] neighborChanged pos=" + pos + " state=" + state.getBlock()
                + " source=" + source);
            System.out.flush();
        }
    }

    private static final java.util.concurrent.atomic.AtomicInteger NEIGHBOR_LOG_BUDGET =
        new java.util.concurrent.atomic.AtomicInteger();

    private static boolean far(BlockPos pos) {
        return Math.abs((long) pos.getX() - 100000008L) <= 8
            && Math.abs((long) pos.getZ() - 8L) <= 8;
    }
}
