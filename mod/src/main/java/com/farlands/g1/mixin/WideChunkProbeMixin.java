package com.farlands.g1.mixin;

import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.y.WideDispatch;
import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Gate-A probe: schedules one real chunk generation at wide X/Z through the
 * vanilla task pipeline and reports when the chunk reaches FULL.
 *
 * <p>Enabled only by {@code -Dfarlands.testgen.widechunk=<chunkX>,<chunkZ>}.
 * Server-only, in-memory, no save, no client changes.</p>
 */
@Mixin(MinecraftServer.class)
public abstract class WideChunkProbeMixin {

    @Shadow protected abstract boolean pollTask();

    @Unique private boolean farlands$wideStarted;
    @Unique private boolean farlands$wideDone;
    @Unique private int farlands$wideTicks;
    @Unique private WideChunkPos farlands$wideCenter;
    @Unique private WideDispatch farlands$wideMap;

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
            farlands$wideCenter = WideChunkPos.of(cx, cz);
            farlands$wideMap = (WideDispatch) level.getChunkSource().chunkMap;
            farlands$wideMap.farlands$beginWide(farlands$wideCenter);
            var pos = WideIdentity.chunkPos(cx, cz);
            level.getChunkSource().chunkMap.scheduleGenerationTask(ChunkStatus.FULL, pos);
            level.getChunkSource().chunkMap.runGenerationTasks();
            System.out.println("[WIDECHUNK] scheduled chunk=" + cx + "," + cz
                + " intView=" + pos.x() + "," + pos.z());
            System.out.flush();
            // The worldgen dispatcher queues main-thread runnables; drain them
            // here (bounded) so the probe finishes before testgen halts.
            long deadline = System.nanoTime() + 30_000_000_000L;
            while (!farlands$wideDone && System.nanoTime() < deadline) {
                ChunkHolder h = farlands$wideMap.farlands$wideHolder(farlands$wideCenter);
                ChunkAccess c = h == null ? null : h.getChunkIfPresent(ChunkStatus.FULL);
                if (c != null) {
                    farlands$report(c, 0);
                    farlands$wideDone = true;
                    farlands$wideMap.farlands$endWide();
                    break;
                }
                pollTask();
                try {
                    Thread.sleep(1L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            if (!farlands$wideDone) {
                System.out.println("[WIDECHUNK] TIMEOUT after schedule (holder="
                    + (farlands$wideMap.farlands$wideHolder(farlands$wideCenter) != null) + ")");
                System.out.flush();
                farlands$wideDone = true;
                farlands$wideMap.farlands$endWide();
            }
            return;
        }
        farlands$wideTicks++;
        ChunkHolder holder = farlands$wideMap.farlands$wideHolder(farlands$wideCenter);
        ChunkAccess chunk = holder == null ? null : holder.getChunkIfPresent(ChunkStatus.FULL);
        if (chunk != null) {
            int nonAir = 0;
            long hash = 0xcbf29ce484222325L;
            for (int sy = chunk.getMinSectionY(); sy <= chunk.getMaxSectionY(); sy++) {
                var section = chunk.getSection(sy);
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
            System.out.println("[WIDECHUNK] DONE ticks=" + farlands$wideTicks
                + " nonAir=" + nonAir + " hash=" + Long.toHexString(hash));
            System.out.flush();
            farlands$wideDone = true;
            farlands$wideMap.farlands$endWide();
        } else if (farlands$wideTicks > 600) {
            System.out.println("[WIDECHUNK] TIMEOUT ticks=" + farlands$wideTicks
                + " holder=" + (holder != null));
            System.out.flush();
            farlands$wideDone = true;
            farlands$wideMap.farlands$endWide();
        }
    }

    @Unique
    private void farlands$report(ChunkAccess chunk, int ticks) {
        int nonAir = 0;
        long hash = 0xcbf29ce484222325L;
        for (int sy = chunk.getMinSectionY(); sy <= chunk.getMaxSectionY(); sy++) {
            var section = chunk.getSection(sy);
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
