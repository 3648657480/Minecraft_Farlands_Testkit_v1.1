package com.farlands.g1.mixin;

import com.farlands.g1.client.WideChunkDebugRenderer;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** C-slice 5: adds wide-chunk gizmos during the debug render pass. */
@Mixin(DebugRenderer.class)
public class DebugRendererWideGizmoMixin {

    @Inject(method = "emitGizmos", at = @At("TAIL"))
    private void farlands$wideGizmos(Frustum frustum, double camX, double camY, double camZ,
            float partialTick, CallbackInfo ci) {
        WideChunkDebugRenderer.emit();
        WideChunkDebugRenderer.emitBlocks();
        WideChunkDebugRenderer.emitFaces();
    }
}
