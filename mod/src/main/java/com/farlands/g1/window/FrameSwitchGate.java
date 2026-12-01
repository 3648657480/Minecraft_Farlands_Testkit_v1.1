package com.farlands.g1.window;

import java.lang.reflect.Field;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.server.level.ChunkTaskDispatcher;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.AbstractConsecutiveExecutor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntitySection;

/**
 * Read-only checks that must pass before the runtime frame may switch.
 *
 * <p>Nothing here mutates state. If any check fails the caller must defer the
 * switch to a later tick instead of migrating a half-quiet level.</p>
 */
public final class FrameSwitchGate {

    private FrameSwitchGate() {
    }

    /** Result of the gate: true means the level is quiet enough to switch. */
    public static boolean isQuiet(ServerLevel level, StringBuilder reason) {
        Object chunkMap = level.getChunkSource().chunkMap;
        if (hasWork(chunkMap, "pendingUnloads") || hasWork(chunkMap, "unloadQueue")
                || hasWork(chunkMap, "pendingGenerationTasks")) {
            reason.append("pending-work");
            return false;
        }
        if (longField(chunkMap, "activeChunkWrites") > 0L) {
            reason.append("active-writes");
            return false;
        }
        var dispatcher = (ChunkTaskDispatcher) field(chunkMap, "worldgenTaskDispatcher");
        if (dispatcher.hasWork()) {
            reason.append("worldgen-dispatcher");
            return false;
        }
        // Ticket dispatcher Runnables capture column keys and cannot be rekeyed.
        var tickets = (ChunkTaskDispatcher) field(field(chunkMap, "distanceManager"), "ticketDispatcher");
        Object ticketExecutor = field(tickets, "dispatcher");
        if (!executorIdle(ticketExecutor) || tickets.hasWork()
                || hasWork(tickets, "chunkPositionsInExecution") || !executorIdle(ticketExecutor)) {
            reason.append("ticket-dispatcher");
            return false;
        }
        Object poi = field(chunkMap, "poiManager");
        synchronized (field(poi, "loadLock")) {
            if (hasWork(poi, "pendingLoads") || hasWork(poi, "dirtyChunks")
                    || ((Map<?, ?>) field(poi, "storage")).values().stream().anyMatch(value ->
                            ((Optional<?>) value).filter(section -> hasWork(section, "records")).isPresent())) {
                reason.append("poi-records-or-work");
                return false;
            }
        }
        for (String name : new String[]{"updatingChunkMap", "visibleChunkMap"}) {
            for (Object value : ((Map<?, ?>) field(chunkMap, name)).values()) {
                ChunkHolder holder = (ChunkHolder) value;
                if (!holderQuiet(holder)) {
                    reason.append("holder-work");
                    return false;
                }
                for (ChunkAccess chunk : chunks(holder)) {
                    if (!chunk.getBlockEntitiesPos().isEmpty()) {
                        reason.append("block-entities");
                        return false;
                    }
                    boolean scheduled = chunk instanceof LevelChunk full
                            ? hasTicks(full.getBlockTicks()) || hasTicks(full.getFluidTicks())
                            : chunk.getBlockTicks().count() != 0 || chunk.getFluidTicks().count() != 0;
                    if (scheduled) {
                        reason.append("scheduled-ticks");
                        return false;
                    }
                }
            }
        }
        if (onlyOwner(level) == null) {
            reason.append("other-entities");
            return false;
        }
        return true;
    }

    public static boolean isLightQuiet(ServerLevel level) {
        var light = level.getChunkSource().getLightEngine();
        var dispatcher = (ChunkTaskDispatcher) field(light, "taskDispatcher");
        Object dispatchExecutor = field(dispatcher, "dispatcher");
        // A running executor can have an empty queue while executing its last task.
        return executorIdle(dispatchExecutor) && !dispatcher.hasWork()
                && executorIdle(field(light, "consecutiveExecutor")) && executorIdle(dispatchExecutor)
                && !((AtomicBoolean) field(light, "scheduled")).get()
                && !hasWork(light, "lightTasks") && !light.hasLightWork();
    }

