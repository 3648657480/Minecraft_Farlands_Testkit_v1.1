package com.farlands.g1.util;

import java.util.concurrent.atomic.AtomicInteger;

/** Shared budget for far-coordinate diagnostic logging (plain class, not a mixin). */
public final class NeighborLogGate {

    private static final AtomicInteger BUDGET = new AtomicInteger();

    private NeighborLogGate() {
    }

    public static boolean enabled() {
        return Boolean.getBoolean("farlands.testgen.nblog");
    }

    public static boolean take() {
        return enabled() && BUDGET.incrementAndGet() <= 60;
    }
}
