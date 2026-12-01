package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.op.InterpolatedFunction$Sampler")
public abstract class InterpolatedDensitySamplerWideMixin {
    @Shadow @Final private DensitySampler input;

    @Inject(method = "sampleValue", at = @At("HEAD"), cancellable = true)
    private void farlands$sampleInput(SamplerContext context, int x, int y, int z,
            CallbackInfoReturnable<Float> cir) {
        if (FarProjection.rawOrigin() != null) {
            cir.setReturnValue(this.input.sampleValue(context, x, y, z));
        }
    }
}
