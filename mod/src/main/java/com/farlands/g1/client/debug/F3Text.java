package com.farlands.g1.client.debug;

import com.farlands.g1.util.FarConfig;
import net.minecraft.client.Minecraft;

/** F3 language helper: auto follows the game language, or force zh/en. */
public final class F3Text {

    private F3Text() {
    }

    public static boolean chinese() {
        String lang = FarConfig.f3Lang();
        if ("zh".equalsIgnoreCase(lang)) {
            return true;
        }
        if ("en".equalsIgnoreCase(lang)) {
            return false;
        }
        String selected = Minecraft.getInstance().getLanguageManager().getSelected();
        return selected != null && selected.toLowerCase(java.util.Locale.ROOT).startsWith("zh");
    }

    public static String t(String cn, String en) {
        return chinese() ? cn : en;
    }
}
