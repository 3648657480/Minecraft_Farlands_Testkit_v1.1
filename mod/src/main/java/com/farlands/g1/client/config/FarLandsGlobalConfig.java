package com.farlands.g1.client.config;

import com.farlands.g1.util.FarConfig;
import java.util.Properties;

/**
 * Settings-screen view over the global template
 * ({@code config/farlands-g1.properties}).
 *
 * <p>G1.1 has one config source per scope: the global template seeds NEW
 * worlds, and each world may override keys in its own {@code farlands.properties}.
 * The screen edits the template; Save writes it back through
 * {@link FarConfig#saveGlobalTemplate(Properties)} so the annotated layout stays
 * intact (no second config file, no drift from the CLI keys).</p>
 */
public final class FarLandsGlobalConfig {

    private final Properties values;

    /** Preset selector state (UI-only; presets write values, Save persists). */
    public String preset = "P1";

    private FarLandsGlobalConfig(Properties values) {
        this.values = values;
    }

    /** The current global template; never null (falls back to an empty set). */
    public static FarLandsGlobalConfig get() {
        Properties p = FarConfig.globalTemplate();
        return new FarLandsGlobalConfig(p != null ? p : new Properties());
    }

    public String get(String key, String def) {
        String v = values.getProperty(key);
        return v == null ? def : v;
    }

    public boolean getBool(String key, boolean def) {
        String v = values.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v);
    }

    public void set(String key, String value) {
        values.setProperty(key, value);
    }

    /** Persists the template (annotated). */
    public void save() {
        FarConfig.saveGlobalTemplate(values);
    }
}
