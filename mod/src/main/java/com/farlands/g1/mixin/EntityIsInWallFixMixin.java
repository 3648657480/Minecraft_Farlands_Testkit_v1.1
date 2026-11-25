package com.farlands.g1.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Corrects the far-coordinate "inside a block" detection.
 *
 * <p>Beyond the ±30M domain {@code isInWall} reports true for resting items,
 * which makes the engine push them in a random direction every tick (jitter,
 * never on ground). This re-checks the real collision shapes at the entity's
 * own bounding box and clears the false positive.</p>
 */
@Mixin(Entity.class)
public class EntityIsInWallFixMixin {

    @Inject(method = "isInWall", at = @At("RETURN"), cancellable = true)
    private void farlands$fixInWall(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) {
            return;
        }
        if (!((Object) this instanceof ItemEntity self)) {
            return;
        }
        if (Math.abs((long) self.blockPosition().getX()) <= 30_000_000L
            && Math.abs((long) self.blockPosition().getZ()) <= 30_000_000L) {
            return;
        }
        var collisions = self.level().getBlockCollisions(self, self.getBoundingBox());
        if (!collisions.iterator().hasNext()) {
            cir.setReturnValue(false);
        }
    }
}
