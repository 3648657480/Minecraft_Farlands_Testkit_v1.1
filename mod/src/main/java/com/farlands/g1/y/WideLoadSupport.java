package com.farlands.g1.y;

import net.minecraft.world.level.ChunkPos;

/** Duck interface on {@code ChunkMap}: does a sidecar exist for this chunk? */
public interface WideLoadSupport {

    boolean farlands$hasSidecar(ChunkPos pos);
}
