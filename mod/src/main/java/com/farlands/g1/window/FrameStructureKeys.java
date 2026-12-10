package com.farlands.g1.window;

import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import java.math.BigInteger;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.storage.ChunkScanAccess;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Structure references use the same packed absolute column on disk and in memory. */
public final class FrameStructureKeys {
    public interface StartAccess {
        AbsoluteChunk farlands$absoluteStart();
        void farlands$setAbsoluteStart(AbsoluteChunk column);
    }

    public interface StorageAccess {
        CompletableFuture<Void> farlands$scanStructureChunk(ChunkScanAccess scanner, AbsoluteChunk absolute,
                StreamTagVisitor visitor);
    }

    private FrameStructureKeys() {}

    public static FrameCoordinates frame(LevelAccessor level) {
        if (level instanceof WorldGenRegion region) {
            return FrameCoordinates.of(region.getLevel());
        }
        return level instanceof ServerLevel server ? FrameCoordinates.of(server) : FrameCoordinates.IDENTITY;
    }

    public static ChunkPos absolutePosition(FrameCoordinates frame, ChunkPos local) {
        if (frame.isIdentity()) {
            return local;
        }
        var absolute = frame.absoluteChunk(local.x(), local.z());
        // Vanilla's structure references and presence cache pack two signed int axes.
        return new ChunkPos(LocalFrame.absoluteIntNarrow(absolute.x(), "structure chunk X"),
                LocalFrame.absoluteIntNarrow(absolute.z(), "structure chunk Z"));
    }

    public static long absoluteReference(FrameCoordinates frame, long localKey) {
        return frame.isIdentity() ? localKey : absolutePosition(frame, ChunkPos.unpack(localKey)).pack();
    }

    public static ChunkPos localReference(FrameCoordinates frame, long absoluteKey) {
        ChunkPos absolute = ChunkPos.unpack(absoluteKey);
        return frame.isIdentity() ? absolute : new ChunkPos(frame.localChunkX(BigInteger.valueOf(absolute.x())),
                frame.localChunkZ(BigInteger.valueOf(absolute.z())));
    }

    public static void bindStart(StructureStart start, FrameCoordinates frame, ChunkPos owner) {
        if (start != null && start.isValid()) {
            // Keep the absolute key for a later switch out of the zero frame.
            var absolute = frame.isIdentity() ? new AbsoluteChunk(owner.x(), owner.z())
                    : frame.absoluteChunk(owner.x(), owner.z());
            ((StartAccess) (Object) start).farlands$setAbsoluteStart(absolute);
        }
    }

    public static AbsoluteChunk checkStart(StructureStart start, FrameCoordinates frame, ChunkPos owner) {
        var expected = frame.absoluteChunk(owner.x(), owner.z());
        var stored = ((StartAccess) (Object) start).farlands$absoluteStart();
        ChunkPos localStart = start.getChunkPos();
        if (!expected.equals(stored) || !owner.equals(localStart)) {
            throw new IllegalStateException("[Frame] structure column mismatch absolute=" + expected
                    + " stored=" + stored + " localOwner=" + owner + " localStart=" + localStart);
        }
        return stored;
    }
}
