package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Util;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;

/** Read-only snapshot of the loaded columns in the current render window. */
public final class RingDump {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LIMIT = 32;
    private static final Field TRACKER =
            ClientFrameSwitch.field(LevelExtractor.class, "sectionUpdateTracker");

    private record Column(int x, int z, LevelChunk chunk, double distanceSquared) {}

    private RingDump() {}

    public static void capture(Minecraft minecraft) {
        var player = minecraft.player;
        var level = minecraft.level;
        var view = minecraft.levelRenderer.viewArea();
        if (player == null || level == null || view == null) return;

        var frame = ((ClientFrameLevel) level).farlands$frame();
        var origin = frame.origin();
        String playerPos = xyz(absoluteBlock(player.getX(), origin.x()), player.getY(),
                absoluteBlock(player.getZ(), origin.z()));
        var center = view.getCameraSectionPos();
        int radius = view.getViewDistance();
        var columns = new ArrayList<Column>();
        for (int dz = -radius; dz <= radius; dz++) {
            int z = center.z() + dz;
            double deltaZ = z * 16.0 + 8 - player.getZ();
            for (int dx = -radius; dx <= radius; dx++) {
                int x = center.x() + dx;
                var chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk == null) continue;
                double deltaX = x * 16.0 + 8 - player.getX();
                columns.add(new Column(x, z, chunk, deltaX * deltaX + deltaZ * deltaZ));
            }
        }
        columns.sort(Comparator.comparingDouble(Column::distanceSquared).reversed());

        var tracker = tracker(minecraft);
        int sections = 0;
        int dark = 0;
        int skyZero = 0;
        int noMesh = 0;
        int[] skyHistogram = new int[16];
        int firstAbove = Math.clamp(SectionPos.blockToSectionCoord(player.getY() - 8) + 1,
                view.minSectionY(), view.maxSectionY() + 1);
        LOGGER.info("[RingDump] begin probe=ring-dump-v1 epoch={} player={} origin={}",
                frame.epoch(), playerPos, xyz(origin.x(), origin.y(), origin.z()));
        for (var column : columns) {
            // Within one column the horizontal distance ties. Sample nearest player Y first.
            int above = firstAbove;
            int below = above - 1;
            while (sections < LIMIT && (below >= view.minSectionY() || above <= view.maxSectionY())) {
                int y;
                if (below >= view.minSectionY()
                        && (above > view.maxSectionY() || player.getY() <= (below + above) * 8.0 + 8)) {
                    y = below--;
                } else {
                    y = above++;
                }
                var pos = SectionPos.of(column.x(), y, column.z());
                var block = pos.center();
                var render = view.getRenderSectionAt(block);
                var mesh = render == null ? CompiledSectionMesh.UNCOMPILED : render.getSectionMesh();
                boolean hasMesh = mesh != CompiledSectionMesh.UNCOMPILED;
                long start = mesh.getCompileTaskStartTime();
                long compiledAgoMs = start == 0 ? -1 : (Util.getNanos() - start) / 1_000_000;
                var dirtyState = tracker == null ? null : tracker.getDirtyState(pos.asLong());
                boolean dirty = (dirtyState != null && dirtyState.isDirty())
                        || (render != null && ClientRenderShift.hasPendingCompile(render));
                int sky = level.getBrightness(LightLayer.SKY, block);
                int blockLight = level.getBrightness(LightLayer.BLOCK, block);
                boolean empty = column.chunk().getSection(level.getSectionIndexFromSectionY(y)).hasOnlyAir();

                sections++;
                skyHistogram[sky]++;
                if (sky == 0) {
                    skyZero++;
                    if (blockLight == 0) dark++;
                }
                if (!hasMesh) noMesh++;

                LOGGER.info("[RingDump] pos={} hasMesh={} sky={} block={} dirty={} compiledAgoMs={} empty={}",
                        xyz(origin.x().add(BigInteger.valueOf(column.x())), y,
                                origin.z().add(BigInteger.valueOf(column.z()))),
                        hasMesh, sky, blockLight, dirty, compiledAgoMs, empty);
            }
            if (sections == LIMIT) break;
        }
        LOGGER.info("[RingDump] epoch={} player={} sections={} dark={} skyZero={} noMesh={}",
                frame.epoch(), playerPos, sections, dark, skyZero, noMesh);
        if (dark > 0 && noMesh == 0) {
            LOGGER.info("[RingDump] skyHistogram[0..15]={}", Arrays.toString(skyHistogram));
        }
    }

    private static SectionUpdateTracker tracker(Minecraft minecraft) {
        try {
            return (SectionUpdateTracker) TRACKER.get(minecraft.levelExtractor);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read section dirty tracker", failure);
        }
    }

    private static String absoluteBlock(double local, BigInteger sectionOrigin) {
        return BigDecimal.valueOf(local).add(new BigDecimal(sectionOrigin.shiftLeft(4))).toPlainString();
    }

    private static String xyz(Object x, Object y, Object z) {
        return "(" + x + "," + y + "," + z + ")";
    }
}
