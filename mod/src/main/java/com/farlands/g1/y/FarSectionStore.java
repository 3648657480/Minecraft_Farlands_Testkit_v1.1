package com.farlands.g1.y;

import com.farlands.g1.util.WideIdentity;
import com.scalarwide.mc.integer.WideChunkPos;
import com.scalarwide.mc.integer.WideSectionKey2560;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Section sidecar storage (G1.1 format, magic {@code G1S1}).
 *
 * <p>Each section is keyed by its absolute {@link WideSectionKey2560}
 * (X/Y/Z BigInteger), and the chunk file is named by a hash of the wide
 * ChunkPos so far coordinates do not exceed path limits. The section window is
 * still an int view; the sidecar only carries sections outside the dimension
 * band (the vanilla NBT carries the in-band ones and the saved band).</p>
 *
 * <p>No migration: worlds saved by the transitional G2-derived format
 * ({@code G2S2}) are not read; old worlds are discarded by policy.</p>
 */
public final class FarSectionStore {

    private static final int MAGIC = 0x47315331; // "G1S1" (2560 section keys)
    private static final int VERSION = 1;
    /** Only chunks whose window is outside the dimension band need a sidecar. */
    private static final long FAR_SECTION = 1_000_000L;
    private static final int MAX_BIGINT_BYTES = 512;

    private FarSectionStore() {
    }

    private static Path dir(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("farlands_sections");
    }

    /** v2: content-addressed by wide coordinates; safe at any section magnitude. */
    private static Path file(ServerLevel level, WideChunkPos pos) {
        return dir(level).resolve(sha256(pos.x().toString() + ":" + pos.z().toString())
            + ".g1s");
    }

    public static void save(ServerLevel level, ChunkAccess chunk) {
        if (!WideIdentity.available()) {
            return; // farlands.wide2560 patch set absent
        }
        if (!Boolean.parseBoolean(System.getProperty("farlands.farsex.save", "true"))) {
            return; // read-only verification run: do not overwrite the fixture
        }
        if (!(chunk instanceof WindowedChunk windowed)
            || !Boolean.getBoolean("farlands.y.window")) {
            return;
        }
        int min = windowed.farlands$windowMinSectionY();
        int max = windowed.farlands$windowMaxSectionY();
        if (Math.abs((long) min) < FAR_SECTION && Math.abs((long) max) < FAR_SECTION) {
            return; // dimension-band chunk: vanilla save is correct
        }
        Map<WideSectionKey2560, LevelChunkSection> all = windowed.farlands$allSections();
        List<Map.Entry<WideSectionKey2560, LevelChunkSection>> entries = new ArrayList<>();
        for (Map.Entry<WideSectionKey2560, LevelChunkSection> entry : all.entrySet()) {
            if (entry.getValue() != null) {
                entries.add(entry);
            }
        }
        if (entries.isEmpty()) {
            return;
        }
        WideChunkPos wide = WideIdentity.widePos(chunk.getPos());
        Path out = file(level, wide);
        try {
            Files.createDirectories(out.getParent());
            try (DataOutputStream data = new DataOutputStream(
                new GZIPOutputStream(Files.newOutputStream(out)))) {
                data.writeInt(MAGIC);
                data.writeInt(VERSION);
                writeBigInteger(data, wide.x().toBigInteger());
                writeBigInteger(data, wide.z().toBigInteger());
                data.writeInt(min);
                data.writeInt(entries.size());
                for (Map.Entry<WideSectionKey2560, LevelChunkSection> entry : entries) {
                    WideSectionKey2560 key = entry.getKey();
                    writeBigInteger(data, key.x().toBigInteger());
                    writeBigInteger(data, key.y().toBigInteger());
                    writeBigInteger(data, key.z().toBigInteger());
                    FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
                    entry.getValue().write(buffer);
                    byte[] bytes = ByteBufUtil.getBytes(buffer);
                    data.writeInt(bytes.length);
                    data.write(bytes);
                }
            }
            if (Boolean.getBoolean("farlands.y.diag")) {
                System.out.println("[FARSEC] saved pos=" + wide + " min=" + min
                    + " sections=" + entries.size() + " bytes=" + Files.size(out));
                System.out.flush();
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("[FARSEC] save failed pos=" + wide + ": " + e);
            System.out.flush();
        }
    }

    public static void load(ServerLevel level, ChunkPos pos, ChunkAccess chunk) {
        if (!WideIdentity.available()) {
            return; // farlands.wide2560 patch set absent
        }
        if (!(chunk instanceof WindowedChunk windowed)
            || !Boolean.getBoolean("farlands.y.window")) {
            return;
        }
        // The sidecar is the band authority: 26.3 writes the chunk NBT yPos from
        // the dimension accessor (verified with javap -c), so the window start is
        // not recoverable from vanilla NBT. If there is a sidecar for this chunk,
        // restore its sections and move the window to the saved start; if not,
        // the chunk is an ordinary dimension-band chunk.
        WideChunkPos wide = WideIdentity.widePos(pos);
        Path in = file(level, wide);
        if (!Files.isRegularFile(in)) {
            return;
        }
        try (DataInputStream data = new DataInputStream(
            new GZIPInputStream(Files.newInputStream(in)))) {
            int magic = data.readInt();
            int version = data.readInt();
            if (magic == MAGIC && version == VERSION) {
                loadSections(level, windowed, wide, data);
            } else {
                System.out.println("[FARSEC] ignoring sidecar pos=" + wide
                    + " magic=" + Integer.toHexString(magic) + " version=" + version);
                System.out.flush();
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("[FARSEC] load failed pos=" + wide + ": " + e);
            System.out.flush();
        }
    }

    private static void loadSections(ServerLevel level, WindowedChunk windowed, WideChunkPos expected,
        DataInputStream data) throws IOException {
        BigInteger chunkX = readBigInteger(data);
        BigInteger chunkZ = readBigInteger(data);
        int min = data.readInt();
        int count = data.readInt();
        boolean coordsMatch = expected.x().toBigInteger().equals(chunkX)
            && expected.z().toBigInteger().equals(chunkZ);
        int restored = 0;
        for (int i = 0; i < count; i++) {
            BigInteger x = readBigInteger(data);
            BigInteger y = readBigInteger(data);
            BigInteger z = readBigInteger(data);
            int len = data.readInt();
            byte[] bytes = new byte[len];
            data.readFully(bytes);
            LevelChunkSection section = new LevelChunkSection(level.palettedContainerFactory());
            section.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes)));
            windowed.farlands$putSection(y.longValueExact(), section);
            restored++;
        }
        // The sidecar carries the band the chunk was saved with; restoring it is
        // the only way to recover a far window (vanilla NBT normalizes yPos to
        // the dimension band on read).
        windowed.farlands$moveWindowToStart(min);
        if (Boolean.getBoolean("farlands.y.diag")) {
            System.out.println("[FARSEC] loaded pos=" + expected + " coordsMatch="
                + coordsMatch + " min=" + min + " sections=" + restored + " band="
                + windowed.farlands$windowMinSectionY() + ".."
                + windowed.farlands$windowMaxSectionY());
            System.out.flush();
        }
    }

    private static void writeBigInteger(DataOutputStream out, BigInteger value)
        throws IOException {
        byte[] bytes = value.toByteArray();
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static BigInteger readBigInteger(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len <= 0 || len > MAX_BIGINT_BYTES) {
            throw new IOException("invalid BigInteger length " + len);
        }
        byte[] bytes = new byte[len];
        in.readFully(bytes);
        return new BigInteger(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}


