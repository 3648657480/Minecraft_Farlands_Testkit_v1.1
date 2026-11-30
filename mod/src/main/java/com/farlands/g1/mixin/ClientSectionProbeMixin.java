package com.farlands.g1.mixin;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.SectionPos;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class ClientSectionProbeMixin {
    @Unique private static final Logger FARLANDS_SECTION_LOGGER = LogUtils.getLogger();
    @Unique private static final boolean FARLANDS_SECTION_PROBE =
            Boolean.parseBoolean(System.getProperty("farlands.testgen.clientChunkProbe", "true"));

    @Shadow private ViewArea viewArea;
    @Shadow public abstract ObjectArrayList<RenderSection> visibleSections();
    @Shadow @Final private SectionOcclusionGraph sectionOcclusionGraph;

    @Unique private WeakReference<ClientPacketListener> farlands$connection = new WeakReference<>(null);
    @Unique private int farlands$targetFrames;
    @Unique private int farlands$dispatchLines;

    @Inject(method = "compileSections", at = @At("RETURN"))
    private void farlands$sampleRenderSection(CameraRenderState camera, CallbackInfo ci) {
        if (!FARLANDS_SECTION_PROBE || camera.blockPos == null || viewArea == null
                || !farlands$isTarget(SectionPos.blockToSectionCoord(camera.blockPos.getX()),
                        SectionPos.blockToSectionCoord(camera.blockPos.getZ()))
                || !farlands$hasSession() || farlands$targetFrames >= 180) {
            return;
        }
        int frame = ++farlands$targetFrames;
        if (frame != 1 && frame != 60 && frame != 180) {
            return;
        }

        var pos = camera.blockPos;
        int x = SectionPos.blockToSectionCoord(pos.getX());
        int y = SectionPos.blockToSectionCoord(pos.getY());
        int z = SectionPos.blockToSectionCoord(pos.getZ());
        RenderSection section = viewArea.getRenderSectionAt(pos);
        var mesh = section == null ? null : section.getSectionMesh();
        var center = viewArea.getCameraSectionPos();
        var box = section == null ? null : section.getBoundingBox();
        FARLANDS_SECTION_LOGGER.info(
                "[ClientProbe] render section=({},{},{}) frame={} center={} keyX={} eastKeyX={} slot={} graph={} frustum={} mesh={} boxX={}..{}",
                x, y, z, frame, center, SectionPos.x(SectionPos.asLong(x, y, z)),
                SectionPos.x(SectionPos.asLong(x + 1, y, z)), section != null,
                section != null && sectionOcclusionGraph.getNode(section) != null,
                section != null && visibleSections().contains(section),
                mesh == null ? "none" : mesh == CompiledSectionMesh.UNCOMPILED ? "uncompiled"
                        : mesh.hasRenderableLayers() ? "geometry" : "empty",
                box == null ? null : box.minX, box == null ? null : box.maxX);
    }

    @Redirect(method = "compileSections", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;"
                    + "compileSync(Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;)V"))
    private void farlands$compileSync(RenderSection section, RenderSectionRegion region) {
        farlands$logDispatch(section, "sync");
        section.compileSync(region);
    }

    @Redirect(method = "compileSections", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;"
                    + "compileAsync(Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;)V"))
    private void farlands$compileAsync(RenderSection section, RenderSectionRegion region) {
        farlands$logDispatch(section, "async");
        section.compileAsync(region);
    }

    @Unique
    private void farlands$logDispatch(RenderSection section, String mode) {
        if (!FARLANDS_SECTION_PROBE) {
            return;
        }
        long node = section.getSectionNode();
        int x = SectionPos.x(node);
        int z = SectionPos.z(node);
        if (farlands$isTarget(x, z) && farlands$hasSession() && farlands$dispatchLines < 4) {
            ++farlands$dispatchLines;
            FARLANDS_SECTION_LOGGER.info("[ClientProbe] compile section=({},{},{}) dispatch={}",
                    x, SectionPos.y(node), z, mode);
        }
    }

    @Unique
    private boolean farlands$hasSession() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return false;
        }
        if (farlands$connection.get() != connection) {
            farlands$connection = new WeakReference<>(connection);
            farlands$targetFrames = 0;
            farlands$dispatchLines = 0;
        }
        return true;
    }

    @Unique
    private static boolean farlands$isTarget(int x, int z) {
        return x == 134_217_727 && z == 0;
    }
}
