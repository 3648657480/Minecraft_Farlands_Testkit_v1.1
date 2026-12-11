package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.ShiftNoiseFunction$ShiftB$1")
abstract class ShiftBNoiseFrameMixin {
    @WrapOperation(method = "sampleVolume", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;addToVolume("
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityBuffer;"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;DDF)V"))
    private void farlands$permutedVolume(Noise noise, DensityBuffer buffer, DensityVolume volume,
            double horizontalScale, double verticalScale, float amplitude, Operation<Void> original) {
        FarProjection.withShiftBVolume(() -> original.call(noise, buffer, volume, horizontalScale, verticalScale, amplitude));
    }

    @WrapOperation(method = "sampleValue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$permutedPoint(Noise noise, double x, double y, double z, Operation<Float> original,
            SamplerContext context, int blockX, int blockY, int blockZ) {
        return original.call(noise, FarProjection.samplerZ(blockZ) * 0.25, FarProjection.samplerX(blockX) * 0.25, z);
    }
}
