package com.farlands.g1.window;

import static com.farlands.g1.window.FrameSwitchGate.field;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSortedSet;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AbstractInterpolationHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.PositionStep;
import net.minecraft.world.entity.SteppedInterpolationHandler;
import net.minecraft.world.entity.SteppedInterpolationTracker;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.DynamicGraphMinFixedPoint;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Server-thread transaction for runtime frame changes. */
public final class FrameSwitch {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_SKIPPED = 10;

    private final Map<Object, Boolean> skipped = new IdentityHashMap<>();

    private static final class FieldWriteAborted extends RuntimeException {
        FieldWriteAborted(int skipped) {
            super("field writes skipped=" + skipped);
        }
    }

    private final int dx;
    private final int dz;
    private final Deque<Runnable> undo = new ArrayDeque<>();
    private final List<Runnable> writes = new ArrayList<>();
    private final List<Runnable> checks = new ArrayList<>();
    private final long[] elapsed = new long[Phase.values().length];
    private Phase phase;
    private int chunkCount;

    private final Map<ChunkAccess, Boolean> movedChunks = new IdentityHashMap<>();

    private enum Phase { MAPS, TICKETS, ENT, LIGHT, BE, POI, TICKS }

    public record Migration(int chunks, long maps, long tickets, long ent, long light,
            long be, long poi, long ticks) {}

    public interface ResendAccess {
        void farlands$requestFrameResends(List<FrameCoordinates.AbsoluteChunk> columns);
    }

