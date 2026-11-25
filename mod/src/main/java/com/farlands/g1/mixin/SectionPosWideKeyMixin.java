package com.farlands.g1.mixin;

import com.farlands.g1.util.FarSectionKeys;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Synthetic long keys for sections beyond the 28-bit packed domain. */
@Mixin(SectionPos.class)
public class SectionPosWideKeyMixin {

    @Inject(method = "asLong()J", at = @At("HEAD"), cancellable = true)
    private void farlands$asLong(CallbackInfoReturnable<Long> cir) {
        SectionPos self = (SectionPos) (Object) this;
        if (FarSectionKeys.far(self.x(), self.y(), self.z())) {
            cir.setReturnValue(FarSectionKeys.keyFor(self.x(), self.y(), self.z()));
        }
    }

    @Inject(method = "asLong(III)J", at = @At("HEAD"), cancellable = true)
    private static void farlands$asLongStatic(int x, int y, int z, CallbackInfoReturnable<Long> cir) {
        if (FarSectionKeys.far(x, y, z)) {
            cir.setReturnValue(FarSectionKeys.keyFor(x, y, z));
        }
    }

    @Inject(method = "of(J)Lnet/minecraft/core/SectionPos;", at = @At("HEAD"), cancellable = true)
    private static void farlands$of(long key, CallbackInfoReturnable<SectionPos> cir) {
        SectionPos pos = FarSectionKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }

    @Inject(method = "x(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$x(long key, CallbackInfoReturnable<Integer> cir) {
        SectionPos pos = FarSectionKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos.x());
        }
    }

    @Inject(method = "y(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$y(long key, CallbackInfoReturnable<Integer> cir) {
        SectionPos pos = FarSectionKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos.y());
        }
    }

    @Inject(method = "z(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$z(long key, CallbackInfoReturnable<Integer> cir) {
        SectionPos pos = FarSectionKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos.z());
        }
    }
}
