package com.farlands.g1.mixin;

import com.farlands.g1.runtime.EndIslandMath;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * B line (integer subsystems, 26.3 rewrite): the End island density sampler
 * computes from {@code blockX / 8} as an INT (local coordinate), so End islands
 * repeat with the local int window at far real coordinates. Feed the real
 * coordinate through {@link EndIslandMath#heightValue} (a wide double copy that
 * matches vanilla's truncation/float semantics - bit-identical within the
 * normal int range). 26.3 counterpart of the 26.2
 * {@code DensityFunctions$EndIslandDensityFunction} injection.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.EndIslandFunction$Sampler")
public class EndIslandFunctionSamplerMixin {

    @Shadow private SimplexNoise islandNoise;

    @Inject(method = "sampleValue", at = @At("HEAD"), cancellable = true)
    private void farlands$realEndIsland(SamplerContext context, int blockX, int blockY, int blockZ,
            CallbackInfoReturnable<Float> cir) {
        if (!FarProjection.isEpochActive() || FarConfig.vanillaMode()) {
            return;
        }
        cir.setReturnValue((EndIslandMath.heightValue(this.islandNoise,
            FarProjection.unwrapX(blockX) / 8.0, FarProjection.unwrapZ(blockZ) / 8.0) - 8.0F) / 128.0F);
    }
}
