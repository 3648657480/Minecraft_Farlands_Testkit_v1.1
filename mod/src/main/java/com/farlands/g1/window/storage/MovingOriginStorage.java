package com.farlands.g1.window.storage;

import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;

/** Per-level tracked origin state, accessed on the server thread. */
public final class MovingOriginStorage {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Address ZERO = new Address(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO);

    private final Path originFile;
    private Address origin = ZERO;
    private Address writtenOrigin;

    public MovingOriginStorage(Path directory) {
        originFile = directory.resolve("farlands-origin.txt");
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
}
