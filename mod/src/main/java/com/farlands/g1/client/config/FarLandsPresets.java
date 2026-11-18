package com.farlands.g1.client.config;

import com.farlands.g1.client.FarLandsI18n;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Experiment-purpose presets for the settings screen.
 *
 * <p>Applying a preset only writes values into the config model; the user still
 * presses Save (draft-first, never silent). Presets only use keys G1.1 still
 * implements: {@code mode}, {@code fluid_tick_limit}, {@code debug}.</p>
 */
public final class FarLandsPresets {

    private static final Map<String, Map<String, String>> PRESETS = new LinkedHashMap<>();

    static {
        // P1 标准（默认）：不改任何值
        PRESETS.put("P1", Map.of());
        // P2 安全锁：稳定探索，限制流体、关调试
        PRESETS.put("P2", Map.of(
            "fluid_tick_limit", "1000",
            "debug", "0"));
        // P3 高性能：大迁移 / 低内存
        PRESETS.put("P3", Map.of(
            "fluid_tick_limit", "500",
            "debug", "0"));
        // P4 排查：详细日志
        PRESETS.put("P4", Map.of("debug", "2"));
        // P5 深度排查：逐 sample 日志（注意日志量）
        PRESETS.put("P5", Map.of("debug", "3"));
        // P6 原版地形：A 状态
        PRESETS.put("P6", Map.of("mode", "vanilla"));
        // P7 官方参照：B 状态（需官方 MC_DEBUG_* 旗标配套）
        PRESETS.put("P7", Map.of("mode", "native"));
    }

    private FarLandsPresets() {
    }

    /** Applies the preset's key/values into the config model. */
    public static int apply(String preset, FarLandsGlobalConfig config) {
        Map<String, String> values = PRESETS.getOrDefault(preset, Map.of());
        values.forEach(config::set);
        return values.size();
    }

    public static String describe(String preset) {
        boolean zh = FarLandsI18n.zh();
        return switch (preset) {
            case "P1" -> zh ? "标准（默认）" : "Standard (default)";
            case "P2" -> zh ? "安全锁（稳定探索）" : "Safety lock (stable play)";
            case "P3" -> zh ? "高性能（大迁移）" : "Performance (mass migration)";
            case "P4" -> zh ? "排查（详细日志）" : "Diagnose (verbose)";
            case "P5" -> zh ? "深度排查（逐 sample）" : "Deep diagnose (per sample)";
            case "P6" -> zh ? "原版地形（A 状态）" : "Vanilla terrain (state A)";
            case "P7" -> zh ? "官方参照（B 状态）" : "Official reference (state B)";
            default -> preset;
        };
    }
}
