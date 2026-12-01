package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameLevel;
import java.util.Deque;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ClientLevel.class)
public abstract class ClientLevelFrameMixin implements ClientFrameLevel {
    @Shadow @Final @Mutable private ClientChunkCache chunkSource;
    @Shadow @Final private Deque<Runnable> lightUpdateQueue;
    @Unique private State farlands$clientFrame = State.INITIAL;

    @Override
    public State farlands$frame() {
        return farlands$clientFrame;
    }

    @Override
    public void farlands$setFrame(State frame) {
        farlands$clientFrame = frame;
    }

    @Override
    public void farlands$replaceChunkCache(ClientChunkCache cache) {
        chunkSource = cache;
    }

    @Override
    public void farlands$drainFrameLightUpdates() {
        Runnable task;
        while ((task = lightUpdateQueue.pollFirst()) != null) {
            task.run();
        }
        chunkSource.getLightEngine().runLightUpdates();
    }
}
