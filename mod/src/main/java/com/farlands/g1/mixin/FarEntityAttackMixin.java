package com.farlands.g1.mixin;

import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Entity-attack fallback at far coordinates.
 *
 * <p>The vanilla crosshair entity pick returns MISS beyond the ±30M domain, so
 * attacks never reach the server. When the regular attack produced no entity
 * target, this traces the view ray against nearby entity bounding boxes and
 * sends the attack packet directly.</p>
 */
@Mixin(Minecraft.class)
public class FarEntityAttackMixin {

    @org.spongepowered.asm.mixin.Unique
    private long farlands$lastAttack;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void farlands$attackFarEntity(CallbackInfoReturnable<Boolean> cir) {
        if (!com.farlands.g1.util.FarConfig.farAttackFallback()) {
            return;
        }
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            return;
        }
        if (Math.abs((long) mc.player.blockPosition().getX()) <= 30_000_000L
            && Math.abs((long) mc.player.blockPosition().getZ()) <= 30_000_000L) {
            return;
        }
        if (mc.hitResult != null
            && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
            return; // vanilla already targeted an entity
        }
        long now = System.currentTimeMillis();
        if (now - farlands$lastAttack < 250L) {
            return;
        }
        Vec3 eye = mc.player.getEyePosition(1.0F);
        double reach = 3.5;
        Vec3 end = eye.add(mc.player.getViewVector(1.0F).scale(reach));
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player || !entity.isAlive() || entity.isSpectator()
                || entity.isRemoved()
                || entity instanceof net.minecraft.world.entity.item.ItemEntity
                || entity instanceof net.minecraft.world.entity.ExperienceOrb
                || !entity.isAttackable()
                || mc.level.getEntity(entity.getId()) != entity
                || entity.distanceToSqr(mc.player) > reach * reach) {
                continue;
            }
            AABB box = entity.getBoundingBox().inflate(0.4);
            Optional<Vec3> hit = box.clip(eye, end);
            if (hit.isPresent()) {
                double dist = hit.get().distanceToSqr(eye);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = entity;
                }
            }
        }
        if (best != null) {
            farlands$lastAttack = now;
            mc.gameMode.attack(mc.player, best);
            cir.setReturnValue(true);
        }
    }
}
