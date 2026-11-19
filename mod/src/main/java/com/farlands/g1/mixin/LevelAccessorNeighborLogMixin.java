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

    @Inject(method = "updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V",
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
