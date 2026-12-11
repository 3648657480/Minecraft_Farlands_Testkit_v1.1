package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.runtime.VanillaBlockPosKey;
import com.farlands.g1.util.FarProjection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Biome.class)
abstract class BiomeTemperatureCacheKeyMixin {
    @ModifyVariable(method = "getTemperature", at = @At("HEAD"), argsOnly = true)
    private BlockPos farlands$absoluteTemperaturePosition(BlockPos local) {
        if (!FarRandom.rebased(FarRandom.frame())) {
            return local;
        }
        return new BlockPos(FarProjection.samplerIntX(local.getX()), local.getY(),
                FarProjection.samplerIntZ(local.getZ()));
    }

    @Redirect(method = "getTemperature", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long farlands$packTemperaturePosition(BlockPos pos) {
        return FarRandom.generationActive()
                ? VanillaBlockPosKey.pack(pos.getX(), pos.getY(), pos.getZ())
                : pos.asLong();
    }
}
