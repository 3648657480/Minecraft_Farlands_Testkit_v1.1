package com.farlands.g1.client;

import com.farlands.g1.net.WideChunkPayload;
import com.scalarwide.mc.integer.WideChunkPos;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * C-slice 2: client-side wide chunk store, keyed by the 2048-bit identity.
 *
 * <p>Payloads received from the server are kept by wide coordinates until the
 * renderer accepts wide section keys (C-slice 3). No vanilla client cache is
 * touched, so normal chunks are unaffected.</p>
 */
public final class WideClientChunks {

    private static final Map<WideChunkPos, WideChunkPayload> CHUNKS = new ConcurrentHashMap<>();

    private WideClientChunks() {
    }

    public static void accept(WideChunkPayload payload) {
        WideChunkPos key = WideChunkPos.of(payload.chunkX(), payload.chunkZ());
        CHUNKS.put(key, payload);
        System.out.println("[WIDECLIENT] stored chunk=" + payload.chunkX() + "," + payload.chunkZ()
            + " bytes=" + payload.data().length + " count=" + CHUNKS.size());
        System.out.flush();
    }

    public static WideChunkPayload get(long chunkX, long chunkZ) {
        return CHUNKS.get(WideChunkPos.of(chunkX, chunkZ));
    }

    public static int count() {
        return CHUNKS.size();
    }

    public static void clear() {
        CHUNKS.clear();
    }
}
