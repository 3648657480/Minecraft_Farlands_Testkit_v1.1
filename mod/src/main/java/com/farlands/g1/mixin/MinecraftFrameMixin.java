package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientFrameSwitch;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class MinecraftFrameMixin {
    // The pre-render loop drains packets before ticking the player or extracting render state.
    @Redirect(method = "runTick(Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
    private void farlands$processFrameBoundary(PacketProcessor processor) {
        ClientFrameSwitch.processBoundary((Minecraft) (Object) this, processor);
    }
}
