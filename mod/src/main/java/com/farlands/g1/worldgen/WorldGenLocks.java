package com.farlands.g1.worldgen;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public final class WorldGenLocks {
    private static final int RADIUS = 2;
    private static final int SIDE = 2 * RADIUS + 1;
    private final ConcurrentHashMap<Cell, LockEntry> locks = new ConcurrentHashMap<>();

    public void runLocked(int centerX, int centerZ, Runnable task) {
        Cell[] held = new Cell[SIDE * SIDE];
        int count = 0;
        try {
            // Loop order is lexicographic (x, z). Long arithmetic covers the int edges.
            for (long x = (long) centerX - RADIUS; x <= (long) centerX + RADIUS; x++) {
                for (long z = (long) centerZ - RADIUS; z <= (long) centerZ + RADIUS; z++) {
                    Cell cell = new Cell(x, z);
                    LockEntry entry = locks.compute(cell, (key, current) -> {
                        LockEntry reserved = current == null ? new LockEntry() : current;
                        reserved.users++;
                        return reserved;
                    });
                    entry.lock.lock();
                    held[count++] = cell;
                }
            }
            task.run();
        } finally {
            for (int i = count - 1; i >= 0; i--) {
                locks.compute(held[i], (key, entry) -> {
                    entry.lock.unlock();
                    // Reservations include waiters, so the last release can safely remove the cell.
                    return --entry.users == 0 ? null : entry;
                });
            }
        }
    }

    private record Cell(long x, long z) {
    }

    private static final class LockEntry {
        private final ReentrantLock lock = new ReentrantLock();
        private int users;
    }
}
