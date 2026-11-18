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
    @Unique private String farlands$wideMode = "generate";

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
            String mode = System.getProperty("farlands.testgen.widechunk.mode");
            if (mode != null && !mode.isEmpty()) {
                farlands$wideMode = mode;
            }
            WideChunkKeys.beginAlias(cx, cz);
            if ("read".equals(farlands$wideMode)) {
                // Storage-only read: deserialize the sidecar without the
                // scheduler. The on-demand (scheduler) load is still open.
                if (com.farlands.g1.y.FarChunkStore.exists(level, farlands$widePos)) {
                    var loaded = com.farlands.g1.y.FarChunkStore.load(level, farlands$widePos);
                    farlands$report(loaded, 0);
                } else {
                    System.out.println("[WIDECHUNK] no sidecar for read");
                    System.out.flush();
                }
                farlands$finish();
                return;
            }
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
        if ("readticket".equals(farlands$wideMode) && farlands$wideTicks % 20 == 0) {
            System.out.println("[WIDECHUNK] status tick=" + farlands$wideTicks
                + " persisted=" + (holder == null ? "-" : holder.getPersistedStatus())
                + " latest=" + (holder == null ? "-" : holder.getLatestStatus()));
            System.out.flush();
        }
        if (chunk != null) {
            if ("write".equals(farlands$wideMode)) {
                int mx = chunk.getPos().getMinBlockX();
                int mz = chunk.getPos().getMinBlockZ();
                boolean set = chunk.setBlockState(new net.minecraft.core.BlockPos(mx, 100, mz),
                    net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState(), 0) != null;
                System.out.println("[WIDECHUNK] markerSet=" + set + " at " + mx + ",100," + mz);
                System.out.flush();
            }
            farlands$report(chunk, farlands$wideTicks);
            if ("write".equals(farlands$wideMode)) {
                System.out.println("[WIDECHUNK] roundTripBad="
                    + com.farlands.g1.y.FarChunkStore.roundTripMismatches(level, chunk));
                System.out.flush();
                com.farlands.g1.y.FarChunkStore.save(level, chunk);
            }
            System.out.println("[WIDECHUNK] MODE=" + farlands$wideMode);
            System.out.flush();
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
            int secNonAir = 0;
            long secHash = 0xcbf29ce484222325L;
            for (int ly = 0; ly < 16; ly++) {
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        var state = section.getBlockState(lx, ly, lz);
                        if (state.isAir()) {
                            continue;
                        }
                        secNonAir++;
                        long h = state.toString().hashCode();
                        secHash = (secHash ^ h) * 0x100000001b3L;
                        nonAir++;
                        hash = (hash ^ h) * 0x100000001b3L;
                    }
                }
            }
            System.out.println("[WIDECHUNK] sec=" + i + " nonAir=" + secNonAir
                + " h=" + Long.toHexString(secHash));
        }
        int mx = chunk.getPos().getMinBlockX();
        int mz = chunk.getPos().getMinBlockZ();
        System.out.println("[WIDECHUNK] DONE ticks=" + ticks
            + " nonAir=" + nonAir + " hash=" + Long.toHexString(hash)
            + " marker=" + chunk.getBlockState(new net.minecraft.core.BlockPos(mx, 100, mz)));
        System.out.flush();
    }
}
