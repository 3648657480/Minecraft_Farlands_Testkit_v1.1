package com.farlands.g1.window;

import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;

/** Opt-in sender counters. Sender state is confined to the server thread. */
public final class SenderSample {
    // Temporarily default-on for the 2026-12-08 switch-correlation flight; set
    // -Dfarlands.perf.senderSample=false to silence it again.
    public static final boolean ENABLED =
            Boolean.parseBoolean(System.getProperty("farlands.perf.senderSample", "true"));

    public interface Access {
        SenderSample farlands$senderSample();
        int farlands$pendingChunkCount();
    }

    public interface EpochAccess {
        long farlands$senderSampleEpoch();
    }

    private record FrameKey(ResourceKey<Level> dimension, long epoch) {}
    private sealed interface Counts permits ServerCounts, ClientCounts {}
    private record ServerCounts(int tick, int before, int after, long added) implements Counts {}
    private record ClientCounts(int kept, int dropped) implements Counts {}

    // Flush may deliver the marker several ticks after the switch. Match both observations
    // by dimension and epoch without waiting on either game thread or sending another packet.
    private static final Map<MinecraftServer, LinkedHashMap<FrameKey, Counts>> FRAMES =
            ENABLED ? new WeakHashMap<>() : null;
    private static final Logger LOGGER = ENABLED ? LogUtils.getLogger() : null;

    private final StackWalker walker = StackWalker.getInstance();
    private int marks;
    private int enqueueTick = Integer.MIN_VALUE;
    private int enqueued;
    private int priorEnqueueTick = Integer.MIN_VALUE;
    private int priorEnqueued;
    private long totalAdded;
    private ServerLevel lastLevel;
    private int lastPending;
    private long lastLogTick = Long.MIN_VALUE / 2;
    private Switch pendingSwitch;

    private record Switch(ServerLevel level, long epoch, int tick, int before, int after, long previouslyAdded) {}

    public void mark(LevelChunk chunk, boolean added) {
        var level = (ServerLevel) chunk.getLevel();
        int tick = level.getServer().getTickCount();
        if (enqueueTick != tick) {
            priorEnqueueTick = enqueueTick;
            priorEnqueued = enqueued;
            enqueueTick = tick;
            enqueued = 0;
        }
        if (added) {
            enqueued++;
            totalAdded++;
        }
        if ((++marks & 63) == 0) {
            long epoch = ((EpochAccess) level).farlands$senderSampleEpoch();
            String source = walker.walk(frames -> frames.limit(20)
                    .dropWhile(frame -> !frame.getMethodName().equals("markChunkPendingToSend"))
                    .skip(1).limit(6)
                    .map(frame -> frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber())
                    .collect(Collectors.joining(" <- ")));
            LOGGER.info("[SwitchCorr] source epoch={} tick={} dimension={} local={} added={} caller={}",
                    epoch, tick, level.dimension().identifier(), chunk.getPos(), added, source);
        }
    }

    public long totalAdded() {
        return totalAdded;
    }

    public void switched(ServerLevel level, long epoch, int before, int after, long previouslyAdded) {
        pendingSwitch = new Switch(level, epoch, level.getServer().getTickCount(), before, after, previouslyAdded);
    }

    /** Called at the next level tick head, after the previous tick's connection sends. */
    public void tick(ServerLevel level, int tick, long epoch, int pending, int sent) {
        var change = pendingSwitch;
        if (change != null && change.tick() != tick) {
            pendingSwitch = null;
            // The sender's per-tick counter may already have advanced before ServerLevel.tick.
            long currentTickAdded = enqueueTick == tick ? enqueued : 0;
            correlate(change.level().getServer(), new FrameKey(change.level().dimension(), change.epoch()),
                    new ServerCounts(change.tick(), change.before(), change.after(),
                            totalAdded - change.previouslyAdded() - currentTickAdded));
        }
        int finishedTick = tick - 1;
        // Compare the same tick boundary; sends occur after the preceding level tick.
        if (lastLevel == level && pending > lastPending && (long) finishedTick - lastLogTick >= 20) {
            lastLogTick = finishedTick;
            int added = enqueueTick == finishedTick ? enqueued : priorEnqueueTick == finishedTick ? priorEnqueued : 0;
            LOGGER.info("[SwitchCorr] tick epoch={} pending={} enqueued={} sent={} tick={} dimension={} delta={}",
                    epoch, pending, added, sent, finishedTick,
                    level.dimension().identifier(), pending - lastPending);
        }
        lastLevel = level;
        lastPending = pending;
    }

    public static void clientApplied(MinecraftServer server, ResourceKey<Level> dimension, long epoch,
            int kept, int dropped) {
        if (server != null) {
            correlate(server, new FrameKey(dimension, epoch), new ClientCounts(kept, dropped));
        }
    }

    private static void correlate(MinecraftServer server, FrameKey key, Counts counts) {
        ServerCounts serverCounts;
        ClientCounts clientCounts;
        synchronized (FRAMES) {
            var frames = FRAMES.computeIfAbsent(server, ignored -> new LinkedHashMap<>());
            var other = frames.remove(key);
            if (other == null || other.getClass() == counts.getClass()) {
                frames.put(key, counts);
                if (frames.size() > 32) frames.pollFirstEntry();
                return;
            }
            serverCounts = (ServerCounts) (counts instanceof ServerCounts ? counts : other);
            clientCounts = (ClientCounts) (counts instanceof ClientCounts ? counts : other);
        }
        LOGGER.info("[SwitchCorr] epoch={} before={} after={} added={} kept={} dropped={} tick={} dimension={}",
                key.epoch(), serverCounts.before(), serverCounts.after(), serverCounts.added(),
                clientCounts.kept(), clientCounts.dropped(), serverCounts.tick(), key.dimension().identifier());
    }
}
