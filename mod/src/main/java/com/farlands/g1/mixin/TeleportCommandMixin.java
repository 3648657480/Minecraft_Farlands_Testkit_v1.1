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
     * vanilla's +/-30M spawnable-bounds guard, so the guard is bypassed in
     * every mode: epoch/relocation is the common infrastructure that makes
     * far coordinates reachable at all (all three states share it; they
     * differ only in the terrain generator).
     */
    @Redirect(
        method = "performTeleport",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isInSpawnableBounds(Lnet/minecraft/core/BlockPos;)Z")
    )
    private static boolean farlands$spawnableBounds(BlockPos pos) {
        return true;
    }
}
