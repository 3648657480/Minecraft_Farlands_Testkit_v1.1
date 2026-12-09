package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameAckPayload;
import com.farlands.g1.window.FrameSwitch;
import com.mojang.logging.LogUtils;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin implements FrameSwitch.MovementAccess {
    @Shadow public ServerPlayer player;
    @Shadow public abstract void resetPosition();

    @Inject(method = "tickPlayer", at = @At("HEAD"), cancellable = true)
    private void farlands$holdStagedPlayer(CallbackInfoReturnable<Boolean> cir) {
        if (com.farlands.g1.window.FarTeleport.isStaged(player)) cir.setReturnValue(false);
    }

    @Inject(method = "hasClientLoaded", at = @At("HEAD"), cancellable = true)
    private void farlands$holdStagedActions(CallbackInfoReturnable<Boolean> cir) {
        if (com.farlands.g1.window.FarTeleport.isStaged(player)) cir.setReturnValue(false);
    }
    @Unique private static final Logger FARLANDS_FRAME_LOGGER = LogUtils.getLogger();
    @Unique private ServerLevel farlands$pendingFrameLevel;
    @Unique private long farlands$pendingFrameEpoch;
    @Unique private int farlands$heldPlayerMoves;
    @Unique private int farlands$heldVehicleMoves;

    @Override
    public boolean farlands$awaitingFrameAck() {
        return farlands$pendingFrameLevel != null;
    }

    @Override
    public void farlands$expectFrameAck(ServerLevel level, long epoch) {
        farlands$pendingFrameLevel = level;
        farlands$pendingFrameEpoch = epoch;
        resetPosition();
    }

    @Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/ServerboundCustomPayloadPacket;)V",
            at = @At("HEAD"))
    private void farlands$observeFrameAck(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (packet.payload() instanceof FrameAckPayload ack) {
            // Process the ACK in the same FIFO as movement packets. Packets sent before
            // the client applies the frame still carry positions in the old coordinates.
            PacketUtils.ensureRunningOnSameThread(packet, (ServerGamePacketListenerImpl) (Object) this, player.level());
            FARLANDS_FRAME_LOGGER.info("[Frame] ack epoch={}", ack.epoch());
            if (farlands$pendingFrameLevel != null && ack.epoch() == farlands$pendingFrameEpoch) {
                farlands$pendingFrameLevel = null;
                FARLANDS_FRAME_LOGGER.info("[Frame] move-gate-v1 epoch={} droppedPlayer={} droppedVehicle={}",
                        ack.epoch(), farlands$heldPlayerMoves, farlands$heldVehicleMoves);
                farlands$heldPlayerMoves = 0;
                farlands$heldVehicleMoves = 0;
            }
        }
    }

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread("
                    + "Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;"
                    + "Lnet/minecraft/server/level/ServerLevel;)V", shift = At.Shift.AFTER), cancellable = true)
    private void farlands$holdOldFramePlayerMove(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (farlands$pendingFrameLevel == player.level() && packet.hasPosition()) {
            farlands$heldPlayerMoves++;
            ci.cancel();
        }
    }

    @Inject(method = "handleMoveVehicle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread("
                    + "Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;"
                    + "Lnet/minecraft/server/level/ServerLevel;)V", shift = At.Shift.AFTER), cancellable = true)
    private void farlands$holdOldFrameVehicleMove(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
        if (farlands$pendingFrameLevel == player.level()) {
            farlands$heldVehicleMoves++;
            ci.cancel();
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
