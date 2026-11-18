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
