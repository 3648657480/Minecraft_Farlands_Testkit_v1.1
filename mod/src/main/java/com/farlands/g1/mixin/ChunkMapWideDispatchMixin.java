package com.farlands.g1.mixin;

import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.y.WideDispatch;
import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gate-A wide-centre lookup for {@code ChunkMap} (P2b, test path only).
 *
 * <p>While {@link WideChunkPos} centre is registered, lookups for packed keys
 * within {@link #RADIUS} of the centre's int view are re-interpreted as wide
 * chunk coordinates ({@code centre + offset}) and served from a wide-keyed
 * holder table. Everything else falls through to vanilla.</p>
 *
 * <p>This is deliberately temporary: gate B replaces vanilla's packed maps
 * instead of overlaying them.</p>
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapWideDispatchMixin implements WideDispatch {

    @Unique
    private static final int RADIUS = 12;

    @Shadow @Final private ServerLevel level;
    @Shadow @Final private ThreadedLevelLightEngine lightEngine;

    @Unique
    private final Map<WideChunkPos, ChunkHolder> farlands$wideHolders = new ConcurrentHashMap<>();

    @Unique
    private volatile WideChunkPos farlands$wideCentre;

    @Override
    public void farlands$beginWide(WideChunkPos center) {
        this.farlands$wideCentre = center;
    }

    @Override
    public void farlands$endWide() {
        this.farlands$wideCentre = null;
    }

    @Override
    public ChunkHolder farlands$wideHolder(WideChunkPos key) {
        return this.farlands$wideHolders.get(key);
    }

    @Inject(method = "getUpdatingChunkIfPresent", at = @At("HEAD"), cancellable = true)
    private void farlands$wideLookup(long packed, CallbackInfoReturnable<ChunkHolder> cir) {
        WideChunkPos key = farlands$wideKey(packed);
        if (key != null) {
            cir.setReturnValue(farlands$holder(key));
        }
    }

    /**
     * The vanilla task cache calls {@code acquireGeneration} eagerly for every
     * cell while building {@code StaticCache2D}; without this hook the far cells
     * resolve to null and the task throws before it starts.
     */
    @Inject(method = "acquireGeneration", at = @At("HEAD"), cancellable = true)
    private void farlands$wideAcquire(long packed,
            CallbackInfoReturnable<GenerationChunkHolder> cir) {
        WideChunkPos key = farlands$wideKey(packed);
        if (key != null) {
            ChunkHolder holder = farlands$holder(key);
            holder.increaseGenerationRefCount();
            cir.setReturnValue(holder);
        }
    }

    @Unique
    private WideChunkPos farlands$wideKey(long packed) {
        WideChunkPos center = this.farlands$wideCentre;
        if (center == null) {
            return null;
        }
        int nx = ChunkPos.getX(packed);
        int nz = ChunkPos.getZ(packed);
        long dx = (long) nx - (int) WideChunkPos.x(center);
        long dz = (long) nz - (int) WideChunkPos.z(center);
        if (Math.abs(dx) > RADIUS || Math.abs(dz) > RADIUS) {
            return null; // unrelated vanilla chunk
        }
        return center.neighbor(dx, dz);
    }

    @Unique
    private ChunkHolder farlands$holder(WideChunkPos key) {
        return this.farlands$wideHolders.computeIfAbsent(key, k -> {
            ChunkPos pos = WideIdentity.chunkPos(WideChunkPos.x(k), WideChunkPos.z(k));
            return new ChunkHolder(pos, ChunkLevel.byStatus(ChunkStatus.FULL), this.level,
                this.lightEngine,
                (p, supplier, a, b) -> { /* no ticket bookkeeping on the test path */ },
                (ChunkMap) (Object) this);
        });
    }
}
