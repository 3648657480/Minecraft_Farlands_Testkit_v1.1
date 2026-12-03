package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientRenderShift;
import com.farlands.g1.client.ChunkTiming;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherFrameMixin implements ClientRenderShift.Workers {
    @Unique private final ReentrantReadWriteLock farlands$frameGate = new ReentrantReadWriteLock(true);

    @Unique private long farlands$uploadStart;

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("HEAD"))
    private void farlands$beginTerrainUpload(CallbackInfo ci) {
        if (ChunkTiming.ENABLED) farlands$uploadStart = System.nanoTime();
    }

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("RETURN"))
    private void farlands$endTerrainUpload(CallbackInfo ci) {
        if (ChunkTiming.ENABLED) {
            var dispatcher = (SectionRenderDispatcher) (Object) this;
            ChunkTiming.upload(System.nanoTime() - farlands$uploadStart, dispatcher.getCompileQueueSize());
        }
    }

    @Override
    public ReentrantReadWriteLock farlands$frameGate() {
        return farlands$frameGate;
    }

    @ModifyArg(method = {"schedule", "runTask"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/TracingExecutor;execute(Ljava/lang/Runnable;)V"))
    private Runnable farlands$guardFrameWorker(Runnable task) {
        if (!ClientRenderShift.ENABLED) {
            return task;
        }
        return () -> {
            var lock = farlands$frameGate.readLock();
            lock.lock();
            try {
                task.run();
            } finally {
                lock.unlock();
            }
        };
    }
}
