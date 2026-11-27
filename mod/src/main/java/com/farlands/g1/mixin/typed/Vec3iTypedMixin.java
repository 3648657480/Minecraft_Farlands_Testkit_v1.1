package com.farlands.g1.mixin.typed;

import com.farlands.g1.mixin.Vec3iLongAccessor;
import love.crysh.mixinta.anno.TypedOverwrite;
import net.minecraft.core.Vec3i;
import org.spongepowered.asm.mixin.Mixin;

/**
 * PoC: migrate {@code Vec3i.getX()} from int to long via MixinTA.
 *
 * <p>The implementation returns the widened coordinate. MixinTA rewrites call
 * sites: they invoke the new descriptor and unconverted consumers get an
 * implicit narrowing back to int, so the class still verifies.</p>
 */
@Mixin(Vec3i.class)
public class Vec3iTypedMixin {

    @TypedOverwrite(method = "getX()I")
    public long getX() {
        return ((Vec3iLongAccessor) this).farlands$getLongX();
    }
}
