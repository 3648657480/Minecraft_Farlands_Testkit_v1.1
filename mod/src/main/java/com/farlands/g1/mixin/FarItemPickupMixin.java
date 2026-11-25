package com.farlands.g1.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Item pickup fallback at far coordinates.
 *
 * <p>Beyond the ±30M domain the AABB entity query used by the vanilla pickup
 * path returns nothing, so {@code playerTouch} is never reached. This scans the
 * server player list directly and performs the normal pickup call.</p>
 */
@Mixin(ItemEntity.class)
public class FarItemPickupMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void farlands$pickup(CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (!com.farlands.g1.util.FarConfig.farItemPickup()) {
            return;
        }
        if (self.level().isClientSide() || self.hasPickUpDelay() || self.isRemoved()) {
            return;
        }
        if (Math.abs((long) self.blockPosition().getX()) <= 30_000_000L
            && Math.abs((long) self.blockPosition().getZ()) <= 30_000_000L) {
            return;
        }
        if (!(self.level() instanceof ServerLevel level)) {
            return;
        }
        var box = self.getBoundingBox().inflate(1.0, 0.5, 1.0);
        for (Player player : level.players()) {
            if (self.isRemoved()) {
                return;
            }
            if (player.isSpectator() || !player.isAlive()) {
                continue;
            }
            if (player.getBoundingBox().intersects(box) && player.distanceToSqr(self) < 4.0) {
                self.playerTouch(player);
            }
        }
    }
}
