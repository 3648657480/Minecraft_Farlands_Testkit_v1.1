package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sends block updates directly at far coordinates.
 *
 * <p>Beyond the vanilla ±30M domain the normal broadcast path does not reach the
 * client, so block edits stay invisible until an unrelated update flushes them.
 * This forwarding keeps the client in sync immediately; the normal path still
 * runs for everything else.</p>
 */
@Mixin(ServerLevel.class)
public class FarBlockUpdateForwardMixin {

    private static final double RANGE = 160.0;

    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void farlands$forwardUpdate(BlockPos pos, BlockState oldState, BlockState newState,
            int flags, CallbackInfo ci) {
        if (!com.farlands.g1.util.FarConfig.farBlockForward()) {
            return;
        }
        if (Math.abs((long) pos.getX()) <= 30_000_000L
            && Math.abs((long) pos.getZ()) <= 30_000_000L) {
            return;
        }
        if (oldState == newState) {
            return;
        }
        ServerLevel self = (ServerLevel) (Object) this;
        for (ServerPlayer player : self.players()) {
            if (player.blockPosition().distSqr(pos) <= RANGE * RANGE) {
                player.connection.send(new ClientboundBlockUpdatePacket(pos, newState));
            }
        }
    }
}
