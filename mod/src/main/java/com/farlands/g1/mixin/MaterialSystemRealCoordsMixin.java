package com.farlands.g1.mixin;

import com.farlands.g1.runtime.SurfaceWide;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Samples the 26.3 material system noises at the worker's absolute column. */
@Mixin(MaterialSystem.class)
public abstract class MaterialSystemRealCoordsMixin {

    @Shadow private Noise badlandsPillarNoise;
    @Shadow private Noise badlandsPillarRoofNoise;
    @Shadow private Noise icebergPillarNoise;
    @Shadow private Noise icebergPillarRoofNoise;

    @Unique
    private double farlands$scale(Noise noise) {
        if (noise == this.badlandsPillarNoise) {
            return 0.2;
        }
        if (noise == this.badlandsPillarRoofNoise) {
            return 0.75;
        }
        if (noise == this.icebergPillarNoise) {
            return 1.28;
        }
        if (noise == this.icebergPillarRoofNoise) {
            return 1.17;
        }
        return 1.0;
    }

    @Redirect(method = {"getSurfaceDepth", "getSurfaceSecondary", "erodedBadlandsExtension",
            "frozenOceanExtension", "getBand"}, at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"), require = 9)
    private float farlands$sampleAbsolute(Noise noise, double x, double y, double z) {
        return SurfaceWide.sample(noise, x, y, z, farlands$scale(noise));
    }
}
