package com.farlands.g1.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * FarLands "Terrain" tab on the create-world screen: worldgen sampling policy
 * and the pro experimental transform.
 *
 * <p>Inputs are disabled until the manual is acknowledged. All values default
 * to no-ops; tooltips carry the full config key.</p>
 */
public class FarLandsTerrainTab extends GridLayoutTab {

    public FarLandsTerrainTab() {
        super(FarLandsI18n.t("\u5730\u5f62", "Terrain"));
        Font font = Minecraft.getInstance().font;
        Properties d = WorldDraft.get();
        GridLayout.RowHelper h = this.layout.columnSpacing(8).rowSpacing(6).createRowHelper(4);
        List<AbstractWidget> inputs = new ArrayList<>();

        h.addChild(warn(font,
            "\u26a0 \u8bf7\u7167\u624b\u518c docs/CONFIG.md \u586b\u5199\uff1b\u8fd9\u4e9b\u9009\u9879\u4f1a\u6539\u53d8\u6240\u6709\u5730\u5f62\u3002",
            "\u26a0 Fill per docs/CONFIG.md; these change ALL terrain."), 4);
        h.addChild(warn(font,
            "pro \u9ed8\u8ba4\u662f no-op\uff0c\u4ec5\u6d4b\u8bd5\u4e16\u754c\u4f7f\u7528\u3002",
            "pro defaults are no-ops; test worlds only."), 4);

        Checkbox ack = Checkbox.builder(
                FarLandsI18n.t("\u6211\u5df2\u9605\u8bfb\u624b\u518c\uff0c\u5e76\u7167\u624b\u518c\u586b\u5199",
                    "I have read the manual and filled per it"),
                font)
            .selected(false)
            .onValueChange((cb, val) -> inputs.forEach(w -> {
                w.active = val;
                if (w instanceof EditBox e) {
                    e.setEditable(val);
                }
            }))
            .build();
        h.addChild(ack, 4);

        CycleButton<String> farMode = CycleButton.builder(s -> Component.literal(s),
                d.getProperty("mode", "aligned"))
            .withValues("vanilla", "native", "aligned")
            .create(Component.literal("mode"),
                (btn, val) -> WorldDraft.put("mode", val));
        inputs.add(farMode);
        pair(h, font, "\u6a21\u5f0f", "Mode",
            "mode\uff1avanilla / native / aligned\u3002",
            "mode: vanilla / native / aligned.",
            farMode);

        for (AbstractWidget w : inputs) {
            w.active = false;
            if (w instanceof EditBox e) {
                e.setEditable(false);
            }
        }
    }

    private static void pair(GridLayout.RowHelper h, Font font, String lcn, String len,
            String tcn, String ten, AbstractWidget field) {
        h.addChild(new StringWidget(FarLandsI18n.t(lcn, len), font), 1);
        field.setTooltip(Tooltip.create(FarLandsI18n.t(tcn, ten)));
        h.addChild(field, 1);
    }

    private static StringWidget warn(Font font, String cn, String en) {
        return new StringWidget(FarLandsI18n.t(cn, en).withStyle(ChatFormatting.RED), font);
    }

    private static EditBox text(Font font, Properties d, String key, String hint,
            List<AbstractWidget> inputs) {
        EditBox box = new EditBox(font, 110, 20, Component.literal(key));
        box.setValue(d.getProperty(key, ""));
        box.setHint(Component.literal(hint));
        box.setResponder(v -> WorldDraft.put(key, v.trim()));
        inputs.add(box);
        return box;
    }
}
