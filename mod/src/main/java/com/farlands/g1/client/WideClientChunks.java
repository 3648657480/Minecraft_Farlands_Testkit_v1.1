package com.farlands.g1.client;

import com.farlands.g1.net.WideChunkData;
import com.farlands.g1.net.WideChunkPayload;
import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * C-slice 2/4: client-side wide chunk store with block queries.
 *
 * <p>Payloads are decoded into sections against the client level's palette
 * factory and kept by the 2048-bit identity. No vanilla client cache is touched,
 * so normal chunks are unaffected.</p>
 */
public final class WideClientChunks {

    private record Entry(WideChunkData data, Map<Integer, LevelChunkSection> sections) {
    }

    private static final Map<WideChunkPos, Entry> CHUNKS = new ConcurrentHashMap<>();

    private WideClientChunks() {
    }

    public static void accept(WideChunkPayload payload, PalettedContainerFactory factory) {
        WideChunkPos key = WideChunkPos.of(payload.chunkX(), payload.chunkZ());
        try {
            WideChunkData data = WideChunkData.fromBytes(payload.data());
            Map<Integer, LevelChunkSection> sections = data.decodeSections(factory);
            CHUNKS.put(key, new Entry(data, sections));
            System.out.println("[WIDECLIENT] stored chunk=" + payload.chunkX() + "," + payload.chunkZ()
                + " bytes=" + payload.data().length + " sections=" + sections.size()
                + " count=" + CHUNKS.size());
        } catch (java.io.IOException e) {
            System.out.println("[WIDECLIENT] decode failed " + payload.chunkX() + ","
                + payload.chunkZ() + ": " + e);
        }
        System.out.flush();
    }

    /** Block state for a wide chunk plus chunk-local coordinates and absolute y. */
    public static BlockState getBlockState(long chunkX, long chunkZ, int localX, int y, int localZ) {
        Entry entry = CHUNKS.get(WideChunkPos.of(chunkX, chunkZ));
        if (entry == null) {
            return Blocks.AIR.defaultBlockState();
        }
        LevelChunkSection section = entry.sections().get(y >> 4);
        if (section == null) {
            return Blocks.AIR.defaultBlockState();
        }
        return section.getBlockState(localX, y & 15, localZ);
    }

    /** Wide keys currently held (debug rendering). */
    public static java.util.Set<WideChunkPos> keys() {
        return CHUNKS.keySet();
    }

    public static int count() {
        return CHUNKS.size();
    }

    public static void clear() {
        CHUNKS.clear();
    }
}
