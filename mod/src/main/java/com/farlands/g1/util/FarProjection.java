package com.farlands.g1.util;

import java.math.BigInteger;
import java.util.function.Supplier;

/**
 * Coordinate helpers for the bytecode-patched call sites.
 *
 * <p>Ordinary engine coordinates use the identity projection. A terrain worker
 * can publish the local and absolute block origins of its chunk for sampling.</p>
 */
public final class FarProjection {

    public static final boolean RAW_GENERATION =
            Boolean.parseBoolean(System.getProperty("farlands.widegen.raw", "true"));

    private static final java.util.concurrent.atomic.AtomicLong RAW_PATHS = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong INTERP_PATHS = new java.util.concurrent.atomic.AtomicLong();

    public static void countTestgenPath(boolean raw) {
        if (FarConfig.testgen() != null) {
            (raw ? RAW_PATHS : INTERP_PATHS).incrementAndGet();
        }
    }

    public static long testgenPathCount(boolean raw) {
        return (raw ? RAW_PATHS : INTERP_PATHS).get();
    }

    // Aquifer centers extend a chunk to the left and sample up to three further
    // chunks away. Reserve that halo when selecting the signed int path.
    private static final int GENERATION_HALO = 64;
    private static final ThreadLocal<RawOrigin> RAW_ORIGIN = new ThreadLocal<>();

    public record RawOrigin(int localBlockX, int localBlockZ, long blockX, long blockZ) {
        public long x(int local) {
            return Math.addExact(blockX, local - localBlockX);
        }

        public long z(int local) {
            return Math.addExact(blockZ, local - localBlockZ);
        }

        public RawOrigin column(int x, int z) {
            return new RawOrigin(x, z, x(x), z(z));
        }
    }

    public static boolean outsideGenerationDomain(long minBlock) {
        return minBlock < (long) Integer.MIN_VALUE + GENERATION_HALO
                || minBlock > (long) Integer.MAX_VALUE - GENERATION_HALO - 15;
    }

    public static RawOrigin rawOrigin() {
        return RAW_GENERATION ? RAW_ORIGIN.get() : null;
    }

    public static <T> T withRawOrigin(RawOrigin origin, Supplier<T> task) {
        RawOrigin previous = RAW_ORIGIN.get();
        RAW_ORIGIN.set(origin);
        try {
            return task.get();
        } finally {
            if (previous == null) {
                RAW_ORIGIN.remove();
            } else {
                RAW_ORIGIN.set(previous);
            }
        }
    }

    public static <T> T generateRaw(RawOrigin origin, Supplier<T> task) {
        if (!RawSamplerBridge.PRESENT) {
            throw new IllegalStateException("[M5-lite] Running Minecraft jar is missing the raw sampler bridge");
        }
        return withRawOrigin(origin, task);
    }

    private static final class RawSamplerBridge {
        private static final boolean PRESENT = present();

        private static boolean present() {
            try {
                Class.forName("net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction$Sampler",
                        false, FarProjection.class.getClassLoader()).getDeclaredField("farlands$rawSamplerBridge");
                com.mojang.logging.LogUtils.getLogger().info("[M5-lite] 26.3 raw sampler bridge active");
                return true;
            } catch (ReflectiveOperationException missing) {
                return false;
            }
        }
    }

    /** Point-sampler bridge used on jars built without legacy P2. */
    public static double rawSamplerX(int local) {
        RawOrigin origin = rawOrigin();
        return origin == null ? (double) local : (double) origin.x(local);
    }

    public static double rawSamplerZ(int local) {
        RawOrigin origin = rawOrigin();
        return origin == null ? (double) local : (double) origin.z(local);
    }

    private FarProjection() {
    }

    /** Real block X of a local value: identity (no epoch). */
    public static double unwrapX(int v) {
        return (double) v;
    }

    /** Real block Z of a local value: identity (no epoch). */
    public static double unwrapZ(int v) {
        return (double) v;
    }

