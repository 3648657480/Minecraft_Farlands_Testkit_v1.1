package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarAquiferHelper;
import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NoiseChunk.class)
public abstract class NoiseChunkWideMixin {
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/SamplerContext$Builder;"
                    + "enableCaches()Lnet/minecraft/world/level/levelgen/densityfunction/SamplerContext$Builder;"))
    private SamplerContext.Builder farlands$enableCaches(SamplerContext.Builder builder) {
        // This context serves both the chunk's int view and the aquifer's relative lattice.
        return FarProjection.rawOrigin() == null ? builder.enableCaches() : builder;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/Aquifer$Config;create("
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySamplerSet;"
                    + "Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;"
                    + "Lnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;)"
                    + "Lnet/minecraft/world/level/levelgen/Aquifer;"))
    private Aquifer farlands$createAquifer(Aquifer.Config config, DensitySamplerSet samplers,
            PositionalRandomFactory random, DensityVolume volume, Aquifer.FluidPicker picker) {
        var origin = FarProjection.rawOrigin();
        return origin == null ? config.create(samplers, random, volume, picker)
                : FarAquiferHelper.create(config, samplers, random, volume, picker, origin);
    }
}
