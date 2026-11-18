package com.farlands.g1.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Per-world configuration ({@code farlands.properties} in the world directory).
 * JVM properties override the file, which overrides defaults.
 *
 * <p>Epoch, relocation and the far-sampling policy were retired with the
 * local-domain architecture. A world config that still carries one of those
 * keys is rejected as a policy violation instead of being silently ignored.</p>
 *
 * <p>See {@link #save()} for the annotated file layout.</p>
 */
public final class FarConfig {

    // ---- mode: three-state switch (vanilla | native | aligned) ----
    private static volatile String mode = "aligned";
    // ---- performance ----
    private static volatile int fluidTickLimit = 2000;
    // ---- debug ----
    private static volatile int debug = 0;
    // ---- test harness: headless distance-phenomenon experiments ----
    private static volatile String testgen = null;
    private static volatile boolean testgenStop = false;
    private static volatile int testgenSettle = 200;
    private static volatile boolean testspawn = false;

    private static volatile Path file;
    private static volatile Path globalFile;
    private static volatile Properties globalTemplate;
    private static volatile Properties draft;

    /**
     * Canonical key order. Every config source (global template, world draft,
     * per-world file) uses these names.
     */
    private static final String[] KEYS = {
        "mode",
        "fluid_tick_limit",
        "debug",
        "testgen", "testgen_stop", "testgen_settle", "testspawn"
    };

    /**
     * Keys that belonged to the retired epoch / relocation / sampling-policy
     * architecture. Their presence means the world predates the retirement:
     * fail fast rather than run with a half-understood configuration.
     */
    private static final String[] RETIRED_KEYS = {
        "epoch_x", "epoch_z",
        "auto_relocate", "relocate_margin", "archive_dir",
        "worldgen_sample_mode", "worldgen_sample_clamp", "worldgen_far_threshold",
        "pro_sample_offset_x", "pro_sample_offset_z", "pro_sample_scale",
        "spawnset"
    };

    private FarConfig() {
    }

    /** Loads the config for a world. */
    public static void load(Path worldDir) {
        // reset cross-world static state first
        mode = "aligned";
        fluidTickLimit = 2000;
        debug = 0;
        testgen = null;
        testgenStop = false;
        testgenSettle = 200;
        testspawn = false;
        file = worldDir.resolve("farlands.properties");
        Properties p = new Properties();
        boolean fresh = !Files.isRegularFile(file);
        if (fresh) {
            // Brand-new world: seed from the world-creation draft (the FarLands
            // tab on the create-world screen) or, failing that, the global
            // template. Configuration is available BEFORE the world is generated.
            Properties seed = draft != null ? draft : globalTemplate;
            if (seed != null) {
                for (String k : KEYS) {
                    String v = seed.getProperty(k);
                    if (v != null) {
                        p.setProperty(k, v);
                    }
                }
            }
        } else {
            try (var in = Files.newInputStream(file)) {
                p.load(in);
            } catch (Exception e) {
                // the world exists and so does its configuration: falling back
                // to defaults would silently change gen behavior - refuse instead
                policyViolation("world config exists but cannot be read: " + file + " (" + e + ")");
            }
            // retired keys: reject, never silently ignore
            for (String retired : RETIRED_KEYS) {
                if (p.containsKey(retired)) {
                    policyViolation("configuration key '" + retired
                        + "' belongs to the retired epoch architecture; remove it from "
                        + file + " (old worlds are not migrated).");
                }
            }
        }
        override(p, "farlands.mode", "mode");
        override(p, "farlands.fluid_tick_limit", "fluid_tick_limit");
        override(p, "farlands.debug", "debug");
        override(p, "farlands.testgen", "testgen");
        override(p, "farlands.testgen.stop", "testgen_stop");
        override(p, "farlands.testgen.settle", "testgen_settle");
        override(p, "farlands.testspawn", "testspawn");

        try {
            mode = p.getProperty("mode", "aligned").trim();
            if (!"vanilla".equals(mode) && !"native".equals(mode) && !"aligned".equals(mode)) {
                policyViolation("mode must be vanilla/native/aligned, got '" + mode + "'");
            }
            // official debug flags vs. mod mode: never mix silently (R8/R9).
            // MC_DEBUG_ENABLE_FARLANDS (master-gated) makes vanilla skip the
            // coordinate fold; combining it with a non-native world mode would
            // contaminate attribution, so fail fast instead of overriding.
            if (net.minecraft.SharedConstants.DEBUG_ENABLE_FARLANDS && !"native".equals(mode)) {
                policyViolation("official JVM flags are ON (MC_DEBUG_ENABLED + "
                    + "MC_DEBUG_ENABLE_FARLANDS) but this world's mode='" + mode + "'. The official "
                    + "flags and the mod mode must not be mixed: either remove the -DMC_DEBUG_* "
                    + "flags, or set mode=native in farlands.properties.");
            }
            if (net.minecraft.SharedConstants.DEBUG_ENABLE_FARLANDS && "native".equals(mode)) {
                log(1, "official far-lands JVM flags are ON; mode=native agrees (no halt)");
            }
            fluidTickLimit = Integer.parseInt(p.getProperty("fluid_tick_limit", "2000"));
            debug = Integer.parseInt(p.getProperty("debug", "0"));
            testgen = trimOrNull(p.getProperty("testgen"));
            testgenStop = Boolean.parseBoolean(p.getProperty("testgen_stop", "false"));
            testgenSettle = Integer.parseInt(p.getProperty("testgen_settle", "200"));
            testspawn = Boolean.parseBoolean(p.getProperty("testspawn", "false"));
            if (fluidTickLimit < 0) {
                policyViolation("fluid_tick_limit must be >= 0 (0 = unlimited), got " + fluidTickLimit);
            }
            if (debug < 0 || debug > 3) {
                policyViolation("debug must be 0-3, got " + debug);
            }
            if (testgenSettle < 0) {
                policyViolation("testgen_settle must be >= 0, got " + testgenSettle);
            }
        } catch (NumberFormatException e) {
            policyViolation("config parse failed: " + e.getMessage());
        }
        // Materialize <world>/farlands.properties so it exists on disk from the
        // first load - covers worlds created without the client mixin (e.g.
        // dedicated servers) or any world whose file was never written.
        if (fresh) {
            writeWorldConfig(p);
        }
        if (fresh) {
            save();
            draft = null;
        }
    }

    private static void writeWorldConfig(Properties p) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# FarLands G1 - world configuration\n");
            sb.append("# Edit this file and re-enter the world; see docs/CONFIG.md.\n");
            for (String k : KEYS) {
                String v = p.getProperty(k);
                if (v != null) {
                    sb.append(k).append('=').append(v).append('\n');
                }
            }
            Files.writeString(file, sb.toString());
            System.out.println("[FarLands-G1] created world config: " + file);
        } catch (Exception e) {
            System.out.println("[FarLands-G1] config write FAILED: " + e);
        }
    }

    private static String trimOrNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static void override(Properties p, String jvmKey, String fileKey) {
        String v = System.getProperty(jvmKey);
        if (v != null && !v.isEmpty()) {
            p.setProperty(fileKey, v);
        }
    }

    /** Default value for every key (the seed for the global template). */
    private static Properties defaultsProperties() {
        Properties p = new Properties();
        p.setProperty("mode", "aligned");
        p.setProperty("fluid_tick_limit", "2000");
        p.setProperty("debug", "0");
        p.setProperty("testgen", "");
        p.setProperty("testgen_stop", "false");
        p.setProperty("testgen_settle", "200");
        p.setProperty("testspawn", "false");
        return p;
    }

    /**
     * Loads (or creates) the global template at
     * {@code config/farlands-g1.properties}. Called at mod init, before any
     * world exists: this is how configuration becomes available BEFORE world
     * creation. New worlds are seeded from it (or from the create-world UI).
     */
    public static void loadGlobalTemplate(Path configDir) {
        try {
            Files.createDirectories(configDir);
            globalFile = configDir.resolve("farlands-g1.properties");
            Properties p = defaultsProperties();
            boolean created = false;
            if (Files.isRegularFile(globalFile)) {
                try (var in = Files.newInputStream(globalFile)) {
                    p.load(in);
                } catch (Exception e) {
                    System.out.println("[FarLands-G1] global template read FAILED: " + e);
                }
            } else {
                saveGlobalTemplate(p);
                created = true;
            }
            // keep the annotated file complete: if a newer version added keys,
            // rewrite so the user can see and edit them
            if (!created) {
                boolean missing = false;
                for (String k : KEYS) {
                    if (!p.containsKey(k)) {
                        missing = true;
                        break;
                    }
                }
                if (missing) {
                    saveGlobalTemplate(p);
                }
            }
            globalTemplate = p;
            System.out.println("[FarLands-G1] global template loaded: " + globalFile);
        } catch (Exception e) {
            globalTemplate = defaultsProperties();
            System.out.println("[FarLands-G1] global template FAILED: " + e);
        }
    }

    /** The global template (defaults for new worlds); never null after init. */
    public static Properties globalTemplate() {
        return globalTemplate;
    }

    /** The pending create-world draft (client UI); null when none. */
    public static Properties draft() {
        return draft;
    }

    /** Sets the pending create-world draft; consumed by the next fresh load. */
    public static void setDraft(Properties p) {
        draft = p;
    }

    /** Writes a Properties as the global template (annotated). */
    public static void saveGlobalTemplate(Properties p) {
        Path f = globalFile;
        if (f == null) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# ============================================================\n");
            sb.append("#  FarLands G1 - GLOBAL TEMPLATE\n");
            sb.append("#  Defaults for NEW worlds. Edit this file before creating a\n");
            sb.append("#  world (or use the FarLands tab on the create-world screen).\n");
            sb.append("#  Per-world farlands.properties overrides this once created.\n");
            sb.append("#  JVM flags override this file: -Dfarlands.<key>=<value>\n");
            sb.append("# ============================================================\n");
            sb.append('\n');
            for (String k : KEYS) {
                String v = p.getProperty(k);
                if (v != null) {
                    sb.append(k).append('=').append(v).append('\n');
                }
            }
            Files.writeString(f, sb.toString());
        } catch (Exception e) {
            System.out.println("[FarLands-G1] global template write FAILED: " + e);
        }
    }

    /**
     * The single build version, read from the mod metadata (which the build
     * fills from the repo-root {@code VERSION} file). Every banner and doc
     * must agree with this - it is the authoritative version source.
     */
    public static String buildVersion() {
        try {
            return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer("farlands-g1")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");
        } catch (Throwable t) {
            return "dev";
        }
    }

    /** Thrown when the configuration is invalid or unreadable. */
    public static final class ConfigException extends RuntimeException {
        public ConfigException(String message) {
            super(message);
        }
    }

    /**
     * Policy violation: the configuration is invalid or unreadable. Reject it
     * by throwing (fail-fast) instead of silently running with defaults. The
     * world-load path propagates this exception into a normal crash report, so
     * the JVM's shutdown sequence (hooks included) runs.
     */
    private static void policyViolation(String message) {
        System.out.println("[FarLands-G1] POLICY VIOLATION: " + message);
        System.out.println("[FarLands-G1] configuration rejected; world load aborted.");
        System.out.flush();
        throw new ConfigException("FarLands-G1 policy violation: " + message);
    }

    /** Leveled logging: prints when {@code level <= debug} (debug: 0-3). */
    public static void log(int level, String message) {
        if (level <= debug) {
            System.out.println("[FarLands-G1] " + message);
            System.out.flush();
        }
    }

    /** Persists the current values (annotated, grouped, human-readable). */
    public static void save() {
        Path f = file;
        if (f == null) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# ============================================================\n");
            sb.append("#  FarLands G1 - world configuration\n");
            sb.append("#  Edit values, then re-enter the world (some need a restart).\n");
            sb.append("#  JVM flags override this file: -Dfarlands.<key>=<value>\n");
            sb.append("#  Epoch keys are retired: a world carrying epoch_x/epoch_z/\n");
            sb.append("#  auto_relocate/archive_dir/spawnset is rejected at load.\n");
            sb.append("# ============================================================\n");
            sb.append('\n');
            sb.append("# ---- mode: three-state switch (see docs/THREE-STATES.md) ----\n");
            sb.append("#   vanilla = plain 26.3 terrain generator (no far lands)\n");
            sb.append("#   native  = official debug 'far-lands-like': the coordinate\n");
            sb.append("#             fold (wrap) is skipped and fluids are disabled\n");
            sb.append("#   aligned = our engine (wide identity; delivery target)\n");
            sb.append("mode=").append(mode).append('\n');
            sb.append('\n');
            sb.append("# ---- performance ----\n");
            sb.append("# max fluid ticks per game tick (0 = unlimited; 2000 is safe\n");
            sb.append("# for anomalous terrain)\n");
            sb.append("fluid_tick_limit=").append(fluidTickLimit).append('\n');
            sb.append('\n');
            sb.append("# ---- debug ----\n");
            sb.append("# 0 = off, 1 = basic events, 2 = detailed, 3 = EVERYTHING\n");
            sb.append("# WARNING: level 3 produces an ENORMOUS amount of log\n");
            sb.append("# output (per-chunk / per-tick traces). Use only for\n");
            sb.append("# short diagnostic sessions.\n");
            sb.append("debug=").append(debug).append('\n');
            sb.append('\n');
            sb.append("# ---- test harness: headless distance-phenomenon experiments ----\n");
            sb.append("# testgen forces generation of chunk regions and prints a\n");
            sb.append("# deterministic fingerprint (wgHash / topY / biome / blocks).\n");
            sb.append("# Format: cx,cz,n;cx,cz,n  (n = n x n region, default 1).\n");
            sb.append("# testgen_stop=true settles, saves and halts the game after.\n");
            sb.append("# testspawn runs the spawn-search path headlessly.\n");
            sb.append("testgen=").append(testgen == null ? "" : testgen).append('\n');
            sb.append("testgen_stop=").append(testgenStop).append('\n');
            sb.append("testgen_settle=").append(testgenSettle).append('\n');
            sb.append("testspawn=").append(testspawn).append('\n');
            Files.writeString(f, sb.toString());
        } catch (Exception e) {
            System.out.println("[FarLands-G1] config write FAILED: " + e);
        }
    }

    /** Three-state switch: vanilla | native | aligned. */
    public static String mode() {
        return mode;
    }

    /** B state: official debug far-lands-like (fold skipped, fluids off). */
    public static boolean nativeMode() {
        return "native".equals(mode);
    }

    /** A state: plain 26.3 generator behavior (all hooks inert). */
    public static boolean vanillaMode() {
        return "vanilla".equals(mode);
    }

    public static int fluidTickLimit() {
        return fluidTickLimit;
    }

    /** Debug level 0-3 (3 = enormous log output). */
    public static int debug() {
        return debug;
    }

    /** testgen spec "cx,cz,n;cx,cz,n", or null when disabled. */
    public static String testgen() {
        return testgen;
    }

    /** After testgen: settle, save and halt the game. */
    public static boolean testgenStop() {
        return testgenStop;
    }

    /** Settle ticks before save/halt (default 200). */
    public static int testgenSettle() {
        return testgenSettle;
    }

    /** Run the headless spawn-search path. */
    public static boolean testspawn() {
        return testspawn;
    }
}
