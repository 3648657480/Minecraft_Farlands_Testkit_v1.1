package com.farlands.g1.runtime;

import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.world.phys.Vec3;

/**
 * Floating-origin UBO upload, invoked from the patched
 * {@code GlobalSettingsUniform.update(...)}.
 *
 * <p>PORT 26.3: the renderer moved to the renderpearl API and
 * {@code GlobalSettingsUniform.update} changed signature (the partial tick is
 * now a {@code float}); the patcher-side {@code GsuPatch} currently skips on
 * 26.3, so this is a compile-safe placeholder. The renderpearl upload +
 * floating origin is re-implemented in the B-line rework.</p>
 */
public final class GsuHelper {

    private GsuHelper() {
    }

    public static void update(GlobalSettingsUniform gsu, int width, int height, double glintAlpha,
                              long gameTime, float partialTick, int menuBlurRadius,
                              Vec3 cameraPos, boolean useRgss) {
        // B-line 26.3: renderpearl UBO upload + floating render origin.
    }
}
