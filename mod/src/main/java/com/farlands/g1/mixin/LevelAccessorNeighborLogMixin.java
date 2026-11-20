package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Logs the {@code LevelAccessor} default neighbour fan-out (the 2-arg
 * {@code updateNeighborsAt(BlockPos, Block)} that {@code Level.setBlock}
 * actually calls).
 */
@Mixin(LevelAccessor.class)
public interface LevelAccessorNeighborLogMixin {

    @Inject(method = "neighborShapeChanged(Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)V",
        at = @At("HEAD"))
    default void farlands$logShapeChange(net.minecraft.core.Direction direction,
            BlockPos pos, BlockPos neighborPos,
            net.minecraft.world.level.block.state.BlockState state, int flags, int recursion,
            CallbackInfo ci) {
        if (Boolean.getBoolean("farlands.testgen.nblog")
            && (near(pos) || near(neighborPos))) {
            System.out.println("[NB] neighborShapeChanged dir=" + direction + " pos=" + pos
                + " neighborPos=" + neighborPos + " state=" + state.getBlock()
                + " flags=" + flags + " recursion=" + recursion);
            System.out.flush();
        }
    }

    private static boolean near(BlockPos pos) {
        return Math.abs((long) pos.getX() - 100000008L) <= 8
            && Math.abs((long) pos.getZ() - 8L) <= 8;
    }    @Inject(method = "updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V",
        at = @At("HEAD"))
    default void farlands$logNeighbors2(BlockPos pos, Block source, CallbackInfo ci) {
        if (Boolean.getBoolean("farlands.testgen.nblog")
            && Math.abs((long) pos.getX() - 100000008L) <= 8
            && Math.abs((long) pos.getZ() - 8L) <= 8) {
            System.out.println("[NB] updateNeighborsAt2 pos=" + pos + " source=" + source);
            System.out.flush();
        }
    }
}
