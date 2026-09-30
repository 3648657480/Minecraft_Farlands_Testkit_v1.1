package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.material.FlowingFluid;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * B state (mode = native): the official debug setup disables liquid spreading
 * at far coordinates ({@code MC_DEBUG_DISABLE_LIQUID_SPREADING}). Emulate it
 * from the mod config at the single read site
 * ({@code FlowingFluid.canPassThroughWall}) so the state is selectable per
 * world / via {@code -Dfarlands.mode=native}. When the mode is not
 * {@code native} the original field value is returned unchanged.
 */
@Mixin(FlowingFluid.class)
public class FlowingFluidNativeMixin {

    @Redirect(
        method = "canPassThroughWall",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/SharedConstants;DEBUG_DISABLE_LIQUID_SPREADING:Z",
            opcode = Opcodes.GETSTATIC))
    private static boolean farlands$liquidSpreading() {
        return FarConfig.nativeMode() || SharedConstants.DEBUG_DISABLE_LIQUID_SPREADING;
    }
}
