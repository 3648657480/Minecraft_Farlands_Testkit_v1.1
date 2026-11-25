package com.farlands.g1.client.debug;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

import com.farlands.g1.util.FarConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.HitResult;

/**
 * 26.4-style debug screen: two {@link DebugColumn}s of {@link DebugGroup}s,
 * each row a {@link DebugFact} (name right-aligned, value left-aligned).
 */
public final class FarDebugScreen264 {

    private FarDebugScreen264() {
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, Font font) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        int width = mc.getWindow().getGuiScaledWidth();
        DebugColumn left = new DebugColumn(DebugColumn.Side.LEFT);
        DebugColumn right = new DebugColumn(DebugColumn.Side.RIGHT);
        left.newFrame();
        right.newFrame();

        left.add(position(mc), g, font, width);
        left.add(farLands(mc), g, font, width);
        left.add(world(mc), g, font, width);
        left.add(environment(mc), g, font, width);
        left.add(targeted(mc), g, font, width);

        right.add(system(mc), g, font, width);
        right.add(performance(mc), g, font, width);
        right.add(chunks(mc), g, font, width);
        right.add(options(mc), g, font, width);
    }

    private static void fact(DebugGroupContents c, String name, Object value) {
        c.addFact(name, Component.literal(String.valueOf(value)));
    }

    private static DebugGroupContents position(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.POSITION);
        var player = mc.player;
        BlockPos pos = player.blockPosition();
        ChunkPos chunk = player.chunkPosition();
        SectionPos section = SectionPos.of(pos);
        fact(c, "XYZ", String.format(Locale.ROOT, "%.3f / %.3f / %.3f",
            player.getX(), player.getY(), player.getZ()));
        fact(c, "Block", pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
        fact(c, "Chunk", chunk.x() + ", " + chunk.z());
        fact(c, "Section", section.x() + ", " + section.y() + ", " + section.z());
        Direction dir = player.getDirection();
        fact(c, "Facing", dir.getName() + "  yaw=" + Math.round(player.getYRot())
            + " pitch=" + Math.round(player.getXRot()));
        fact(c, "Dimension", mc.level.dimension().identifier());
        return c;
    }

    private static DebugGroupContents farLands(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.FARLANDS);
        BlockPos pos = mc.player.blockPosition();
        SectionPos section = SectionPos.of(pos);
        fact(c, "Mode", FarConfig.mode());
        fact(c, "Wide", Boolean.getBoolean("farlands.wide"));
        fact(c, "Wide2560", Boolean.getBoolean("farlands.wide2560"));
        fact(c, "BlockKey", pos.asLong());
        fact(c, "SectionKey", section.asLong());
        fact(c, "FluidTickLimit", FarConfig.fluidTickLimit());
        fact(c, "Debug", FarConfig.debug());
        if (FarConfig.f3ExactCoords()) {
            fact(c, "Exact", exact(mc.player.getX()) + " / " + exact(mc.player.getY())
                + " / " + exact(mc.player.getZ()));
            double maxAbs = Math.max(Math.abs(mc.player.getX()),
                Math.max(Math.abs(mc.player.getY()), Math.abs(mc.player.getZ())));
            fact(c, "Precision", Math.ulp(maxAbs));
        }
        return c;
    }

    private static DebugGroupContents world(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.WORLD);
        BlockPos pos = mc.player.blockPosition();
        mc.level.getBiome(pos).unwrapKey().ifPresent(k -> fact(c, "Biome", k.identifier()));
        fact(c, "Light", mc.level.getMaxLocalRawBrightness(pos));
        fact(c, "DayTime", mc.level.getDefaultClockTime());
        fact(c, "Difficulty", mc.level.getDifficulty());
        return c;
    }

    private static DebugGroupContents environment(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.ENVIRONMENT);
        fact(c, "Rain", String.format(Locale.ROOT, "%.2f", mc.level.getRainLevel(1.0F)));
        fact(c, "Thunder", String.format(Locale.ROOT, "%.2f", mc.level.getThunderLevel(1.0F)));
        return c;
    }

    private static DebugGroupContents targeted(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.TARGET);
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) {
            fact(c, "Type", mc.hitResult.getType());
            fact(c, "Pos", mc.hitResult.getLocation());
            if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult block) {
                fact(c, "Block", mc.level.getBlockState(block.getBlockPos()));
            }
            if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult entity) {
                fact(c, "Entity", entity.getEntity().getType());
            }
        } else {
            fact(c, "Type", "MISS");
        }
        return c;
    }

    private static DebugGroupContents system(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.SYSTEM);
        fact(c, "Java", System.getProperty("java.version"));
        fact(c, "OS", System.getProperty("os.name"));
        Runtime rt = Runtime.getRuntime();
        fact(c, "Memory", (rt.totalMemory() - rt.freeMemory()) / 1048576L
            + " / " + rt.maxMemory() / 1048576L + " MB");
        return c;
    }

    private static DebugGroupContents performance(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.PERFORMANCE);
        fact(c, "FPS", mc.getFps());
        fact(c, "Entities", mc.level == null ? 0
            : com.google.common.collect.Iterables.size(mc.level.entitiesForRendering()));
        return c;
    }

    private static DebugGroupContents chunks(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.CHUNKS);
        if (mc.level == null || mc.player == null) {
            return c;
        }
        var source = mc.level.getChunkSource();
        fact(c, "Loaded", source.getLoadedChunksCount());
        var clientChunk = mc.level.getChunk(mc.player.chunkPosition().x(),
            mc.player.chunkPosition().z());
        fact(c, "Client", clientChunk.getPersistedStatus());
        int nonEmpty = 0;
        for (var section : clientChunk.getSections()) {
            if (!section.hasOnlyAir()) {
                nonEmpty++;
            }
        }
        fact(c, "Sections", nonEmpty + "/" + clientChunk.getSections().length);
        if (mc.getSingleplayerServer() != null) {
            var serverLevel = mc.getSingleplayerServer().overworld();
            var holder = serverLevel.getChunk(mc.player.chunkPosition().x(),
                mc.player.chunkPosition().z());
            fact(c, "Server", holder == null ? "absent" : holder.getFullStatus());
        }
        return c;
    }

    private static DebugGroupContents options(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.OPTIONS);
        fact(c, "F3 group", FarConfig.f3Farlands());
        fact(c, "Exact coords", FarConfig.f3ExactCoords());
        fact(c, "Block forward", FarConfig.farBlockForward());
        fact(c, "Attack fallback", FarConfig.farAttackFallback());
        fact(c, "Pickup fallback", FarConfig.farItemPickup());
        fact(c, "Border fix", FarConfig.farBorderFix());
        fact(c, "Wide chunk save", FarConfig.wideChunkSave());
        return c;
    }

    private static String exact(double v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_UP).toPlainString();
    }
}
