package com.farlands.g1.mixin;

import com.farlands.g1.y.WideLoadSupport;
import net.minecraft.server.level.ChunkGenerationTask;
import net.minecraft.server.level.GeneratingChunkMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * B2: chunks with a sidecar take the LOADING pyramid instead of generation.
 *
 * <p>{@code canLoadWithoutGeneration} runs before the chunk is loaded (holder
 * status null), so vanilla always chooses generation. For a wide chunk whose
 * sidecar exists, force the load-only decision; the EMPTY step then returns the
 * restored chunk and surface/features never regenerate over it.</p>
 */
@Mixin(ChunkGenerationTask.class)
public abstract class ChunkGenerationTaskSidecarMixin {

    @Shadow @Final private GeneratingChunkMap chunkMap;
    @Shadow @Final private ChunkPos pos;

    @Inject(method = "canLoadWithoutGeneration", at = @At("HEAD"), cancellable = true)
    private void farlands$loadSidecarOnly(CallbackInfoReturnable<Boolean> cir) {
        if (this.chunkMap instanceof WideLoadSupport support && support.farlands$hasSidecar(this.pos)) {
            cir.setReturnValue(true);
        }
    }
}
