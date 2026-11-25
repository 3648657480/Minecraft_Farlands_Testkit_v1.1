package com.farlands.g1.mixin;

import com.farlands.g1.client.debug.FarDebugScreen264;
import com.farlands.g1.util.FarConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the vanilla F3 text with the 26.4-style two-column grouped layout.
 *
 * <p>Falls back to vanilla whenever a debug chart (profiler/FPS/network/
 * lightmap) is shown, so those overlays keep working.</p>
 */
@Mixin(DebugScreenOverlay.class)
public class FarDebugScreenMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void farlands$render264(GuiGraphicsExtractor extractor, CallbackInfo ci) {
        DebugScreenOverlay self = (DebugScreenOverlay) (Object) this;
        if (!FarConfig.f3V264() || !self.showDebugScreen()) {
            return;
        }
        if (self.showProfilerChart() || self.showFpsCharts()
            || self.showNetworkCharts() || self.showLightmapTexture()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        FarDebugScreen264.render(extractor, mc, mc.font);
        ci.cancel();
    }
}
