package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarBlendedSampler;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Wraps 26.3's compiled BlendedNoise sampler with the 26.2-arithmetic epoch
 * path (see {@link FarBlendedSampler}). The FbmSet created inside
 * {@code compileSampler(RandomSource)} is memoized so the wrapper can reuse the
 * exact same noise stacks (calling createFbmSet again would consume the
 * RandomSource differently).
 */
@Mixin(BlendedNoise.class)
public class BlendedNoise262Mixin {

    @Unique
    private static final ThreadLocal<BlendedNoise.FbmSet> farlands$fbms = new ThreadLocal<>();

    @Redirect(method = "compileSampler(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler;",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/synth/BlendedNoise;createFbmSet(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/level/levelgen/synth/BlendedNoise$FbmSet;"))
    private BlendedNoise.FbmSet farlands$memoFbm(BlendedNoise self, RandomSource random) {
        BlendedNoise.FbmSet set = self.createFbmSet(random);
        farlands$fbms.set(set);
        return set;
    }

    @Inject(method = "compileSampler(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler;",
        at = @At("RETURN"), cancellable = true)
    private void farlands$wrapSampler(RandomSource random, CallbackInfoReturnable<DensitySampler> cir) {
        BlendedNoise.FbmSet set = farlands$fbms.get();
        farlands$fbms.remove();
        if (set != null) {
            cir.setReturnValue(new FarBlendedSampler(cir.getReturnValue(), set, (BlendedNoise) (Object) this));
        }
    }
}
