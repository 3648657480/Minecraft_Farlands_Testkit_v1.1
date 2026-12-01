package com.farlands.g1.window.storage;

import com.scalarwide.mc.WideChunkPos;
import com.scalarwide.mc.WideSectionKey2560;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * G2 section sidecars. The caller supplies the storage root and chooses when
 * to persist a chunk. Payloads are serialized section bytes in the G2 format.
 */
public final class FarSectionStore {
    private static final int MAGIC = 0x47325331; // G2S1
    private static final int MAGIC2 = 0x47325332; // G2S2
    private static final int VERSION = 1;
    private static final int VERSION2 = 2;
    private static final int MAX_BIGINT_BYTES = 512;

    public record StoredChunk(int minSectionY, Map<WideSectionKey2560, byte[]> sections) {}

    private final Path directory;

    public FarSectionStore(Path storageRoot) {
        directory = storageRoot.resolve("farlands_sections");
    }

    /** SHA-256 of the UTF-8 decimal pair x:z, as in G2. */
    public Path file(WideChunkPos pos) {
        String pair = pos.x().toBigInteger() + ":" + pos.z().toBigInteger();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(pair.getBytes(StandardCharsets.UTF_8));
            return directory.resolve(HexFormat.of().formatHex(digest) + ".g2s");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public void save(WideChunkPos pos, int minSectionY,
                     Map<WideSectionKey2560, byte[]> sections) throws IOException {
        Map<WideSectionKey2560, byte[]> entries = new LinkedHashMap<>();
        sections.forEach((key, bytes) -> {
            if (bytes != null) {
                entries.put(key, bytes);
            }
        });
        if (entries.isEmpty()) {
            return;
        }

        Path out = file(pos);
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "section-", ".tmp");
        try {
            try (DataOutputStream data = new DataOutputStream(
                new GZIPOutputStream(Files.newOutputStream(temp)))) {
                data.writeInt(MAGIC2);
                data.writeInt(VERSION2);
                writeBigInteger(data, pos.x().toBigInteger());
                writeBigInteger(data, pos.z().toBigInteger());
                data.writeInt(minSectionY);
                data.writeInt(entries.size());
                for (var entry : entries.entrySet()) {
                    WideSectionKey2560 key = entry.getKey();
                    writeBigInteger(data, key.x().toBigInteger());
                    writeBigInteger(data, key.y().toBigInteger());
                    writeBigInteger(data, key.z().toBigInteger());
                    byte[] bytes = entry.getValue();
                    data.writeInt(bytes.length);
                    data.write(bytes);
                }
            }
            Files.move(temp, out, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public Optional<StoredChunk> load(WideChunkPos pos) throws IOException {
        BigInteger chunkX = pos.x().toBigInteger();
        BigInteger chunkZ = pos.z().toBigInteger();
        Path in = file(pos);
        if (Files.notExists(in)) {
            if (chunkX.bitLength() > 63 || chunkZ.bitLength() > 63) {
                return Optional.empty();
            }
            in = directory.resolve(chunkX + "_" + chunkZ + ".g2s");
            if (Files.notExists(in)) {
                return Optional.empty();
            }
        }

        try (DataInputStream data = new DataInputStream(
            new GZIPInputStream(Files.newInputStream(in)))) {
            int magic = data.readInt();
            int version = data.readInt();
            boolean v2 = magic == MAGIC2 && version == VERSION2;
            if (v2) {
                BigInteger storedX = readBigInteger(data);
                BigInteger storedZ = readBigInteger(data);
                if (!chunkX.equals(storedX) || !chunkZ.equals(storedZ)) {
                    throw new IOException("Sidecar identity (" + storedX + ", " + storedZ
                        + ") does not match requested " + pos + " in " + in);
                }
            } else if (magic != MAGIC || version != VERSION) {
                throw new IOException("Unknown section sidecar format: magic="
                    + Integer.toHexString(magic) + ", version=" + version + " in " + in);
            }

            int min = data.readInt();
            int count = data.readInt();
            if (count < 0) {
                throw new IOException("Invalid section count " + count + " in " + in);
            }
            Map<WideSectionKey2560, byte[]> sections = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                BigInteger x = v2 ? readBigInteger(data) : chunkX;
                BigInteger y = v2 ? readBigInteger(data) : BigInteger.valueOf(data.readInt());
                BigInteger z = v2 ? readBigInteger(data) : chunkZ;
                WideSectionKey2560 key;
                try {
                    key = WideSectionKey2560.of(x, y, z);
                } catch (IllegalArgumentException e) {
                    throw new IOException("Section key out of range: (" + x + ", " + y + ", " + z
                        + ") in " + in, e);
                }
                int len = data.readInt();
                if (len < 0) {
                    throw new IOException("Invalid section length " + len + " for " + key);
                }
                byte[] bytes = data.readNBytes(len);
                if (bytes.length != len) {
                    throw new EOFException("Truncated section " + key + " in " + in);
                }
                sections.put(key, bytes);
            }
            if (data.read() != -1) {
                throw new IOException("Unexpected data after section entries in " + in);
            }
            return Optional.of(new StoredChunk(min, Map.copyOf(sections)));
        }
    }

    private static void writeBigInteger(DataOutputStream out, BigInteger value) throws IOException {
        byte[] bytes = value.toByteArray();
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static BigInteger readBigInteger(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len <= 0 || len > MAX_BIGINT_BYTES) {
            throw new IOException("Invalid BigInteger length " + len);
        }
        byte[] bytes = new byte[len];
        in.readFully(bytes);
        return new BigInteger(bytes);
    }
}
