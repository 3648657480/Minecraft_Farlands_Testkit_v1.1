package com.farlands.g1.client;

import com.farlands.g1.util.FarConfig;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Test-machine entry (ported from G2's UI stub, G1.1 wording).
 *
 * <p>Shows the live harness keys from the current world config and points at
 * the CLI workflow; the full panel (fingerprint compare, batch runs) is future
 * work.</p>
 */
public class FarLandsTestMachineScreen extends Screen {

    private final Screen parent;

    public FarLandsTestMachineScreen(Screen parent) {
        super(FarLandsI18n.t("\u6d4b\u8bd5\u673a", "Test Rig"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        StringWidget title = new StringWidget(FarLandsI18n.t(
            "\u6d4b\u8bd5\u673a \u00b7 \u547d\u4ee4\u884c\u65b9\u5f0f", "Test Rig \u00b7 CLI mode"), font);
        title.setX(cx - 80);
        title.setY(50);
        addRenderableWidget(title);

        StringWidget hint = new StringWidget(FarLandsI18n.t(
            "\u7528 tools/exp-run.ps1 \u8dd1 testgen\uff08\u89c1 docs/WORKFLOW.md\uff09",
            "Use tools/exp-run.ps1 for testgen (see docs/WORKFLOW.md)"), font);
        hint.setX(cx - 120);
        hint.setY(70);
        addRenderableWidget(hint);

        String gen = FarConfig.testgen() == null ? "-" : FarConfig.testgen();
        StringWidget live = new StringWidget(Component.literal(
            "mode=" + FarConfig.mode() + "  testgen=" + gen
                + "  stop=" + FarConfig.testgenStop() + "  settle=" + FarConfig.testgenSettle()
                + "  testspawn=" + FarConfig.testspawn()), font);
        live.setX(cx - 170);
        live.setY(90);
        addRenderableWidget(live);

        addRenderableWidget(Button.builder(FarLandsI18n.t("\u5168\u5c40\u8bbe\u7f6e", "Settings"),
                b -> minecraft.setScreenAndShow(new FarLandsSettingsScreen(this)))
            .bounds(cx - 155, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(FarLandsI18n.t("\u5b8c\u6210", "Done"), b -> onClose())
            .bounds(cx + 55, height - 30, 100, 20).build());
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreenAndShow(parent);
        }
    }
}
