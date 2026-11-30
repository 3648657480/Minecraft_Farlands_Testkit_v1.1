package com.farlands.g1.window.storage;

import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import com.scalarwide.mc.WideChunkPos;
import com.scalarwide.mc.WideSectionKey2560;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.slf4j.Logger;

/** Per-level sidecar state, accessed on the server thread at the save snapshot boundary. */
public final class MovingOriginStorage {
    public interface Access {
        MovingOriginStorage farlands$movingOriginStorage();
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean STORE_CHUNKS =
            Boolean.parseBoolean(System.getProperty("farlands.movingOrigin.store", "true"));
    private static final Address ZERO = new Address(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO);

    private final Path originFile;
    private final FarSectionStore store;
    private final Set<WideChunkPos> logged = new HashSet<>();
    private Address origin = ZERO;
    private Address writtenOrigin;

    public MovingOriginStorage(Path directory) {
        originFile = directory.resolve("farlands-origin.txt");
        store = new FarSectionStore(directory);
        try {
            String[] coordinates = Files.readString(originFile).strip().split("\s+");
            if (coordinates.length != 3) {
                throw new IOException("Expected three section coordinates");
            }
            origin = new Address(new BigInteger(coordinates[0]), new BigInteger(coordinates[1]),
                    new BigInteger(coordinates[2]));
            writtenOrigin = origin;
        } catch (NoSuchFileException ignored) {
            // A new level starts at zero.
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[FarStore] read origin failed path={}", originFile, e);
            // Preserve the unreadable file until the level commits a different origin.
            writtenOrigin = ZERO;
        }
        LOGGER.info("[FarStore] origin path={} section={}", originFile, origin);
    }

    public void setOrigin(Address section) {
        origin = section;
    }

    public void saveOrigin() {
        if (origin.equals(writtenOrigin)) {
            return;
        }
        try {
            Path directory = originFile.getParent();
            Files.createDirectories(directory);
            Path temp = Files.createTempFile(directory, "farlands-origin-", ".tmp");
            try {
                Files.writeString(temp, origin.x() + " " + origin.y() + " " + origin.z() + "\n");
                Files.move(temp, originFile, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                writtenOrigin = origin;
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[FarStore] save origin failed path={}", originFile, e);
        }
    }

    public void saveChunk(SerializableChunkData snapshot) {
        if (!STORE_CHUNKS) {
            return;
        }
        var absolute = snapshot.chunkPos();
        Address frame = origin;
        try {
            // Vanilla snapshots still carry absolute columns. Project into the captured frame.
            var localX = BigInteger.valueOf(WideIdentity.chunkX(absolute)).subtract(frame.x());
            var localZ = BigInteger.valueOf(WideIdentity.chunkZ(absolute)).subtract(frame.z());
            var permanent = PermanentChunkAddress.fromLocal(frame, localX, localZ);
            var x = permanent.x().toBigInteger();
            var z = permanent.z().toBigInteger();
            var factory = snapshot.containerFactory();
            Map<WideSectionKey2560, byte[]> sections = new LinkedHashMap<>();
            long bytes = 0;
            for (var section : snapshot.sectionData()) {
                CompoundTag tag = new CompoundTag();
                var chunkSection = section.chunkSection();
                if (chunkSection != null) {
                    tag.put("block_states", factory.blockStatesContainerCodec()
                            .encodeStart(NbtOps.INSTANCE, chunkSection.getStates()).getOrThrow());
                    tag.put("biomes", factory.biomeContainerCodec()
                            .encodeStart(NbtOps.INSTANCE, chunkSection.getBiomes()).getOrThrow());
                }
                if (section.blockLight() != null) {
                    tag.putByteArray("BlockLight", section.blockLight().getData());
                }
                if (section.skyLight() != null) {
                    tag.putByteArray("SkyLight", section.skyLight().getData());
                }
                if (tag.isEmpty()) {
                    continue;
                }
                // The G2S2 container carries the full permanent Y. Payload is 26.3 section NBT.
                tag.putInt("Y", section.y());
                var buffer = new ByteArrayOutputStream();
                try (var output = new DataOutputStream(buffer)) {
                    NbtIo.write(tag, output);
                }
                byte[] payload = buffer.toByteArray();
                var y = BigInteger.valueOf(section.y());
                sections.put(WideSectionKey2560.of(x, y, z), payload);
                bytes += payload.length;
            }
            if (!sections.isEmpty()) {
                store.save(permanent, snapshot.minSectionY(), sections);
                if (logged.add(permanent)) {
                    LOGGER.info("[FarStore] save localChunk=({},{}) permanent=({},{}) bytes={}",
                            localX, localZ, x, z, bytes);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[FarStore] save chunk={} failed path={}", absolute, originFile.getParent(), e);
        }
    }
}
