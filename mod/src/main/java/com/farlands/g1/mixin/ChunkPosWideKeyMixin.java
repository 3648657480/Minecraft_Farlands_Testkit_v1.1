package com.farlands.g1.mixin;

import com.farlands.g1.util.WideChunkKeys;
import com.farlands.g1.util.WideIdentity;
import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Synthetic-key hooks on {@code ChunkPos} (P2b gate A).
 *
 * <p>Vanilla packs chunk identity into one long. A wide chunk cannot fit, so
 * {@code pack()} returns a registered synthetic key, {@code pack(int,int)}
 * resolves through the active alias, and the decode side
 * ({@code getX/getZ/unpack}) maps synthetic keys back to the wide pos with a
 * small int view. Normal chunks fall through untouched.</p>
 */
@Mixin(ChunkPos.class)
public class ChunkPosWideKeyMixin {

    @Inject(method = "pack()J", at = @At("HEAD"), cancellable = true)
    private void farlands$packWide(CallbackInfoReturnable<Long> cir) {
        if (!WideIdentity.available()) {
            return;
        }
        WideChunkPos wide = WideIdentity.widePos((ChunkPos) (Object) this);
        long x = WideChunkPos.x(wide);
        long z = WideChunkPos.z(wide);
        if (x == (int) x && z == (int) z) {
            return; // int-representable: vanilla key
        }
        cir.setReturnValue(WideChunkKeys.keyForWide(x, z));
    }

    @Inject(method = "pack(II)J", at = @At("HEAD"), cancellable = true)
    private static void farlands$packAliased(int x, int z, CallbackInfoReturnable<Long> cir) {
        if (!WideChunkKeys.aliasActive()) {
            return;
        }
        long key = WideChunkKeys.keyForInt(x, z);
        if (key != WideChunkKeys.vanillaPack(x, z)) {
            cir.setReturnValue(key);
        }
    }

    @Inject(method = "getX(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$getX(long key, CallbackInfoReturnable<Integer> cir) {
        if (!WideChunkKeys.syntheticSeen()) {
            return;
        }
        ChunkPos pos = WideChunkKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(WideChunkKeys.intX(key));
        }
    }

    @Inject(method = "getZ(J)I", at = @At("HEAD"), cancellable = true)
    private static void farlands$getZ(long key, CallbackInfoReturnable<Integer> cir) {
        if (!WideChunkKeys.syntheticSeen()) {
            return;
        }
        ChunkPos pos = WideChunkKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(WideChunkKeys.intZ(key));
        }
    }

    @Inject(method = "unpack(J)Lnet/minecraft/world/level/ChunkPos;", at = @At("HEAD"), cancellable = true)
    private static void farlands$unpack(long key, CallbackInfoReturnable<ChunkPos> cir) {
        if (!WideChunkKeys.syntheticSeen()) {
            return;
        }
        ChunkPos pos = WideChunkKeys.posFor(key);
        if (pos != null) {
            cir.setReturnValue(pos);
        }
    }
}
