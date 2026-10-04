package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * B line (integer subsystems, 26.3 material rewrite): ore veins seed their
 * per-block RNG from the LOCAL block coords, so ore veins repeat with the local
 * window at far coordinates. Route through {@link FarRandom} to fold the epoch
 * in (no-op at the origin). 26.3 counterpart of the 26.2 {@code OreVeinifier}
 * injection (the ore-vein rule now lives in {@code material/rule/OreVeinRule},
 * lambda {@code lambda$compile$1}).
 */
@Mixin(OreVeinRule.class)
public class OreVeinRuleRealRandomMixin {

    @Redirect(method = "lambda$compile$1",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;at(III)Lnet/minecraft/util/RandomSource;"))
    private RandomSource farlands$oreRandom(PositionalRandomFactory factory, int x, int y, int z) {
        return FarRandom.at(factory, x, y, z);
    }
}
