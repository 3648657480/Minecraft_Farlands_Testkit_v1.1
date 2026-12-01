package com.farlands.g1.window;

import com.farlands.g1.window.MovingOrigin.Address;

import java.math.BigInteger;
import java.util.Objects;

/** Immutable coordinate frame with a section-aligned horizontal origin. */
public final class LocalFrame {
    private final Address origin;
    private final BigInteger blockOriginX;
    private final BigInteger blockOriginZ;

    public LocalFrame(Address origin) {
        this.origin = Objects.requireNonNull(origin);
        blockOriginX = origin.x().shiftLeft(4);
        blockOriginZ = origin.z().shiftLeft(4);
    }

    /** Converts local X in blocks to absolute X in blocks. */
    public long blockXFromLocal(int localBlock) {
        return toAbsolute(localBlock, blockOriginX, "block X");
    }

    /** Converts absolute X in blocks to local X in blocks. */
    public int localBlockX(long absoluteBlock) {
        return toLocal(absoluteBlock, blockOriginX, "block X");
    }

    /** Converts local Y in blocks to absolute Y with zero offset. */
    public long blockYFromLocal(int localBlock) {
        return localBlock;
    }

    /** Converts absolute Y in blocks to local Y with zero offset. */
    public int localBlockY(long absoluteBlock) {
        return toLocal(absoluteBlock, BigInteger.ZERO, "block Y");
    }

    /** Converts local Z in blocks to absolute Z in blocks. */
    public long blockZFromLocal(int localBlock) {
        return toAbsolute(localBlock, blockOriginZ, "block Z");
    }

    /** Converts absolute Z in blocks to local Z in blocks. */
    public int localBlockZ(long absoluteBlock) {
        return toLocal(absoluteBlock, blockOriginZ, "block Z");
    }

    /** Converts local X in chunks to absolute X in chunks. */
    public long chunkFromLocal(int localChunk) {
        return toAbsolute(localChunk, origin.x(), "chunk X");
    }

    /** Converts absolute X in chunks to local X in chunks. */
    public int localChunk(long absoluteChunk) {
        return toLocal(absoluteChunk, origin.x(), "chunk X");
    }

    /** Converts local X in sections to absolute X in sections. */
    public long sectionFromLocal(int localSection) {
        return toAbsolute(localSection, origin.x(), "section X");
    }

    /** Converts absolute X in sections to local X in sections. */
    public int localSection(long absoluteSection) {
        return toLocal(absoluteSection, origin.x(), "section X");
    }

    /** Returns a new frame with the given absolute origin in sections. */
    public LocalFrame withOrigin(Address newOrigin) {
        return new LocalFrame(newOrigin);
    }

    private static long toAbsolute(int local, BigInteger offset, String coordinate) {
        BigInteger absolute = offset.add(BigInteger.valueOf(local));
        if (absolute.bitLength() > 63) {
            throw new ArithmeticException(coordinate + ": local=" + local + ", origin=" + offset
                    + ", absolute=" + absolute + " is outside long range");
        }
        return absolute.longValueExact();
    }

    private static int toLocal(long absolute, BigInteger offset, String coordinate) {
        BigInteger local = BigInteger.valueOf(absolute).subtract(offset);
        if (local.bitLength() > 31) {
            throw new ArithmeticException(coordinate + ": absolute=" + absolute + ", origin=" + offset
                    + ", local=" + local + " is outside int range");
        }
        return local.intValueExact();
    }
}
