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

    /** Real block X of a local value: identity after epoch retirement. */
    public static double unwrapX(int v) {
        return (double) v;
    }

    /** Real block Z of a local value: identity after epoch retirement. */
    public static double unwrapZ(int v) {
        return (double) v;
    }

    /** Noise sampler X: identity. */
    public static double samplerX(int v) {
        return (double) v;
    }

    /** Noise sampler Z: identity. */
    public static double samplerZ(int v) {
        return (double) v;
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
