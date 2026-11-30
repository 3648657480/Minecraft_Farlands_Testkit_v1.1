package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The patched {@code ChunkPyramid.MAX_CHUNK_COORDINATE_VALUE} stops at
 * {@code 134_217_720}, but a block at {@code 2^31-1} lives in chunk
 * {@code 134_217_727}. Everything past the bound reads {@code VOID_AIR}, which
 * breaks ray tracing and interaction while chunks still load and collide.
 *
 * <p>Allow the full int block range horizontally; the vertical check stays
 * untouched.</p>
 */
@Mixin(Level.class)
public class FarHorizontalBoundsMixin {

    private static final long FARLANDS_MAX_BLOCK = 2_147_483_647L;

    @Inject(method = "isInValidBoundsHorizontal", at = @At("HEAD"), cancellable = true)
    private static void farlands$allowFarHorizontal(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Vec3iLongAccessor accessor = (Vec3iLongAccessor) pos;
        long x = accessor.farlands$getLongX();
        long z = accessor.farlands$getLongZ();
        if (Math.abs(x) <= FARLANDS_MAX_BLOCK && Math.abs(z) <= FARLANDS_MAX_BLOCK) {
            cir.setReturnValue(true);
        }
    }
}
