package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameAckPayload;
import com.farlands.g1.window.FarTeleport;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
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
public class ServerGamePacketListenerImplMixin implements FarTeleport.PlayerTiming {
    @org.spongepowered.asm.mixin.Shadow public net.minecraft.server.level.ServerPlayer player;

    @Unique private FarTeleport farlands$teleportTiming;
    @Unique private Vec3 farlands$beforeMove;

    @Override
    public void farlands$observeTeleport(FarTeleport request) {
        if (farlands$teleportTiming != null) farlands$teleportTiming.abandonTiming();
        farlands$teleportTiming = request;
    }

    @Override
    public void farlands$targetChunkSent(ServerLevel level, ChunkPos chunk) {
        if (farlands$teleportTiming != null) farlands$teleportTiming.targetChunkSent(level, chunk);
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void farlands$beforeMove(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (packet.hasPosition() && farlands$teleportTiming != null
                && ((ServerLevel) player.level()).getServer().isSameThread()) {
            farlands$beforeMove = player.position();
        }
    }

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void farlands$afterMove(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (farlands$teleportTiming != null && ((ServerLevel) player.level()).getServer().isSameThread()
                && farlands$beforeMove != null) {
            if (farlands$teleportTiming.observeMovement(farlands$beforeMove, player)) farlands$teleportTiming = null;
            farlands$beforeMove = null;
        }
    }

    @Inject(method = "tickPlayer", at = @At("HEAD"), cancellable = true)
    private void farlands$holdStagedPlayer(CallbackInfoReturnable<Boolean> cir) {
        if (farlands$teleportTiming != null && farlands$teleportTiming.expireTiming()) farlands$teleportTiming = null;
        if (FarTeleport.isStaged(player)) cir.setReturnValue(false);
    }

    @Inject(method = "hasClientLoaded", at = @At("HEAD"), cancellable = true)
    private void farlands$holdStagedActions(CallbackInfoReturnable<Boolean> cir) {
        if (FarTeleport.isStaged(player)) cir.setReturnValue(false);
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
