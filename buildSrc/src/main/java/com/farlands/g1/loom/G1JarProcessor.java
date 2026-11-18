package com.farlands.g1.loom;

import com.farlands.g1.patch.FarLandsPatcher;
import net.fabricmc.loom.api.processor.MinecraftJarProcessor;
import net.fabricmc.loom.api.processor.ProcessorContext;
import net.fabricmc.loom.api.processor.SpecContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Loom build-time processor: applies the FarLands patch set to the Minecraft
 * jar while Loom prepares it, so development runs and mod compilation use the
 * patched game automatically.
 *
 * <p>Register with:</p>
 * <pre>
 * loom {
 *     addMinecraftJarProcessor(com.farlands.g1.loom.G1JarProcessor)
 * }
 * </pre>
 */
public class G1JarProcessor implements MinecraftJarProcessor<G1JarProcessor.Spec> {

    /**
     * Cache key: Loom re-processes the Minecraft jar only when this spec
     * changes, so the patch flags must be part of it. An empty spec made
     * dev runs reuse a stale jar across different -Dfarlands.* flags.
     */
    public static final class Spec implements MinecraftJarProcessor.Spec {

        private final boolean wide;
        private final boolean continuity;
        private final boolean epoch;
        private final boolean unlock;
        private final boolean noiseDouble;
        private final boolean wide2560;
        private final boolean clientPatches;
        private final int patchRevision;

        public Spec(boolean wide, boolean continuity, boolean epoch, boolean unlock,
                boolean noiseDouble, boolean wide2560, boolean clientPatches, int patchRevision) {
            this.wide = wide;
            this.continuity = continuity;
            this.epoch = epoch;
            this.unlock = unlock;
            this.noiseDouble = noiseDouble;
            this.wide2560 = wide2560;
            this.clientPatches = clientPatches;
            this.patchRevision = patchRevision;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Spec s)) {
                return false;
            }
            return wide == s.wide && continuity == s.continuity && epoch == s.epoch
                && unlock == s.unlock && noiseDouble == s.noiseDouble
                && wide2560 == s.wide2560
                && clientPatches == s.clientPatches
                && patchRevision == s.patchRevision;
        }

        @Override
        public int hashCode() {
            return ((wide ? 1 : 0) | (continuity ? 2 : 0) | (epoch ? 4 : 0) | (unlock ? 8 : 0)
                | (noiseDouble ? 16 : 0) | (wide2560 ? 64 : 0) | (clientPatches ? 32 : 0))
                * 31 + patchRevision;
        }

        @Override
        public String toString() {
            return "wide=" + wide + " continuity=" + continuity + " epoch=" + epoch
                + " unlock=" + unlock + " noise_double=" + noiseDouble
                + " wide2560=" + wide2560
                + " client_patches=" + clientPatches
                + " patchRevision=" + patchRevision;
        }
    }

    @Override
    public String getName() {
        return "farlands-g1";
    }

    @Override
    public Spec buildSpec(SpecContext context) {
        return new Spec(
            Boolean.getBoolean("farlands.wide"),
            Boolean.getBoolean("farlands.continuity"),
            Boolean.getBoolean("farlands.epoch"),
            FarLandsPatcher.unlockEnabled(),
            FarLandsPatcher.flag("farlands.noise_double", true),
            FarLandsPatcher.flag("farlands.wide2560", false),
            FarLandsPatcher.flag("farlands.client_patches", false),
            FarLandsPatcher.PATCH_REVISION);
    }

    @Override
    public void processJar(Path jar, Spec spec, ProcessorContext context) throws IOException {
        Path tmp = jar.resolveSibling(jar.getFileName() + ".g1tmp");
        Files.deleteIfExists(tmp);
        FarLandsPatcher patcher = FarLandsPatcher.createDefault(
            spec.wide, spec.continuity, spec.epoch, spec.unlock, spec.noiseDouble, spec.wide2560);
        FarLandsPatcher.PatchReport report = patcher.patchJar(jar, tmp);
        Files.move(tmp, jar, StandardCopyOption.REPLACE_EXISTING);
        System.out.println("[FarLands-G1] spec: " + spec);
        System.out.println("[FarLands-G1] " + report);
    }
}
