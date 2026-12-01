package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.mojang.logging.LogUtils;
import com.scalarwide.mc.WideChunkPos;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;

/** The boundary between frame-local chunk identities and persistent columns. */
public final class FrameChunkStorage {
    public static final boolean CHECK =
            Boolean.parseBoolean(System.getProperty("farlands.frame.storage.check", "true"));

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long REGION_LIMIT = 1L << 27;
    private static long regionWrites;
    private static long sidecarWrites;

    private FrameChunkStorage() {}

    public static boolean usesRegion(AbsoluteChunk absolute) {
        return absolute.x() >= -REGION_LIMIT && absolute.x() <= REGION_LIMIT
                && absolute.z() >= -REGION_LIMIT && absolute.z() <= REGION_LIMIT;
    }

    public static CompoundTag toRegionTag(CompoundTag tag, AbsoluteChunk absolute) {
        tag.putInt("xPos", Math.toIntExact(absolute.x()));
        tag.putInt("zPos", Math.toIntExact(absolute.z()));
        return tag;
    }

    public static CompoundTag toLocalTag(CompoundTag tag, AbsoluteChunk absolute, ChunkPos local) {
        verifyLocation(tag, absolute, local);
        tag.putInt("xPos", local.x());
        tag.putInt("zPos", local.z());
        return tag;
    }

    public static void verifyLocation(CompoundTag tag, AbsoluteChunk absolute, ChunkPos local) {
        if (!tag.getLong("xPos").equals(Optional.of(absolute.x()))
                || !tag.getLong("zPos").equals(Optional.of(absolute.z()))) {
            throw new IllegalStateException("[Frame] storage location mismatch absolute=" + absolute
                    + " local=" + local + " storedX=" + tag.get("xPos") + " storedZ=" + tag.get("zPos"));
        }
    }

    public static Optional<CompoundTag> readSidecar(FarSectionStore store, AbsoluteChunk absolute) throws IOException {
        var bytes = store.loadChunk(WideChunkPos.of(absolute.x(), absolute.z()));
        if (bytes.isEmpty()) {
            return Optional.empty();
        }
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes.get()))) {
            return Optional.of(NbtIo.read(input));
        }
    }

    public static void writeSidecar(FarSectionStore store, AbsoluteChunk absolute, CompoundTag tag) throws IOException {
        var key = WideChunkPos.of(absolute.x(), absolute.z());
        tag.putLong("xPos", absolute.x());
        tag.putLong("zPos", absolute.z());
        byte[] bytes = nbtBytes(tag);
        store.saveChunk(key, bytes);
        if (CHECK) {
            verifyWrite(absolute, false, bytes, store.loadChunk(key).orElse(null));
        }
    }

    public static byte[] nbtBytes(CompoundTag tag) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(buffer)) {
            NbtIo.write(tag, output);
        }
        return buffer.toByteArray();
    }

    public static synchronized void verifyWrite(AbsoluteChunk absolute, boolean region,
            byte[] expected, byte[] actual) throws IOException {
        int difference = actual == null ? 0 : Arrays.mismatch(expected, actual);
        if (difference != -1) {
            throw new IOException("[Frame] storage mismatch backend=" + (region ? "region" : "sidecar")
                    + " absolute=" + absolute + " expectedBytes=" + expected.length
                    + " actualBytes=" + (actual == null ? "missing" : actual.length)
                    + " firstDifference=" + difference);
        }
        if (region) {
            regionWrites++;
        } else {
            sidecarWrites++;
        }
        long written = regionWrites + sidecarWrites;
        if (written % 100 == 0) {
            LOGGER.info("[Frame] storage ok n={} written={} region={} sidecar={}",
                    written, written, regionWrites, sidecarWrites);
        }
    }
}
