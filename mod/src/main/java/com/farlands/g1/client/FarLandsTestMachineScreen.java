package com.farlands.g1.client;

import com.farlands.g1.client.config.FarLandsGlobalConfig;
import com.farlands.g1.util.FarConfig;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Test-rig page: every test option lives here (global scope), separate from the
 * general settings page.
 */
public class FarLandsTestMachineScreen extends Screen {

    private final Screen parent;
    private EditBox testgenBox;
    private EditBox settleBox;
    private Checkbox stopBox;
    private Checkbox spawnBox;
    private StringWidget status;
    private FarLandsGlobalConfig config;

    public FarLandsTestMachineScreen(Screen parent) {
        super(FarLandsI18n.t("\u6d4b\u8bd5\u673a", "Test Rig"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        config = FarLandsGlobalConfig.get();
        int cx = width / 2;

        StringWidget title = new StringWidget(FarLandsI18n.t(
            "\u6d4b\u8bd5\u673a \u00b7 testgen", "Test Rig \u00b7 testgen"), font);
        title.setX(cx - 60);
        title.setY(36);
        addRenderableWidget(title);

        StringWidget hint = new StringWidget(FarLandsI18n.t(
            "\u5168\u5c40\u8bbe\u7f6e\uff08\u4e0b\u6b21\u8fdb\u5165\u4e16\u754c\u751f\u6548\uff09\uff1bCLI \u89c1 docs/WORKFLOW.md",
            "Global settings (apply on next world load); CLI: docs/WORKFLOW.md"), font);
        hint.setX(cx - 150);
        hint.setY(54);
        addRenderableWidget(hint);

        testgenBox = new EditBox(font, 220, 20, Component.literal("testgen"));
        testgenBox.setValue(config.get("testgen", ""));
        testgenBox.setHint(Component.literal("cx,cz,n;cx,cz,n"));
        testgenBox.setX(cx - 110);
        testgenBox.setY(84);
        addRenderableWidget(testgenBox);

        settleBox = new EditBox(font, 80, 20, Component.literal("testgen_settle"));
        settleBox.setValue(config.get("testgen_settle", "200"));
        settleBox.setX(cx + 40);
        settleBox.setY(116);
        addRenderableWidget(settleBox);

        StringWidget settleLabel = new StringWidget(Component.literal("testgen_settle"), font);
        settleLabel.setX(cx - 110);
        settleLabel.setY(120);
        addRenderableWidget(settleLabel);

        stopBox = Checkbox.builder(FarLandsI18n.t("\u5b89\u9759\u540e\u4fdd\u5b58\u5e76\u505c\u673a", "Settle, save and halt"),
                font)
            .selected(config.getBool("testgen_stop", false))
            .pos(cx - 110, 146)
            .build();
        addRenderableWidget(stopBox);

        spawnBox = Checkbox.builder(FarLandsI18n.t("\u8dd1\u51fa\u751f\u70b9\u641c\u7d22\u8def\u5f84", "Run spawn-search path"),
                font)
            .selected(config.getBool("testgen_spawn", false))
            .pos(cx - 110, 172)
            .build();
        addRenderableWidget(spawnBox);

        status = new StringWidget(Component.literal(""), font);
        status.setX(cx - 110);
        status.setY(202);
        addRenderableWidget(status);

        addRenderableWidget(Button.builder(FarLandsI18n.t("\u4fdd\u5b58", "Save"), b -> save())
            .bounds(cx - 155, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(FarLandsI18n.t("\u5b8c\u6210", "Done"), b -> onClose())
            .bounds(cx + 55, height - 30, 100, 20).build());
    }

    private void save() {
        config.set("testgen", testgenBox.getValue().trim());
        config.set("testgen_settle", settleBox.getValue().trim());
        config.set("testgen_stop", Boolean.toString(stopBox.selected()));
        config.set("testgen_spawn", Boolean.toString(spawnBox.selected()));
        config.save();
        status.setMessage(FarLandsI18n.t("\u5df2\u4fdd\u5b58\uff08\u4e0b\u6b21\u8fdb\u5165\u4e16\u754c\u751f\u6548\uff09",
            "Saved (applies on next world load)"));
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreenAndShow(parent);
        }
    }
}
