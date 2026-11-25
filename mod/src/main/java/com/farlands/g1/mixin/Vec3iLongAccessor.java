package com.farlands.g1.mixin;

import net.minecraft.core.Vec3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Bridge to the long accessors added by the wide Vec3i patch. */
@Mixin(Vec3i.class)
public interface Vec3iLongAccessor {

    @Invoker("getLongX")
    long farlands$getLongX();

    @Invoker("getLongY")
    long farlands$getLongY();

    @Invoker("getLongZ")
    long farlands$getLongZ();
}
