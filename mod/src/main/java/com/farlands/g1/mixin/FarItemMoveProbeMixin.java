package com.farlands.g1.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs collision-resolved movement for far-coordinate item entities. */
@Mixin(Entity.class)
public class FarItemMoveProbeMixin {

    @Inject(method = "move", at = @At("RETURN"))
    private void farlands$probeMove(MoverType type, Vec3 delta, CallbackInfo ci) {
        if (!((Object) this instanceof ItemEntity self)) {
            return;
        }
        if (Math.abs((long) self.blockPosition().getX()) <= 30_000_000L
            && Math.abs((long) self.blockPosition().getZ()) <= 30_000_000L) {
            return;
        }
        int entityQuery = self.level().getEntities(self, self.getBoundingBox().inflate(1.0),
            e -> e instanceof net.minecraft.world.entity.player.Player).size();
        double nearestPlayer = Double.MAX_VALUE;
        if (self.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            for (var p : sl.players()) {
                nearestPlayer = Math.min(nearestPlayer, p.distanceToSqr(self));
            }
        }
        int collisions = 0;
        var box = self.getBoundingBox().inflate(0.01);
        for (var shape : self.level().getBlockCollisions(self, box)) {
            collisions++;
        }
        System.out.println("[ITEM] move in=" + delta + " after=" + self.getDeltaMovement()
            + " pos=" + self.position() + " box=" + self.getBoundingBox()
            + " colls=" + collisions + " entQ=" + entityQuery
            + " nearestPlayer=" + nearestPlayer + " onGround=" + self.onGround()
            + " vColl=" + self.verticalCollision);
        System.out.flush();
    }
}