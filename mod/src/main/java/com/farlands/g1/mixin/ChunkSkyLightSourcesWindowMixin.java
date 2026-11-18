package com.farlands.g1.mixin;

import com.farlands.g1.y.WindowedChunk;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Y-window light guard (first step of the fixed-brightness degradation).
 *
 * <p>{@code ChunkSkyLightSources} is sized for the dimension band and indexes
 * its bit storage with 0..height; a windowed chunk's heightmaps carry absolute
 * block Y, so {@code fillFrom} throws
 * {@code value ... not in the specified inclusive range of 0 to 511} as soon as
 * a far-window chunk is loaded. Skipping the fill leaves the sky-light sources
 * empty for far windows (dark sky, documented degradation) until real
 * far-window lighting is designed.</p>
 *
 * <p>Only active with {@code -Dfarlands.y.window=true} and only for windows
 * outside the dimension band; in-band chunks keep the vanilla path.</p>
 */
@Mixin(ChunkSkyLightSources.class)
public class ChunkSkyLightSourcesWindowMixin {

    private static final int FAR_SECTION = 1_000_000;

    @Inject(method = "fillFrom", at = @At("HEAD"), cancellable = true)
    private void farlands$skipFarWindow(ChunkAccess chunk, CallbackInfo ci) {
        if (!Boolean.getBoolean("farlands.y.window")) {
            return;
        }
        if (chunk instanceof WindowedChunk windowed
            && Math.abs((long) windowed.farlands$windowMinSectionY()) >= FAR_SECTION) {
            ci.cancel();
        }
    }
}
