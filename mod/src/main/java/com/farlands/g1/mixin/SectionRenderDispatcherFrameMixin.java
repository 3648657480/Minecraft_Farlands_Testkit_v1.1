package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientRenderShift;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherFrameMixin implements ClientRenderShift.Workers {
    @Unique private final ReentrantReadWriteLock farlands$frameGate = new ReentrantReadWriteLock(true);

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
