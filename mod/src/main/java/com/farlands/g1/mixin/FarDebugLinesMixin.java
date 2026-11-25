package com.farlands.g1.mixin;

import java.util.List;

import com.farlands.g1.util.FarConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a FarLands group to the F3 screen (left column).
 *
 * <p>Shows the active mode, wide flags, exact block/chunk/section coordinates,
 * the packed identity keys actually used by the engine, and chunk status, in
 * the spirit of 26.4's grouped debug facts.</p>
 */
@Mixin(DebugScreenOverlay.class)
public class FarDebugLinesMixin {

    @Inject(method = "extractLines", at = @At("HEAD"))
    private void farlands$addLines(GuiGraphicsExtractor extractor, List<String> lines,
            boolean left, int y, CallbackInfo ci) {
        if (!left || !com.farlands.g1.util.FarConfig.f3Farlands()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        BlockPos pos = mc.player.blockPosition();
        ChunkPos chunk = mc.player.chunkPosition();
        SectionPos section = SectionPos.of(pos);
        lines.add("");
        lines.add("\u2014 FarLands \u2014");
        lines.add("mode=" + FarConfig.mode()
            + " wide=" + Boolean.getBoolean("farlands.wide")
            + " wide2560=" + Boolean.getBoolean("farlands.wide2560"));
        lines.add("block=" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
        lines.add("chunk=" + chunk.x() + ", " + chunk.z()
            + "  section=" + section.x() + ", " + section.y() + ", " + section.z());
        lines.add("blockKey=" + pos.asLong()
            + "  sectionKey=" + section.asLong());
        lines.add("fluidTickLimit=" + FarConfig.fluidTickLimit()
            + " debug=" + FarConfig.debug());
        if (FarConfig.f3ExactCoords()) {
            java.math.BigDecimal bx = new java.math.BigDecimal(mc.player.getX());
            java.math.BigDecimal by = new java.math.BigDecimal(mc.player.getY());
            java.math.BigDecimal bz = new java.math.BigDecimal(mc.player.getZ());
            lines.add("exact=" + bx.setScale(6, java.math.RoundingMode.HALF_UP).toPlainString()
                + " / " + by.setScale(6, java.math.RoundingMode.HALF_UP).toPlainString()
                + " / " + bz.setScale(6, java.math.RoundingMode.HALF_UP).toPlainString());
            double maxAbs = Math.max(Math.abs(mc.player.getX()),
                Math.max(Math.abs(mc.player.getY()), Math.abs(mc.player.getZ())));
            lines.add("precision(double)=" + Math.ulp(maxAbs));
        }
        lines.add("far: forward=" + FarConfig.farBlockForward()
            + " attack=" + FarConfig.farAttackFallback()
            + " pickup=" + FarConfig.farItemPickup()
            + " border=" + FarConfig.farBorderFix());
        if (mc.getSingleplayerServer() != null) {
            var serverLevel = mc.getSingleplayerServer().overworld();
            var holder = serverLevel.getChunk(chunk.x(), chunk.z());
            lines.add("serverChunk=" + (holder == null ? "absent" : holder.getFullStatus().toString()));
        }
    }
}
