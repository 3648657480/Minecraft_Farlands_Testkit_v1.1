package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MaterialSystem.class)
abstract class MaterialNoiseFrameMixin {
    @WrapOperation(method = {"getSurfaceDepth", "getSurfaceSecondary", "getBand"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"),
            require = 3)
    private float farlands$absoluteColumn(Noise noise, double x, double y, double z, Operation<Float> original) {
        return original.call(noise, FarProjection.samplerX((int) x), y, FarProjection.samplerZ((int) z));
    }

    @WrapOperation(method = "erodedBadlandsExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 1))
    private float farlands$badlandsPillar(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 0) int blockX, @Local(argsOnly = true, ordinal = 1) int blockZ) {
        return original.call(noise, FarProjection.samplerX(blockX) * 0.2, y, FarProjection.samplerZ(blockZ) * 0.2);
    }

    @WrapOperation(method = "erodedBadlandsExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 0))
    private float farlands$badlandsSurface(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 0) int blockX, @Local(argsOnly = true, ordinal = 1) int blockZ) {
        return original.call(noise, FarProjection.samplerX(blockX), y, FarProjection.samplerZ(blockZ));
    }

    @WrapOperation(method = "erodedBadlandsExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 2))
    private float farlands$badlandsRoof(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 0) int blockX, @Local(argsOnly = true, ordinal = 1) int blockZ) {
        return original.call(noise, FarProjection.samplerX(blockX) * 0.75, y, FarProjection.samplerZ(blockZ) * 0.75);
    }

    @WrapOperation(method = "frozenOceanExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 0))
    private float farlands$icebergSurface(Noise noise, double x, double y, double z, Operation<Float> original) {
        return original.call(noise, FarProjection.samplerX((int) x), y, FarProjection.samplerZ((int) z));
    }

    @WrapOperation(method = "frozenOceanExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 1))
    private float farlands$icebergPillar(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 1) int blockX, @Local(argsOnly = true, ordinal = 2) int blockZ) {
        return original.call(noise, FarProjection.samplerX(blockX) * 1.28, y, FarProjection.samplerZ(blockZ) * 1.28);
    }

    @WrapOperation(method = "frozenOceanExtension",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F",
                    ordinal = 2))
    private float farlands$icebergRoof(Noise noise, double x, double y, double z, Operation<Float> original,
            @Local(argsOnly = true, ordinal = 1) int blockX, @Local(argsOnly = true, ordinal = 2) int blockZ) {
        return original.call(noise, FarProjection.samplerX(blockX) * 1.17, y, FarProjection.samplerZ(blockZ) * 1.17);
    }
}
