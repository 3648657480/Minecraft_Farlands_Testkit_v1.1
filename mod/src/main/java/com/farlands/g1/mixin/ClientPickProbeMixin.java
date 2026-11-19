package com.farlands.g1.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pick diagnostic: logs the client's current {@code hitResult} when an attack or
 * use starts, to tell "ray trace misses" apart from "packet lost".
 *
 * <p>Opt-in with {@code -Dfarlands.testgen.picklog=true}.</p>
 */
@Mixin(Minecraft.class)
public class ClientPickProbeMixin {

    @Shadow
    public HitResult hitResult;

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void farlands$pickAttack(CallbackInfoReturnable<Boolean> cir) {
        log("attack");
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void farlands$pickUse(CallbackInfo ci) {
        log("use");
    }

    private static String chunkInfo(Minecraft mc, net.minecraft.core.BlockPos pp) {
        var chunk = mc.level.getChunkSource().getChunk(pp.getX() >> 4, pp.getZ() >> 4,
            net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
        if (chunk == null) {
            return "null";
        }
        int nonEmpty = 0;
        for (int i = 0; i < chunk.getSections().length; i++) {
            var section = chunk.getSection(i);
            if (section != null && !section.hasOnlyAir()) {
                nonEmpty++;
            }
        }
        return "pos=" + chunk.getPos().x() + "," + chunk.getPos().z()
            + " secs=" + chunk.getSections().length + " nonEmpty=" + nonEmpty
            + " direct=" + chunk.getBlockState(pp);
    }
    private void log(String kind) {
        if (!Boolean.getBoolean("farlands.testgen.picklog")) {
            return;
        }
        HitResult hit = this.hitResult;
        String detail = hit == null ? "null" : hit.getType().toString();
        var mc = (Minecraft) (Object) this;
        if (hit instanceof BlockHitResult block) {
            detail += " " + block.getBlockPos()
                + " stateAtHit=" + mc.level.getBlockState(block.getBlockPos());
        }
        if (mc.player != null) {
            var pp = mc.player.blockPosition();
            detail += " playerChunk=" + mc.player.chunkPosition().x() + "," + mc.player.chunkPosition().z()
                + " hasChunk=" + mc.level.getChunkSource().hasChunk(pp.getX() >> 4, pp.getZ() >> 4)
                + " below=" + mc.level.getBlockState(pp.below())
                + " y66=" + mc.level.getBlockState(new net.minecraft.core.BlockPos(pp.getX(), 66, pp.getZ()))
                + " chunkInfo=" + chunkInfo(mc, pp);
        }
        System.out.println("[PICK] " + kind + " hit=" + detail);
        System.out.flush();
    }
}
