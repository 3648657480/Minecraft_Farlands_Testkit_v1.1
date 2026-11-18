package com.farlands.g1.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C-slice 1: a wide chunk payload carrying the authoritative wide chunk
 * coordinates plus the serialized section bytes.
 *
 * <p>Vanilla's chunk packet uses int coordinates, so wide chunks cannot be sent
 * through it. This payload is registered into the custom-payload codec by
 * {@code ClientboundCustomPayloadPacketWideMixin}.</p>
 */
public record WideChunkPayload(long chunkX, long chunkZ, byte[] data)
        implements CustomPacketPayload {

    public static final Type<WideChunkPayload> TYPE =
        CustomPacketPayload.createType("farlands_wide_chunk");

    public static final StreamCodec<FriendlyByteBuf, WideChunkPayload> STREAM_CODEC =
        CustomPacketPayload.codec(WideChunkPayload::write, WideChunkPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeLong(this.chunkX);
        buf.writeLong(this.chunkZ);
        buf.writeByteArray(this.data);
    }

    private static WideChunkPayload read(FriendlyByteBuf buf) {
        return new WideChunkPayload(buf.readLong(), buf.readLong(), buf.readByteArray());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
