package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * B state (mode = native): reproduce the official debug "far-lands-like"
 * behavior of 26.3 - {@code MC_DEBUG_ENABLE_FARLANDS} makes the vanilla
 * {@code GradientNoise.wrap} return the coordinate unfolded. This mixin does
 * the same from the mod config, so the state is selectable per world
 * ({@code farlands.properties}) or via {@code -Dfarlands.mode=native} without
 * relaunching with JVM flags. In every other mode it falls through to the
 * vanilla body, so {@code vanilla}/{@code aligned} stay bit-identical here.
 */
@Mixin(GradientNoise.class)
public class GradientNoiseNativeMixin {

    @Inject(method = "wrap", at = @At("HEAD"), cancellable = true)
    private static void farlands$nativeWrap(double x, CallbackInfoReturnable<Double> cir) {
        if (FarConfig.nativeMode()) {
            cir.setReturnValue(x);
        }
    }
}