    private record GenerationOrigin(int localBlockX, int localBlockZ, long blockX, long blockZ) {}

    private static final ThreadLocal<GenerationOrigin> GENERATION_ORIGIN = new ThreadLocal<>();

    /** Publishes a wide block origin whose local coordinates are its wrapped ints. */
    public static void setGenerationOrigin(long blockX, long blockZ) {
        GENERATION_ORIGIN.set(new GenerationOrigin((int) blockX, (int) blockZ, blockX, blockZ));
    }

    /** Sets the sampler input for one terrain worker while its writes use local coordinates. */
    public static <T> T withGenerationOrigin(int localBlockX, int localBlockZ, long blockX, long blockZ,
            Supplier<T> task) {
        GenerationOrigin previous = GENERATION_ORIGIN.get();
        GENERATION_ORIGIN.set(new GenerationOrigin(localBlockX, localBlockZ, blockX, blockZ));
        try {
            return task.get();
        } finally {
            if (previous == null) {
                clearGenerationOrigin();
            } else {
                GENERATION_ORIGIN.set(previous);
            }
        }
    }

    /** Clears the generation origin (end of {@code buildTerrain}). */
    public static void clearGenerationOrigin() {
        GENERATION_ORIGIN.remove();
    }

    /**
     * Noise sampler X: adds the current chunk's real origin to the wrapped int
     * coordinate. Identity when no origin is published (normal worlds, or the
     * P2 patch not active), so default generation stays bit-identical.
     */
    public static double samplerX(int v) {
        RawOrigin raw = rawOrigin();
        if (raw != null) {
            return (double) raw.x(v);
        }
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        if (origin == null) {
            return (double) v;
        }
        // Keep the relative offset in the density stack's wrapped int domain.
        return (double) (origin.blockX() + (v - origin.localBlockX()));
    }

    /** Noise sampler Z; see {@link #samplerX(int)}. */
    public static double samplerZ(int v) {
        RawOrigin raw = rawOrigin();
        if (raw != null) {
            return (double) raw.z(v);
        }
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        if (origin == null) {
            return (double) v;
        }
        return (double) (origin.blockZ() + (v - origin.localBlockZ()));
    }

    /** Collision-domain X: identity. */
    public static double collisionX(int v) {
        return (double) v;
    }

    /** Collision-domain Z: identity. */
    public static double collisionZ(int v) {
        return (double) v;
    }

    /** F3 display X: identity. */
    public static double displayX(double local) {
        return local;
    }

    /** F3 display Z: identity. */
    public static double displayZ(double local) {
        return local;
    }

    /** Chunk coordinate normalization: identity. */
    public static int chunkNorm(int chunk) {
        return chunk;
    }

    /** Real block X as double: identity. */
    public static double realBlockX(int local) {
        return (double) local;
    }

    /** Real block Z as double: identity. */
    public static double realBlockZ(int local) {
        return (double) local;
    }

    /** Exact real block X: identity. */
    public static BigInteger realBlockBigX(long local) {
        return BigInteger.valueOf(local);
    }

    /** Exact real block Z: identity. */
    public static BigInteger realBlockBigZ(long local) {
        return BigInteger.valueOf(local);
    }

    /** Seed offset for integer-domain features: 0 (no epoch). */
    public static long epochSeedOffset() {
        return 0L;
    }

    /** The epoch was retired; kept so legacy call sites stay inert. */
    public static boolean isEpochActive() {
        return false;
    }

    /** Retired: always 0. */
    public static double epochBlockX() {
        return 0.0;
    }

    /** Retired: always 0. */
    public static double epochBlockZ() {
        return 0.0;
    }

    /** Retired: always 0. */
    public static BigInteger epochBigX() {
        return BigInteger.ZERO;
    }

    /** Retired: always 0. */
    public static BigInteger epochBigZ() {
        return BigInteger.ZERO;
    }
}
