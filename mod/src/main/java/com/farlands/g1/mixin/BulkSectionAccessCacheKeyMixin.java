package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.util.FarProjection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.BulkSectionAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(BulkSectionAccess.class)
abstract class BulkSectionAccessCacheKeyMixin {
    @Redirect(method = "getSection", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;asLong(Lnet/minecraft/core/BlockPos;)J"))
    private long farlands$packSectionSample(BlockPos pos) {
        if (!FarRandom.generationActive()) {
            return SectionPos.asLong(pos);
        }
        int x = SectionPos.blockToSectionCoord(FarProjection.samplerIntX(pos.getX()));
        int y = SectionPos.blockToSectionCoord(pos.getY());
        int z = SectionPos.blockToSectionCoord(FarProjection.samplerIntZ(pos.getZ()));
        // The vanilla SectionPos key stores sections as 22/20/22 bits.
        return ((x & 0x3FFFFFL) << 42) | ((z & 0x3FFFFFL) << 20) | (y & 0xFFFFFL);
    }
}
