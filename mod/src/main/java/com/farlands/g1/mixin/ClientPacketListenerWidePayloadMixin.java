package com.farlands.g1.mixin;

import com.farlands.g1.client.WideClientChunks;
import com.farlands.g1.net.WideChunkPayload;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-slice 2: routes {@link WideChunkPayload} into the wide client store.
 *
 * <p>{@code handleCustomPayload} is the abstract dispatch point implemented by
 * {@code ClientPacketListener}; cancelling it after storing keeps vanilla's
 * unknown-payload path untouched.</p>
 */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerWidePayloadMixin {

    @Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V",
        at = @At("HEAD"), cancellable = true)
    private void farlands$widePayload(CustomPacketPayload payload, CallbackInfo ci) {
        if (payload instanceof WideChunkPayload wide) {
            var factory = net.minecraft.client.Minecraft.getInstance().level.palettedContainerFactory();
            WideClientChunks.accept(wide, factory);
            ci.cancel();
        }
    }
}
