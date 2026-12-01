package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.storage.FramePositionTags;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SectionStorage.class)
public abstract class SectionStorageFrameMixin {
    @Shadow @Final protected LevelHeightAccessor levelHeightAccessor;
    @Shadow protected abstract void setDirty(long key);

    @Unique
    private FrameCoordinates farlands$poiFrame() {
        return (Object) this instanceof PoiManager && levelHeightAccessor instanceof ServerLevel level
                ? FrameCoordinates.of(level) : null;
    }

    @Redirect(method = "tryRead", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;read(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Optional<CompoundTag>> farlands$readPoi(SimpleRegionStorage storage, ChunkPos local) {
        FrameCoordinates frame = farlands$poiFrame();
        if (frame == null || frame.isIdentity()) {
            return storage.read(local);
        }
        return storage.read(farlands$absolute(frame, local))
                .thenApply(result -> result.map(tag -> FramePositionTags.poi(tag, frame, false)));
    }

    @Redirect(method = "writeChunk(Lnet/minecraft/world/level/ChunkPos;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> farlands$writePoi(SimpleRegionStorage storage, ChunkPos local, CompoundTag tag) {
        FrameCoordinates frame = farlands$poiFrame();
        if (frame == null || frame.isIdentity()) {
            return storage.write(local, tag);
        }
        return storage.write(farlands$absolute(frame, local), FramePositionTags.poi(tag, frame, true));
    }

    @Unique
    private static ChunkPos farlands$absolute(FrameCoordinates frame, ChunkPos local) {
        return new ChunkPos(Math.toIntExact(frame.absoluteChunkX(local.x())),
                Math.toIntExact(frame.absoluteChunkZ(local.z())));
    }

    @Redirect(method = "getOrCreate", at = @At(value = "INVOKE", target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object farlands$createPoi(Function<Object, Object> factory, Object callback, long key) {
        return factory.apply(farlands$poiDirty((Runnable) callback, key));
    }

    @Redirect(method = "lambda$unpackChunk$1", at = @At(value = "INVOKE", target = "Ljava/util/function/BiFunction;apply(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object farlands$unpackPoi(BiFunction<Object, Object, Object> unpacker,
            Object packed, Object callback, long key, Object original) {
        return unpacker.apply(packed, farlands$poiDirty((Runnable) callback, key));
    }

    @Unique
    private Runnable farlands$poiDirty(Runnable original, long key) {
        FrameCoordinates frame = farlands$poiFrame();
        if (frame == null) {
            return original;
        }
        SectionPos section = SectionPos.of(key);
        long x = frame.absoluteChunkX(section.x());
        long z = frame.absoluteChunkZ(section.z());
        int y = section.y();
        return () -> {
            FrameCoordinates current = farlands$poiFrame();
            setDirty(SectionPos.asLong(current.localChunkX(x), y, current.localChunkZ(z)));
        };
    }
}
