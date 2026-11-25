package com.farlands.g1.client.debug;

/** Group definitions for the 26.4-style screen (FarLands flavour, localized). */
public final class DebugGroups {

    private DebugGroups() {
    }

    public static DebugGroup position() {
        return group(F3Text.t("位置", "Position"), 0xFFD479, DebugColumn.Side.LEFT);
    }

    public static DebugGroup farLands() {
        return group(F3Text.t("远域", "FarLands"), 0x7FE7FF, DebugColumn.Side.LEFT);
    }

    public static DebugGroup generator() {
        return group(F3Text.t("\u751f\u6210\u5668", "Generator"), 0xC9A26E,
            DebugColumn.Side.LEFT);
    }

    public static DebugGroup world() {
        return group(F3Text.t("世界", "World"), 0x9AE66E, DebugColumn.Side.LEFT);
    }

    public static DebugGroup environment() {
        return group(F3Text.t("环境", "Environment"), 0xB6F09B, DebugColumn.Side.LEFT);
    }

    public static DebugGroup target() {
        return group(F3Text.t("准星目标", "Targeted"), 0xFF9ED2, DebugColumn.Side.LEFT);
    }

    public static DebugGroup system() {
        return group(F3Text.t("系统", "System"), 0xB9C4D0, DebugColumn.Side.RIGHT);
    }

    public static DebugGroup performance() {
        return group(F3Text.t("性能", "Performance"), 0xFFE07A, DebugColumn.Side.RIGHT);
    }

    public static DebugGroup chunks() {
        return group(F3Text.t("区块", "Chunks"), 0x9FB8FF, DebugColumn.Side.RIGHT);
    }

    public static DebugGroup bookmarks() {
        return group(F3Text.t("\u8fdc\u57df\u4e66\u7b7e", "Far bookmarks"), 0xFFB86B,
            DebugColumn.Side.RIGHT);
    }

    public static DebugGroup options() {
        return group(F3Text.t("远域选项", "FarLands Options"), 0xD0A6FF, DebugColumn.Side.RIGHT);
    }

    private static DebugGroup group(String title, int accent, DebugColumn.Side side) {
        return DebugGroup.Builder.titled(title)
            .withAccentColor(accent)
            .withPreferredColumn(side)
            .build();
    }
}
