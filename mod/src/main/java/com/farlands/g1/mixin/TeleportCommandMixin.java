package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.commands.TeleportCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TeleportCommand.class)
public class TeleportCommandMixin {
    /**
     * The epoch world's local window reaches ~+/-1.07G blocks, far beyond
     * vanilla's +/-30M spawnable-bounds guard, so the guard must be bypassed
     * in native/aligned modes. In mode=vanilla (state A) the original vanilla
     * check is restored so A stays behaviorally vanilla (vanilla refuses
     * /tp beyond +/-30M with "invalid position").
     */
    @Redirect(
        method = "performTeleport",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isInSpawnableBounds(Lnet/minecraft/core/BlockPos;)Z")
    )
    private static boolean farlands$spawnableBounds(BlockPos pos) {
        if (com.farlands.g1.util.FarConfig.vanillaMode()) {
            return net.minecraft.world.level.Level.isInSpawnableBounds(pos);
        }
        return true;
    }
}
