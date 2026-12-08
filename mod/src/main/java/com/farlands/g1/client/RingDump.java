package com.farlands.g1.client;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

/** Read-only snapshot of the loaded columns in the current render window. */
public final class RingDump {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LIMIT = 24;
    private static final int COLUMN_CENTER = 8;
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
            double deltaZ = z * 16.0 + COLUMN_CENTER - player.getZ();
            for (int dx = -radius; dx <= radius; dx++) {
                int x = center.x() + dx;
                var chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk == null || !chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)) continue;
                double deltaX = x * 16.0 + COLUMN_CENTER - player.getX();
                columns.add(new Column(x, z, chunk, deltaX * deltaX + deltaZ * deltaZ));
            }
        }
        columns.sort(Comparator.comparingDouble(Column::distanceSquared).reversed());

        var tracker = tracker(minecraft);
        double edgeDistance = Math.max(0, radius - 2) * 16.0;
        double edgeDistanceSquared = edgeDistance * edgeDistance;
        int logged = 0;
        int surfaceSections = 0;
        int noMesh = 0;
        int darkMesh = 0;
        int okMesh = 0;
        var block = new BlockPos.MutableBlockPos();
        LOGGER.info("[RingDump] begin probe=ring-dump-v2 epoch={} player={} origin={} viewDistance={}",
                frame.epoch(), playerPos, xyz(origin.x(), origin.y(), origin.z()), radius);
        for (var column : columns) {
            boolean detail = logged < LIMIT;
            boolean atEdge = column.distanceSquared() >= edgeDistanceSquared;
            if (!detail && !atEdge) break;
            int surfaceY = column.chunk().getHeight(Heightmap.Types.WORLD_SURFACE, COLUMN_CENTER, COLUMN_CENTER);
            if (surfaceY < level.getMinY()) continue; // This block column is all air.
            int sectionY = SectionPos.blockToSectionCoord(surfaceY);
            block.set(SectionPos.sectionToBlockCoord(column.x(), COLUMN_CENTER), surfaceY,
                    SectionPos.sectionToBlockCoord(column.z(), COLUMN_CENTER));
            var render = view.getRenderSectionAt(block);
            boolean hasMesh = render != null && render.getSectionMesh() != CompiledSectionMesh.UNCOMPILED;

            // Read the light incident on the top face, above the potentially opaque surface block.
            block.setY(surfaceY + 1);
            int sky = detail || hasMesh ? level.getBrightness(LightLayer.SKY, block) : 0;
            int blockLight = detail || (hasMesh && sky == 0) ? level.getBrightness(LightLayer.BLOCK, block) : 0;
            if (atEdge) {
                surfaceSections++;
                if (!hasMesh) {
                    noMesh++;
                } else if (sky > 0) {
                    okMesh++;
                } else if (blockLight == 0) {
                    darkMesh++;
                }
            }
            if (detail) {
                var dirtyState = tracker == null ? null : tracker.getDirtyState(
                        SectionPos.asLong(column.x(), sectionY, column.z()));
                boolean dirty = (dirtyState != null && dirtyState.isDirty())
                        || (render != null && ClientRenderShift.hasPendingCompile(render));
                var x = origin.x().add(BigInteger.valueOf(column.x()));
                var z = origin.z().add(BigInteger.valueOf(column.z()));
                LOGGER.info("[RingDump] column=({},{}) surfaceY={} section={} hasMesh={} sky={} block={} dirty={}",
                        x, z, surfaceY, xyz(x, sectionY, z), hasMesh, sky, blockLight, dirty);
                logged++;
            }
        }
        LOGGER.info("[RingDump] survey surface={} noMesh={} darkMesh={} okMesh={}",
                surfaceSections, noMesh, darkMesh, okMesh);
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
