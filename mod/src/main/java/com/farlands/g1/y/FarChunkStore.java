package com.farlands.g1.y;

import com.farlands.g1.util.WideIdentity;
import com.scalarwide.mc.integer.WideChunkPos;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Whole-chunk sidecar for wide X/Z chunks (P2b gate B, format {@code G1C1}).
 *
 * <p>Vanilla region storage cannot key a wide chunk, so far chunks are written
 * to a wide-coordinate-addressed file instead and restored before the vanilla
 * load path runs. Only block-state sections are carried (no entities, ticks or
 * structures yet); the restored chunk is a FULL proto chunk.</p>
 */
public final class FarChunkStore {

    private static final int MAGIC = 0x47314331; // "G1C1"
    private static final int VERSION = 1;
    private static final int MAX_FILE_BYTES = 8 * 1024 * 1024;

    private FarChunkStore() {
    }

    private static Path dir(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("farlands_chunks");
    }

    private static Path file(ServerLevel level, WideChunkPos pos) {
        return dir(level).resolve(sha256(pos.x().toString() + ":" + pos.z().toString()) + ".g1c");
    }

    public static boolean exists(ServerLevel level, ChunkPos pos) {
        if (!WideIdentity.available()) {
            return false;
        }
        return Files.isRegularFile(file(level, WideIdentity.widePos(pos)));
    }

    public static void save(ServerLevel level, ChunkAccess chunk) {
        WideChunkPos wide = WideIdentity.widePos(chunk.getPos());
        Path out = file(level, wide);
        try {
            Files.createDirectories(out.getParent());
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            int count = 0;
            try (DataOutputStream data = new DataOutputStream(new GZIPOutputStream(bytes))) {
                data.writeInt(MAGIC);
                data.writeInt(VERSION);
                writeBigInteger(data, wide.x().toBigInteger());
                writeBigInteger(data, wide.z().toBigInteger());
                int minSection = level.getMinSectionY();
                for (int i = 0; i < chunk.getSectionsCount(); i++) {
                    LevelChunkSection section = chunk.getSection(i);
                    if (section != null && !section.hasOnlyAir()) {
                        count++;
                    }
                }
                data.writeInt(count);
                for (int i = 0; i < chunk.getSectionsCount(); i++) {
                    LevelChunkSection section = chunk.getSection(i);
                    if (section == null || section.hasOnlyAir()) {
                        continue;
                    }
                    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                    section.write(buf);
                    byte[] payload = new byte[buf.readableBytes()];
                    buf.readBytes(payload);
                    data.writeInt(minSection + i);
                    data.writeInt(payload.length);
                    data.write(payload);
                }
            }
            byte[] all = bytes.toByteArray();
            if (all.length > MAX_FILE_BYTES) {
                System.out.println("[FARC] refusing oversized sidecar " + out + " bytes=" + all.length);
                System.out.flush();
                return;
            }
            Files.write(out, all);
            System.out.println("[FARC] saved " + wide + " sections=" + count + " bytes=" + all.length);
            System.out.flush();
        } catch (IOException e) {
            System.out.println("[FARC] save failed " + wide + ": " + e);
            System.out.flush();
        }
    }

