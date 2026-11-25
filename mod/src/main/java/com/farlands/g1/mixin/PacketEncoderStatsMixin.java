package com.farlands.g1.mixin;

import com.farlands.g1.util.FarNetStats;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts encoded packet bytes for the F3 TX readout. */
@Mixin(PacketEncoder.class)
public class PacketEncoderStatsMixin {

    @Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V",
        at = @At("RETURN"))
    private void farlands$countTx(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf out, CallbackInfo ci) {
        if (FarNetStats.isClientChannel(ctx.channel())) {
            FarNetStats.addTx(out.readableBytes());
        }
    }
}
