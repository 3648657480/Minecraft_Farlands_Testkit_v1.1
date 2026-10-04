package com.farlands.g1.mixin;

import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * B line (integer subsystems, 26.3 material rewrite): the 3D material-rule
 * noise condition samples its {@link Noise} from the LOCAL context block
 * coords. Redirect to the real coordinate (epoch + local); origin stays
 * bit-identical. 26.3 counterpart of the 26.2
 * {@code SurfaceRules$Context$2} injection.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.material.MaterialRuleContext$2")
public class MaterialRuleContextNoise3dMixin {

    @Redirect(method = "getAsDouble",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F"))
    private float farlands$real3d(Noise noise, double x, double y, double z) {
        if (!FarProjection.isEpochActive()) {
            return noise.get(x, y, z);
        }
        return noise.get(FarProjection.unwrapX((int) x), y, FarProjection.unwrapZ((int) z));
    }
}
