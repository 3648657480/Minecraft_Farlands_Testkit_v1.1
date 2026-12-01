package com.farlands.g1.mixin;

import com.farlands.g1.runtime.SurfaceWide;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Reads the worker's absolute column when a material rule evaluates noise. */
@Mixin(targets = "net.minecraft.world.level.levelgen.material.MaterialRuleContext$1")
public class MaterialRuleContextNoise2dMixin {

    @Redirect(method = "getAsDouble",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$real2d(Noise noise, double x, double y, double z) {
        return SurfaceWide.sample(noise, x, y, z, 1.0);
    }
}
