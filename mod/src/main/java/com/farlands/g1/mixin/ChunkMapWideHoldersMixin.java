package com.farlands.g1.mixin;

import com.farlands.g1.y.WideHolderMap;
import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Adds a wide-keyed holder table to {@code ChunkMap} (P2b identity layer).
 *
 * <p>Vanilla's three holder maps stay keyed by {@code ChunkPos.pack()}; this
 * table is additive and only used by the opt-in P2b test path. It exists to
 * prove (and later drive) generation at wide X/Z without aliasing onto the
 * packed-int key.</p>
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapWideHoldersMixin implements WideHolderMap {

    @Unique
    private final Map<WideChunkPos, GenerationChunkHolder> farlands$wideHolders =
        new ConcurrentHashMap<>();

    @Override
    public GenerationChunkHolder farlands$putWide(WideChunkPos key, GenerationChunkHolder holder) {
        return this.farlands$wideHolders.put(key, holder);
    }

    @Override
    public GenerationChunkHolder farlands$getWide(WideChunkPos key) {
        return this.farlands$wideHolders.get(key);
    }

    @Override
    public int farlands$wideCount() {
        return this.farlands$wideHolders.size();
    }
}
