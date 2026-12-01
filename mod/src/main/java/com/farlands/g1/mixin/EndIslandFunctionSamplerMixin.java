package com.farlands.g1.mixin;

import com.farlands.g1.runtime.EndIslandMath;
import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives the 26.3 outer-island leaf the absolute section coordinates. */
@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.EndIslandFunction$Sampler")
public class EndIslandFunctionSamplerMixin {

    @Shadow private SimplexNoise islandNoise;

    @Inject(method = "sampleValue", at = @At("HEAD"), cancellable = true)
    private void farlands$realEndIsland(SamplerContext context, int blockX, int blockY, int blockZ,
            CallbackInfoReturnable<Float> cir) {
        var origin = FarProjection.rawOrigin();
        if (origin == null) {
            return;
        }
        cir.setReturnValue((EndIslandMath.outerHeightValue(this.islandNoise,
            origin.x(blockX) / 8L, origin.z(blockZ) / 8L) - 8.0F) / 128.0F);
    }
}
