package com.farlands.g1.client;

import com.farlands.g1.client.config.FarLandsGlobalConfig;
import com.farlands.g1.client.config.FarLandsOption;
import com.farlands.g1.client.config.FarLandsPresets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Global settings screen (ported from G2's UI, adapted to G1.1's keys).
 *
 * <p>Only options G1.1 actually implements are listed. Every row is 34 px tall:
 * single-line widgets for BOOL/ENUM, label-above-box for TEXT so no text is ever
 * clipped. Tooltips carry the raw config key plus a one-line description.</p>
 *
 * <p>The screen edits the global template ({@code config/farlands-g1.properties})
 * that seeds new worlds; per-world overrides stay in {@code farlands.properties}.</p>
 */
public class FarLandsSettingsScreen extends Screen {

    private static final String[][] CATEGORIES = {
        {"\u4e16\u754c\u4e0e\u6a21\u5f0f", "World"},
        {"\u884c\u4e3a", "Behavior"},
        {"\u6d4b\u8bd5", "Test"},
    };

    private static final java.util.List<FarLandsOption> OPTIONS = java.util.List.of(
        new FarLandsOption("mode", "\u5730\u5f62\u6a21\u5f0f", "Terrain mode",
            "vanilla \u539f\u7248 / native \u5b98\u65b9\u8c03\u8bd5\u53c2\u7167 / aligned \u672c\u5f15\u64ce",
            "vanilla / native (official debug reference) / aligned (this engine)",
            FarLandsOption.Type.ENUM, FarLandsOption.Scope.GLOBAL, "aligned",
            "vanilla", "native", "aligned"),
        new FarLandsOption("fluid_tick_limit", "\u6d41\u4f53 tick \u4e0a\u9650", "Fluid tick limit",
            "\u6bcf\u6e38\u620f tick \u6d41\u4f53\u66f4\u65b0\u4e0a\u9650\uff080 = \u65e0\u9650\uff09",
            "Fluid updates per tick (0 = unlimited)",
            FarLandsOption.Type.TEXT, FarLandsOption.Scope.GLOBAL, "2000"),

        new FarLandsOption("debug", "\u8c03\u8bd5\u7ea7\u522b", "Debug level",
            "\u65e5\u5fd7\u7ea7\u522b 0-3\uff1b3 = \u9010 sample \u65e5\u5fd7\uff08\u786c\u9876 2000 \u884c\uff09",
            "Log level 0-3; 3 = per-sample log (2000-line cap)",
            FarLandsOption.Type.ENUM, FarLandsOption.Scope.GLOBAL, "0", "0", "1", "2", "3"),
        new FarLandsOption("testspawn", "\u51fa\u751f\u70b9\u641c\u7d22\u63a2\u9488", "Spawn-search probe",
            "\u65e0\u5934\u8dd1\u51fa\u751f\u70b9\u641c\u7d22\u8def\u5f84\uff08\u8bca\u65ad\u7528\uff09",
            "Run the spawn-search path headlessly (diagnostic)",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "false"),

        new FarLandsOption("testgen", "testgen", "testgen",
            "\u65e0\u5934\u751f\u6210\u533a\u57df\u5e76\u6253\u5370\u6307\u7eb9\uff1acx,cz,n;cx,cz,n",
            "Headless region generation + fingerprint: cx,cz,n;cx,cz,n",
            FarLandsOption.Type.TEXT, FarLandsOption.Scope.GLOBAL, ""),
        new FarLandsOption("testgen_stop", "testgen \u540e\u505c\u673a", "testgen stop",
            "\u5b89\u9759\u7b49\u5f85\u3001\u4fdd\u5b58\u540e\u505c\u673a",
            "Settle, save and halt after testgen",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "false"),
        new FarLandsOption("testgen_settle", "\u4fdd\u5b58\u524d settle ticks", "Settle ticks",
            "\u4fdd\u5b58\u524d\u7684 settle tick \u6570\uff08\u9ed8\u8ba4 200\uff09",
            "Settle ticks before save/halt (default 200)",
            FarLandsOption.Type.TEXT, FarLandsOption.Scope.GLOBAL, "200")
    );

    private static final String[] PRESETS = {"P1", "P2", "P3", "P4", "P5", "P6", "P7"};
    private static final int ROW_HEIGHT = 34;

    private final Screen parent;
    private int category;
    private int page;
    private CycleButton<String> presetCycle;
    private final Map<String, Checkbox> checks = new HashMap<>();
    private final Map<String, CycleButton<String>> cycles = new HashMap<>();
    private final Map<String, EditBox> edits = new HashMap<>();

