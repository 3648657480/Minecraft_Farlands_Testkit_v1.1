package com.farlands.g1.util;

import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;

/** Client-side network counters (packets + bytes) used by the debug screen. */
public final class FarNetStats {

    private static final AtomicLong TX_PACKETS = new AtomicLong();
    private static final AtomicLong RX_PACKETS = new AtomicLong();
    private static final AtomicLong TX_BYTES = new AtomicLong();
    private static final AtomicLong RX_BYTES = new AtomicLong();

    private static volatile long lastSampleTime = System.nanoTime();
    private static volatile long lastTxPackets;
    private static volatile long lastRxPackets;
    private static volatile long lastTxBytes;
    private static volatile long lastRxBytes;
    private static volatile double txPktRate;
    private static volatile double rxPktRate;
    private static volatile double txRate;
    private static volatile double rxRate;

    private FarNetStats() {
    }

    /** True when the handler context belongs to the client's own connection. */
    public static boolean isClientChannel(io.netty.channel.Channel channel) {
        if (channel == null) {
            return false;
        }
        var listener = Minecraft.getInstance().getConnection();
        if (listener == null) {
            return false;
        }
        Connection connection = listener.getConnection();
        if (connection == null) {
            return false;
        }
        return ((com.farlands.g1.mixin.ConnectionChannelAccessor) connection).farlands$channel() == channel;
    }

    public static void addTx(long bytes) {
        TX_PACKETS.incrementAndGet();
        TX_BYTES.addAndGet(bytes);
    }

    public static void addRx(long bytes) {
        RX_PACKETS.incrementAndGet();
        RX_BYTES.addAndGet(bytes);
    }

    public static long txPackets() {
        return TX_PACKETS.get();
    }

    public static long rxPackets() {
        return RX_PACKETS.get();
    }

    public static long txBytes() {
        return TX_BYTES.get();
    }

    public static long rxBytes() {
        return RX_BYTES.get();
    }

    public static double txPacketRate() {
        sample();
        return txPktRate;
    }

    public static double rxPacketRate() {
        sample();
        return rxPktRate;
    }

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
        long txp = TX_PACKETS.get();
        long rxp = RX_PACKETS.get();
        long txb = TX_BYTES.get();
        long rxb = RX_BYTES.get();
        double seconds = elapsed / 1.0e9;
        txPktRate = (txp - lastTxPackets) / seconds;
        rxPktRate = (rxp - lastRxPackets) / seconds;
        txRate = (txb - lastTxBytes) / 1024.0 / seconds;
        rxRate = (rxb - lastRxBytes) / 1024.0 / seconds;
        lastTxPackets = txp;
        lastRxPackets = rxp;
        lastTxBytes = txb;
        lastRxBytes = rxb;
        lastSampleTime = now;
    }
}
