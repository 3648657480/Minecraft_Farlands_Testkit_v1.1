package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logs player block-break server path at far coordinates. */
@Mixin(ServerPlayerGameMode.class)
public class GameModeBreakLogMixin {

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void farlands$logDestroy(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (true) {
            System.out.println("[PLAYER] destroyBlock pos=" + pos);
            System.out.flush();
        }
    }

    private static boolean far(BlockPos pos) {
        return Math.abs((long) pos.getX()) > 30_000_000L || Math.abs((long) pos.getZ()) > 30_000_000L;
    }
}