    private FrameSwitch(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    public static boolean hasSamples(ServerLevel level) {
        Object chunkMap = level.getChunkSource().chunkMap;
        long loadedColumns = FrameSwitch.<ChunkHolder>map(chunkMap, "updatingChunkMap").values().stream()
                .filter(holder -> holder.getLatestChunk() != null).limit(3).count();
        Object tickets = field(chunkMap, "ticketStorage");
        return loadedColumns == 3 && (!map(tickets, "tickets").isEmpty()
                || !map(tickets, "deactivatedTickets").isEmpty());
    }

    public static boolean isTeleportPending(ServerPlayer owner) {
        return field(owner.connection, "awaitingPositionFromClient") != null;
    }

    public static Migration migrate(ServerLevel level, ServerPlayer owner, int dx, int dz, long epoch,
            long deferred, int radius, boolean clientApply, FrameCoordinates nextFrame, Runnable publish) {
        FrameSwitch transaction = new FrameSwitch(dx, dz);
        Object poi = field(level.getChunkSource().chunkMap, "poiManager");
        synchronized (field(poi, "loadLock")) {
            // A prefetch can register after the initial quiet check.
            if (FrameSwitchGate.hasPoiReadInFlight(poi)) {
                return null;
            }
            return transaction.execute(level, owner, poi, epoch, deferred, radius, clientApply, nextFrame, publish);
        }
    }

    private Migration execute(ServerLevel level, ServerPlayer owner, Object poi, long epoch,
            long deferred, int radius, boolean clientApply, FrameCoordinates nextFrame, Runnable publish) {
        try {
            prepare(Phase.ENT, () -> entities(level, owner));
            prepare(Phase.MAPS, () -> chunks(level, nextFrame));
            prepare(Phase.TICKETS, () -> tickets(level));
            var state = new FrameSwitchState(this, dx, dz);
            prepare(Phase.BE, () -> {
                state.blockEntities(movedChunks.keySet());
                state.blockEvents(level);
            });
            prepare(Phase.POI, () -> state.pointsOfInterest(poi));
            prepare(Phase.TICKS, () -> state.scheduledTicks(movedChunks.keySet(), level));
            if (clientApply) {
                prepare(Phase.LIGHT, () -> lighting(level.getChunkSource().getLightEngine()));
                prepare(Phase.MAPS, () -> chunkTracking(owner));
            }
            applyWrites();
            checks.forEach(Runnable::run);
            publish.run();
            return migration();
        } catch (RuntimeException | Error failure) {
            rollback(failure);
            logSwitch(epoch, dx, dz, migration(), deferred, false, radius, 0, 0);
            if (failure instanceof FieldWriteAborted && failure.getSuppressed().length == 0) {
                LOGGER.debug("[Frame] switch deferred epoch={} skipped={}", epoch, skipped.size());
                return null;
            }
            throw new IllegalStateException("[Frame] epoch=" + epoch + " delta=(" + dx + ",0," + dz + ") "
                    + failure.getMessage(), failure);
        }
    }

    private void applyWrites() {
        writes.forEach(Runnable::run);
        if (!skipped.isEmpty()) {
            // Shared indexes cannot publish alongside an object in the old frame.
            throw new FieldWriteAborted(skipped.size());
        }
    }

    private void rollback(Throwable failure) {
        while (!undo.isEmpty()) {
            try {
                undo.pop().run();
            } catch (RuntimeException | Error rollbackFailure) {
                if (rollbackFailure != failure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
        }
    }

    private Migration migration() {
        return new Migration(chunkCount, elapsed[Phase.MAPS.ordinal()], elapsed[Phase.TICKETS.ordinal()],
                elapsed[Phase.ENT.ordinal()], elapsed[Phase.LIGHT.ordinal()],
                elapsed[Phase.BE.ordinal()], elapsed[Phase.POI.ordinal()], elapsed[Phase.TICKS.ordinal()]);
    }

    private void prepare(Phase phase, Runnable action) {
        this.phase = phase;
        measure(phase, action);
    }

    private void measure(Phase phase, Runnable action) {
        long start = System.nanoTime();
        try {
            action.run();
        } finally {
            elapsed[phase.ordinal()] += System.nanoTime() - start;
        }
    }

    void check(Runnable action) {
        Phase current = phase;
        checks.add(() -> measure(current, action));
    }

    public static void logSwitch(long epoch, int dx, int dz, Migration migration,
            long deferred, boolean ok, int radius, int queued, long resend) {
        long total = migration.maps() + migration.tickets() + migration.ent() + migration.light()
                + migration.be() + migration.poi() + migration.ticks();
        LOGGER.info(String.format(Locale.ROOT,
                "[Frame] switch epoch=%d delta=(%d,0,%d) ms=%.2f [maps=%.2f tickets=%.2f ent=%.2f light=%.2f be=%.2f poi=%.2f ticks=%.2f]"
                        + " chunks=%d ok=%b repair=structure-keys-v1 radius=%d resend=%.2f queued=%d deferred=%d",
                epoch, dx, dz, total / 1e6, migration.maps() / 1e6, migration.tickets() / 1e6,
                migration.ent() / 1e6, migration.light() / 1e6, migration.be() / 1e6,
                migration.poi() / 1e6, migration.ticks() / 1e6, migration.chunks(), ok,
                radius, resend / 1e6, queued, deferred));
    }

    public static void updateTrackingCenter(ServerLevel level, ServerPlayer owner) {
        // move() skips this update when lastSectionPos already matches the migrated player.
        // Vanilla must diff the translated old view against the new center, after the marker.
        try {
            TrackingUpdate.METHOD.invoke(level.getChunkSource().chunkMap, owner);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot update 26.3 chunk tracking center", failure);
        }
    }

    private static final class TrackingUpdate {
        private static final Method METHOD;

        static {
            try {
                METHOD = ChunkMap.class.getDeclaredMethod("updateChunkTracking", ServerPlayer.class);
                METHOD.setAccessible(true);
            } catch (ReflectiveOperationException failure) {
                throw new ExceptionInInitializerError(failure);
            }
        }
    }

    // Sample on the client thread. The integrated server reads only the published value.
    private record ClientColumns(MinecraftServer server, ResourceKey<Level> dimension, int count) {}
    private static volatile ClientColumns clientColumns;

    public static void sampleClientColumns(MinecraftServer server, ResourceKey<Level> dimension, int count) {
        clientColumns = server == null ? null : new ClientColumns(server, dimension, count);
    }

    /** Server-thread backlog of already tracked columns, in current frame coordinates. */
    public static final class ChunkResends {
        private static final long BUDGET_NS = 2_000_000L;
        private static final int MAX_FAILED_ATTEMPTS = 3;
        private static final long WARN_AFTER_NS = 10_000_000_000L;

        private final ServerPlayer owner;
        private LinkedHashMap<ChunkPos, Integer> pending = new LinkedHashMap<>();
        private Map<ChunkPos, SendState> beforeSwitch = Map.of();
        private final Map<ChunkPos, SendState> afterSwitch = new HashMap<>();
        private final LongSet diagnosedColumns = new LongLinkedOpenHashSet();
        private long droppedStale;
        private long loggedDroppedStale;
        private long droppedUnsendable;
        private int lastRemaining;
        private long backlogSince;
        private boolean warned;
        private String lastFailure = "none";

        public ChunkResends(ServerPlayer owner) {
            this.owner = owner;
        }

        public boolean isFor(ServerPlayer player) {
            return owner == player;
        }

        public void captureBeforeSwitch(ServerLevel level, int dx, int dz) {
            var chunkMap = level.getChunkSource().chunkMap;
            var states = new HashMap<ChunkPos, SendState>();
            owner.getChunkTrackingView().forEach(pos -> {
                var shifted = new ChunkPos(Math.subtractExact(pos.x(), dx), Math.subtractExact(pos.z(), dz));
                states.put(shifted, SendState.capture(chunkMap, owner, pos));
            });
            beforeSwitch = states;
            afterSwitch.clear();
            diagnosedColumns.clear();
        }

        public void captureAfterSwitch(ServerLevel level) {
            var chunkMap = level.getChunkSource().chunkMap;
            for (var pos : beforeSwitch.keySet()) {
                afterSwitch.put(pos, SendState.capture(chunkMap, owner, pos));
            }
        }

        public int refresh(ServerLevel level, int dx, int dz) {
            var chunkMap = level.getChunkSource().chunkMap;
            boolean wasEmpty = pending.isEmpty();
            var shifted = new LinkedHashMap<ChunkPos, Integer>();
            // Keep unfinished work and its attempt count ahead of new work.
            for (var entry : pending.entrySet()) {
                ChunkPos pos = entry.getKey();
                var current = new ChunkPos(pos.x() - dx, pos.z() - dz);
                if (chunkMap.isChunkTracked(owner, current.x(), current.z())) {
                    shifted.put(current, entry.getValue());
                } else {
                    dropStale(current);
                }
            }
            owner.getChunkTrackingView().forEach(pos -> {
                if (chunkMap.isChunkTracked(owner, pos.x(), pos.z())) {
                    shifted.putIfAbsent(pos, 0);
                }
            });
            pending = shifted;
            startBacklog(wasEmpty);
            return pending.size();
        }

        public void request(ServerLevel level, List<FrameCoordinates.AbsoluteChunk> columns) {
            boolean wasEmpty = pending.isEmpty();
            var frame = FrameCoordinates.of(level);
            for (var column : columns) {
                ChunkPos position;
                try {
                    position = new ChunkPos(frame.localChunkX(column.x()), frame.localChunkZ(column.z()));
                } catch (ArithmeticException outsideFrame) {
                    continue;
                }
                pending.putIfAbsent(position, 0);
            }
            startBacklog(wasEmpty);
        }

        private void startBacklog(boolean wasEmpty) {
            if (wasEmpty && !pending.isEmpty()) {
                backlogSince = System.nanoTime();
                warned = false;
                lastFailure = "none";
            }
        }

        private void dropStale(ChunkPos pos) {
            droppedStale++;
            lastFailure = "no longer tracked " + pos;
        }

        public void drain(ServerLevel level, long epoch) {
            if (pending.isEmpty() && lastRemaining == 0 && droppedStale == loggedDroppedStale) {
                return;
            }
            long start = System.nanoTime();
            var source = level.getChunkSource();
            int sent = 0;
            long previousDrops = droppedUnsendable;
            int initialSize = pending.size();
            for (int attempt = 0; attempt < initialSize; attempt++) {
                if (attempt > 0 && System.nanoTime() - start >= BUDGET_NS) {
                    break;
                }
                var columns = pending.entrySet().iterator();
                var entry = columns.next();
                ChunkPos pos = entry.getKey();
                int previousFailures = entry.getValue();
                columns.remove();
                if (!source.chunkMap.isChunkTracked(owner, pos.x(), pos.z())) {
                    dropStale(pos);
                    continue;
                }
                var chunk = source.chunkMap.getChunkToSend(pos.pack());
                if (chunk == null) {
                    if (diagnosedColumns.size() < 5 && diagnosedColumns.add(pos.pack())) {
                        var now = SendState.capture(source.chunkMap, owner, pos);
                        LOGGER.warn("[Frame] unsendable key=({},{}) tracked={} ticketLevel={} status={} future={} reason={} "
                                        + "epoch={} wasAccessible={} loadingLevel={} simulationLevel={} before={} after={}",
                                pos.x(), pos.z(), now.tracked(), now.ticketLevel(), now.status(), now.future(),
                                now.reason(), epoch, now.wasAccessible(), now.loadingLevel(), now.simulationLevel(),
                                beforeSwitch.get(pos), afterSwitch.get(pos));
                    }
                    int failures = previousFailures + 1;
                    lastFailure = "getChunkToSend returned null for " + pos + " (attempt " + failures + ")";
                    if (failures < MAX_FAILED_ATTEMPTS) {
                        pending.put(pos, failures);
                    } else {
                        droppedUnsendable++;
                    }
                    continue;
                }
                owner.connection.send(new ClientboundLevelChunkWithLightPacket(
                        chunk, source.getLightEngine(), null, null));
                sent++;
            }
            int remaining = pending.size();
            if (sent != 0 || remaining != lastRemaining || droppedStale != loggedDroppedStale
                    || droppedUnsendable != previousDrops) {
                var sample = clientColumns;
                int count = sample != null && sample.server() == level.getServer()
                        && sample.dimension().equals(level.dimension()) ? sample.count() : -1;
                LOGGER.info("[Frame] resend epoch={} sent={} remaining={} droppedStale={} droppedUnsendable={} clientChunks={}",
                        epoch, sent, remaining, droppedStale, droppedUnsendable, count);
                lastRemaining = remaining;
                loggedDroppedStale = droppedStale;
            }
            if (remaining != 0 && !warned && System.nanoTime() - backlogSince >= WARN_AFTER_NS) {
                warned = true;
                LOGGER.warn("[Frame] resend overdue epoch={} remaining={} next={} lastFailure={}",
                        epoch, remaining, pending.keySet().iterator().next(), lastFailure);
            }
        }
    }

    private record SendState(boolean sendable, boolean tracked, Integer ticketLevel, String status,
            String future, Boolean wasAccessible, int loadingLevel, int simulationLevel, String reason) {
        private static SendState capture(ChunkMap map, ServerPlayer owner, ChunkPos pos) {
            long key = pos.pack();
            ChunkHolder holder = FrameSwitch.<ChunkHolder>map(map, "visibleChunkMap").get(key);
            boolean tracked = map.isChunkTracked(owner, pos.x(), pos.z());
            boolean sendable = map.getChunkToSend(key) != null;
            var distance = (DistanceManager) field(map, "distanceManager");
            int loading = distance.getChunkLevel(key, false);
            int simulation = distance.getChunkLevel(key, true);
            if (holder == null) {
                return new SendState(sendable, tracked, null, "-", "-", null, loading, simulation, "no-visible-holder");
            }
            var sync = holder.getSendSyncFuture();
            var ticking = holder.getTickingChunkFuture();
            String tickingState = !ticking.isDone() ? "pending"
                    : ticking.isCompletedExceptionally() ? completion(ticking)
                    : ticking.getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).orElse(null) == null ? "unloaded" : "ready";
            String reason = sendable ? "ready" : !sync.isDone() ? "send-sync-pending" : "ticking-" + tickingState;
            int ticket = holder.getTicketLevel();
            return new SendState(sendable, tracked, ticket, ChunkLevel.fullStatus(ticket) + "/" + holder.getLatestStatus(),
                    "sendSync:" + completion(sync) + ",ticking:" + tickingState,
                    holder.wasAccessibleSinceLastSave(), loading, simulation, reason);
        }

        private static String completion(CompletableFuture<?> future) {
            if (future.isCancelled()) {
                return "cancelled";
            }
            if (future.isCompletedExceptionally()) {
                return "exceptional";
            }
            return future.isDone() ? "done" : "pending";
        }
    }

    private void chunkTracking(ServerPlayer owner) {
        var oldView = owner.getChunkTrackingView();
        if (oldView instanceof ChunkTrackingView.Positioned view) {
            var shifted = ChunkTrackingView.of(shift(view.center()), view.viewDistance());
            change(() -> owner.setChunkTrackingView(shifted), () -> owner.setChunkTrackingView(oldView));
        }
        rekeySet(owner.connection.chunkSender, "pendingChunks", this::shiftColumn);
    }

    public static void rekeyClientLighting(LevelLightEngine light, int dx, int dz) {
        var transaction = new FrameSwitch(dx, dz);
        transaction.lighting(light);
        transaction.writes.forEach(Runnable::run);
    }

    public static boolean rekeyClientBlockEntities(List<LevelChunk> chunks, int dx, int dz) {
        var transaction = new FrameSwitch(dx, dz);
        try {
            transaction.prepare(Phase.BE, () -> new FrameSwitchState(transaction, dx, dz).blockEntities(chunks));
            chunks.forEach(chunk -> transaction.set(chunk, "chunkPos", transaction.shift(chunk.getPos())));
            transaction.applyWrites();
            transaction.checks.forEach(Runnable::run);
            return true;
        } catch (RuntimeException | Error failure) {
            transaction.rollback(failure);
            if (failure instanceof FieldWriteAborted && failure.getSuppressed().length == 0) {
                return false;
            }
            throw failure;
        }
    }

    private void lighting(LevelLightEngine light) {
        rekeyLightLayer(field(light, "blockEngine"), false);
        rekeyLightLayer(field(light, "skyEngine"), true);
    }

    private void rekeyLightLayer(Object engine, boolean sky) {
        if (engine == null) {
            return;
        }
        Object storage = field(engine, "storage");
        rekey(lightIndex(storage, "sectionStates"), this::shiftSection);
        rekey(map(storage, "queuedSections"), this::shiftSection);
        for (String name : List.of("columnsWithSources", "columnsToRetainQueuedDataFor",
                "changedSections", "sectionsAffectedByLightUpdates", "toRemove")) {
            rekeySet(storage, name, this::shiftSection);
        }
        for (String name : List.of("updatingSectionData", "visibleSectionData")) {
            var data = (DataLayerStorageMap<?>) field(storage, name);
            rekey(map(data, "map"), this::shiftSection);
            if (sky) {
                rekey(lightIndex(data, "topSections"), this::shiftSection);
            }
            change(data::clearCache, data::clearCache);
        }
        var lastKeys = (long[]) field(engine, "lastChunkPos");
        var lastChunks = (Object[]) field(engine, "lastChunk");
        Runnable clearCache = () -> {
            Arrays.fill(lastKeys, ChunkPos.INVALID_CHUNK_POS);
            Arrays.fill(lastChunks, null);
        };
        change(clearCache, clearCache);
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, ?> lightIndex(Object owner, String name) {
        return (Map<Long, ?>) field(owner, name);
    }

    private void rekeySet(Object owner, String name, LongUnaryOperator shift) {
        rekeySet((LongSet) field(owner, name), shift);
    }

    private void rekeySet(LongSet target, LongUnaryOperator shift) {
        long[] old = target.toLongArray();
        var shifted = new LongLinkedOpenHashSet(old.length);
        for (long key : old) {
            shifted.add(shift.applyAsLong(key));
        }
        change(() -> {
            target.clear();
            target.addAll(shifted);
        }, () -> {
            target.clear();
            for (long key : old) {
                target.add(key);
            }
        });
    }

    private Vec3 shiftPosition(Vec3 position) {
        return position.add(-16L * dx, 0, -16L * dz);
    }

    private BlockPos shiftBlock(BlockPos position) {
        return new BlockPos(Math.toIntExact(position.getX() - 16L * dx), position.getY(),
                Math.toIntExact(position.getZ() - 16L * dz));
    }

    private void entityPosition(Entity entity, boolean sample) {
        long bx = -16L * dx;
        long bz = -16L * dz;
        Vec3 old = entity.position();
        Vec3 expected = shiftPosition(old);
        set(entity, "position", expected);
        set(entity, "blockPosition", shiftBlock(entity.blockPosition()));
        set(entity, "chunkPosition", shift(entity.chunkPosition()));
        set(entity, "bb", entity.getBoundingBox().move(bx, 0, bz));
        set(entity, "xo", entity.xo + bx);
        set(entity, "zo", entity.zo + bz);
        set(entity, "xOld", entity.xOld + bx);
        set(entity, "zOld", entity.zOld + bz);
        set(entity, "mainSupportingBlockPos", entity.mainSupportingBlockPos.map(this::shiftBlock));
        shiftVectorField(entity, "lastKnownPosition");
        shiftVectorField(entity.getPositionCodec(), "base");
        if (entity.portalProcess != null) {
            set(entity.portalProcess, "entryPosition", shiftBlock(entity.portalProcess.getEntryPosition()));
        }
        if (entity instanceof BlockAttachedEntity) {
            set(entity, "pos", shiftBlock((BlockPos) field(entity, "pos")));
        }
        if (entity instanceof ServerPlayer player) {
            set(player, "lastSectionPos", SectionPos.of(shiftSection(player.getLastSectionPos().asLong())));
        }
        interpolate(entity);
        if (sample) {
            check(() -> {
                if (!entity.position().equals(expected) || entity.getY() != old.y) {
                    throw new IllegalStateException("entity " + entity.getId() + " old=" + old
                            + " expected=" + expected + " actual=" + entity.position());
                }
            });
        }
        Entity vehicle = entity.getVehicle();
        List<Entity> passengers = entity.getPassengers();
        if (vehicle != null || !passengers.isEmpty()) {
            check(() -> {
                if (entity.getVehicle() != vehicle || !entity.getPassengers().equals(passengers)) {
                    throw new IllegalStateException("entity ride links changed id=" + entity.getId());
                }
            });
        }
    }

    private void shiftVectorField(Object target, String name) {
        if (field(target, name) instanceof Vec3 position) {
            set(target, name, shiftPosition(position));
        }
    }

    private void interpolate(Entity entity) {
        var handler = entity.getInterpolation();
        if (handler instanceof AbstractInterpolationHandler) {
            shiftVectorField(field(handler, "lastPositionAndRotation"), "position");
        }
        if (handler instanceof LinearInterpolationHandler) {
            shiftVectorField(field(handler, "interpolationData"), "position");
        } else if (handler instanceof SteppedInterpolationHandler) {
            Object data = field(handler, "interpolationData");
            shiftVectorField(field(data, "lastStepPosRot"), "position");
            for (Object step : (List<?>) field(data, "remainingSteps")) {
                shiftVectorField(step, "position");
            }
        }
        if (handler.interpolationTracker() instanceof SteppedInterpolationTracker tracker) {
            shiftTrackedSteps(tracker);
        }
        if (entity instanceof AbstractMinecart cart && cart.getBehavior() instanceof NewMinecartBehavior behavior) {
            shiftList(behavior.lerpSteps, this::shiftMinecartStep);
            shiftList(behavior.currentLerpSteps, this::shiftMinecartStep);
            set(behavior, "oldLerp", shiftMinecartStep(behavior.oldLerp));
        }
    }

    @SuppressWarnings("unchecked")
    private void shiftTrackedSteps(SteppedInterpolationTracker tracker) {
        shiftList((List<PositionStep>) field(tracker, "trackedSteps"),
                step -> new PositionStep(shiftPosition(step.position()), step.tickOffset()));
    }

    private NewMinecartBehavior.MinecartStep shiftMinecartStep(NewMinecartBehavior.MinecartStep step) {
        return new NewMinecartBehavior.MinecartStep(shiftPosition(step.position()), step.movement(),
                step.yRot(), step.xRot(), step.weight());
    }

    private <T> void shiftList(List<T> target, java.util.function.UnaryOperator<T> shift) {
        if (!target.isEmpty()) {
            List<T> old = List.copyOf(target);
            List<T> shifted = old.stream().map(shift).toList();
            change(() -> {
                target.clear();
                target.addAll(shifted);
            }, () -> {
                target.clear();
                target.addAll(old);
            });
        }
    }

    private void entities(ServerLevel level, ServerPlayer owner) {
        Object manager = field(level, "entityManager");
        Object storage = field(manager, "sectionStorage");
        Long2ObjectMap<EntitySection<Entity>> sections = map(storage, "sections");
        var ids = (LongSortedSet) field(storage, "sectionIds");
        long[] oldIds = ids.toLongArray();
        long[] shiftedIds = Arrays.stream(oldIds).map(this::shiftSection).toArray();
        var migrated = new IdentityHashMap<Entity, Boolean>();
        boolean sampledOther = false;
        for (var entry : sections.long2ObjectEntrySet()) {
            long oldKey = entry.getLongKey();
            long newKey = shiftSection(oldKey);
            EntitySection<Entity> section = entry.getValue();
            for (Entity entity : (Iterable<Entity>) section.getEntities()::iterator) {
                boolean sample = entity == owner || !sampledOther;
                sampledOther |= entity != owner;
                Object callback = field(entity, "levelCallback");
                require((long) field(callback, "currentSectionKey") == oldKey
                                && field(callback, "currentSection") == section && ids.contains(oldKey),
                        "entity callback section", oldKey, newKey);
                entityPosition(entity, sample);
                migrated.put(entity, true);
                set(callback, "currentSectionKey", newKey);
                if (entity instanceof EnderDragon dragon) {
                    for (Entity part : dragon.getSubEntities()) {
                        entityPosition(part, false);
                    }
                }
                if (sample) {
                    check(() -> require(sections.get(newKey) == section && ids.contains(newKey)
                                    && (long) field(callback, "currentSectionKey") == newKey
                                    && SectionPos.of(entity).asLong() == newKey,
                            "entity section", oldKey, newKey));
                }
            }
        }
        if (!migrated.containsKey(owner)) {
            throw new IllegalStateException("owner missing from entity sections");
        }

        var trackedEntities = (Int2ObjectMap<?>) field(level.getChunkSource().chunkMap, "entityMap");
        // Tracking and lookup maps use entity IDs/UUIDs. Their entries retain object identity.
        for (var entry : trackedEntities.int2ObjectEntrySet()) {
            Object tracked = entry.getValue();
            Entity entity = (Entity) field(tracked, "entity");
            if (entry.getIntKey() != entity.getId() || !migrated.containsKey(entity)) {
                throw new IllegalStateException("tracked entity missing from entity sections id=" + entry.getIntKey());
            }
            SectionPos last = (SectionPos) field(tracked, "lastSectionPos");
            set(tracked, "lastSectionPos", SectionPos.of(shiftSection(last.asLong())));
            shiftVectorField(field(field(tracked, "serverEntity"), "positionCodec"), "base");
        }
        rekey(sections, this::shiftSection);
        change(() -> replaceIds(ids, shiftedIds), () -> replaceIds(ids, oldIds));
        rekey(map(manager, "chunkVisibility"), this::shiftColumn);
        rekey(map(manager, "chunkLoadStatuses"), this::shiftColumn);
        rekeySet(manager, "chunksToUnload", this::shiftColumn);
    }

    private static void replaceIds(LongSortedSet target, long[] keys) {
        target.clear();
        for (long key : keys) {
            target.add(key);
        }
    }

    private void chunks(ServerLevel level, FrameCoordinates nextFrame) {
        Object chunkMap = level.getChunkSource().chunkMap;
        Long2ObjectMap<ChunkHolder> updating = map(chunkMap, "updatingChunkMap");
        var seenHolders = new IdentityHashMap<ChunkHolder, Boolean>();
        var seenStarts = new IdentityHashMap<StructureStart, Boolean>();
        FrameCoordinates oldFrame = FrameCoordinates.of(level);
        for (String name : List.of("updatingChunkMap", "visibleChunkMap", "pendingUnloads")) {
            Long2ObjectMap<ChunkHolder> index = map(chunkMap, name);
            rekey(index, this::shiftColumn);
            for (ChunkHolder holder : index.values()) {
                if (seenHolders.put(holder, true) != null) {
                    continue;
                }
                set(holder, "pos", shift(holder.getPos()));
                for (ChunkAccess chunk : FrameSwitchGate.chunks(holder)) {
                    if (movedChunks.put(chunk, true) == null) {
                        ChunkPos newOwner = shift(chunk.getPos());
                        set(chunk, "chunkPos", newOwner);
                        for (var entry : chunk.getAllStarts().entrySet()) {
                            StructureStart start = entry.getValue();
                            if (start == null || !start.isValid() || seenStarts.put(start, true) != null) {
                                continue;
                            }
                            if (seenStarts.size() == 1) {
                                var absolute = FrameStructureKeys.checkStart(start, oldFrame, chunk.getPos());
                                check(() -> {
                                    require(chunk.getStartForStructure(entry.getKey()) == start,
                                            "structure start missing", 1, 0);
                                    var actual = FrameStructureKeys.checkStart(start, nextFrame, chunk.getPos());
                                    if (!absolute.equals(actual)) {
                                        throw new IllegalStateException("[Frame] structure column changed from "
                                                + absolute + " to " + actual);
                                    }
                                    LOGGER.info("[Frame] structure column ok absolute={}", actual);
                                });
                            }
                            FrameStructureGeometry.prepare(this, start, newOwner);
                        }
                    }
                }
            }
        }

        chunkCount = seenHolders.size();
        int samples = 0;
        for (var entry : updating.long2ObjectEntrySet()) {
            long oldKey = entry.getLongKey();
            ChunkHolder holder = entry.getValue();
            ChunkAccess chunk = holder.getLatestChunk();
            if (chunk == null) {
                continue;
            }
            check(() -> {
                long actual = chunk.getPos().pack();
                require(updating.get(actual) == holder && holder.getPos().pack() == actual,
                        "chunk index", oldKey, actual);
                checkColumn("chunk", oldKey, actual);
            });
            if (++samples == 3) {
                break;
            }
        }
        require(samples == 3, "three loaded columns required", 3, samples);
    }

    private void tickets(ServerLevel level) {
        Object chunkMap = level.getChunkSource().chunkMap;
        // ServerChunkCache shares this ChunkMap.DistanceManager. Loading levels live in
        // the updating holders and toDrop; the loading tracker stores pending levels only.
        Object distance = field(chunkMap, "distanceManager");
        rekey(map(distance, "playersPerChunk"), this::shiftColumn);
        rekeySet(distance, "ticketsToRelease", this::shiftColumn);
        rekeySet(chunkMap, "toDrop", this::shiftColumn);
        rekeyDistanceGraph(field(distance, "loadingChunkTracker"));
        for (String name : List.of("simulationChunkTracker", "naturalSpawnChunkCounter", "playerTicketManager")) {
            Object tracker = field(distance, name);
            rekeyDistanceGraph(tracker);
            rekey(lightIndex(tracker, "chunks"), this::shiftColumn);
        }
        Object playerTickets = field(distance, "playerTicketManager");
        rekey(lightIndex(playerTickets, "queueLevels"), this::shiftColumn);
        rekeySet(playerTickets, "toUpdate", this::shiftColumn);
        Object storage = field(chunkMap, "ticketStorage");
        Long2ObjectMap<Object> active = map(storage, "tickets");
        Long2ObjectMap<Object> inactive = map(storage, "deactivatedTickets");
        var sample = active.isEmpty() ? inactive : active;
        require(!sample.isEmpty(), "ticket required", 1, 0);
        var entry = sample.long2ObjectEntrySet().iterator().next();
        long oldKey = entry.getLongKey();
        Object ticketList = entry.getValue();
        long newKey = shiftColumn(oldKey);
        rekey(active, this::shiftColumn);
        rekey(inactive, this::shiftColumn);
        check(() -> {
            require(sample.get(newKey) == ticketList, "ticket index", oldKey, newKey);
            for (var current : sample.long2ObjectEntrySet()) {
                if (current.getLongKey() == newKey) {
                    checkColumn("ticket", oldKey, current.getLongKey());
                    return;
                }
            }
            throw new IllegalStateException("[Frame] missing ticket key " + newKey);
        });
    }

    private void rekeyDistanceGraph(Object tracker) {
        rekeyDistanceGraph(tracker, this::shiftColumn);
    }

    void rekeyDistanceGraph(Object tracker, LongUnaryOperator shift) {
        LongUnaryOperator graphShift = key -> {
            long moved = shift.applyAsLong(key);
            require(key != DynamicGraphMinFixedPoint.SOURCE && moved != DynamicGraphMinFixedPoint.SOURCE,
                    "distance graph source collision", key, moved);
            return moved;
        };
        rekey(lightIndex(tracker, "computedLevels"), graphShift);
        var queues = (LongSet[]) field(field(tracker, "priorityQueue"), "queues");
        for (LongSet queue : queues) {
            rekeySet(queue, graphShift);
        }
    }

    private ChunkPos shift(ChunkPos position) {
        return new ChunkPos(Math.subtractExact(position.x(), dx), Math.subtractExact(position.z(), dz));
    }

    long shiftColumn(long key) {
        return shift(ChunkPos.unpack(key)).pack();
    }

    long shiftSection(long key) {
        int x = Math.subtractExact(SectionPos.x(key), dx);
        int y = SectionPos.y(key);
        int z = Math.subtractExact(SectionPos.z(key), dz);
        long shifted = SectionPos.asLong(x, y, z);
        require(SectionPos.x(shifted) == x && SectionPos.z(shifted) == z, "section overflow", key, shifted);
        return shifted;
    }

    private void checkColumn(String kind, long oldKey, long newKey) {
        ChunkPos old = ChunkPos.unpack(oldKey);
        ChunkPos shifted = ChunkPos.unpack(newKey);
        require((long) shifted.x() + dx == old.x() && (long) shifted.z() + dz == old.z(),
                kind, oldKey, newKey);
    }

    private static void require(boolean condition, String kind, long oldKey, long newKey) {
        if (!condition) {
            throw new IllegalStateException("[Frame] " + kind + " old=" + oldKey + " new=" + newKey);
        }
    }

    @SuppressWarnings("unchecked")
    private static <V> Long2ObjectMap<V> map(Object owner, String name) {
        return (Long2ObjectMap<V>) field(owner, name);
    }

    <V> void rekey(Map<Long, V> target, LongUnaryOperator shift) {
        var old = new Long2ObjectLinkedOpenHashMap<>(target);
        var shifted = new Long2ObjectLinkedOpenHashMap<V>();
        for (var entry : old.long2ObjectEntrySet()) {
            shifted.put(shift.applyAsLong(entry.getLongKey()), entry.getValue());
        }
        change(() -> replace(target, shifted), () -> replace(target, old));
    }

    private static <V> void replace(Map<Long, V> target, Map<Long, V> source) {
        target.clear();
        target.putAll(source);
    }

    void set(Object owner, String name, Object value) {
        var access = FrameFields.access(owner.getClass(), name);
        Object old = field(owner, name);
        Phase current = phase;
        Runnable apply = () -> {
            if (skipped.containsKey(owner)) {
                return;
            }
            try {
                FrameFields.writeField(owner, access, value);
            } catch (IllegalAccessException | RuntimeException failure) {
                FrameFields.logSkip(access.field());
                skipped.put(owner, true);
                if (skipped.size() > MAX_SKIPPED) {
                    throw new FieldWriteAborted(skipped.size());
                }
                return;
            }
            undo.push(() -> restoreField(owner, access, old));
        };
        writes.add(current == null ? apply : () -> measure(current, apply));
    }

    private static void restoreField(Object owner, FrameFields.Access access, Object value) {
        try {
            FrameFields.writeField(owner, access, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot restore frame field " + access.field(), e);
        }
    }

    void change(Runnable apply, Runnable restore) {
        Phase current = phase;
        writes.add(() -> {
            undo.push(restore);
            if (current == null) {
                apply.run();
            } else {
                measure(current, apply);
            }
        });
    }
}
