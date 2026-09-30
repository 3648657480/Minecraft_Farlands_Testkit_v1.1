package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import net.minecraft.SharedConstants;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * B state (mode = native): {@code MC_DEBUG_DISABLE_FLUID_GENERATION}
 * equivalent for the aquifer fluid picker (both read sites inside
 * {@code NoiseBasedAquifer.computeSubstance}). The original field value is
 * returned unchanged in every other mode.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer")
public class AquiferFluidNativeMixin {

    @Redirect(
        method = "computeSubstance",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/SharedConstants;DEBUG_DISABLE_FLUID_GENERATION:Z",
            opcode = Opcodes.GETSTATIC))
    private static boolean farlands$fluidGeneration() {
        return FarConfig.nativeMode() || SharedConstants.DEBUG_DISABLE_FLUID_GENERATION;
    }
}
