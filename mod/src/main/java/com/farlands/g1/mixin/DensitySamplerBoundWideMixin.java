package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the generator's native buffer indexing and writes, but fills by point in far chunks. */
@Mixin(DensitySampler.Bound.class)
public abstract class DensitySamplerBoundWideMixin {
    @Shadow @Final private DensitySampler sampler;
    @Shadow @Final private SamplerContext context;

    @Inject(method = "sampleVolume(Lnet/minecraft/world/level/levelgen/densityfunction/DensityBuffer;"
            + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;)V",
            at = @At("HEAD"), cancellable = true)
    private void farlands$fillRaw(DensityBuffer buffer, DensityVolume volume, CallbackInfo ci) {
        if (FarProjection.rawOrigin() != null) {
            DensitySampler.sampleVolumeNaive(this.context, buffer, volume, this.sampler);
            ci.cancel();
        }
    }

    @Inject(method = "sampleVolume(Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;)"
            + "Lnet/minecraft/world/level/levelgen/densityfunction/ScopedDensityBuffer;",
            at = @At("HEAD"), cancellable = true)
    private void farlands$allocateRaw(DensityVolume volume, CallbackInfoReturnable<ScopedDensityBuffer> cir) {
        if (FarProjection.rawOrigin() != null) {
            ScopedDensityBuffer buffer = this.context.acquireBuffer(volume);
            try {
                DensitySampler.sampleVolumeNaive(this.context, buffer, volume, this.sampler);
            } catch (RuntimeException | Error failure) {
                buffer.close();
                throw failure;
            }
            cir.setReturnValue(buffer);
        }
    }
}
