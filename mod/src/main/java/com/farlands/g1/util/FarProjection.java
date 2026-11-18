package com.farlands.g1.util;

import java.math.BigInteger;

/**
 * Coordinate shim for the retired epoch architecture.
 *
 * <p>The epoch (local domain + real origin + relocation) was removed: the
 * engine no longer maintains a separate local domain, so every accessor here is
 * the identity. The class is kept as a single seam for the bytecode-patched
 * call sites and for the mixins that will be re-pointed at the wide-coordinate
 * sampling channel (identity + 2560 keys) instead of an epoch.</p>
 *
 * <p>Nothing in this class may carry state.</p>
 */
public final class FarProjection {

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

    /**
     * Per-generation-chunk real origin, published by the generator mixin for the
     * duration of {@code buildTerrain}. {@code [0]} = real block X, {@code [1]} =
     * real block Z of the chunk's minimum corner. Thread-local because chunk
     * generation is one task per thread.
     */
    private static final ThreadLocal<long[]> GENERATION_ORIGIN = new ThreadLocal<>();

    /** Publishes the real block origin of the chunk being generated. */
    public static void setGenerationOrigin(long blockX, long blockZ) {
        GENERATION_ORIGIN.set(new long[]{blockX, blockZ});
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
        long[] origin = GENERATION_ORIGIN.get();
        if (origin == null) {
            return (double) v;
        }
        // v and (int) origin are congruent modulo 2^32 (the int domain wrapped);
        // the difference is the small in-chunk offset, added to the real origin.
        return (double) (origin[0] + (v - (int) origin[0]));
    }

    /** Noise sampler Z; see {@link #samplerX(int)}. */
    public static double samplerZ(int v) {
        long[] origin = GENERATION_ORIGIN.get();
        if (origin == null) {
            return (double) v;
        }
        return (double) (origin[1] + (v - (int) origin[1]));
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
