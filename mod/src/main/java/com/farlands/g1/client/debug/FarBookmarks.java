package com.farlands.g1.client.debug;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import net.minecraft.client.Minecraft;

/** Rolling list of recent far-coordinate bookmarks (max 5, 512-block spacing). */
public final class FarBookmarks {

    public record Entry(int x, int y, int z, String dim) {
    }

    private static final int MAX = 5;
    private static final int MIN_SPACING = 512;
    private static final Deque<Entry> ENTRIES = new ArrayDeque<>();

    private FarBookmarks() {
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        int x = (int) mc.player.getX();
        int y = (int) mc.player.getY();
        int z = (int) mc.player.getZ();
        if (Math.abs((long) x) <= 30_000_000L && Math.abs((long) z) <= 30_000_000L) {
            return;
        }
        String dim = mc.level.dimension().identifier().toString();
        Entry last = ENTRIES.peekFirst();
        if (last != null) {
            long dx = (long) x - last.x();
            long dz = (long) z - last.z();
            if (dim.equals(last.dim()) && dx * dx + dz * dz < (long) MIN_SPACING * MIN_SPACING) {
                return;
            }
        }
        ENTRIES.addFirst(new Entry(x, y, z, dim));
        while (ENTRIES.size() > MAX) {
            ENTRIES.removeLast();
        }
    }

    public static List<Entry> recent() {
        return new ArrayList<>(ENTRIES);
    }
}
