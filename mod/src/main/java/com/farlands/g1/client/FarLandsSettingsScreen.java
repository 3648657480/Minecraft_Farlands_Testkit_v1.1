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
import net.minecraft.ChatFormatting;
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
        {"\u5e38\u89c4", "General"},
        {"\u8c03\u8bd5\u5c4f\u5e55", "Debug screen"},
    };

    private static final java.util.List<FarLandsOption> OPTIONS = java.util.List.of(
        new FarLandsOption("f3_lang", "F3 \u8bed\u8a00", "F3 language",
            "auto \u8ddf\u968f\u6e38\u620f / zh \u4e2d\u6587 / en English",
            "auto follows the game / zh Chinese / en English",
            FarLandsOption.Type.ENUM, FarLandsOption.Scope.GLOBAL, "auto", "auto", "zh", "en"),
        new FarLandsOption("f3_group_environment", "\u663e\u793a\u73af\u5883\u7ec4", "Show environment group",
            "\u5728 F3 \u663e\u793a\u96e8/\u96f7\u884c\uff08\u9ed8\u8ba4\u5173\uff09",
            "Show rain/thunder in F3 (default off)",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "false"),
        new FarLandsOption("f3_group_options", "\u663e\u793a\u8fdc\u57df\u9009\u9879\u7ec4", "Show options group",
            "\u5728 F3 \u663e\u793a\u8fdc\u57df\u5f00\u5173\u72b6\u6001\uff08\u9ed8\u8ba4\u5173\uff09",
            "Show the FarLands option states in F3 (default off)",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "false"),
        new FarLandsOption("f3_generator", "\u751f\u6210\u5668\u680f", "Generator group",
            "\u5728 F3 \u663e\u793a\u751f\u6210\u5668\u7c7b\u578b\u3001\u79cd\u5b50\u3001\u9ad8\u5ea6\u8303\u56f4",
            "Show generator type, seed and Y range in F3",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_sidecar", "\u4fa7\u8f66\u72b6\u6001", "Sidecar status",
            "\u5728 F3 \u663e\u793a\u5f53\u524d\u533a\u5757\u662f\u5426\u5df2\u6709\u4fa7\u8f66\u6570\u636e",
            "Show whether the current chunk has sidecar data",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_bookmarks", "\u8fdc\u57df\u4e66\u7b7e", "Far bookmarks",
            "\u8bb0\u5f55\u6700\u8fd1 5 \u4e2a\u8fdc\u57df\u5750\u6807\u5e76\u5728 F3 \u663e\u793a",
            "Record the last 5 far coordinates and show them in F3",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_copy", "F3+C \u590d\u5236", "F3+C copy",
            "F3+C \u590d\u5236 /\u200btp \u547d\u4ee4\u4e0e\u8eab\u4efd\u952e",
            "F3+C copies a /tp command plus identity keys",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_hw_info", "CPU/GPU/\u5206\u8fa8\u7387", "CPU/GPU/Resolution",
            "System \u680f\u663e\u793a CPU / GPU / \u5206\u8fa8\u7387\uff08\u5426\u5219\u663e\u793a Java / OS\uff09",
            "Show CPU / GPU / resolution in System (otherwise Java / OS)",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_split_xyz", "XYZ \u5206\u884c", "Split XYZ",
            "\u5c06 X / Y / Z \u548c Exact \u5404\u81ea\u5360\u4e00\u884c\uff0c\u907f\u514d\u88ab\u622a\u65ad",
            "Put X/Y/Z and exact values on their own lines",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("f3_scale", "F3 \u7f29\u653e", "F3 scale",
            "26.4 \u98ce\u683c\u8c03\u8bd5\u5c4f\u7684\u5168\u5c40\u7f29\u653e\uff080.5-1.0\uff09",
            "Global scale of the 26.4-style screen (0.5-1.0)",
            FarLandsOption.Type.TEXT, FarLandsOption.Scope.GLOBAL, "0.8"),
        new FarLandsOption("f3_farlands", "F3 FarLands \u5206\u7ec4", "F3 FarLands group",
                        "\u5728 F3 \u5de6\u680f\u663e\u793a FarLands \u5206\u7ec4",
                        "Show the FarLands group in F3",
                        FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
                    new FarLandsOption("f3_exact_coords", "\u7cbe\u786e\u5750\u6807", "Exact coordinates",
            "\u5728 F3 \u663e\u793a BigDecimal \u7cbe\u786e\u5750\u6807\u4e0e double \u7cbe\u5ea6",
            "Show exact decimal coordinates and double precision in F3",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_block_forward", "\u8fdc\u57df\u65b9\u5757\u66f4\u65b0\u76f4\u53d1", "Far block forwarding",
            "\u8fdc\u5750\u6807\u65b9\u5757\u66f4\u65b0\u76f4\u63a5\u53d1\u7ed9\u9644\u8fd1\u73a9\u5bb6",
            "Send far block updates directly to nearby players",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_attack_fallback", "\u8fdc\u57df\u653b\u51fb\u56de\u9000", "Far attack fallback",
            "\u8fdc\u5750\u6807\u5b9e\u4f53\u62fe\u53d6\u5931\u6548\u65f6\u81ea\u5efa\u5c04\u7ebf\u653b\u51fb",
            "Client-side entity attack fallback at far coordinates",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_item_pickup", "\u8fdc\u57df\u62fe\u53d6\u56de\u9000", "Far pickup fallback",
            "\u8fdc\u5750\u6807 AABB \u5b9e\u4f53\u67e5\u8be2\u5931\u6548\u65f6\u76f4\u63a5\u626b\u63cf\u73a9\u5bb6",
            "Direct player scan fallback for far item pickup",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("far_border_fix", "\u8fdc\u57df\u8fb9\u754c\u4fee\u6b63", "Far border fix",
            "\u8fdc\u5750\u6807\u89c6\u4e3a\u4e16\u754c\u8fb9\u754c\u5185\uff08\u5173\u6389\u53ef\u590d\u73b0\u7269\u54c1\u6296\u52a8\uff09",
            "Treat far positions as inside the world border",
            FarLandsOption.Type.BOOL, FarLandsOption.Scope.GLOBAL, "true"),
        new FarLandsOption("debug", "\u8c03\u8bd5\u7ea7\u522b", "Debug level",
            "\u65e5\u5fd7\u7ea7\u522b 0-3\uff1b3 = \u9010 sample \u65e5\u5fd7\uff08\u786c\u9876 2000 \u884c\uff09",
            "Log level 0-3; 3 = per-sample log (2000-line cap)",
            FarLandsOption.Type.ENUM, FarLandsOption.Scope.GLOBAL, "0", "0", "1", "2", "3")
    );

    private static final String[] PRESETS = {"P1", "P2", "P3", "P4", "P5", "P6", "P7"};
    private static final int ROW_HEIGHT = 46;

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
        System.out.println("[FarLands-G1] settings init: category=" + category
            + " rows=" + rows.size() + " height=" + height
            + " options=" + OPTIONS.size()
            + " keys=" + OPTIONS.stream().map(o -> o.key() + ":" + family(o.key())).toList());
        System.out.flush();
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
            String descText = FarLandsI18n.t(option.descCn(), option.descEn()).getString();
            StringWidget descWidget = new StringWidget(
                Component.literal(descText).withStyle(ChatFormatting.GRAY), font);
            descWidget.setX(x + 6);
            descWidget.setY(option.type() == FarLandsOption.Type.TEXT ? y + 34 : y + 26);
            addRenderableWidget(descWidget);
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
        return key.startsWith("f3_") ? 1 : 0;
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
