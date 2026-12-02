package com.farlands.g1.mixin;

import com.farlands.g1.window.LoadingWindow;
import com.farlands.g1.worldgen.GlobalWorldGenExecutors;
import com.farlands.g1.worldgen.WorldGenLocks;
import com.mojang.logging.LogUtils;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ChunkTaskDispatcher;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.util.thread.TaskScheduler;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkTaskDispatcher.class)
abstract class ChunkTaskDispatcherParallelMixin implements LoadingWindow.DispatcherStats {
    @Unique private static final Logger FARLANDS_WORLDGEN_LOGGER = LogUtils.getLogger();
    @Unique private WorldGenLocks farlands$worldGenLocks;
    @Unique private AtomicInteger farlands$parallelBatches;

    @Shadow protected abstract void pollTask();

    @Override
    public int farlands$parallelBatchCount() {
        return farlands$parallelBatches == null ? 0 : farlands$parallelBatches.get();
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void farlands$configureParallelWorldGen(TaskScheduler<Runnable> executor,
            Executor dispatcherExecutor, CallbackInfo ci) {
        if ("worldgen".equals(executor.name())) {
            if (GlobalWorldGenExecutors.ENABLED) {
                farlands$worldGenLocks = new WorldGenLocks();
                farlands$parallelBatches = new AtomicInteger();
            }
            FARLANDS_WORLDGEN_LOGGER.info("[WorldGen] a2-v1 parallel={} workers={}",
                    GlobalWorldGenExecutors.ENABLED,
                    GlobalWorldGenExecutors.ENABLED ? GlobalWorldGenExecutors.PARALLELISM : 0);
        }
    }

    @Inject(method = "scheduleForExecution", at = @At("HEAD"), cancellable = true)
    private void farlands$scheduleParallelBatch(ChunkTaskPriorityQueue.TasksForChunk batch, CallbackInfo ci) {
        if (farlands$parallelBatches == null) {
            return;
        }

        int x = ChunkPos.getX(batch.chunkPos());
        int z = ChunkPos.getZ(batch.chunkPos());
        farlands$parallelBatches.incrementAndGet();
        try {
            GlobalWorldGenExecutors.execute(() -> {
                try {
                    farlands$worldGenLocks.runLocked(x, z, () -> batch.tasks().forEach(Runnable::run));
                } catch (Throwable failure) {
                    FARLANDS_WORLDGEN_LOGGER.error("[WorldGen] parallel task failed at ({}, {})", x, z, failure);
                    throw failure;
                } finally {
                    farlands$parallelBatches.decrementAndGet();
                }
            });
        } catch (RuntimeException | Error failure) {
            farlands$parallelBatches.decrementAndGet();
            FARLANDS_WORLDGEN_LOGGER.error("[WorldGen] parallel task failed at ({}, {})", x, z, failure);
            throw failure;
        }
        pollTask();
        ci.cancel();
    }

    @Inject(method = "hasWork", at = @At("RETURN"), cancellable = true)
    private void farlands$includeParallelBatches(CallbackInfoReturnable<Boolean> cir) {
        if (farlands$parallelBatches != null && farlands$parallelBatches.get() != 0) {
            cir.setReturnValue(true);
        }
    }
}
