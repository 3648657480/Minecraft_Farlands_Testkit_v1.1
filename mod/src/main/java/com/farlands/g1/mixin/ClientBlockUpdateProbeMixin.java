package com.farlands.g1.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs far-coordinate block updates received by the client. */
@Mixin(ClientPacketListener.class)
public class ClientBlockUpdateProbeMixin {

    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void farlands$probeSingle(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        var pos = packet.getPos();
        if (Math.abs((long) pos.getX()) > 30_000_000L
            && com.farlands.g1.util.ProbeCounter.clientRecv()) {
            System.out.println("[BUPDATE] client single pos=" + pos + " state="
                + packet.getBlockState().getBlock());
            System.out.flush();
        }
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void farlands$probeSection(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (!com.farlands.g1.util.ProbeCounter.clientRecv()) {
            return;
        }
        packet.runUpdates((pos, state) -> {
            if (Math.abs((long) pos.getX()) > 30_000_000L) {
                System.out.println("[BUPDATE] client section pos=" + pos + " state=" + state.getBlock());
            }
        });
        System.out.flush();
    }
}
