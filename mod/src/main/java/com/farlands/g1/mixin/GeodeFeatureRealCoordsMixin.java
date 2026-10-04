package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * B line (integer subsystems): {@code GeodeFeature.place} samples its geode
 * noise at the raw BlockPos (local) coordinates, so geodes repeat with the
 * local window at far coordinates. Redirect to the real coordinate
 * (epoch + local); no-op at the origin / in vanilla mode. 26.3 note: the call
 * site is {@code Noise.get(DDD)F} (26.2 used {@code NormalNoise.getValue(DDD)D}).
 */
@Mixin(GeodeFeature.class)
public class GeodeFeatureRealCoordsMixin {

    @Redirect(method = "place",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$realGeodeNoise(Noise noise, double x, double y, double z) {
        if (!FarProjection.isEpochActive() || FarConfig.vanillaMode()) {
            return noise.get(x, y, z);
        }
        return noise.get(FarProjection.unwrapX((int) x), y, FarProjection.unwrapZ((int) z));
    }
}
