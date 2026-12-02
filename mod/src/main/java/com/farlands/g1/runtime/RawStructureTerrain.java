package com.farlands.g1.runtime;

import com.farlands.g1.util.FarProjection;
import com.mojang.logging.LogUtils;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.levelgen.Beardifier;

/** Limits missing-start fallback to a single raw Beardifier lookup. */
public final class RawStructureTerrain {
    private static final boolean DIAGNOSTICS = Boolean.getBoolean("farlands.widegen.diag");
    private static final ThreadLocal<Boolean> CHECKING_STARTS = new ThreadLocal<>();

    private RawStructureTerrain() {
    }

    public static Beardifier beardifier(StructureManager structures, ChunkPos pos) {
        if (FarProjection.rawOrigin() == null || checkingStarts()) {
            return Beardifier.forStructuresInChunk(structures, pos);
        }

        CHECKING_STARTS.set(Boolean.TRUE);
        try {
            return Beardifier.forStructuresInChunk(structures, pos);
        } catch (UnavailableStart unavailable) {
            return Beardifier.EMPTY;
        } finally {
            CHECKING_STARTS.remove();
        }
    }

    public static boolean checkingStarts() {
        return CHECKING_STARTS.get() == Boolean.TRUE;
    }

    public static void unavailable(ChunkPos center, ChunkStep step, int x, int z, long distance) {
        if (DIAGNOSTICS) {
            LogUtils.getLogger().info(
                    "[WideGen] structure start unavailable center=({}, {}) radius={} step={} missing=({}, {}) distance={}",
                    center.x(), center.z(), step.directDependencies().getRadius(), step.targetStatus(),
                    x, z, distance);
        }
        throw new UnavailableStart();
    }

    private static final class UnavailableStart extends RuntimeException {
        private UnavailableStart() {
            super(null, null, false, false);
        }
    }
}
