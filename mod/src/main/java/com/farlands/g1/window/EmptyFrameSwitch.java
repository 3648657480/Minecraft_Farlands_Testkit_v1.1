package com.farlands.g1.window;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.storage.SectionStorage;

/** Destination-frame publication after vanilla has saved and unloaded every old column. */
public final class EmptyFrameSwitch {
    private EmptyFrameSwitch() {}

    public static boolean ready(ServerLevel level) {
        Object chunks = level.getChunkSource().chunkMap;
        if (!((Map<?, ?>) FrameSwitchGate.field(FrameSwitchGate.field(chunks, "ticketStorage"), "tickets")).isEmpty()) return false;
        for (String field : List.of("updatingChunkMap", "visibleChunkMap", "pendingUnloads", "entityMap")) {
            if (!((Map<?, ?>) FrameSwitchGate.field(chunks, field)).isEmpty()) return false;
        }
        Object manager = FrameSwitchGate.field(level, "entityManager");
        Object sections = FrameSwitchGate.field(manager, "sectionStorage");
        if (!((Map<?, ?>) FrameSwitchGate.field(sections, "sections")).isEmpty()) return false;
        Object poi = FrameSwitchGate.field(chunks, "poiManager");
        if (!((Collection<?>) FrameSwitchGate.field(poi, "dirtyChunks")).isEmpty()) return false;
        return FrameSwitchGate.isQuiet(level, new StringBuilder()) && FrameSwitchGate.isLightQuiet(level);
    }

    public static void commit(ServerLevel level, FrameCoordinates destination) {
        if (!ready(level)) throw new IllegalStateException("old frame is still active");
        var undo = new ArrayDeque<Runnable>();
        try {
            Object chunks = level.getChunkSource().chunkMap;
            Object cache = level.getChunkSource();
            java.util.Arrays.fill((Object[]) FrameSwitchGate.field(cache, "lastChunk"), null);
            java.util.Arrays.fill((Object[]) FrameSwitchGate.field(cache, "lastChunkStatus"), null);
            java.util.Arrays.fill((long[]) FrameSwitchGate.field(cache, "lastChunkPos"), net.minecraft.world.level.ChunkPos.INVALID_CHUNK_POS);
            Object manager = FrameSwitchGate.field(level, "entityManager");
            clear(level, "blockEvents", undo);
            clear(level, "blockEventsToReschedule", undo);
            java.util.Arrays.fill((Object[]) FrameSwitchGate.field(level.getPathTypeCache(), "pathTypes"), null);
            clear(manager, "chunkVisibility", undo);
            clear(manager, "chunkLoadStatuses", undo);
            Object poi = FrameSwitchGate.field(chunks, "poiManager");
            clear(poi, "storage", undo);
            clear(poi, "loadedChunks", undo);
            Field inherited = SectionStorage.class.getDeclaredField("loadedChunks");
            inherited.setAccessible(true);
            clearValue(inherited.get(poi), undo);
            Object tracker = FrameSwitchGate.field(poi, "distanceTracker");
            clear(tracker, "levels", undo);
            clearGraph(tracker, undo);
            Object light = level.getChunkSource().getLightEngine();
            for (String name : List.of("blockEngine", "skyEngine")) {
                Object engine = FrameSwitchGate.field(light, name);
                if (engine == null) continue;
                Object storage = FrameSwitchGate.field(engine, "storage");
                for (String field : List.of("sectionStates", "queuedSections", "columnsWithSources",
                        "columnsToRetainQueuedDataFor", "changedSections", "sectionsAffectedByLightUpdates", "toRemove")) {
                    clear(storage, field, undo);
                }
                for (String field : List.of("updatingSectionData", "visibleSectionData")) {
                    Object data = FrameSwitchGate.field(storage, field);
                    clear(data, "map", undo);
                    if (name.equals("skyEngine")) clear(data, "topSections", undo);
                    data.getClass().getMethod("clearCache").invoke(data);
                }
                java.util.Arrays.fill((long[]) FrameSwitchGate.field(engine, "lastChunkPos"), net.minecraft.world.level.ChunkPos.INVALID_CHUNK_POS);
                java.util.Arrays.fill((Object[]) FrameSwitchGate.field(engine, "lastChunk"), null);
            }
            ((FarTeleport.Access) level).farlands$publishTeleportFrame(destination);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            while (!undo.isEmpty()) undo.pop().run();
            throw new IllegalStateException("Cannot publish empty destination frame", failure);
        }
    }

    private static void clearGraph(Object graph, Deque<Runnable> undo) {
        clear(graph, "computedLevels", undo);
        for (Object queue : (Object[]) FrameSwitchGate.field(FrameSwitchGate.field(graph, "priorityQueue"), "queues")) {
            clearValue(queue, undo);
        }
    }

    private static void clear(Object owner, String field, Deque<Runnable> undo) {
        clearValue(FrameSwitchGate.field(owner, field), undo);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void clearValue(Object value, Deque<Runnable> undo) {
        if (value instanceof Map map) {
            Map snapshot = new java.util.LinkedHashMap(map);
            undo.push(() -> { map.clear(); map.putAll(snapshot); });
            map.clear();
        } else if (value instanceof Collection collection) {
            List snapshot = new ArrayList(collection);
            undo.push(() -> { collection.clear(); collection.addAll(snapshot); });
            collection.clear();
        } else {
            throw new IllegalStateException("Not a spatial index: " + value.getClass());
        }
    }
}
