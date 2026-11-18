package com.farlands.g1.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

/**
 * Client visual-test hook: grabs one screenshot after N client ticks.
 *
 * <p>Opt-in with {@code -Dfarlands.testgen.screenshot=1}; the delay is
 * {@code -Dfarlands.testgen.screenshotAfter} (ticks, default 300). Used to prove
 * rendering changes in this headless-ish environment.</p>
 */
@Mixin(Minecraft.class)
public class ClientScreenshotProbeMixin {

    @Unique
    private static int farlands$screenshotTicks = -1;

    @Inject(method = "tick", at = @At("TAIL"))
    private void farlands$screenshotTick(CallbackInfo ci) {
        if (!Boolean.getBoolean("farlands.testgen.screenshot")) {
            return;
        }
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level == null) {
            return;
        }
        if (farlands$screenshotTicks < 0) {
            farlands$screenshotTicks = 0;
            System.out.println("[SHOT] armed in-world");
            System.out.flush();
        }
        farlands$screenshotTicks++;
        int after = Integer.getInteger("farlands.testgen.screenshotAfter", 300);
        if (farlands$screenshotTicks == after) {
            String name = "farlands-probe-" + System.currentTimeMillis() + ".png";
            File dir = new File(mc.gameDirectory, "screenshots");
            Screenshot.grab(dir, name, mc.gameRenderer.mainRenderTarget(), 1, component -> {
                System.out.println("[SHOT] saved " + name);
                System.out.flush();
            });
            System.out.println("[SHOT] requested " + name);
            System.out.flush();
        }
    }
}
