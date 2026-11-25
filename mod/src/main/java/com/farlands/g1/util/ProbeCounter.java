package com.farlands.g1.util;

import java.util.concurrent.atomic.AtomicInteger;

/** Bounded counters for far-coordinate block-update probes. */
public final class ProbeCounter {

    private static final AtomicInteger SERVER_SEND = new AtomicInteger();
    private static final AtomicInteger SERVER_CHANGED = new AtomicInteger();
    private static final AtomicInteger HOLDER_CHANGED = new AtomicInteger();
    private static final AtomicInteger CLIENT_RECV = new AtomicInteger();
    private static final int LIMIT = 200_000;

    private ProbeCounter() {
    }

    public static boolean serverSend() {
        return SERVER_SEND.incrementAndGet() <= LIMIT;
    }

    public static boolean serverChanged() {
        return SERVER_CHANGED.incrementAndGet() <= LIMIT;
    }

    public static boolean holderChanged() {
        return HOLDER_CHANGED.incrementAndGet() <= LIMIT;
    }

    public static boolean clientRecv() {
        return CLIENT_RECV.incrementAndGet() <= LIMIT;
    }
}
