package com.farlands.g1.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs single-block updates received at far coordinates. */
@Mixin(ClientPacketListener.class)
public class ClientBlockUpdateLogMixin {

    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void farlands$logSectionUpdate(net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()) {
            return;
        }
        packet.runUpdates((pos, state) -> {
            if (Math.abs((long) pos.getX()) > 30_000_000L || Math.abs((long) pos.getZ()) > 30_000_000L) {
                System.out.println("[CLIENTBLOCK] section pos=" + pos + " state=" + state.getBlock());
            }
        });
        System.out.flush();
    }
    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void farlands$logBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (!com.farlands.g1.util.NeighborLogGate.enabled()) {
            return;
        }
        var pos = packet.getPos();
        if (Math.abs((long) pos.getX()) <= 30_000_000L
            && Math.abs((long) pos.getZ()) <= 30_000_000L) {
            return;
        }
        System.out.println("[CLIENTBLOCK] update pos=" + pos + " state="
            + packet.getBlockState().getBlock());
        System.out.flush();
    }
}
