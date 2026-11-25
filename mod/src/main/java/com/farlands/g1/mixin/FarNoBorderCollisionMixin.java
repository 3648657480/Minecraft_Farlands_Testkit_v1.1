package com.farlands.g1.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Disables world-border collision for far positions.
 *
 * <p>{@code noBorderCollision} intersects the entity box with the border wall
 * shape; beyond ±30M that always intersects, which makes items think they are
 * stuck and get pushed every tick.</p>
 */
@Mixin(CollisionGetter.class)
public interface FarNoBorderCollisionMixin {

    @Inject(method = "noBorderCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z",
        at = @At("HEAD"), cancellable = true)
    default void farlands$noBorder(Entity entity, AABB box, CallbackInfoReturnable<Boolean> cir) {
        if (!com.farlands.g1.util.FarConfig.farBorderFix()) {
            return;
        }
        if (Math.abs(box.minX) > 30_000_000.0 || Math.abs(box.minZ) > 30_000_000.0
            || Math.abs(box.maxX) > 30_000_000.0 || Math.abs(box.maxZ) > 30_000_000.0) {
            cir.setReturnValue(true);
        }
    }
}
