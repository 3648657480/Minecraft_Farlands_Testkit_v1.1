package com.farlands.g1.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * C-slice 3: platform-neutral decoder for the {@code G1C1} sidecar bytes.
 *
 * <p>Both the server (sidecar load) and the client (custom payload) use the same
 * layout. Section bytes are kept raw until a {@link PalettedContainerFactory} is
 * available, then decoded into {@link LevelChunkSection}s for block queries.</p>
 */
public final class WideChunkData {

    public static final int MAGIC = 0x47314331; // "G1C1"

    private final long chunkX;
    private final long chunkZ;
    private final Map<Integer, byte[]> sectionBytes;

    private WideChunkData(long chunkX, long chunkZ, Map<Integer, byte[]> sectionBytes) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.sectionBytes = sectionBytes;
    }

    public static WideChunkData fromBytes(byte[] raw) throws IOException {
        try (DataInputStream data = new DataInputStream(
                new GZIPInputStream(new ByteArrayInputStream(raw)))) {
            int magic = data.readInt();
            int version = data.readInt();
            if (magic != MAGIC) {
                throw new IOException("bad sidecar magic " + Integer.toHexString(magic));
            }
            BigIntegerReader reader = new BigIntegerReader(data);
            long x = reader.nextLong();
            long z = reader.nextLong();
            int count = data.readInt();
            Map<Integer, byte[]> sections = new HashMap<>();
            for (int i = 0; i < count; i++) {
                int sectionY = data.readInt();
                int len = data.readInt();
                byte[] payload = new byte[len];
                data.readFully(payload);
                sections.put(sectionY, payload);
            }
            return new WideChunkData(x, z, sections);
        }
    }

    public long chunkX() {
        return chunkX;
    }

    public long chunkZ() {
        return chunkZ;
    }

    /** Decodes raw section bytes into usable sections keyed by absolute section Y. */
    public Map<Integer, LevelChunkSection> decodeSections(PalettedContainerFactory factory) {
        Map<Integer, LevelChunkSection> out = new java.util.TreeMap<>();
        for (Map.Entry<Integer, byte[]> entry : sectionBytes.entrySet()) {
            LevelChunkSection section = new LevelChunkSection(factory);
            section.read(new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(entry.getValue())));
            out.put(entry.getKey(), section);
        }
        return out;
    }

    /** Block state at chunk-local x/z and absolute y. */
    public net.minecraft.world.level.block.state.BlockState getBlockState(
            Map<Integer, LevelChunkSection> sections, int localX, int y, int localZ) {
        LevelChunkSection section = sections.get(y >> 4);
        if (section == null) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        return section.getBlockState(localX, y & 15, localZ);
    }

    private static final class BigIntegerReader {
        private final DataInputStream data;

        BigIntegerReader(DataInputStream data) {
            this.data = data;
        }

        long nextLong() throws IOException {
            int len = data.readInt();
            if (len < 0 || len > 1024) {
                throw new IOException("bad wide coordinate length " + len);
            }
            byte[] bytes = new byte[len];
            data.readFully(bytes);
            return new java.math.BigInteger(bytes).longValueExact();
        }
    }
}
