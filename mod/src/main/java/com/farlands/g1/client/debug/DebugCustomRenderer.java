package com.farlands.g1.client.debug;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 26.4-style custom renderer hooked into a debug group. */
public interface DebugCustomRenderer {

    void extract(GuiGraphicsExtractor graphics, int left, int top, DebugColumn.Side side);

    int height();

    int width(int groupWidth);
}
