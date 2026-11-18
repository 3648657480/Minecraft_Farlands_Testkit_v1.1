package com.farlands.g1.mixin;

import com.farlands.g1.net.WideChunkPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * C-slice 1: registers {@link WideChunkPayload} in the gameplay custom-payload
 * codec.
 *
 * <p>26.3 vanilla only registers {@code BrandPayload} in this list (no Fabric
 * API in this mod), so the static codec is rebuilt at class-init tail with our
 * type appended; unknown types still fall back to {@link DiscardedPayload}.</p>
 */
@Mixin(ClientboundCustomPayloadPacket.class)
public class ClientboundCustomPayloadPacketWideMixin {

    @Mutable
    @Shadow
    @Final
    private static StreamCodec<RegistryFriendlyByteBuf, ClientboundCustomPayloadPacket>
        GAMEPLAY_STREAM_CODEC;

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void farlands$registerWidePayload(CallbackInfo ci) {
        CustomPacketPayload.FallbackProvider<RegistryFriendlyByteBuf> fallback =
            id -> DiscardedPayload.codec(id, 1 << 20);
        List<CustomPacketPayload.TypeAndCodec<? super RegistryFriendlyByteBuf, ?>> list
            = new java.util.ArrayList<>();
        list.add(new CustomPacketPayload.TypeAndCodec<>(BrandPayload.TYPE, BrandPayload.STREAM_CODEC));
        list.add(new CustomPacketPayload.TypeAndCodec<>(WideChunkPayload.TYPE, WideChunkPayload.STREAM_CODEC));
        GAMEPLAY_STREAM_CODEC = CustomPacketPayload.codec(fallback, list)
            .map(ClientboundCustomPayloadPacket::new, ClientboundCustomPayloadPacket::payload);
    }
}
