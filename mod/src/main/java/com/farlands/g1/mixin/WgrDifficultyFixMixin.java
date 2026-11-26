package com.farlands.g1.mixin;

import com.farlands.g1.util.FarBlockKeys;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.DifficultyInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps {@code WorldGenRegion.getCurrentDifficultyAt} from throwing at far
 * block coordinates.
 *
 * <p>The method guards on {@code hasChunk(chunkX, chunkZ)} computed from the
 * truncated int block position; beyond 2^31 the guard fails and it throws
 * "We are asking a region for a chunk out of bound". For far positions the
 * guard is treated as satisfied; the region chunk lookup itself is clamped
 * elsewhere.</p>
 */
@Mixin(WorldGenRegion.class)
public class WgrDifficultyFixMixin {

    @Unique
    private BlockPos farlands$difficultyPos;

    @Inject(method = "getCurrentDifficultyAt", at = @At("HEAD"))
    private void farlands$capture(BlockPos pos, CallbackInfoReturnable<DifficultyInstance> cir) {
        this.farlands$difficultyPos = pos;
    }

    @Redirect(method = "getCurrentDifficultyAt",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/WorldGenRegion;hasChunk(II)Z"))
    private boolean farlands$hasChunk(WorldGenRegion self, int chunkX, int chunkZ) {
        BlockPos pos = this.farlands$difficultyPos;
        if (pos != null) {
            long x = ((Vec3iLongAccessor) pos).farlands$getLongX();
            long z = ((Vec3iLongAccessor) pos).farlands$getLongZ();
            if (FarBlockKeys.far(x, ((Vec3iLongAccessor) pos).farlands$getLongY(), z)) {
                return true;
            }
        }
        return self.hasChunk(chunkX, chunkZ);
    }
}
