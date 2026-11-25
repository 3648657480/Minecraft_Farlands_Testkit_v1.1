package com.farlands.g1.client.debug;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;

/** 26.4-style debug column: stacks groups top-down and tracks height. */
public class DebugColumn {

    private static final int MARGIN_TOP = 2;
    private final Side side;
    private List<DebugGroup> previousGroups = new ArrayList<>();
    private List<DebugGroup> currentGroups = new ArrayList<>();
    private int heightSoFar = MARGIN_TOP;

    public DebugColumn(Side side) {
        this.side = side;
    }

    public void clear() {
        previousGroups = new ArrayList<>();
        currentGroups = new ArrayList<>();
    }

    public void newFrame() {
        previousGroups = currentGroups;
        currentGroups = new ArrayList<>();
        heightSoFar = MARGIN_TOP;
    }

    public boolean containsGroup(DebugGroup group) {
        return previousGroups.contains(group) || currentGroups.contains(group);
    }

    public boolean isFull(int maxHeight) {
        return heightSoFar >= maxHeight;
    }

    public void add(DebugGroupContents contents, GuiGraphicsExtractor graphics, Font font,
            int scaledScreenWidth) {
        Rect2i rect = contents.extract(graphics, heightSoFar, font, side, scaledScreenWidth);
        heightSoFar += rect.getHeight() + 9;
        currentGroups.add(contents.group());
    }

    public List<DebugGroup> getPreviousGroups() {
        return previousGroups;
    }

    public int getHeightSoFar() {
        return heightSoFar;
    }

    public enum Side {
        LEFT,
        RIGHT;
    }
}