    public static ChunkAccess load(ServerLevel level, ChunkPos pos) {
        WideChunkPos wide = WideIdentity.widePos(pos);
        Path in = file(level, wide);
        ProtoChunk proto = null;
        try (DataInputStream data = new DataInputStream(
                new GZIPInputStream(Files.newInputStream(in)))) {
            int magic = data.readInt();
            int version = data.readInt();
            BigInteger x = readBigInteger(data);
            BigInteger z = readBigInteger(data);
            // The caller may hold an int-view ChunkPos decoded from the synthetic
            // key; rebuild the authoritative wide pos from the sidecar so the
            // restored chunk matches the wide request exactly.
            ChunkPos widePos = WideIdentity.chunkPos(x.longValue(), z.longValue());
            proto = new ProtoChunk(widePos, UpgradeData.EMPTY, level,
                level.palettedContainerFactory(), null);
            int count = data.readInt();
            boolean same = wide.x().toBigInteger().equals(x) && wide.z().toBigInteger().equals(z);
            int minSection = level.getMinSectionY();
            for (int n = 0; n < count; n++) {
                int sectionY = data.readInt();
                int len = data.readInt();
                byte[] payload = new byte[len];
                data.readFully(payload);
                LevelChunkSection section = new LevelChunkSection(level.palettedContainerFactory());
                section.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(payload)));
                int index = sectionY - minSection;
                if (index >= 0 && index < proto.getSections().length) {
                    proto.getSections()[index] = section;
                }
            }
            proto.setPersistedStatus(ChunkStatus.FULL);
            System.out.println("[FARC] loaded " + wide + " coordsMatch=" + same
                + " sections=" + count + " magic=" + Integer.toHexString(magic)
                + " version=" + version);
            System.out.flush();
        } catch (IOException | RuntimeException e) {
            System.out.println("[FARC] load failed " + wide + ": " + e);
            System.out.flush();
        }
        return proto;
    }

    /** In-process round-trip check: returns mismatching section indexes. */
    public static java.util.List<Integer> roundTripMismatches(ServerLevel level, ChunkAccess chunk) {
        java.util.List<Integer> bad = new java.util.ArrayList<>();
        int minSection = level.getMinSectionY();
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            LevelChunkSection section = chunk.getSection(i);
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            section.write(buf);
            byte[] payload = new byte[buf.readableBytes()];
            buf.readBytes(payload);
            LevelChunkSection copy = new LevelChunkSection(level.palettedContainerFactory());
            copy.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(payload)));
            long a = 0xcbf29ce484222325L;
            long b = 0xcbf29ce484222325L;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        a = (a ^ section.getBlockState(x, y, z).toString().hashCode()) * 0x100000001b3L;
                        b = (b ^ copy.getBlockState(x, y, z).toString().hashCode()) * 0x100000001b3L;
                    }
                }
            }
            if (a != b) {
                bad.add(minSection + i);
            }
        }
        return bad;
    }
    /**
     * Gate B2: overwrite a generated chunk's sections with the persisted
     * sidecar. Called at the FULL step so surface/features may have run on the
     * chunk, but the persisted blocks win.
     */
    public static void applyTo(ServerLevel level, ChunkAccess target) {
        if (!exists(level, target.getPos())) {
            return;
        }
        ChunkAccess source = load(level, target.getPos());
        if (source == null) {
            return;
        }
        int minSection = level.getMinSectionY();
        int applied = 0;
        for (int i = 0; i < source.getSections().length && i < target.getSections().length; i++) {
            LevelChunkSection section = source.getSection(i);
            if (section != null && !section.hasOnlyAir()) {
                target.getSections()[i] = section;
                applied++;
            }
        }
        System.out.println("[FARC] applied to " + target.getPos() + " sections=" + applied
            + " minSection=" + minSection);
        System.out.flush();
    }

    /** Raw sidecar bytes (for the custom payload transport). */
    public static byte[] rawBytes(ServerLevel level, ChunkPos pos) {
        Path in = file(level, WideIdentity.widePos(pos));
        try {
            return Files.isRegularFile(in) ? Files.readAllBytes(in) : null;
        } catch (IOException e) {
            System.out.println("[FARC] raw read failed " + in + ": " + e);
            System.out.flush();
            return null;
        }
    }
    private static void writeBigInteger(DataOutputStream data, BigInteger value) throws IOException {
        byte[] bytes = value.toByteArray();
        data.writeInt(bytes.length);
        data.write(bytes);
    }

    private static BigInteger readBigInteger(DataInputStream data) throws IOException {
        int len = data.readInt();
        if (len < 0 || len > 1024) {
            throw new IOException("bad wide coordinate length " + len);
        }
        byte[] bytes = new byte[len];
        data.readFully(bytes);
        return new BigInteger(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
