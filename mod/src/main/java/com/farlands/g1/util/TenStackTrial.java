package com.farlands.g1.util;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

/** Opt-in preset for the client integration trial, including its integrated server. */
public final class TenStackTrial {
    private static final boolean ENABLED = load();

    private TenStackTrial() {}

    private static boolean load() {
        var loader = FabricLoader.getInstance();
        boolean enabled = loader.getEnvironmentType() == EnvType.CLIENT
                && Files.isRegularFile(loader.getGameDir().resolve("config/farlands-ten-stack.enabled"));
        LogUtils.getLogger().info("[FarLands] ten-stack-profile-v1 enabled={}", enabled);
        return enabled;
    }

    public static boolean flag(String key) {
        return Boolean.parseBoolean(System.getProperty(key, Boolean.toString(ENABLED)));
    }

    public static int uploadBudgetMs() {
        return Integer.getInteger("farlands.perf.terrainUploadBudgetMs", ENABLED ? 2 : 0);
    }
}
