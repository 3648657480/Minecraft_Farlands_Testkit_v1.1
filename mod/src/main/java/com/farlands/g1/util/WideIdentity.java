package com.farlands.g1.util;

import com.scalarwide.mc.integer.WideChunkPos;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.level.ChunkPos;

/**
 * Runtime bridge to the 2560-bit identity added by the bytecode patch set
 * ({@code ChunkPos.widePos()}, gated by {@code -Dfarlands.wide2560}).
 *
 * <p>The mod must compile whether or not that patch is installed (the default
 * patch set does not include it), so the method is looked up reflectively once
 * instead of being referenced directly. Callers must check
 * {@link #available()} before use.</p>
 */
public final class WideIdentity {

    private static final MethodHandle WIDE_POS = lookup();

    private WideIdentity() {
    }

    private static MethodHandle lookup() {
        try {
            return MethodHandles.lookup().findVirtual(ChunkPos.class, "widePos",
                MethodType.methodType(WideChunkPos.class));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** True when the running jar carries the wide2560 identity patch. */
    public static boolean available() {
        return WIDE_POS != null;
    }

    /** The 1024-bit chunk identity; throws if the patch set is absent. */
    public static WideChunkPos widePos(ChunkPos pos) {
        MethodHandle handle = WIDE_POS;
        if (handle == null) {
            throw new IllegalStateException(
                "ChunkPos.widePos() missing: the jar was patched without -Dfarlands.wide2560");
        }
        try {
            return (WideChunkPos) handle.invoke(pos);
        } catch (Throwable t) {
            throw new IllegalStateException("ChunkPos.widePos() failed", t);
        }
    }
}
