package com.farlands.g1.y;

import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.server.level.ChunkHolder;

/**
 * Gate-A duck interface on {@code ChunkMap}: a temporary wide-centre lookup
 * layer used only by the P2b test path (server, in-memory, no save, no client).
 *
 * <p>Vanilla keys holders by {@code ChunkPos.pack()} (32+32). While a wide
 * centre is registered, {@code getUpdatingChunkIfPresent} resolves int lookups
 * within a small radius as offsets from that centre and returns holders from a
 * wide-keyed table. This lets the real {@code ChunkGenerationTask} pipeline run
 * for a far chunk without replacing vanilla's maps yet; gate B replaces it with
 * true wide keys.</p>
 */
public interface WideDispatch {

    /** Registers the wide centre that int lookups are resolved against. */
    void farlands$beginWide(WideChunkPos center);

    /** Clears the wide centre. */
    void farlands$endWide();

    /** Holder created for a wide key, or null if never looked up. */
    ChunkHolder farlands$wideHolder(WideChunkPos key);
}
