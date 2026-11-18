package com.farlands.g1.mixin;

import com.farlands.g1.client.WideClientChunks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

/**
 * C-demo: one-property client visual check.
 *
 * <p>With {@code -Dfarlands.testgen.clientdemo=true}, after the singleplayer
 * world loads this loads the first {@code farlands_chunks/*.g1c} sidecar into
 * the wide client store, enables the wide gizmo and holds the player at the
 * chunk's origin so a screenshot shows the debug box.</p>
 */
@Mixin(Minecraft.class)
public class ClientDemoMixin {

    @Unique private int farlands$demoTicks;
    @Unique private boolean farlands$demoArmed;
    @Unique private double farlands$demoX;
    @Unique private double farlands$demoZ;

    @Inject(method = "tick", at = @At("TAIL"))
    private void farlands$demo(CallbackInfo ci) {
        if (!Boolean.getBoolean("farlands.testgen.clientdemo")) {
            return;
        }
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!farlands$demoArmed) {
            farlands$demoTicks++;
            if (farlands$demoTicks < 40) {
                return; // let the world settle
            }
            if (mc.getSingleplayerServer() == null) {
                System.out.println("[CLIENTDEMO] singleplayer only");
                System.out.flush();
                farlands$demoArmed = true;
                return;
            }
            Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
            Path dir = root.resolve("farlands_chunks");
            int loaded = WideClientChunks.loadFromDirectory(dir,
                mc.level.palettedContainerFactory());
            System.setProperty("farlands.testgen.widegizmo", "true");
            System.setProperty("farlands.testgen.wideblocks", "true");
            System.setProperty("farlands.testgen.widefaces", "true");
            var payload = WideClientChunks.firstPayload();
            if (payload != null) {
                farlands$demoX = payload.chunkX() * 16.0 + 8.0;
                farlands$demoZ = payload.chunkZ() * 16.0 + 8.0;
            }
            System.out.println("[CLIENTDEMO] loaded=" + loaded + " target=" + farlands$demoX
                + "," + farlands$demoZ);
            System.out.flush();
            farlands$demoArmed = true;
            return;
        }
        if (farlands$demoX != 0.0 || farlands$demoZ != 0.0) {
            // Hold the client player at the wide chunk; the camera follows.
            mc.player.setPos(farlands$demoX, 100.0, farlands$demoZ);
        }
    }
}