    public FarLandsSettingsScreen(Screen parent) {
        super(FarLandsI18n.t("\u5168\u5c40\u8bbe\u7f6e", "Global Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        checks.clear();
        cycles.clear();
        edits.clear();

        for (int i = 0; i < CATEGORIES.length; i++) {
            final int index = i;
            Button button = Button.builder(FarLandsI18n.t(CATEGORIES[i][0], CATEGORIES[i][1]), b -> {
                this.category = index;
                this.page = 0;
                this.rebuildWidgets();
            }).bounds(10, 50 + i * 24, 92, 20).build();
            addRenderableWidget(button);
        }

        FarLandsGlobalConfig config = FarLandsGlobalConfig.get();
        presetCycle = CycleButton.builder(s -> Component.literal(s), config.preset)
            .withValues(java.util.List.of(PRESETS))
            .create(118, 22, 96, 20, FarLandsI18n.t("\u9884\u8bbe", "Preset"));
        presetCycle.setTooltip(Tooltip.create(Component.literal(FarLandsPresets.describe(config.preset))));
        addRenderableWidget(presetCycle);
        addRenderableWidget(Button.builder(FarLandsI18n.t("\u5e94\u7528", "Apply"), b -> {
            int applied = FarLandsPresets.apply(presetCycle.getValue(), config);
            this.rebuildWidgets();
            System.out.println("[FarLands-G1] preset " + presetCycle.getValue()
                + " applied (" + applied + " value(s); press Save to persist)");
        }).bounds(218, 22, 56, 20).build());

        StringWidget source = new StringWidget(FarLandsI18n.t(
            "\u6765\u6e90\uff1a\u5168\u5c40\u6a21\u677f config/farlands-g1.properties\uff08\u65b0\u4e16\u754c\u7ee7\u627f\uff09",
            "Source: global template config/farlands-g1.properties (new worlds)"), font);
        source.setX(284);
        source.setY(26);
        addRenderableWidget(source);

        java.util.List<FarLandsOption> rows = optionsFor(category);
        int rowsPerPage = Math.max(2, (height - 64 - 52) / ROW_HEIGHT);
        int pages = Math.max(1, (rows.size() + rowsPerPage - 1) / rowsPerPage);
        if (page >= pages) {
            page = pages - 1;
        }
        int from = page * rowsPerPage;
        int to = Math.min(rows.size(), from + rowsPerPage);

        int x = 118;
        int y = 52;
        int width = Math.min(260, this.width - x - 16);
        for (int i = from; i < to; i++) {
            FarLandsOption option = rows.get(i);
            Component label = labelFor(option);
            Tooltip tooltip = Tooltip.create(Component.literal(option.key() + "\n"
                + FarLandsI18n.t(option.descCn(), option.descEn()).getString()));
            switch (option.type()) {
                case BOOL -> {
                    Checkbox box = Checkbox.builder(label, font)
                        .pos(x, y + 7)
                        .selected(config.getBool(option.key(), Boolean.parseBoolean(option.def())))
                        .tooltip(tooltip)
                        .build();
                    checks.put(option.key(), box);
                    addRenderableWidget(box);
                }
                case ENUM -> {
                    CycleButton<String> cycle = CycleButton.builder(s -> Component.literal(s),
                            config.get(option.key(), option.def()))
                        .withValues(java.util.List.of(option.choices()))
                        .create(x, y + 7, width, 20, label);
                    cycle.setTooltip(tooltip);
                    cycles.put(option.key(), cycle);
                    addRenderableWidget(cycle);
                }
                case TEXT -> {
                    StringWidget rowLabel = new StringWidget(label, font);
                    rowLabel.setX(x);
                    rowLabel.setY(y);
                    addRenderableWidget(rowLabel);
                    EditBox box = new EditBox(font, width, 18, Component.empty());
                    box.setValue(config.get(option.key(), option.def()));
                    box.setTooltip(tooltip);
                    box.setX(x);
                    box.setY(y + 14);
                    edits.put(option.key(), box);
                    addRenderableWidget(box);
                }
            }
            y += ROW_HEIGHT;
        }

        if (pages > 1) {
            final int current = page;
            Button prev = Button.builder(Component.literal("<"), b -> {
                this.page = Math.max(0, current - 1);
                this.rebuildWidgets();
            }).bounds(118, height - 56, 24, 20).build();
            Button next = Button.builder(Component.literal(">"), b -> {
                this.page = Math.min(pages - 1, current + 1);
                this.rebuildWidgets();
            }).bounds(146, height - 56, 24, 20).build();
            addRenderableWidget(prev);
            addRenderableWidget(next);
            StringWidget pageInfo = new StringWidget(Component.literal((page + 1) + "/" + pages), font);
            pageInfo.setX(176);
            pageInfo.setY(height - 50);
            addRenderableWidget(pageInfo);
        }

        addRenderableWidget(Button.builder(FarLandsI18n.t("\u4fdd\u5b58", "Save"), b -> saveAll())
            .bounds(width / 2 - 105, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(FarLandsI18n.t("\u5b8c\u6210", "Done"), b -> onClose())
            .bounds(width / 2 + 5, height - 30, 100, 20).build());
    }

    private static Component labelFor(FarLandsOption option) {
        StringBuilder suffix = new StringBuilder();
        if (option.scope() == FarLandsOption.Scope.WORLD) {
            suffix.append(FarLandsI18n.zh() ? " [\u4e16\u754c\u7ea7]" : " [world]");
        }
        if (System.getProperty("farlands." + option.key()) != null
            || System.getProperty("farlands." + option.key().replace('.', '_')) != null) {
            suffix.append(" [-D]");
        }
        return FarLandsI18n.t(option.cn() + suffix, option.en() + suffix);
    }

    private static java.util.List<FarLandsOption> optionsFor(int category) {
        java.util.List<FarLandsOption> out = new java.util.ArrayList<>();
        for (FarLandsOption option : OPTIONS) {
            if (family(option.key()) == category) {
                out.add(option);
            }
        }
        return out;
    }

    private static int family(String key) {
        if (key.equals("mode") || key.equals("fluid_tick_limit")) {
            return 0;
        }
        if (key.equals("debug") || key.equals("testspawn")) {
            return 1;
        }
        return 2;
    }

    private void saveAll() {
        FarLandsGlobalConfig config = FarLandsGlobalConfig.get();
        checks.forEach((key, box) -> config.set(key, Boolean.toString(box.selected())));
        cycles.forEach((key, cycle) -> config.set(key, cycle.getValue()));
        edits.forEach((key, box) -> config.set(key, box.getValue()));
        if (presetCycle != null) {
            config.preset = presetCycle.getValue();
        }
        config.save();
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreenAndShow(parent);
        }
    }
}
