package com.farlands.g1.mixin;

import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs server-side entity interaction packets. */
@Mixin(ServerGamePacketListenerImpl.class)
public class ServerInteractProbeMixin {

    @Inject(method = "handleInteract", at = @At("HEAD"))
    private void farlands$probeInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        System.out.println("[ATTACK] server handleInteract id=" + packet.entityId());
        System.out.flush();
    }
}
