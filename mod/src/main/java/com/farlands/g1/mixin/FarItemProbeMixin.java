package com.farlands.g1.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs far-coordinate item physics and pickup attempts. */
@Mixin(ItemEntity.class)
public class FarItemProbeMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void farlands$probeTick(CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (Math.abs((long) self.blockPosition().getX()) <= 30_000_000L
            && Math.abs((long) self.blockPosition().getZ()) <= 30_000_000L) {
            return;
        }
        if (self.tickCount % 10 != 0) {
            return;
        }
        System.out.println("[ITEM] tick t=" + self.tickCount + " pos=" + self.position()
            + " delta=" + self.getDeltaMovement() + " onGround=" + self.onGround()
            + " below=" + self.level().getBlockState(self.blockPosition().below()).getBlock());
        System.out.flush();
    }

    @Inject(method = "playerTouch", at = @At("HEAD"))
    private void farlands$probeTouch(Player player, CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (Math.abs((long) self.blockPosition().getX()) <= 30_000_000L
            && Math.abs((long) self.blockPosition().getZ()) <= 30_000_000L) {
            return;
        }
        System.out.println("[ITEM] playerTouch player=" + player.blockPosition()
            + " item=" + self.blockPosition() + " distSqr=" + player.distanceToSqr(self));
        System.out.flush();
    }
}
