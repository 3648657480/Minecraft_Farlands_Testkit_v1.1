package com.farlands.g1.window.storage;

import com.farlands.g1.window.MovingOrigin;
import com.scalarwide.mc.WideChunkPos;
import java.math.BigInteger;
import net.minecraft.world.level.ChunkPos;

/** Converts a window-local chunk to its permanent storage identity. */
public final class PermanentChunkAddress {
    private PermanentChunkAddress() {}

    public static WideChunkPos fromLocal(MovingOrigin.Address origin, ChunkPos local) {
        BigInteger x = origin.x().add(BigInteger.valueOf(local.x()));
        BigInteger z = origin.z().add(BigInteger.valueOf(local.z()));
        try {
            return WideChunkPos.of(x, z);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                "Permanent chunk outside signed 1024-bit range: x=" + x + ", z=" + z, e);
        }
    }
}
