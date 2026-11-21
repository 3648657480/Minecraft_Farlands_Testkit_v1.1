package com.farlands.g1.util;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Tracks a few far-coordinate block positions after a player edit and prints
 * their server-side state on the following ticks, together with the chunk
 * identity and dirty flag. Diagnostics only (enabled with
 * {@code -Dfarlands.testgen.nblog=true}).
 */
public final class FarEditProbe {

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private FarEditProbe() {
    }

    private record Entry(BlockPos pos, int delay) {
    }

    public static void schedule(BlockPos pos) {
        if (!NeighborLogGate.enabled()) {
            return;
        }
        synchronized (ENTRIES) {
            ENTRIES.add(new Entry(pos.immutable(), 0));
            ENTRIES.add(new Entry(pos.immutable(), 1));
            ENTRIES.add(new Entry(pos.immutable(), 5));
        }
    }

    public static void tick(ServerLevel level) {
        if (!NeighborLogGate.enabled()) {
            return;
        }
        List<Entry> due = new ArrayList<>();
        synchronized (ENTRIES) {
            for (int i = 0; i < ENTRIES.size(); i++) {
                Entry entry = ENTRIES.get(i);
                if (entry.delay() <= 0) {
                    due.add(entry);
                    ENTRIES.remove(i--);
                } else {
                    ENTRIES.set(i, new Entry(entry.pos(), entry.delay() - 1));
                }
            }
        }
        for (Entry entry : due) {
            BlockPos pos = entry.pos();
            LevelChunk chunk = level.getChunkAt(pos);
            System.out.println("[EDITPROBE] pos=" + pos
                + " state=" + level.getBlockState(pos).getBlock()
                + " chunk=" + System.identityHashCode(chunk)
                + " chunkPos=" + chunk.getPos().x() + "," + chunk.getPos().z()
                + " unsaved=" + chunk.isUnsaved()
                + " status=" + chunk.getFullStatus());
        }
        System.out.flush();
    }
}
