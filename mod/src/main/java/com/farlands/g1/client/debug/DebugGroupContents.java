package com.farlands.g1.client.debug;

import java.util.ArrayList;
import java.util.List;

import com.google.common.base.Strings;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/** 26.4-style group contents: facts (name/value), plain lines, custom renderers. */
public record DebugGroupContents(DebugGroup group, List<String> lines, List<Fact> facts,
        List<DebugCustomRenderer> customRenderers) {

    private static final int MARGIN_LEFT = 3;
    private static final int MARGIN_RIGHT = 3;
    private static final int TITLE_LEFT_PADDING = 3;
    private static final int FACT_NAME_VALUE_PADDING = 5;
    private static final int LINE_HEIGHT = 9;

    public record Fact(String name, Component value) {
    }

    public DebugGroupContents(DebugGroup group) {
        this(group, new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    public void addFact(String name, Component value) {
        facts.add(new Fact(name, value));
    }

    public void addLine(String line) {
        lines.add(line);
    }

    public void addCustomRenderer(DebugCustomRenderer renderer) {
        customRenderers.add(renderer);
    }

    private static String fit(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int limit = Math.max(0, maxWidth - font.width(ellipsis));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            if (font.width(sb.toString() + text.charAt(i)) > limit) {
                break;
            }
            sb.append(text.charAt(i));
        }
        return sb + ellipsis;
    }

    public Rect2i extract(GuiGraphicsExtractor graphics, int top, Font font,
            DebugColumn.Side side, int scaledScreenWidth) {
        int fullWidth = lines.stream().mapToInt(font::width).max().orElse(0);
        int titleWidth = font.width(group.title());
        if (titleWidth + TITLE_LEFT_PADDING > fullWidth) {
            fullWidth = titleWidth + TITLE_LEFT_PADDING;
        }

        int fullHeight = (lines.size() + facts.size()) * LINE_HEIGHT;
        if (titleWidth > 0) {
            fullHeight += LINE_HEIGHT;
        }

        int maxWidth = (int) (scaledScreenWidth * 0.36);
        if (fullWidth > maxWidth) {
            fullWidth = maxWidth;
        }
        int factNameWidth = facts.stream().mapToInt(f -> font.width(f.name())).max().orElse(0);
        for (Fact fact : facts) {
            int width = factNameWidth + FACT_NAME_VALUE_PADDING + font.width(fact.value());
            if (width > fullWidth) {
                fullWidth = Math.min(width, maxWidth);
            }
        }
        for (DebugCustomRenderer custom : customRenderers) {
            fullWidth = Math.max(fullWidth, custom.width(fullWidth));
            fullHeight += custom.height();
        }

        int left = side == DebugColumn.Side.LEFT
            ? MARGIN_LEFT
            : scaledScreenWidth - MARGIN_RIGHT - fullWidth;
        int y = top;
        if (titleWidth > 0) {
            graphics.fill(left - 1, y - 1, left + fullWidth + 1, y + LINE_HEIGHT - 1, 0x90202020);
            graphics.text(font, group.title(), left + TITLE_LEFT_PADDING, y, 0xFFFFFFFF, false);
            y += LINE_HEIGHT;
        }
        graphics.fill(left - 1, y - 1, left + fullWidth + 1, top + fullHeight + 1, 0x90101010);

        for (Fact fact : facts) {
            String name = fact.name() + ":";
            graphics.text(font, name, left + (factNameWidth - font.width(fact.name())), y,
                0xFFC0C0C0, false);
            int valueX = left + factNameWidth + FACT_NAME_VALUE_PADDING;
            int valueRoom = Math.max(8, left + fullWidth - valueX);
            graphics.text(font, fit(font, fact.value().getString(), valueRoom), valueX, y,
                0xFFE0E0E0, false);
            y += LINE_HEIGHT;
        }
        if (!facts.isEmpty() && !lines.isEmpty()) {
            y += 2;
        }
        for (String line : lines) {
            if (!Strings.isNullOrEmpty(line)) {
                graphics.text(font, fit(font, line, fullWidth - 2), left, y, 0xFFC0C0C0, false);
            }
            y += LINE_HEIGHT;
        }
        for (DebugCustomRenderer custom : customRenderers) {
            custom.extract(graphics, left, y, side);
            y += custom.height();
        }

        if (group.accentColor().isPresent()) {
            int accent = ARGB.opaque(group.accentColor().getAsInt());
            if (side == DebugColumn.Side.LEFT) {
                graphics.fill(0, top - 1, 1, top + fullHeight + 1, accent);
            } else {
                graphics.fill(scaledScreenWidth - 1, top - 1, scaledScreenWidth,
                    top + fullHeight + 1, accent);
            }
        }
        return new Rect2i(left, top, fullWidth, fullHeight);
    }
}
