package com.farlands.g1.mixin;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.farlands.g1.util.FarConfig;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * F3+C copies a ready-to-use teleport command together with the packed
 * identity keys, so a far-coordinate bug can be pasted into a report directly.
 */
@Mixin(KeyboardHandler.class)
public class FarCopyKeyMixin {

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void farlands$copyKeys(long window, int key, KeyEvent event, CallbackInfo ci) {
        final int keyC = 67; // GLFW_KEY_C
        if (key != keyC || !FarConfig.f3Copy()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!mc.options.keyDebugOverlay.isDown()) {
            return;
        }
        BlockPos pos = mc.player.blockPosition();
        SectionPos section = SectionPos.of(pos);
        String text = "/tp @s " + exact(mc.player.getX()) + " " + exact(mc.player.getY())
            + " " + exact(mc.player.getZ()) + "\n"
            + "# dim=" + mc.level.dimension().identifier()
            + " block=" + pos.getX() + "," + pos.getY() + "," + pos.getZ()
            + " chunk=" + mc.player.chunkPosition().x() + "," + mc.player.chunkPosition().z()
            + " section=" + section.x() + "," + section.y() + "," + section.z() + "\n"
            + "# blockKey=" + String.format("0x%016X", pos.asLong())
            + " sectionKey=" + String.format("0x%016X", section.asLong());
        mc.keyboardHandler.setClipboard(text);
        System.out.println("[FarLands-G1] copied tp + identity keys");
        ci.cancel();
    }

    private static String exact(double v) {
        return new BigDecimal(v).setScale(3, RoundingMode.HALF_UP).toPlainString();
    }
}
