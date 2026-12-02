package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameAckPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
public class ServerGamePacketListenerImplMixin {
    @org.spongepowered.asm.mixin.Shadow public net.minecraft.server.level.ServerPlayer player;

    @Inject(method = "tickPlayer", at = @At("HEAD"), cancellable = true)
    private void farlands$holdStagedPlayer(CallbackInfoReturnable<Boolean> cir) {
        if (com.farlands.g1.window.FarTeleport.isStaged(player)) cir.setReturnValue(false);
    }

    @Inject(method = "hasClientLoaded", at = @At("HEAD"), cancellable = true)
    private void farlands$holdStagedActions(CallbackInfoReturnable<Boolean> cir) {
        if (com.farlands.g1.window.FarTeleport.isStaged(player)) cir.setReturnValue(false);
    }
    @Unique private static final Logger FARLANDS_FRAME_LOGGER = LogUtils.getLogger();

    @Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/ServerboundCustomPayloadPacket;)V",
            at = @At("HEAD"))
    private void farlands$observeFrameAck(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (packet.payload() instanceof FrameAckPayload ack) {
            FARLANDS_FRAME_LOGGER.info("[Frame] ack epoch={}", ack.epoch());
        }
    }

    @Inject(method = "clampHorizontal", at = @At("HEAD"), cancellable = true)
    private static void bypassClampHorizontal(double d, CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(d);
    }

    @Inject(method = "clampVertical", at = @At("HEAD"), cancellable = true)
    private static void bypassClampVertical(double d, CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(d);
    }
}
