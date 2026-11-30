package com.farlands.g1.client.debug;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

import com.farlands.g1.util.FarConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.farlands.g1.mixin.Vec3iLongAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.HitResult;

/**
 * 26.4-style debug screen with FarLands extras: bilingual labels, distance to
 * the packed-coordinate limit, and a colour-coded precision warning.
 */
public final class FarDebugScreen264 {

    /** BlockPos packing limit (27-bit horizontal, see BlockPosPackingPatch). */
    public static final long BLOCK_LIMIT = 67_108_863L;

    private FarDebugScreen264() {
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, Font font) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        float scale = mc.level == null ? 1.0F : (float) FarConfig.f3Scale();
        var pose = g.pose();
        pose.pushMatrix();
        if (scale != 1.0F) {
            pose.scale(scale, scale);
        }
        int width = (int) (mc.getWindow().getGuiScaledWidth() / scale);
        int guiHeight = (int) (mc.getWindow().getGuiScaledHeight() / scale);
        DebugColumn left = new DebugColumn(DebugColumn.Side.LEFT);
        DebugColumn right = new DebugColumn(DebugColumn.Side.RIGHT);
        left.newFrame();
        right.newFrame();

        int maxTop = guiHeight - 24;
        java.util.List<DebugGroupContents> leftGroups = new java.util.ArrayList<>();
        leftGroups.add(position(mc));
        leftGroups.add(farLands(mc));
        if (FarConfig.f3Generator()) {
            leftGroups.add(generator(mc));
        }
        leftGroups.add(world(mc));
        if (FarConfig.f3GroupEnvironment()) {
            leftGroups.add(environment(mc));
        }
        leftGroups.add(targeted(mc));
        for (var contents : leftGroups) {
            if (left.isFull(maxTop)) {
                right.add(contents, g, font, width);
            } else {
                left.add(contents, g, font, width);
            }
        }
        java.util.List<DebugGroupContents> rightGroups = new java.util.ArrayList<>();
        rightGroups.add(system(mc));
        rightGroups.add(performance(mc));
        rightGroups.add(chunks(mc));
        if (FarConfig.f3GroupOptions()) {
            rightGroups.add(options(mc));
        }
        for (var contents : rightGroups) {
            right.add(contents, g, font, width);
        }
        if (FarConfig.f3Bookmarks()) {
            FarBookmarks.tick(mc);
            right.add(bookmarks(mc), g, font, width);
        }
        pose.popMatrix();
    }

    private static void fact(DebugGroupContents c, String name, Object value) {
        c.addFact(name, Component.literal(String.valueOf(value)));
    }

    private static void fact(DebugGroupContents c, String name, Component value) {
        c.addFact(name, value);
    }

    private static Component colored(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(color);
    }

    private static DebugGroupContents position(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.position());
        var player = mc.player;
        BlockPos pos = player.blockPosition();
        Vec3iLongAccessor acc = (Vec3iLongAccessor) pos;
        long bx = acc.farlands$getLongX();
        long by = acc.farlands$getLongY();
        long bz = acc.farlands$getLongZ();
        long chunkX = Math.floorDiv(bx, 16L);
        long chunkZ = Math.floorDiv(bz, 16L);
        long sectionY = Math.floorDiv(by, 16L);
        if (FarConfig.f3SplitXyz()) {
            fact(c, "X", String.format(Locale.ROOT, "%.3f", player.getX()));
            fact(c, "Y", String.format(Locale.ROOT, "%.3f", player.getY()));
            fact(c, "Z", String.format(Locale.ROOT, "%.3f", player.getZ()));
        } else {
            fact(c, "XYZ", String.format(Locale.ROOT, "%.3f / %.3f / %.3f",
                player.getX(), player.getY(), player.getZ()));
        }
        fact(c, F3Text.t("方块", "Block"), bx + ", " + by + ", " + bz);
        fact(c, F3Text.t("区块", "Chunk"), chunkX + ", " + chunkZ);
        fact(c, F3Text.t("区段", "Section"), chunkX + ", " + sectionY + ", " + chunkZ);
        Direction dir = player.getDirection();
        fact(c, F3Text.t("朝向", "Facing"), dir.getName());
        fact(c, F3Text.t("偏航", "Yaw"), Math.round(player.getYRot()));
        fact(c, F3Text.t("俯仰", "Pitch"), Math.round(player.getXRot()));
        fact(c, F3Text.t("维度", "Dimension"), mc.level.dimension().identifier());
        return c;
    }

    private static DebugGroupContents farLands(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.farLands());
        BlockPos pos = mc.player.blockPosition();
        SectionPos section = SectionPos.of(pos);
        fact(c, F3Text.t("模式", "Mode"), FarConfig.mode());
        fact(c, "Wide", Boolean.getBoolean("farlands.wide"));
        fact(c, "Wide2560", Boolean.getBoolean("farlands.wide2560"));
        fact(c, "BlockKey", String.format("0x%016X", pos.asLong()));
        fact(c, "SectionKey", String.format("0x%016X", section.asLong()));

        long roomX = BLOCK_LIMIT - Math.abs((long) pos.getX());
        long roomZ = BLOCK_LIMIT - Math.abs((long) pos.getZ());
        long room = Math.min(roomX, roomZ);
        ChatFormatting roomColor = room < 1_000_000L ? ChatFormatting.RED
            : room < 10_000_000L ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
        fact(c, F3Text.t("上限", "Limit"), colored(String.valueOf(BLOCK_LIMIT), roomColor));
        fact(c, F3Text.t("距上限", "To limit"), colored(String.valueOf(room), roomColor));
        if (room < 0) {
            fact(c, F3Text.t("警告", "Warning"),
                colored(F3Text.t("已超出打包上限，交互/物理将失效", "Beyond packed limit: interactions break"),
                    ChatFormatting.RED));
        }

        if (FarConfig.f3ExactCoords()) {
            if (FarConfig.f3SplitXyz()) {
                fact(c, F3Text.t("精确 X", "Exact X"), exact(mc.player.getX()));
                fact(c, F3Text.t("精确 Y", "Exact Y"), exact(mc.player.getY()));
                fact(c, F3Text.t("精确 Z", "Exact Z"), exact(mc.player.getZ()));
            } else {
                fact(c, F3Text.t("精确", "Exact"), exact(mc.player.getX()) + " / "
                    + exact(mc.player.getY()) + " / " + exact(mc.player.getZ()));
            }
            double maxAbs = Math.max(Math.abs(mc.player.getX()),
                Math.max(Math.abs(mc.player.getY()), Math.abs(mc.player.getZ())));
            double ulp = Math.ulp(maxAbs);
            ChatFormatting precisionColor = ulp > 1.0 / 16.0 ? ChatFormatting.RED
                : ulp > 1.0 / 64.0 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
            fact(c, F3Text.t("精度", "Precision"), colored(String.valueOf(ulp), precisionColor));
        }
        return c;
    }

    private static DebugGroupContents generator(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.generator());
        int minY = mc.level.getMinY();
        int height = mc.level.getHeight();
        fact(c, F3Text.t("高度范围", "Y range"), minY + " .. " + (minY + height - 1));
        fact(c, F3Text.t("高度", "Height"), height);
        if (mc.getSingleplayerServer() != null) {
            var serverLevel = mc.getSingleplayerServer().overworld();
            var gen = serverLevel.getChunkSource().getGenerator();
            fact(c, F3Text.t("种子", "Seed"), serverLevel.getSeed());
            fact(c, F3Text.t("类型", "Type"), gen.getClass().getSimpleName());
            fact(c, F3Text.t("群系源", "Biome source"), gen.getBiomeSource().getClass().getSimpleName());
            try {
                var randomState = serverLevel.getChunkSource().getGeneratorState().randomState();
                var sampler = randomState.createClimateSampler(
                    net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED);
                BlockPos p = mc.player.blockPosition();
                var point = sampler.sample(p.getX(), p.getY(), p.getZ());
                fact(c, "Continents", climate(point.continentalness()));
                fact(c, "Erosion", climate(point.erosion()));
                fact(c, "Depth", climate(point.depth()));
                fact(c, "Temperature", climate(point.temperature()));
                fact(c, "Vegetation", climate(point.humidity()));
                fact(c, "Ridges", climate(point.weirdness()));
            } catch (Throwable t2) {
                fact(c, F3Text.t("气候噪声", "Climate"), "-");
            }
        } else {
            fact(c, F3Text.t("种子", "Seed"), "-");
        }
        return c;
    }

    private static DebugGroupContents world(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.world());
        BlockPos pos = mc.player.blockPosition();
        mc.level.getBiome(pos).unwrapKey().ifPresent(k -> fact(c, F3Text.t("群系", "Biome"), k.identifier()));
        fact(c, F3Text.t("光照", "Light"), mc.level.getMaxLocalRawBrightness(pos));
        fact(c, F3Text.t("时间", "DayTime"), mc.level.getDefaultClockTime());
        return c;
    }

    private static DebugGroupContents environment(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.environment());
        fact(c, F3Text.t("雨", "Rain"), String.format(Locale.ROOT, "%.2f", mc.level.getRainLevel(1.0F)));
        fact(c, F3Text.t("雷", "Thunder"), String.format(Locale.ROOT, "%.2f", mc.level.getThunderLevel(1.0F)));
        return c;
    }

    private static DebugGroupContents targeted(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.target());
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) {
            fact(c, F3Text.t("类型", "Type"), mc.hitResult.getType());
            var hit = mc.hitResult.getLocation();
            if (FarConfig.f3SplitXyz()) {
                fact(c, F3Text.t("命中 X", "Hit X"), String.format(Locale.ROOT, "%.3f", hit.x));
                fact(c, F3Text.t("命中 Y", "Hit Y"), String.format(Locale.ROOT, "%.3f", hit.y));
                fact(c, F3Text.t("命中 Z", "Hit Z"), String.format(Locale.ROOT, "%.3f", hit.z));
            } else {
                fact(c, F3Text.t("位置", "Pos"), hit);
            }
            if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult block) {
                var state = mc.level.getBlockState(block.getBlockPos());
                fact(c, F3Text.t("方块", "Block"), state.getBlock());
                fact(c, F3Text.t("状态", "State"), state);
            }
            if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult entity) {
                fact(c, F3Text.t("实体", "Entity"), entity.getEntity().getType());
            }
        } else {
            fact(c, F3Text.t("类型", "Type"), "MISS");
        }
        return c;
    }

    private static DebugGroupContents system(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.system());
        if (FarConfig.f3HwInfo()) {
            try {
                var processor = new oshi.SystemInfo().getHardware().getProcessor();
                fact(c, "CPU", processor.getProcessorIdentifier().getName()
                    .replaceAll("\\s+", " ") + " x" + processor.getLogicalProcessorCount());
            } catch (Throwable t) {
                fact(c, "CPU", "unknown");
            }
            var device = com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo();
            fact(c, "GPU", device.name() + " (" + device.vendorName() + ")");
            fact(c, F3Text.t("驱动", "Driver"), firstLine(device.driverInfo()));
            fact(c, F3Text.t("分辨率", "Resolution"), mc.getWindow().getScreenWidth() + "x"
                + mc.getWindow().getScreenHeight());
        } else {
            fact(c, "Java", System.getProperty("java.version"));
            fact(c, "OS", System.getProperty("os.name"));
        }
        Runtime rt = Runtime.getRuntime();
        fact(c, F3Text.t("内存", "Memory"), (rt.totalMemory() - rt.freeMemory()) / 1048576L
            + " / " + rt.maxMemory() / 1048576L + " MB");
        return c;
    }

    private static DebugGroupContents performance(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.performance());
        fact(c, "FPS", mc.getFps());
        fact(c, F3Text.t("实体", "Entities"), mc.level == null ? 0
            : com.google.common.collect.Iterables.size(mc.level.entitiesForRendering()));
        fact(c, "TX", String.format(Locale.ROOT, "%.1f pkt/s  %.1f KB/s",
            com.farlands.g1.util.FarNetStats.txPacketRate(),
            com.farlands.g1.util.FarNetStats.txRateKbps()));
        fact(c, "RX", String.format(Locale.ROOT, "%.1f pkt/s  %.1f KB/s",
            com.farlands.g1.util.FarNetStats.rxPacketRate(),
            com.farlands.g1.util.FarNetStats.rxRateKbps()));
        return c;
    }

    private static DebugGroupContents chunks(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.chunks());
        if (mc.level == null || mc.player == null) {
            return c;
        }
        var source = mc.level.getChunkSource();
        fact(c, F3Text.t("已加载", "Loaded"), source.getLoadedChunksCount());
        var clientChunk = mc.level.getChunk(mc.player.chunkPosition().x(),
            mc.player.chunkPosition().z());
        fact(c, F3Text.t("客户端", "Client"), clientChunk.getPersistedStatus());
        int nonEmpty = 0;
        for (var section : clientChunk.getSections()) {
            if (!section.hasOnlyAir()) {
                nonEmpty++;
            }
        }
        fact(c, F3Text.t("区段", "Sections"), nonEmpty + "/" + clientChunk.getSections().length);
        if (FarConfig.f3Sidecar() && mc.getSingleplayerServer() != null) {
            var serverLevel = mc.getSingleplayerServer().overworld();
            boolean present = com.farlands.g1.y.FarChunkStore.exists(serverLevel,
                mc.player.chunkPosition());
            fact(c, F3Text.t("侧车", "Sidecar"),
                present ? F3Text.t("已有", "present") : F3Text.t("无", "absent"));
        }
        if (mc.getSingleplayerServer() != null) {
            var serverLevel = mc.getSingleplayerServer().overworld();
            // Never block the render thread on chunk loading; an unloaded chunk is "absent".
            var holder = serverLevel.getChunkSource().getChunkNow(
                mc.player.chunkPosition().x(), mc.player.chunkPosition().z());
            fact(c, F3Text.t("服务端", "Server"), holder == null ? "absent" : holder.getFullStatus());
        }
        return c;
    }

    private static DebugGroupContents bookmarks(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.bookmarks());
        var list = FarBookmarks.recent();
        if (list.isEmpty()) {
            c.addLine(F3Text.t("(无)", "(none)"));
            return c;
        }
        int i = 1;
        for (var entry : list) {
            fact(c, "#" + i, entry.x() + ", " + entry.z());
            i++;
        }
        return c;
    }

    private static DebugGroupContents options(Minecraft mc) {
        var c = new DebugGroupContents(DebugGroups.options());
        fact(c, F3Text.t("F3 分组", "F3 group"), FarConfig.f3Farlands());
        fact(c, F3Text.t("精确坐标", "Exact coords"), FarConfig.f3ExactCoords());
        fact(c, F3Text.t("方块直发", "Block forward"), FarConfig.farBlockForward());
        fact(c, F3Text.t("攻击回退", "Attack fallback"), FarConfig.farAttackFallback());
        fact(c, F3Text.t("拾取回退", "Pickup fallback"), FarConfig.farItemPickup());
        fact(c, F3Text.t("边界修正", "Border fix"), FarConfig.farBorderFix());
        fact(c, F3Text.t("侧车保存", "Wide chunk save"), FarConfig.wideChunkSave());
        return c;
    }

    private static String climate(long quantized) {
        return String.format(Locale.ROOT, "%.4f",
            net.minecraft.world.level.biome.Climate.unquantizeCoord(quantized));
    }

    private static String firstLine(String text) {
        if (text == null) {
            return "-";
        }
        int nl = text.indexOf(10);
        return nl < 0 ? text : text.substring(0, nl);
    }

    private static String exact(double v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_UP).toPlainString();
    }
}
