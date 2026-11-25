package com.farlands.g1.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Treats far coordinates as inside the world border.
 *
 * <p>The vanilla border is capped at ±30M, but the far domain lives beyond it.
 * Outside the border {@code noCollision} fails for every entity, so items get
 * pushed every tick (jitter, never on ground). This makes border checks and
 * clamps a no-op for far positions.</p>
 */
@Mixin(WorldBorder.class)
public class FarWorldBorderFixMixin {

    @Inject(method = "isWithinBounds(DD)Z", at = @At("HEAD"), cancellable = true)
    private void farlands$bounds2(double x, double z, CallbackInfoReturnable<Boolean> cir) {
        if (far(x, z)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isWithinBounds(DDD)Z", at = @At("HEAD"), cancellable = true)
    private void farlands$bounds3(double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (far(x, z)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isWithinBounds(DDDD)Z", at = @At("HEAD"), cancellable = true)
    private void farlands$bounds4(double minX, double minZ, double maxX, double maxZ,
            CallbackInfoReturnable<Boolean> cir) {
        if (far(minX, minZ) || far(maxX, maxZ)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isWithinBounds(Lnet/minecraft/world/level/ChunkPos;)Z", at = @At("HEAD"), cancellable = true)
    private void farlands$boundsChunk(net.minecraft.world.level.ChunkPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (far(pos.x() * 16.0, pos.z() * 16.0)) {
            cir.setReturnValue(true);
        }
    }    private static boolean far(double x, double z) {
        return com.farlands.g1.util.FarConfig.farBorderFix()
            && (Math.abs(x) > 30_000_000.0 || Math.abs(z) > 30_000_000.0);
    }

    @Inject(method = "isWithinBounds(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void farlands$boundsPos(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (far(pos.getX(), pos.getZ())) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isWithinBounds(Lnet/minecraft/world/phys/Vec3;)Z", at = @At("HEAD"), cancellable = true)
    private void farlands$boundsVec(Vec3 vec, CallbackInfoReturnable<Boolean> cir) {
        if (far(vec.x, vec.z)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isWithinBounds(Lnet/minecraft/world/phys/AABB;)Z", at = @At("HEAD"), cancellable = true)
    private void farlands$boundsBox(AABB box, CallbackInfoReturnable<Boolean> cir) {
        if (far(box.minX, box.minZ) || far(box.maxX, box.maxZ)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "clampToBounds(DDD)Lnet/minecraft/core/BlockPos;", at = @At("HEAD"), cancellable = true)
    private void farlands$clampPos(double x, double y, double z, CallbackInfoReturnable<BlockPos> cir) {
        if (far(x, z)) {
            cir.setReturnValue(BlockPos.containing(x, y, z));
        }
    }

    @Inject(method = "clampVec3ToBound(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
        at = @At("HEAD"), cancellable = true)
    private void farlands$clampVec(Vec3 vec, CallbackInfoReturnable<Vec3> cir) {
        if (far(vec.x, vec.z)) {
            cir.setReturnValue(vec);
        }
    }

    @Inject(method = "clampVec3ToBound(DDD)Lnet/minecraft/world/phys/Vec3;",
        at = @At("HEAD"), cancellable = true)
    private void farlands$clampVecRaw(double x, double y, double z, CallbackInfoReturnable<Vec3> cir) {
        if (far(x, z)) {
            cir.setReturnValue(new Vec3(x, y, z));
        }
    }
}
