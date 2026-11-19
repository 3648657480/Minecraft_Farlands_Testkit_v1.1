package com.farlands.g1.mixin;

import java.util.concurrent.atomic.AtomicInteger;

/** Shared budget for neighbour-update diagnostic logging (plain class, not a mixin). */
final class NeighborLogGate {

    private static final AtomicInteger BUDGET = new AtomicInteger();

    private NeighborLogGate() {
    }

    static boolean enabled() {
        return Boolean.getBoolean("farlands.testgen.nblog");
    }

    static boolean take() {
        return enabled() && BUDGET.incrementAndGet() <= 60;
    }
}
