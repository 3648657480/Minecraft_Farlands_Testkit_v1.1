package com.farlands.g1.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Logs the client's attack target type at far coordinates. */
@Mixin(Minecraft.class)
public class ClientAttackProbeMixin {

    @Shadow public HitResult hitResult;

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void farlands$probeAttack(CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.player == null
            || (Math.abs((long) mc.player.blockPosition().getX()) <= 30_000_000L
                && Math.abs((long) mc.player.blockPosition().getZ()) <= 30_000_000L)) {
            return;
        }
        HitResult hit = this.hitResult;
        String detail = hit == null ? "null" : hit.getType().toString();
        if (hit instanceof EntityHitResult entityHit) {
            detail += " " + entityHit.getEntity().getType() + "@" + entityHit.getEntity().blockPosition();
        }
        System.out.println("[ATTACK] hit=" + detail);
        System.out.flush();
    }
}
