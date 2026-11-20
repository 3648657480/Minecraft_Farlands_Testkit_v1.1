package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs ServerLevel neighbour fan-out at the 1e8 probe window. */
@Mixin(ServerLevel.class)
public class ServerLevelNeighborLogMixin {

    @Inject(method = "updateNeighborsAt(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V",
        at = @At("HEAD"))
    private void farlands$logServerNeighbors(BlockPos pos, Block source, CallbackInfo ci) {
        if (com.farlands.g1.util.NeighborLogGate.take()
            && (Math.abs((long) pos.getX()) > 30_000_000L || Math.abs((long) pos.getZ()) > 30_000_000L)) {
            System.out.println("[NB] serverLevelUpdateNeighbors pos=" + pos + " source=" + source);
            System.out.flush();
        }
    }
}