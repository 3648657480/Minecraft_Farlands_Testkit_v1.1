package com.farlands.g1.mixin;

import com.farlands.g1.util.FarNetStats;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketDecoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Counts decoded frame bytes for the F3 RX readout. */
@Mixin(PacketDecoder.class)
public class PacketDecoderStatsMixin {

    @Inject(method = "decode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Ljava/util/List;)V",
        at = @At("HEAD"))
    private void farlands$countRx(ChannelHandlerContext ctx, ByteBuf in, List<Object> out, CallbackInfo ci) {
        if (FarNetStats.isClientChannel(ctx.channel())) {
            FarNetStats.addRx(in.readableBytes());
        }
    }
}
