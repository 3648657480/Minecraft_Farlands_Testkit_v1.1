package com.farlands.g1.util;

import com.scalarwide.mc.integer.WideChunkPos;
import net.minecraft.world.level.ChunkPos;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Gate-A synthetic chunk keys (P2b).
 *
 * <p>26.3 keys chunk identity by a packed 64-bit {@code ChunkPos.pack()} value.
 * A wide chunk cannot be packed into that value, so while an alias is active we
 * allocate a unique synthetic key from a registry and intercept
 * {@code pack()/pack(int,int)/getX(long)/getZ(long)/unpack(long)} to keep every
 * vanilla consumer (ChunkMap maps, tickets, scheduling) consistent. Int views
 * stay small (alias-relative), so region/chessboard maths behaves.</p>
 *
 * <p>Test path only: keys are runtime-only and never persisted. Gate B replaces
 * this with a real wide-keyed layout.</p>
 */
public final class WideChunkKeys {

    /** Alias: int lookups within {@link #RADIUS} map to wide neighbours of the centre. */
    public record Alias(long centerX, long centerZ, int viewX, int viewZ) {
    }

    private static final int RADIUS = 16;

    private static volatile Alias alias;
    private static volatile boolean syntheticSeen;

    private static final ConcurrentHashMap<Long, ChunkPos> BY_KEY = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Long> BY_POS = new ConcurrentHashMap<>();

    private WideChunkKeys() {
    }

    public static void beginAlias(long centerX, long centerZ) {
        alias = new Alias(centerX, centerZ, (int) centerX, (int) centerZ);
    }

    public static void endAlias() {
        alias = null;
    }

    public static boolean aliasActive() {
        return alias != null;
    }

    /** True once any synthetic key was allocated; cheap hot-path guard. */
    public static boolean syntheticSeen() {
        return syntheticSeen;
    }

    public static long vanillaPack(int x, int z) {
        return ((long) x & 0xFFFFFFFFL) | (((long) z & 0xFFFFFFFFL) << 32);
    }

    /** {@code ChunkPos.pack(int,int)} replacement while an alias is active. */
    public static long keyForInt(int x, int z) {
        Alias a = alias;
        if (a == null) {
            return vanillaPack(x, z);
        }
        long dx = (long) x - a.viewX();
        long dz = (long) z - a.viewZ();
        if (Math.abs(dx) > RADIUS || Math.abs(dz) > RADIUS) {
            return vanillaPack(x, z);
        }
        return keyForWide(a.centerX() + dx, a.centerZ() + dz);
    }

    /** Allocates (or returns) the synthetic key for a wide chunk coordinate. */
    public static long keyForWide(long x, long z) {
        String pos = x + "," + z;
        Long known = BY_POS.get(pos);
        if (known != null) {
            return known;
        }
        return BY_POS.computeIfAbsent(pos, ignored -> allocate(x, z));
    }

    private static long allocate(long x, long z) {
        long key = mix(x, z);
        while (true) {
            ChunkPos previous = BY_KEY.putIfAbsent(key, WideIdentity.chunkPos(x, z));
            if (previous == null) {
                syntheticSeen = true;
                return key;
            }
            key += 0x9E3779B97F4A7C15L;
        }
    }

    /** Wide chunk pos for a synthetic key, or null. */
    public static ChunkPos posFor(long key) {
        return syntheticSeen ? BY_KEY.get(key) : null;
    }

    /** Int view X for a key (synthetic -> alias-relative). */
    public static int intX(long key) {
        ChunkPos pos = posFor(key);
        if (pos == null) {
            return (int) key;
        }
        return (int) WideChunkPos.x(WideIdentity.widePos(pos));
    }

    /** Int view Z for a key (synthetic -> alias-relative). */
    public static int intZ(long key) {
        ChunkPos pos = posFor(key);
        if (pos == null) {
            return (int) (key >> 32);
        }
        return (int) WideChunkPos.z(WideIdentity.widePos(pos));
    }

    private static long mix(long x, long z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h;
    }
}