    private static boolean executorIdle(Object executor) {
        var state = (AtomicReference<?>) field(executor, "status");
        return ((Enum<?>) state.get()).name().equals("SLEEPING")
                && ((AbstractConsecutiveExecutor<?>) executor).size() == 0;
    }

    /** Returns the single owner player, or null when the level has other entities. */
    public static ServerPlayer onlyOwner(ServerLevel level) {
        ServerPlayer owner = null;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof ServerPlayer player) {
                if (owner != null || !level.getServer().isSingleplayerOwner(player.nameAndId())) {
                    return null;
                }
                owner = player;
            } else {
                return null;
            }
        }
        // Hidden or not-yet-visible entities are not in getAllEntities().
        if (owner == null || entityCount(level) != 1) {
            return null;
        }
        return owner;
    }

    static Set<ChunkAccess> chunks(ChunkHolder holder) {
        Set<ChunkAccess> chunks = new LinkedHashSet<>();
        var futures = (AtomicReferenceArray<?>) field(holder, "futures");
        for (int index = 0; index < futures.length(); index++) {
            var future = (CompletableFuture<?>) futures.get(index);
            if (future != null && future.getNow(null) instanceof ChunkResult<?> result
                    && result.orElse(null) instanceof ChunkAccess chunk) {
                chunks.add(chunk);
                if (chunk instanceof ImposterProtoChunk wrapper) {
                    chunks.add(wrapper.getWrapped());
                }
            }
        }
        return chunks;
    }

    private static boolean hasTicks(Object ticks) {
        return hasWork(ticks, "pendingTicks") || hasWork(ticks, "tickQueue");
    }

    private static boolean holderQuiet(ChunkHolder holder) {
        if (((AtomicReference<?>) field(holder, "task")).get() != null
                || longField(holder, "generationRefCount") != 0L
                || !holder.getSaveSyncFuture().isDone() || !holder.getSendSyncFuture().isDone()) {
            return false;
        }
        var generationSave = (CompletableFuture<?>) field(holder, "generationSaveSyncFuture");
        if (generationSave != null && !generationSave.isDone()) {
            return false;
        }
        var futures = (AtomicReferenceArray<?>) field(holder, "futures");
        for (int index = 0; index < futures.length(); index++) {
            var future = (CompletableFuture<?>) futures.get(index);
            if (future != null && (!future.isDone() || future.isCompletedExceptionally())) {
                return false;
            }
        }
        return true;
    }

    private static long entityCount(ServerLevel level) {
        Object storage = field(level, "entityManager");
        Object sections = field(storage, "sectionStorage");
        var map = (Map<?, ?>) field(sections, "sections");
        long total = 0;
        for (Object section : map.values()) {
            total += ((EntitySection<?>) section).size();
        }
        return total;
    }

    private static boolean hasWork(Object owner, String fieldName) {
        Object value = field(owner, fieldName);
        if (value instanceof Map<?, ?> map) {
            return !map.isEmpty();
        }
        if (value instanceof java.util.Collection<?> collection) {
            return !collection.isEmpty();
        }
        return value != null;
    }

    private static long longField(Object owner, String fieldName) {
        Object value = field(owner, fieldName);
        return ((Number) value).longValue();
    }

    static Object field(Object owner, String name) {
        try {
            return findField(owner, name).get(owner);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read frame field " + name, e);
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Field> FIELD_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    static Field findField(Object owner, String name) {
        String key = owner.getClass().getName() + "#" + name;
        Field cached = FIELD_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        Class<?> type = owner.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                FIELD_CACHE.put(key, field);
                return field;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (RuntimeException e) {
                break;
            }
        }
        throw new IllegalStateException("Missing frame gate field " + name);
    }
}
