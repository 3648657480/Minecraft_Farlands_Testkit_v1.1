package com.farlands.g1.client.debug;

import net.minecraft.network.chat.Component;

/** Group definitions for the 26.4-style screen (FarLands flavour). */
public final class DebugGroups {

    public static final DebugGroup POSITION = DebugGroup.Builder.titled("Position")
        .withAccentColor(0xFFD479).withPreferredColumn(DebugColumn.Side.LEFT).build();
    public static final DebugGroup FARLANDS = DebugGroup.Builder.titled("FarLands")
        .withAccentColor(0x7FE7FF).withPreferredColumn(DebugColumn.Side.LEFT).build();
    public static final DebugGroup WORLD = DebugGroup.Builder.titled("World")
        .withAccentColor(0x9AE66E).withPreferredColumn(DebugColumn.Side.LEFT).build();
    public static final DebugGroup ENVIRONMENT = DebugGroup.Builder.titled("Environment")
        .withAccentColor(0xB6F09B).withPreferredColumn(DebugColumn.Side.LEFT).build();
    public static final DebugGroup TARGET = DebugGroup.Builder.titled("Targeted")
        .withAccentColor(0xFF9ED2).withPreferredColumn(DebugColumn.Side.LEFT).build();

    public static final DebugGroup SYSTEM = DebugGroup.Builder.titled("System")
        .withAccentColor(0xB9C4D0).withPreferredColumn(DebugColumn.Side.RIGHT).build();
    public static final DebugGroup PERFORMANCE = DebugGroup.Builder.titled("Performance")
        .withAccentColor(0xFFE07A).withPreferredColumn(DebugColumn.Side.RIGHT).build();
    public static final DebugGroup CHUNKS = DebugGroup.Builder.titled("Chunks")
        .withAccentColor(0x9FB8FF).withPreferredColumn(DebugColumn.Side.RIGHT).build();
    public static final DebugGroup OPTIONS = DebugGroup.Builder.titled("FarLands Options")
        .withAccentColor(0xD0A6FF).withPreferredColumn(DebugColumn.Side.RIGHT).build();

    private DebugGroups() {
    }

    public static DebugGroupContents of(DebugGroup group) {
        return new DebugGroupContents(group);
    }

    public static DebugFact fact(String name, Object value) {
        DebugFact fact = new DebugFact();
        fact.text(Component.empty());
        fact.value(String.valueOf(value));
        return fact;
    }
}
