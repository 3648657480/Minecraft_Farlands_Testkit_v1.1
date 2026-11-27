package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;

/**
 * W2: {@code Vec3i.getX()} is migrated to {@code long} by the build-time typed
 * transform, so this class must not call the removed int descriptor. It goes
 * through the long invoker instead.
 */
@Mixin(Vec3.class)
public class Vec3RealCoordsMixin {

    @Unique
    private static double farlands$real(long v) {
        if (FarProjection.isEpochActive()) {
            return (double) v;
        }
        return (double) v;
    }

    @Overwrite
    public static Vec3 atLowerCornerOf(final Vec3i pos) {
        Vec3iLongAccessor accessor = (Vec3iLongAccessor) pos;
        return new Vec3(farlands$real(accessor.farlands$getLongX()),
                (double) accessor.farlands$getLongY(),
                farlands$real(accessor.farlands$getLongZ()));
    }

    @Overwrite
    public static Vec3 atLowerCornerWithOffset(final Vec3i pos, final double ox, final double oy, final double oz) {
        Vec3iLongAccessor accessor = (Vec3iLongAccessor) pos;
        return new Vec3(farlands$real(accessor.farlands$getLongX()) + ox,
                (double) accessor.farlands$getLongY() + oy,
                farlands$real(accessor.farlands$getLongZ()) + oz);
    }
}
