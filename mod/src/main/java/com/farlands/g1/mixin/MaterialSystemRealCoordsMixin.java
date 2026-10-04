package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * B line (integer subsystems, 26.3 material rewrite): the material system's
 * surface noises (surface depth/secondary, badlands, iceberg, clay bands) are
 * sampled with the WORLD block coordinates, which in the epoch engine are
 * LOCAL. At far real coordinates the material patterns therefore repeat with
 * the local window. Redirect those noise calls to the real coordinate
 * (epoch + local * scale); origin stays bit-identical. 26.3 counterpart of the
 * 26.2 {@code SurfaceSystemRealCoordsMixin}.
 *
 * <p>The x/z arguments are already multiplied by the noise's horizontal scale
 * at the call sites (0.2/0.75 badlands, 1.28/1.17 iceberg, 1.0 otherwise), so
 * the real value is {@code x + epochBlock * scale}.</p>
 */
@Mixin(MaterialSystem.class)
public abstract class MaterialSystemRealCoordsMixin {

    @Shadow private Noise surfaceNoise;
    @Shadow private Noise surfaceSecondaryNoise;
    @Shadow private Noise badlandsSurfaceNoise;
    @Shadow private Noise badlandsPillarNoise;
    @Shadow private Noise badlandsPillarRoofNoise;
    @Shadow private Noise icebergSurfaceNoise;
    @Shadow private Noise icebergPillarNoise;
    @Shadow private Noise icebergPillarRoofNoise;
    @Shadow private Noise clayBandsOffsetNoise;

    @Unique
    private static final java.util.concurrent.atomic.AtomicBoolean farlands$logged =
        new java.util.concurrent.atomic.AtomicBoolean();

    @Unique
    private float farlands$real(Noise noise, double x, double y, double z) {
        if (!FarProjection.isEpochActive() || FarConfig.vanillaMode()) {
            return noise.get(x, y, z);
        }
        double scale = farlands$scale(noise);
        if (farlands$logged.compareAndSet(false, true) && Boolean.getBoolean("farlands.diag.material")) {
            System.out.println("[FarLands-G1] material real-coords active: epochX=" + FarProjection.epochBlockX()
                + " first x=" + x + " -> " + (x + FarProjection.epochBlockX() * scale));
            System.out.flush();
        }
        return noise.get(x + FarProjection.epochBlockX() * scale, y,
            z + FarProjection.epochBlockZ() * scale);
    }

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

    @Redirect(method = "getSurfaceDepth",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$surfaceDepth(Noise noise, double x, double y, double z) {
        return farlands$real(noise, x, y, z);
    }

    @Redirect(method = "getSurfaceSecondary",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$surfaceSecondary(Noise noise, double x, double y, double z) {
        return farlands$real(noise, x, y, z);
    }

    @Redirect(method = "erodedBadlandsExtension",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$badlands(Noise noise, double x, double y, double z) {
        return farlands$real(noise, x, y, z);
    }

    @Redirect(method = "frozenOceanExtension",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$iceberg(Noise noise, double x, double y, double z) {
        return farlands$real(noise, x, y, z);
    }

    @Redirect(method = "getBand",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$band(Noise noise, double x, double y, double z) {
        return farlands$real(noise, x, y, z);
    }
}
