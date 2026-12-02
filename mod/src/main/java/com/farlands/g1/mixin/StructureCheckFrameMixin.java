package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameStructureKeys;
import it.unimi.dsi.fastutil.longs.Long2BooleanFunction;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.ChunkScanAccess;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(StructureCheck.class)
public abstract class StructureCheckFrameMixin {
    @Shadow @Final private LevelHeightAccessor heightAccessor;

    @Redirect(method = {"checkStart", "tryLoadFromStorage", "onStructureLoad", "incrementReference"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ChunkPos;pack()J"),
            require = 4, allow = 4)
    private long farlands$absoluteCacheKey(ChunkPos local) {
        return FrameStructureKeys.absolutePosition(farlands$structureFrame(), local).pack();
    }

    @Redirect(method = "tryLoadFromStorage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/ChunkScanAccess;"
                    + "scanChunk(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/StreamTagVisitor;)"
                    + "Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Void> farlands$scanAbsolute(ChunkScanAccess scanner, ChunkPos local,
            StreamTagVisitor visitor) {
        var frame = farlands$structureFrame();
        if (frame.isIdentity()) {
            return scanner.scanChunk(local, visitor);
        }
        var level = (ServerLevel) heightAccessor;
        return ((FrameStructureKeys.StorageAccess) level.getChunkSource().chunkMap)
                .farlands$scanStructureChunk(scanner, frame.absoluteChunk(local.x(), local.z()), visitor);
    }

    @Redirect(method = "checkStart", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2BooleanMap;"
                    + "computeIfAbsent(JLit/unimi/dsi/fastutil/longs/Long2BooleanFunction;)Z"),
            require = 1, allow = 1)
    private boolean farlands$predictInCurrentFrame(Long2BooleanMap cache, long absoluteKey,
            Long2BooleanFunction predictor) {
        // Biome/placement prediction takes local coordinates. Keep the original prediction
        // cache for the zero frame and recompute predictions in shifted frames.
        return farlands$structureFrame().isIdentity()
                ? cache.computeIfAbsent(absoluteKey, predictor) : predictor.get(absoluteKey);
    }

    @Unique
    private FrameCoordinates farlands$structureFrame() {
        return heightAccessor instanceof ServerLevel server ? FrameCoordinates.of(server) : FrameCoordinates.IDENTITY;
    }
}
