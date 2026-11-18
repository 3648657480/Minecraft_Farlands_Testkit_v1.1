package com.farlands.g1.client;

import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;

/**
 * C-slice 5: camera-relative debug visual for wide chunks.
 *
 * <p>Uses the 26.3 gizmo API (world-space doubles) instead of the vanilla
 * section grid, so a chunk at wide X/Z can be drawn without touching
 * {@code SectionPos}/{@code RenderSection}. Opt-in with
 * {@code -Dfarlands.testgen.widegizmo=1}.</p>
 */
public final class WideChunkDebugRenderer {

    private WideChunkDebugRenderer() {
    }

    /**
     * Terrain sketch: one gizmo point per exposed block column top. Opt-in with
     * {@code -Dfarlands.testgen.wideblocks=true}.
     */
    /**
     * Terrain faces: filled top-face rects for every exposed block column.
     * Opt-in with {@code -Dfarlands.testgen.widefaces=true}.
     */
    public static void emitFaces() {
        if (!Boolean.getBoolean("farlands.testgen.widefaces")) {
            return;
        }
        for (WideClientChunks.View view : WideClientChunks.views()) {
            double minX = WideChunkPos.x(view.key()) * 16.0;
            double minZ = WideChunkPos.z(view.key()) * 16.0;
            for (var entry : view.sections().entrySet()) {
                var section = entry.getValue();
                if (section == null || section.hasOnlyAir()) {
                    continue;
                }
                int sectionY = entry.getKey();
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 15; y >= 0; y--) {
                            if (!section.getBlockState(x, y, z).isAir()) {
                                double bx = minX + x;
                                double bz = minZ + z;
                                double by = sectionY * 16.0 + y + 1.0;
                                var style = net.minecraft.gizmos.GizmoStyle.fill(0xFFFF6060);
                                Gizmos.rect(
                                    new net.minecraft.world.phys.Vec3(bx, by, bz),
                                    new net.minecraft.world.phys.Vec3(bx + 1.0, by, bz),
                                    new net.minecraft.world.phys.Vec3(bx + 1.0, by, bz + 1.0),
                                    new net.minecraft.world.phys.Vec3(bx, by, bz + 1.0),
                                    style);
                                break;
                            }
                        }
                    }
                }
            }
        }
    }
    public static void emitBlocks() {
        if (!Boolean.getBoolean("farlands.testgen.wideblocks")) {
            return;
        }
        for (WideClientChunks.View view : WideClientChunks.views()) {
            double minX = WideChunkPos.x(view.key()) * 16.0;
            double minZ = WideChunkPos.z(view.key()) * 16.0;
            for (var entry : view.sections().entrySet()) {
                var section = entry.getValue();
                if (section == null || section.hasOnlyAir()) {
                    continue;
                }
                int sectionY = entry.getKey();
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 15; y >= 0; y--) {
                            if (!section.getBlockState(x, y, z).isAir()) {
                                Gizmos.point(new net.minecraft.world.phys.Vec3(
                                    minX + x + 0.5, sectionY * 16.0 + y + 0.5, minZ + z + 0.5),
                                    0xFFFF6060, 1.0f);
                                break;
                            }
                        }
                    }
                }
            }
        }
    }
    public static void emit() {
        if (!Boolean.getBoolean("farlands.testgen.widegizmo")) {
            return;
        }
        for (WideChunkPos key : WideClientChunks.keys()) {
            double minX = WideChunkPos.x(key) * 16.0;
            double minZ = WideChunkPos.z(key) * 16.0;
            AABB box = new AABB(minX, -64.0, minZ, minX + 16.0, 320.0, minZ + 16.0);
            Gizmos.cuboid(box, GizmoStyle.stroke(0xFFFF4040));
        }
    }
}
