package com.farlands.g1.client.config;

/**
 * Option descriptor for the settings screen.
 *
 * <p>{@code key} is the raw config key (shown in the tooltip together with the
 * localized description, so UI and file/CLI stay one-to-one). All G1.1 options
 * are global-template defaults for new worlds; per-world overrides stay in
 * {@code farlands.properties}.</p>
 */
public record FarLandsOption(String key, String cn, String en, String descCn, String descEn,
                             Type type, Scope scope, String def, String... choices) {

    public enum Type {
        BOOL, ENUM, TEXT
    }

    public enum Scope {
        GLOBAL, WORLD
    }
}
