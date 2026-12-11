package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.util.FarProjection;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer")
abstract class AquiferRandomFrameMixin {
    // The continuity fork already goes through FarAquiferHelper.
    @Redirect(method = "computeSubstance", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;at(III)Lnet/minecraft/util/RandomSource;"),
            require = 0)
    private RandomSource farlands$gridRandom(PositionalRandomFactory factory, int x, int y, int z) {
        return FarRandom.atAquiferGrid(factory, x, y, z);
    }

    @Redirect(method = "computeRandomizedFluidSurfaceLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler$Bound;sampleValue(III)F"))
    private float farlands$fluidLevelNoise(DensitySampler.Bound noise, int x, int y, int z,
            int blockX, int blockY, int blockZ, int lowestSurfaceLevel) {
        return farlands$sampleCellNoise(noise, x, y, z, blockX, blockZ, 4);
    }

    @Redirect(method = "computeFluidType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler$Bound;sampleValue(III)F"))
    private float farlands$lavaNoise(DensitySampler.Bound noise, int x, int y, int z,
            int blockX, int blockY, int blockZ, Aquifer.FluidStatus globalFluid, int fluidSurfaceLevel) {
        return farlands$sampleCellNoise(noise, x, y, z, blockX, blockZ, 6);
    }

    @Unique
    private static float farlands$sampleCellNoise(DensitySampler.Bound noise, int x, int y, int z,
            int blockX, int blockZ, int cellShift) {
        var frame = FarRandom.frame();
        if (!FarRandom.rebased(frame)) {
            return noise.sampleValue(x, y, z);
        }
        var blocks = frame.blocks();
        return FarProjection.withGenerationOrigin(x, z,
                blocks.blockXFromLocal(blockX).shiftRight(cellShift),
                blocks.blockZFromLocal(blockZ).shiftRight(cellShift),
                () -> noise.sampleValue(x, y, z));
    }
}
