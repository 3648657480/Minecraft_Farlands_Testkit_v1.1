package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Logs whether {@code BlockState.updateNeighbourShapes} actually runs for the
 * 1e8 probe window. This is the concrete class method (not the LevelAccessor
 * interface default), so it tells "shape update skipped" apart from
 * "interface dispatch not instrumented".
 * Opt-in with {@code -Dfarlands.testgen.nblog=true}.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public class ShapeUpdateLogMixin {

    @Inject(method = "updateNeighbourShapes(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;II)V",
        at = @At("HEAD"))
    private void farlands$logShapeUpdate(LevelAccessor level, BlockPos pos, int flags, int recursion,
            CallbackInfo ci) {
        if (Boolean.getBoolean("farlands.testgen.nblog") && (near(pos) || nearOrigin(pos))) {
            System.out.println("[NB] updateNeighbourShapes pos=" + pos + " flags=" + flags
                + " recursion=" + recursion);
            System.out.flush();
        }
    }

    private static boolean nearOrigin(BlockPos pos) {
        return Math.abs((long) pos.getX() - 8L) <= 8
            && Math.abs((long) pos.getZ() - 8L) <= 8;
    }

    private static boolean near(BlockPos pos) {
        return Math.abs((long) pos.getX() - 100000008L) <= 8
            && Math.abs((long) pos.getZ() - 8L) <= 8;
    }
}
