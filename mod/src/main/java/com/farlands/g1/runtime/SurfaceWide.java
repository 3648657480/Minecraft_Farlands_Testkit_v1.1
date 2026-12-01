package com.farlands.g1.runtime;

import com.farlands.g1.util.FarProjection;
import java.util.function.Supplier;
import net.minecraft.world.level.levelgen.synth.Noise;

/** Absolute column coordinates for material evaluation inside the terrain worker. */
public final class SurfaceWide {
    private SurfaceWide() {
    }

    public static <T> T withColumn(int x, int z, Supplier<T> task) {
        var origin = FarProjection.rawOrigin();
        return origin == null ? task.get() : FarProjection.withRawOrigin(origin.column(x, z), task);
    }

    public static float sample(Noise noise, double x, double y, double z, double scale) {
        var origin = FarProjection.rawOrigin();
        if (origin == null) {
            return noise.get(x, y, z);
        }
        // The scaled call sites first multiply an int block coordinate by scale.
        int localX = Math.toIntExact(Math.round(x / scale));
        int localZ = Math.toIntExact(Math.round(z / scale));
        return noise.get((double) origin.x(localX) * scale, y, (double) origin.z(localZ) * scale);
    }
}
