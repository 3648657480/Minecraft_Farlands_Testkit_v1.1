package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.net.WideChunkPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ClientboundCustomPayloadPacket.class)
public class ClientboundCustomPayloadPacketWideMixin {
    @ModifyArg(method = "<clinit>", at = @At(value = "INVOKE", ordinal = 0, target =
            "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec("
                    + "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;"
                    + "Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;"), index = 1)
    private static List<CustomPacketPayload.TypeAndCodec<? super RegistryFriendlyByteBuf, ?>>
            farlands$registerPayloads(List<CustomPacketPayload.TypeAndCodec<? super RegistryFriendlyByteBuf, ?>> vanilla) {
        var types = new ArrayList<>(vanilla);
        types.add(new CustomPacketPayload.TypeAndCodec<>(FrameChangePayload.TYPE, FrameChangePayload.STREAM_CODEC));
        types.add(new CustomPacketPayload.TypeAndCodec<>(WideChunkPayload.TYPE, WideChunkPayload.STREAM_CODEC));
        return types;
    }
}
