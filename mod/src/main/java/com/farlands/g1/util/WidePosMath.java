package com.farlands.g1.util;

/**
 * C-slice 6: position math for far players/entities.
 *
 * <p>Vanilla derives chunk/section coordinates through int casts; a player at
 * 2^40 blocks wraps. These helpers compute the wide (long) chunk/section from a
 * double position instead, and expose the int view only for call sites that
 * still need it.</p>
 */
public final class WidePosMath {

    private WidePosMath() {
    }

    /** Floor of a block coordinate to a long (exact while |x| <= 2^53). */
    public static long floorBlock(double block) {
        return (long) Math.floor(block);
    }

    /** Wide chunk coordinate containing the block position. */
    public static long chunkCoord(double block) {
        return Math.floorDiv(floorBlock(block), 16L);
    }

    /** Wide section coordinate containing the block position. */
    public static long sectionCoord(double block) {
        return Math.floorDiv(floorBlock(block), 16L);
    }

    /** First block of a wide chunk. */
    public static double chunkOrigin(long chunk) {
        return chunk * 16.0;
    }

    /** True when the value no longer fits an int (the vanilla view wraps). */
    public static boolean exceedsInt(long value) {
        return value != (int) value;
    }

    /** The wrapped int view vanilla would use. */
    public static int intView(long value) {
        return (int) value;
    }
}
