package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restores neighbour shape updates beyond the vanilla ±30M block domain.
 *
 * <p>At far coordinates {@code Level.setBlock} writes the chunk state and calls
 * {@code updateNeighborsAt}, but the shape-update block is not reached (torches
 * keep floating; doors/grass/beds lose one half only). The shape-update call
 * itself works at far coordinates, so this runs it right after the neighbour
 * fan-out, for far positions only.</p>
 */
@Mixin(ServerLevel.class)
public class ServerLevelFarShapePatchMixin {

    @Inject(method = "updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V",
        at = @At("TAIL"))
    private void farlands$shapeAfterNeighbors(BlockPos pos, Block source, CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (Math.abs((long) pos.getX()) <= 30_000_000L
            && Math.abs((long) pos.getZ()) <= 30_000_000L) {
            return;
        }
        if (com.farlands.g1.util.NeighborLogGate.take()) {
            System.out.println("[PATCH] farShapeUpdate pos=" + pos
                + " state=" + self.getBlockState(pos).getBlock());
            System.out.flush();
        }
        self.getBlockState(pos).updateNeighbourShapes(self, pos, 2, 511);
    }
}
