package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Torch shape diagnostic at the 1e8 probe window: shows the direction and
 * support state passed to {@code updateShape}/{@code canSurvive}.
 * Opt-in with {@code -Dfarlands.testgen.nblog=true}.
 */
@Mixin(BaseTorchBlock.class)
public class TorchShapeLogMixin {

    @Inject(method = "canSurvive", at = @At("HEAD"))
    private void farlands$canSurviveHead(BlockState state, LevelReader level, BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (far(pos)) {
            System.out.println("[TORCH] canSurvive head pos=" + pos
                + " below=" + level.getBlockState(pos.below()).getBlock());
            System.out.flush();
        }
    }

    @Inject(method = "canSurvive", at = @At("RETURN"))
    private void farlands$canSurviveReturn(BlockState state, LevelReader level, BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (far(pos)) {
            System.out.println("[TORCH] canSurvive result=" + cir.getReturnValue()
                + " below=" + level.getBlockState(pos.below()).getBlock());
            System.out.flush();
        }
    }

    @Inject(method = "updateShape", at = @At("HEAD"))
    private void farlands$updateShapeHead(BlockState state, LevelReader level,
            ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos,
            BlockState neighborState, RandomSource random, CallbackInfoReturnable<BlockState> cir) {
        if (far(pos)) {
            System.out.println("[TORCH] updateShape head pos=" + pos
                + " dir=" + direction + " neighborPos=" + neighborPos
                + " neighbor=" + neighborState.getBlock()
                + " below=" + level.getBlockState(pos.below()).getBlock()
                + " isDown=" + (direction == Direction.DOWN));
            System.out.flush();
        }
    }

    @Inject(method = "updateShape", at = @At("RETURN"))
    private void farlands$updateShapeReturn(BlockState state, LevelReader level,
            ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos,
            BlockState neighborState, RandomSource random, CallbackInfoReturnable<BlockState> cir) {
        if (far(pos)) {
            System.out.println("[TORCH] updateShape result=" + cir.getReturnValue().getBlock()
                + " dir=" + direction);
            System.out.flush();
        }
    }

    private static boolean far(BlockPos pos) {
        return Boolean.getBoolean("farlands.testgen.nblog")
            && Math.abs((long) pos.getX() - 100000008L) <= 8
            && Math.abs((long) pos.getZ() - 8L) <= 8;
    }
}
