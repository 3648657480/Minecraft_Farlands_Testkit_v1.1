package com.farlands.g1.util;

import java.util.concurrent.atomic.AtomicLong;

/** Client-side network byte counters used by the debug screen. */
public final class FarNetStats {

    private static final AtomicLong TX_BYTES = new AtomicLong();
    private static final AtomicLong RX_BYTES = new AtomicLong();

    private static volatile long lastSampleTime = System.nanoTime();
    private static volatile long lastTx;
    private static volatile long lastRx;
    private static volatile double txRate;
    private static volatile double rxRate;

    private FarNetStats() {
    }

    public static void addTx(long bytes) {
        TX_BYTES.addAndGet(bytes);
    }

    public static void addRx(long bytes) {
        RX_BYTES.addAndGet(bytes);
    }

    public static long txBytes() {
        return TX_BYTES.get();
    }

    public static long rxBytes() {
        return RX_BYTES.get();
    }

    /** Kilobytes per second since the previous sample. */
    public static double txRateKbps() {
        sample();
        return txRate;
    }

    public static double rxRateKbps() {
        sample();
        return rxRate;
    }

    private static synchronized void sample() {
        long now = System.nanoTime();
        long elapsed = now - lastSampleTime;
        if (elapsed < 500_000_000L) {
            return;
        }
        long tx = TX_BYTES.get();
        long rx = RX_BYTES.get();
        double seconds = elapsed / 1.0e9;
        txRate = (tx - lastTx) / 1024.0 / seconds;
        rxRate = (rx - lastRx) / 1024.0 / seconds;
        lastTx = tx;
        lastRx = rx;
        lastSampleTime = now;
    }
}
