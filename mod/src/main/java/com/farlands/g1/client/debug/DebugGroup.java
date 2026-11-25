package com.farlands.g1.client.debug;

import java.util.Optional;
import java.util.OptionalInt;

import net.minecraft.network.chat.Component;

/** 26.4-style debug group: title, optional accent colour, preferred column. */
public class DebugGroup {

    private final Component title;
    private final OptionalInt accentColor;
    private final Optional<DebugColumn.Side> preferredColumn;

    protected DebugGroup(Component title, OptionalInt accentColor,
            Optional<DebugColumn.Side> preferredColumn) {
        this.title = title;
        this.accentColor = accentColor;
        this.preferredColumn = preferredColumn;
    }

    public Component title() {
        return title;
    }

    public OptionalInt accentColor() {
        return accentColor;
    }

    public Optional<DebugColumn.Side> preferredColumn() {
        return preferredColumn;
    }

    public static class Builder {
        private final Component title;
        private OptionalInt accentColor = OptionalInt.empty();
        private Optional<DebugColumn.Side> preferredColumn = Optional.empty();

        protected Builder(Component title) {
            this.title = title;
        }

        public static Builder titled(String title) {
            return titled(Component.literal(title));
        }

        public static Builder titled(Component title) {
            return new Builder(title);
        }

        public Builder withAccentColor(int rgb) {
            this.accentColor = OptionalInt.of(rgb);
            return this;
        }

        public Builder withPreferredColumn(DebugColumn.Side column) {
            this.preferredColumn = Optional.of(column);
            return this;
        }

        public DebugGroup build() {
            return new DebugGroup(title, accentColor, preferredColumn);
        }
    }
}
