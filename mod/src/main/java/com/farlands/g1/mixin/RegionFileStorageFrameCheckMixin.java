package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.storage.FrameChunkStorage;
import java.io.IOException;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RegionFileStorage.class)
public abstract class RegionFileStorageFrameCheckMixin {
    @Shadow public abstract RegionStorageInfo info();

    @Shadow
    private RegionFile getRegionFile(ChunkPos pos, boolean create) throws IOException {
        throw new AssertionError();
    }

    @Inject(method = "write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)V",
            at = @At("RETURN"))
    private void farlands$checkRegion(ChunkPos absolute, CompoundTag tag, CallbackInfo ci) throws IOException {
        if (!FrameChunkStorage.CHECK || SharedConstants.DEBUG_DONT_SAVE_WORLD
                || tag == null || !"chunk".equals(info().type())) {
            return;
        }
        // Read the actual slot on the writer thread before another write can
        // replace it. IOWorker.loadAsync can return queued data instead.
        byte[] expected = FrameChunkStorage.nbtBytes(tag);
        RegionFile region = getRegionFile(absolute, false);
        try (var input = region == null ? null : region.getChunkDataInputStream(absolute)) {
            byte[] actual = input == null ? null : input.readNBytes(expected.length + 1);
            FrameChunkStorage.verifyWrite(new AbsoluteChunk(absolute.x(), absolute.z()), true, expected, actual);
        }
    }
}
