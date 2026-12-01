package com.farlands.g1.window;

import java.lang.reflect.Field;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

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
        Object chunkMap = chunkMap(level);
        if (chunkMap == null) {
            reason.append("no-chunkmap");
            return false;
        }
        if (hasWork(chunkMap, "pendingUnloads") || hasWork(chunkMap, "unloadQueue")
                || hasWork(chunkMap, "pendingGenerationTasks")) {
            reason.append("pending-work");
            return false;
        }
        if (longField(chunkMap, "activeChunkWrites") > 0L) {
            reason.append("active-writes");
            return false;
        }
        if (onlyOwner(level) == null) {
            reason.append("other-entities");
            return false;
        }
        return true;
    }

    /** Returns the single owner player, or null when the level has other entities. */
    public static ServerPlayer onlyOwner(ServerLevel level) {
        ServerPlayer owner = null;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof ServerPlayer player) {
                if (owner != null) {
                    return null;
                }
                owner = player;
            } else {
                return null;
            }
        }
        // Hidden or not-yet-visible entities are not in getAllEntities().
        if (owner == null || entitySectionCount(level) > 1) {
            return null;
        }
        return owner;
    }

    private static Object chunkMap(ServerLevel level) {
        try {
            return level.getChunkSource().getClass().getMethod("chunkMap").invoke(level.getChunkSource());
        } catch (ReflectiveOperationException ignored) {
            return field(level.getChunkSource(), "chunkMap");
        }
    }

    private static int entitySectionCount(ServerLevel level) {
        Object storage = field(level, "entityManager");
        Object sections = storage == null ? null : field(storage, "sectionStorage");
        Object map = sections == null ? null : field(sections, "sections");
        return map instanceof Map<?, ?> m ? m.size() : 0;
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
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static Object field(Object owner, String name) {
        Class<?> type = owner.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(owner);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (IllegalAccessException e) {
                return null;
            }
        }
        return null;
    }
}
