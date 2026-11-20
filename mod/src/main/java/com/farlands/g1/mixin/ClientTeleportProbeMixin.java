package com.farlands.g1.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-real test hook: teleports the singleplayer player to a far position via the
 * integrated server console, so vanilla chunk loading/rendering/collision at
 * that position can be inspected by hand.
 *
 * <p>Opt-in with {@code -Dfarlands.testgen.clienttp=<x>,<y>,<z>}.</p>
 */
@Mixin(Minecraft.class)
public class ClientTeleportProbeMixin {

    @Unique private int farlands$tpTicks;
    @Unique private boolean farlands$tpDone;
    @Unique private Object farlands$lastLevel;

    @Inject(method = "tick", at = @At("TAIL"))
    private void farlands$teleport(CallbackInfo ci) {
        String spec = System.getProperty("farlands.testgen.clienttp");
        if (spec == null || spec.isEmpty()) {
            return;
        }
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level != farlands$lastLevel) {
            farlands$lastLevel = mc.level;
            farlands$tpTicks = 0;
            farlands$tpDone = false;
        }
        if (farlands$tpDone) {
            return;
        }
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) {
            return;
        }
        farlands$tpTicks++;
        if (farlands$tpTicks < 60) {
            return;
        }
        farlands$tpDone = true;
        String[] p = spec.split(",");
        String command = "tp @p " + p[0].trim() + " " + p[1].trim() + " " + p[2].trim();
        try {
            var server = mc.getSingleplayerServer();
            server.getCommands().getDispatcher().execute("gamemode creative @p",
                server.createCommandSourceStack());
            int result = server.getCommands().getDispatcher().execute(command,
                server.createCommandSourceStack());
            System.out.println("[CLIENTTP] result=" + result + " cmd=" + command);
            var sl = server.overworld();
            int tcx = ((int) Math.floor(Double.parseDouble(p[0].trim()))) >> 4;
            int tcz = ((int) Math.floor(Double.parseDouble(p[2].trim()))) >> 4;
            var tchunk = sl.getChunk(tcx, tcz);
            System.out.println("[CLIENTTP] playerChunk=" + tcx + "," + tcz
                + " fullStatus=" + (tchunk == null ? "null" : tchunk.getFullStatus())
                + " loaded=" + (tchunk != null));
        } catch (Throwable t) {
            System.out.println("[CLIENTTP] FAILED " + t);
            t.printStackTrace(System.out);
        }
        System.out.flush();
    }
}
