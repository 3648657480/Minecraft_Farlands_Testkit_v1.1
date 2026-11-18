package com.farlands.g1.runtime;

import com.farlands.g1.util.FloatingOrigin;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Extra F3 (debug screen) lines appended to the position entry by the
 * patched {@code DebugEntryPosition}:
 *
 * <ul>
 *   <li>float precision (ULP) of the camera position on each axis</li>
 *   <li>the floating render origin and origin-relative camera position</li>
 * </ul>
 *
 * <p>The epoch-derived lines (local/in-epoch, epoch, laps, real double ULP)
 * were removed together with the local-domain architecture.</p>
 */
public final class F3Helper {

    private F3Helper() {
    }

    /** XYZ line. */
    public static String xyzLine(Entity entity) {
        return String.format(Locale.ROOT, "XYZ: %.3f / %.5f / %.3f",
            entity.getX(), entity.getY(), entity.getZ());
    }

    /** Block line. */
    public static String blockLine(Entity entity) {
        return String.format(Locale.ROOT, "Block: %.6g %.0f %.6g",
            Math.floor(entity.getX()), entity.getY(), Math.floor(entity.getZ()));
    }

    /** Chunk line. */
    public static String chunkLine(Entity entity) {
        return String.format(Locale.ROOT, "Chunk: %.6g %.0f %.6g",
            Math.floor(entity.getX()) / 16.0, Math.floor(entity.getY()),
            Math.floor(entity.getZ()) / 16.0);
    }

    public static List<String> extraLines(Minecraft mc, Level level, Entity entity) {
        List<String> out = new ArrayList<>();
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        out.add(String.format(Locale.ROOT, "Float precision (ULP): +-%.4g / +-%.4g / +-%.4g",
            (double) Math.ulp((float) x), (double) Math.ulp((float) y), (double) Math.ulp((float) z)));
        Vec3 origin = FloatingOrigin.get();
        if (origin != null && (origin.x != 0.0 || origin.y != 0.0 || origin.z != 0.0)) {
            out.add(String.format(Locale.ROOT, "Render origin: (%.0f, %.0f, %.0f)  cam-rel: (%.2f, %.2f, %.2f)",
                origin.x, origin.y, origin.z, x - origin.x, y - origin.y, z - origin.z));
        }
        // PORT 26.3: the raw noise/density probe used the removed
        // DensityFunction/FunctionContext API. Re-implemented on the new
        // densityfunction sampler architecture in the B-line rework.
        return out;
    }
}
