package com.farlands.g1.mixin;

import com.farlands.g1.runtime.VanillaBlockPosKey;
import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.SamplerContext")
abstract class SamplerContextCacheKeyMixin {
    @Redirect(method = "sampleValueCached", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong(III)J"))
    private long farlands$packSample(int x, int y, int z) {
        return VanillaBlockPosKey.pack(FarProjection.samplerIntX(x), y, FarProjection.samplerIntZ(z));
    }

    @Redirect(method = "sampleValueCached", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;indexOfBlock(III)I"))
    private int farlands$indexCachedVolume(DensityVolume volume, int x, int y, int z) {
        return volume.indexOfBlock(FarProjection.pointToVolumeX(x), y, FarProjection.pointToVolumeZ(z));
    }
}
