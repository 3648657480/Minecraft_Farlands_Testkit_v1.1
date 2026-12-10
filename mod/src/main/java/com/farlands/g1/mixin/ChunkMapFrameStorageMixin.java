package com.farlands.g1.mixin;

import com.farlands.g1.window.FarTeleport;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.FrameStructureKeys.StorageAccess;
import com.farlands.g1.window.storage.FarSectionStore;
import com.farlands.g1.window.storage.FrameChunkStorage;
import com.mojang.datafixers.DataFixer;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.chunk.storage.ChunkScanAccess;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.ChunkStatusUpdateListener;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
public abstract class ChunkMapFrameStorageMixin extends SimpleRegionStorage
        implements StorageAccess, FarTeleport.DestinationReads {
    @Shadow @Final private ServerLevel level;
    @Shadow private CompoundTag upgradeChunkTag(CompoundTag tag) {
        throw new AssertionError();
    }

    @Shadow private boolean save(ChunkAccess chunk) { throw new AssertionError(); }

    @Unique private FarSectionStore farlands$frameStore;
    @Unique private final Map<AbsoluteChunk, CompletableFuture<Optional<CompoundTag>>> farlands$destinationReads =
            new HashMap<>();
    @Unique private FrameCoordinates farlands$prefetchFrame;

    @Override
    public void farlands$prefetchDestination(FrameCoordinates frame, ChunkPos center) {
        farlands$discardDestinationReads();
        farlands$prefetchFrame = frame;
        // These are absolute disk requests. POI, generation and live holders still use the published frame.
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                var local = new ChunkPos(center.x() + dx, center.z() + dz);
                var absolute = frame.absoluteChunk(local.x(), local.z());
                farlands$destinationReads.put(absolute, farlands$loadAbsolute(absolute));
            }
        }
    }

    @Override
    public void farlands$discardDestinationReads() {
        farlands$destinationReads.clear();
        farlands$prefetchFrame = null;
    }

    @Redirect(method = "lambda$scheduleUnload$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z"))
    private boolean farlands$countUnloadSave(ChunkMap map, ChunkAccess chunk) {
        FarTeleport request = ((FarTeleport.Access) level).farlands$unloadingTeleport();
        if (request == null) return save(chunk);
        long started = System.nanoTime();
        boolean submitted = save(chunk);
        request.recordSave(submitted, System.nanoTime() - started);
        return submitted;
    }

    protected ChunkMapFrameStorageMixin(RegionStorageInfo info, Path path, DataFixer fixer,
            boolean sync, DataFixTypes fixType) {
        super(info, path, fixer, sync, fixType);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void farlands$initStore(ServerLevel level, LevelStorageAccess storage, DataFixer fixer,
            StructureTemplateManager structures, Executor executor, BlockableEventLoop<Runnable> mainThread,
            LightChunkGetter lightChunks, ChunkGenerator generator, ChunkStatusUpdateListener statusListener,
            TicketStorage tickets, int viewDistance, boolean sync, CallbackInfo ci) {
        farlands$frameStore = new FarSectionStore(storage.getDimensionPath(level.dimension()));
    }

    @Inject(method = "readChunk(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/concurrent/CompletableFuture;",
            at = @At("HEAD"), cancellable = true)
    private void farlands$readAbsolute(ChunkPos local,
            CallbackInfoReturnable<CompletableFuture<Optional<CompoundTag>>> cir) {
        var frame = FrameCoordinates.of(level);
        boolean vanillaRegion = frame.isIdentity() && FrameChunkStorage.usesRegion(local.x(), local.z());
        boolean prefetchActive = frame.equals(farlands$prefetchFrame);
        if (vanillaRegion && !prefetchActive) return;

        var absolute = frame.absoluteChunk(local.x(), local.z());
        var prefetched = prefetchActive ? farlands$destinationReads.remove(absolute) : null;
        if (prefetched == null && vanillaRegion) return;
        var source = prefetched == null ? farlands$loadAbsolute(absolute) : prefetched;
        cir.setReturnValue(source.thenApply(tags -> tags.map(tag -> {
            FrameChunkStorage.verifyLocation(tag, absolute, local);
            return tag;
        })));
    }

    @Unique
    private CompletableFuture<Optional<CompoundTag>> farlands$loadAbsolute(AbsoluteChunk absolute) {
        CompletableFuture<Optional<CompoundTag>> source;
        if (FrameChunkStorage.usesRegion(absolute)) {
            source = read(new ChunkPos(absolute.x().intValueExact(), absolute.z().intValueExact()));
        } else {
            source = farlands$submitSidecar(() -> FrameChunkStorage.readSidecar(farlands$frameStore, absolute));
        }
        return source.thenApplyAsync(tags -> tags.map(this::upgradeChunkTag),
                Util.backgroundExecutor().forName("upgradeChunk"));
    }

    @Redirect(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;"
                    + "write(Lnet/minecraft/world/level/ChunkPos;Ljava/util/function/Supplier;)"
                    + "Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Void> farlands$writeAbsolute(ChunkMap map, ChunkPos local,
            Supplier<CompoundTag> snapshot) {
        var frame = FrameCoordinates.of(level);
        FarTeleport request = ((FarTeleport.Access) level).farlands$unloadingTeleport();
        if (request == null && farlands$destinationReads.isEmpty()
                && frame.isIdentity() && FrameChunkStorage.usesRegion(local.x(), local.z())) {
            return write(local, snapshot);
        }
        var absolute = frame.absoluteChunk(local.x(), local.z());
        farlands$destinationReads.remove(absolute);
        var write = farlands$writeAt(absolute, snapshot);
        if (request != null) request.trackWrite(absolute, write);
        return write;
    }

    @Unique
    private CompletableFuture<Void> farlands$writeAt(AbsoluteChunk absolute, Supplier<CompoundTag> snapshot) {
        if (FrameChunkStorage.usesRegion(absolute)) {
            return write(new ChunkPos(absolute.x().intValueExact(), absolute.z().intValueExact()), snapshot);
        }
        return farlands$submitSidecar(() -> {
            if (!SharedConstants.DEBUG_DONT_SAVE_WORLD) {
                FrameChunkStorage.writeSidecar(farlands$frameStore, absolute, snapshot.get());
            }
            return null;
        });
    }

    @Override
    public CompletableFuture<Void> farlands$scanStructureChunk(ChunkScanAccess scanner, AbsoluteChunk absolute,
            StreamTagVisitor visitor) {
        if (FrameChunkStorage.usesRegion(absolute)) {
            return scanner.scanChunk(new ChunkPos(absolute.x().intValueExact(), absolute.z().intValueExact()), visitor);
        }
        return farlands$submitSidecar(() -> {
            FrameChunkStorage.readSidecar(farlands$frameStore, absolute).ifPresent(tag -> tag.acceptAsRoot(visitor));
            return null;
        });
    }

    @Unique
    private <T> CompletableFuture<T> farlands$submitSidecar(Callable<T> operation) {
        // Share the region worker's queue, so reads, saves and vanilla save barriers
        // observe sidecar operations in submission order.
        IOWorker worker = ((SimpleRegionStorageWorkerAccessor) this).farlands$worker();
        return ((IOWorkerTaskInvoker) worker).farlands$submitTask(() -> {
            try {
                return CompletableFuture.completedFuture(operation.call());
            } catch (Exception e) {
                return CompletableFuture.<T>failedFuture(e);
            }
        }).thenCompose(result -> result);
    }
}
