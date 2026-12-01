package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarAquiferHelper;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer")
public abstract class AquiferWideSamplerMixin {
    @Redirect(method = "computeRandomizedFluidSurfaceLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler$Bound;sampleValue(III)F"))
    private float farlands$sampleSpread(DensitySampler.Bound sampler, int x, int y, int z) {
        return FarAquiferHelper.sampleGrid(sampler, x, y, z, 4);
    }

    @Redirect(method = "computeFluidType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler$Bound;sampleValue(III)F"))
    private float farlands$sampleLava(DensitySampler.Bound sampler, int x, int y, int z) {
        return FarAquiferHelper.sampleGrid(sampler, x, y, z, 6);
    }
}
