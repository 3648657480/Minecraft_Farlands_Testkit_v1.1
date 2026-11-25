package com.farlands.g1.mixin;

import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drops interaction packets for entities the server no longer knows.
 *
 * <p>At far coordinates the client can keep a dead entity around longer (entity
 * sync is delayed), so repeated attacks would otherwise disconnect the player
 * with "attempting to attack an invalid entity".</p>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public class IgnoreInvalidInteractMixin {

    @Shadow @Final private ServerPlayer player;

    @Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
    private void farlands$ignoreInvalid(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (this.player.level().getEntity(packet.entityId()) == null) {
            ci.cancel();
        }
    }
}
