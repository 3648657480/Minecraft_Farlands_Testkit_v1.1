package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.densityfunction.DistanceMetric;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The 26.3 End router computes the central island as a separate radial density. */
@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.DistanceToPointFunction$Sampler")
public abstract class DistanceToPointSamplerWideMixin {
    @Shadow @Final private int x;
    @Shadow @Final private int y;
    @Shadow @Final private int z;
    @Shadow @Final private DistanceMetric metric;

    @Inject(method = "sampleValue", at = @At("HEAD"), cancellable = true)
    private void farlands$absoluteDistance(SamplerContext context, int x, int y, int z,
            CallbackInfoReturnable<Float> cir) {
        var origin = FarProjection.rawOrigin();
        if (origin != null) {
            cir.setReturnValue(this.metric.compute(
                    (float) (this.x - (double) origin.x(x)), (float) ((long) this.y - y),
                    (float) (this.z - (double) origin.z(z))));
        }
    }
}
