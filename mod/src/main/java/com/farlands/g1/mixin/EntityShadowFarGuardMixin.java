package com.farlands.g1.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Temporary guard: entity shadows walk a block box built from {@code Mth.floor}
 * on absolute coordinates. Beyond the int block range that box is meaningless
 * and the extraction can spin, so skip shadows for far render states.
 */
@Mixin(EntityRenderer.class)
public class EntityShadowFarGuardMixin {

    @Inject(method = "extractShadow", at = @At("HEAD"), cancellable = true)
    private void farlands$skipFarShadow(EntityRenderState state, Minecraft minecraft, Level level, CallbackInfo ci) {
        double x = state.x;
        double z = state.z;
        if (Math.abs(x) > 2.147483647E9 || Math.abs(z) > 2.147483647E9) {
            ci.cancel();
        }
    }
}
