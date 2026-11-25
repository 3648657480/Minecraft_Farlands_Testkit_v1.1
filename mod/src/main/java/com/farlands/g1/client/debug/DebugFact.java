package com.farlands.g1.client.debug;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** 26.4-style debug fact: a name followed by a styled value. */
public class DebugFact {

    private static final Style VALUE_STYLE = Style.EMPTY.withColor(0xFFFFFFFF);
    private final MutableComponent component = Component.empty();

    public DebugFact text(Component component) {
        this.component.append(component);
        return this;
    }

    public DebugFact text(String string) {
        this.component.append(string);
        return this;
    }

    public DebugFact value(String value) {
        this.component.append(Component.literal(value).withStyle(VALUE_STYLE));
        return this;
    }

    public DebugFact value(long value) {
        return this.value(String.valueOf(value));
    }

    public DebugFact value(int value) {
        return this.value(String.valueOf(value));
    }

    public DebugFact value(boolean value) {
        return this.value(String.valueOf(value));
    }

    public DebugFact formattedValue(String format, Object... args) {
        try {
            return this.value(String.format(Locale.ROOT, format, args));
        } catch (RuntimeException e) {
            return this.value(java.util.Arrays.toString(args));
        }
    }

    public Component result() {
        return this.component;
    }
}
