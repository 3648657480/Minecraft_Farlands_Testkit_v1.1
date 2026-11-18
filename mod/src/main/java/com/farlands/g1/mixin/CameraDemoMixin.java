package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientDemoState;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C demo: moves only the render camera to the wide chunk.
 *
 * <p>Applied after {@code Camera.update}, before the render state is extracted.
 * The player entity is untouched, so the integrated server does no far chunk
 * tracking (no int-view storms, no watchdog stalls).</p>
 */
@Mixin(Camera.class)
public abstract class CameraDemoMixin {

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "update", at = @At("TAIL"))
    private void farlands$demoCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (ClientDemoState.active()) {
            setPosition(ClientDemoState.x(), ClientDemoState.y(), ClientDemoState.z());
        }
    }
}
