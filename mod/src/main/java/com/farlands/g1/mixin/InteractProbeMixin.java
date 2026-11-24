package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Interaction diagnostic: logs the incoming action/use packets with the packet
 * block position, the server player block position and whether the target chunk
 * is loaded server-side.
 *
 * <p>Opt-in with {@code -Dfarlands.testgen.interactlog=true}.</p>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class InteractProbeMixin {

    @Shadow @Final private ServerPlayer player;

    @Inject(method = "handlePlayerAction", at = @At("HEAD"))
    private void farlands$action(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        log("action=" + packet.getAction(), packet.getPos());
    }

    @Inject(method = "handleUseItemOn", at = @At("HEAD"))
    private void farlands$useOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        log("useOn", packet.hitResult().getBlockPos());
    }

    @Inject(method = "handleUseItem", at = @At("HEAD"))
    private void farlands$use(ServerboundUseItemPacket packet, CallbackInfo ci) {
        log("useItem", this.player.blockPosition());
    }

    @Inject(method = "handleInteract", at = @At("HEAD"))
    private void farlands$interact(net.minecraft.network.protocol.game.ServerboundInteractPacket packet, CallbackInfo ci) {
        if (!Boolean.getBoolean("farlands.testgen.interactlog")) {
            return;
        }
        var entity = this.player.level().getEntity(packet.entityId());
        System.out.println("[PLAYER] handleInteract id=" + packet.entityId()
            + " action=" + packet.usingSecondaryAction()
            + " playerPos=" + this.player.blockPosition()
            + " entity=" + (entity == null ? "null" : entity.getType() + "@" + entity.blockPosition())
            + " distance=" + (entity == null ? "-" : String.format("%.2f", this.player.distanceTo(entity))));
        System.out.flush();
    }

    private void log(String kind, BlockPos pos) {
        if (!Boolean.getBoolean("farlands.testgen.interactlog")) {
            return;
        }
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        boolean loaded = this.player.level().getChunkSource().hasChunk(cx, cz);
        System.out.println("[INTERACT] " + kind + " packetPos=" + pos
            + " playerPos=" + this.player.blockPosition()
            + " targetChunk=" + cx + "," + cz
            + " loaded=" + loaded);
        System.out.flush();
    }
}
