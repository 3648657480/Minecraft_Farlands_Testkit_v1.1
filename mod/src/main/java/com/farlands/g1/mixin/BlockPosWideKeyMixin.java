package com.farlands.g1.mixin;

import com.farlands.g1.util.FarBlockKeys;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes far block positions round-trip through their synthetic long key. */
@Mixin(BlockPos.class)
public class BlockPosWideKeyMixin {

    @Inject(method = "asLong()J", at = @At("HEAD"), cancellable = true)
    private void farlands$asLong(CallbackInfoReturnable<Long> cir) {
        BlockPos self = (BlockPos) (Object) this;
        long lx = ((Vec3iLongAccessor) self).farlands$getLongX();
        long ly = ((Vec3iLongAccessor) self).farlands$getLongY();
        long lz = ((Vec3iLongAccessor) self).farlands$getLongZ();
        if (FarBlockKeys.far(lx, ly, lz)) {
            cir.setReturnValue(FarBlockKeys.keyFor(lx, ly, lz));
        }
    }

    @Inject(method = "asLong(III)J", at = @At("HEAD"), cancellable = true)
    private static void farlands$asLongStatic(int x, int y, int z, CallbackInfoReturnable<Long> cir) {
        if (FarBlockKeys.far(x, y, z)) {
            cir.setReturnValue(FarBlockKeys.keyFor(x, y, z));
        }
    }

    @Inject(method = "of(J)Lnet/minecraft/core/BlockPos;", at = @At("HEAD"), cancellable = true)
    private static void farlands$of(long key, CallbackInfoReturnable<BlockPos> cir) {
        BlockPos pos = FarBlockKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }

    @Inject(method = "getX(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$getX(long key, CallbackInfoReturnable<Integer> cir) {
        BlockPos pos = FarBlockKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos.getX());
        }
    }

    @Inject(method = "getY(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$getY(long key, CallbackInfoReturnable<Integer> cir) {
        BlockPos pos = FarBlockKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos.getY());
        }
    }

    @Inject(method = "getZ(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$getZ(long key, CallbackInfoReturnable<Integer> cir) {
        BlockPos pos = FarBlockKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos.getZ());
        }
    }
}
