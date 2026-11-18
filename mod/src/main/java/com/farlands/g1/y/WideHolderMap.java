package com.farlands.g1.y;

import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.server.level.GenerationChunkHolder;

/**
 * Duck interface implemented on {@code ChunkMap} by
 * {@code ChunkMapWideHoldersMixin}: an in-memory, wide-keyed holder table used
 * by the P2b test path.
 *
 * <p>Vanilla 26.3 keys chunk holders by {@code ChunkPos.pack()} (32+32 bits), so
 * two chunks whose packed views collide are indistinguishable. This table keeps
 * the authoritative 2048-bit identity ({@link WideChunkPos}) alongside vanilla's
 * packed map; it is opt-in and never replaces vanilla entries.</p>
 */
public interface WideHolderMap {

    /** Put a holder under its wide identity; returns the previous holder (or null). */
    GenerationChunkHolder farlands$putWide(WideChunkPos key, GenerationChunkHolder holder);

    /** Wide lookup. */
    GenerationChunkHolder farlands$getWide(WideChunkPos key);

    /** Number of entries (diagnostics). */
    int farlands$wideCount();
}
