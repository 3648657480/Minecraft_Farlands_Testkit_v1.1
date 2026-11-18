package com.farlands.g1.mixin;

import com.farlands.g1.util.WideChunkKeys;
import com.farlands.g1.util.WideIdentity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Gate-A probe: loads one far chunk through the vanilla ticket + scheduler path.
 *
 * <p>The wide chunk gets a synthetic packed key ({@link WideChunkKeys}); a
 * FORCED ticket with radius 2 is added for it and the vanilla pipeline is left
 * to do the rest. Server-only, in-memory, no save, no client.</p>
 */
@Mixin(MinecraftServer.class)
public abstract class WideChunkProbeMixin {

    @Unique private boolean farlands$wideStarted;
    @Unique private boolean farlands$wideDone;
    @Unique private int farlands$wideTicks;
    @Unique private ChunkPos farlands$widePos;

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void farlands$wideProbe(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        String spec = System.getProperty("farlands.testgen.widechunk");
        if (spec == null || spec.isEmpty() || farlands$wideDone) {
            return;
        }
        MinecraftServer self = (MinecraftServer) (Object) this;
        ServerLevel level = self.overworld();
        if (level == null) {
            return;
        }
        if (!farlands$wideStarted) {
            farlands$wideStarted = true;
            String[] parts = spec.split(",");
            long cx = Long.parseLong(parts[0].trim());
            long cz = Long.parseLong(parts[1].trim());
            farlands$widePos = WideIdentity.chunkPos(cx, cz);
            WideChunkKeys.beginAlias(cx, cz);
            level.getChunkSource().addTicketWithRadius(TicketType.FORCED, farlands$widePos, 2);
            System.out.println("[WIDECHUNK] ticket chunk=" + cx + "," + cz
                + " intView=" + farlands$widePos.x() + "," + farlands$widePos.z()
                + " pack=" + Long.toHexString(farlands$widePos.pack()));
            System.out.flush();
            return;
        }
        farlands$wideTicks++;
        long key = farlands$widePos.pack();
        ChunkHolder holder = level.getChunkSource().chunkMap.getUpdatingChunkIfPresent(key);
        ChunkAccess chunk = holder == null ? null : holder.getChunkIfPresent(ChunkStatus.FULL);
        if (chunk != null) {
            farlands$report(chunk, farlands$wideTicks);
            farlands$finish();
        } else if (farlands$wideTicks > 600) {
            System.out.println("[WIDECHUNK] TIMEOUT ticks=" + farlands$wideTicks
                + " holder=" + (holder != null)
                + " latest=" + (holder == null ? "-" : holder.getLatestStatus()));
            System.out.flush();
            farlands$finish();
        }
    }

    @Unique
    private void farlands$finish() {
        farlands$wideDone = true;
        WideChunkKeys.endAlias();
        ((MinecraftServer) (Object) this).halt(false);
    }

    @Unique
    private void farlands$report(ChunkAccess chunk, int ticks) {
        int nonAir = 0;
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            var section = chunk.getSection(i);
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            for (int ly = 0; ly < 16; ly++) {
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        var state = section.getBlockState(lx, ly, lz);
                        if (state.isAir()) {
                            continue;
                        }
                        nonAir++;
                        hash = (hash ^ state.hashCode()) * 0x100000001b3L;
                    }
                }
            }
        }
        System.out.println("[WIDECHUNK] DONE ticks=" + ticks
            + " nonAir=" + nonAir + " hash=" + Long.toHexString(hash));
        System.out.flush();
    }
}
