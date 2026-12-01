package com.farlands.g1.client;

import com.farlands.g1.net.FrameAckPayload;
import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.window.FrameSwitch;
import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintCache;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.entity.TransientEntitySectionManager;
import org.slf4j.Logger;

public final class ClientFrameSwitch {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final boolean APPLY = Boolean.parseBoolean(System.getProperty("farlands.frame.clientApply", "true"));
    private static final boolean CLEAN = Boolean.parseBoolean(System.getProperty("farlands.frame.cleanSwitch", "true"));
    private static final Field FLAT = field(ClientLevel.ClientLevelData.class, "isFlat");
    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();

    private record Pending(PacketProcessor processor, ClientPacketListener listener, ClientLevel level,
                           FrameChangePayload payload) {}
    private record Column(LevelChunk chunk, ChunkPos shifted, boolean canonical) {}

    private ClientFrameSwitch() {}

    public static boolean enabled(Minecraft minecraft, ClientLevel level) {
        // B1 also sends FrameChange in worlds whose runtime origin stays zero.
        var server = minecraft.getSingleplayerServer();
        return APPLY && CLEAN && level != null && server != null && !server.isPublished()
                && (boolean) read(FLAT, level.getLevelData());
    }

    public static String describeOrigin(byte[] bytes) {
        return bytes.length == 0 ? "<empty>" : new BigInteger(bytes).toString();
    }

    public static void enqueue(PacketProcessor processor, ClientPacketListener listener, ClientLevel level,
                               FrameChangePayload payload) {
        PENDING.set(new Pending(processor, listener, level, payload));
    }

    public static boolean hasPending(PacketProcessor processor) {
        var pending = PENDING.get();
        return pending != null && pending.processor() == processor;
    }

    public static void processBoundary(Minecraft minecraft, PacketProcessor processor) {
        // Pause at each standalone marker and resume the same FIFO before client tick/extraction.
        processor.processQueuedPackets();
        while (hasPending(processor)) {
            var pending = PENDING.get();
            PENDING.remove();
            apply(minecraft, pending);
            processor.processQueuedPackets();
        }
        var level = minecraft.level;
        FrameSwitch.sampleClientColumns(level == null ? null : minecraft.getSingleplayerServer(),
                level == null ? null : level.dimension(), level == null ? -1 : level.getChunkSource().getLoadedChunksCount());
    }

    private static void apply(Minecraft minecraft, Pending pending) {
        long start = System.nanoTime();
        var packet = pending.payload();
        String x = describeOrigin(packet.originX());
        String y = describeOrigin(packet.originY());
        String z = describeOrigin(packet.originZ());
        var level = pending.level();
        int chunks = 0;
        int entities = 0;
        int discarded = 0;
        boolean ok = false;
        try {
            var origin = new Address(new BigInteger(packet.originX()), new BigInteger(packet.originY()),
                    new BigInteger(packet.originZ()));
            var frameLevel = (ClientFrameLevel) level;
            var player = minecraft.player;
            if (minecraft.level != level || minecraft.getConnection() != pending.listener()
                    || player == null || player.level() != level) {
                throw new IllegalStateException("frame no longer belongs to the active level");
            }
            var previous = frameLevel.farlands$frame();
            if (packet.epoch() <= previous.epoch()
                    || (previous.epoch() != 0 && packet.epoch() != Math.incrementExact(previous.epoch()))
                    || origin.y().signum() != 0) {
                throw new IllegalStateException("unexpected epoch or vertical origin after " + previous);
            }
            int dx = origin.x().subtract(previous.origin().x()).intValueExact();
            int dz = origin.z().subtract(previous.origin().z()).intValueExact();
            long bx = -16L * dx;
            long bz = -16L * dz;

            var cache = level.getChunkSource();
            List<Entity> loaded = new ArrayList<>();
            for (Entity entity : level.entitiesForRendering()) {
                if (entity != player) {
                    loaded.add(entity);
                }
            }
            loaded.addAll(level.dragonParts());
            entities = loaded.size() + 1;
            // Pre-marker light tasks capture old coordinates. Finish them before publishing.
            frameLevel.farlands$drainFrameLightUpdates();
            discarded = rekeyChunkCache(level, cache, dx, dz);
            chunks = cache.getLoadedChunksCount();

            frameLevel.farlands$setFrame(new ClientFrameLevel.State(packet.epoch(), origin));
            move(player, bx, bz);
            shiftLastSentPosition(player, "xLast", bx);
            shiftLastSentPosition(player, "zLast", bz);
            for (Entity entity : loaded) {
                move(entity, bx, bz);
            }
            resetRenderer(minecraft, level);
            minecraft.particleEngine.clearParticles();
            minecraft.getSoundManager().stop();
            pending.listener().getConnection().send(
                    new ServerboundCustomPayloadPacket(new FrameAckPayload(packet.epoch())), future -> {
                        if (!future.isSuccess()) {
                            LOGGER.error("[Frame] ack send failed epoch={} origin={}", packet.epoch(), origin,
                                    future.cause());
                        }
                    });
            ok = true;
        } catch (ReflectiveOperationException | RuntimeException | Error failure) {
            throw new IllegalStateException("[Frame] client apply failed epoch=" + packet.epoch()
                    + " origin=(" + x + "," + y + "," + z + ")", failure);
        } finally {
            LOGGER.info("[Frame] client apply epoch={} origin=({},{},{}) ms={} chunks={} discarded={} entities={} ok={}",
                    packet.epoch(), x, y, z, (System.nanoTime() - start) / 1_000_000,
                    chunks, discarded, entities, ok);
        }
    }

    private static void move(Entity entity, long bx, long bz) {
        var interpolation = entity.getInterpolation();
        interpolation.cancel();
        interpolation.interpolationTracker().clear();
        var base = entity.getPositionCodec().getBase();
        entity.setPos(entity.position().add(bx, 0, bz));
        entity.xo += bx;
        entity.zo += bz;
        entity.xOld += bx;
        entity.zOld += bz;
        entity.mainSupportingBlockPos = entity.mainSupportingBlockPos.map(pos -> new BlockPos(
                Math.toIntExact(pos.getX() + bx), pos.getY(), Math.toIntExact(pos.getZ() + bz)));
        entity.getPositionCodec().setBase(base.add(bx, 0, bz));
    }

    private static int rekeyChunkCache(ClientLevel level, ClientChunkCache cache, int dx, int dz)
            throws ReflectiveOperationException {
        Object storage = read(cache, "storage");
        int centerX = Math.subtractExact((int) read(storage, "viewCenterX"), dx);
        int centerZ = Math.subtractExact((int) read(storage, "viewCenterZ"), dz);
        int range = (int) read(storage, "viewRange");
        var slots = chunkSlots(storage);
        var destinations = new Column[slots.length()];
        var discarded = new ArrayList<LevelChunk>();
        for (int i = 0; i < slots.length(); i++) {
            var chunk = slots.get(i);
            if (chunk == null) {
                continue;
            }
            var pos = chunk.getPos();
            if (!chunk.getBlockEntitiesPos().isEmpty()) {
                // A block entity has its own position and registration in the level.
                discarded.add(chunk);
                continue;
            }
            var shifted = new ChunkPos(Math.subtractExact(pos.x(), dx), Math.subtractExact(pos.z(), dz));
            int target = slotIndex(shifted, range);
            var collision = destinations[target];
            boolean canonical = slotIndex(pos, range) == i;
            // Vanilla packet insertion puts the current data in its canonical ring slot.
            if (collision == null || (canonical && !collision.canonical())) {
                destinations[target] = new Column(chunk, shifted, canonical);
                if (collision != null && collision.chunk() != chunk) {
                    discarded.add(collision.chunk());
                }
            } else if (collision.chunk() != chunk) {
                discarded.add(chunk);
            }
        }

        var entities = (TransientEntitySectionManager<?>) read(level, "entityStorage");
        var ticking = (LongSet) read(entities, "tickingChunks");
        var oldTicking = ticking.toLongArray();
        for (long key : oldTicking) {
            entities.stopTicking(ChunkPos.unpack(key));
        }
        var light = cache.getLightEngine();
        for (LevelChunk chunk : discarded) {
            // Every tracked loss is already in the server's frame resend queue.
            level.unload(chunk);
            removeColumnLight(level, light, chunk.getPos());
        }
        if (!discarded.isEmpty()) {
            light.runLightUpdates();
        }
        FrameSwitch.rekeyClientLighting(light, dx, dz);

        for (String name : List.of("addedEmptySections", "removedEmptySections",
                "addedLoadedChunks", "removedLoadedChunks")) {
            for (var set : (LongOpenHashSet[]) read(storage, name)) {
                set.clear();
            }
        }
        ((Map<?, ?>) read(level, "tintCaches")).values()
                .forEach(value -> ((BlockTintCache) value).invalidateAll());
        Field position = field(ChunkAccess.class, "chunkPos");
        Method added = storageMethod(storage, "onChunkAdded", LevelChunk.class);
        int count = 0;
        for (int i = 0; i < destinations.length; i++) {
            var column = destinations[i];
            if (column == null) {
                slots.set(i, null);
                continue;
            }
            position.set(column.chunk(), column.shifted());
            slots.set(i, column.chunk());
            added.invoke(storage, column.chunk());
            entities.startTicking(column.shifted());
            count++;
        }
        field(storage.getClass(), "chunkCount").setInt(storage, count);
        cache.updateViewCenter(centerX, centerZ);
        return discarded.size();
    }

    @SuppressWarnings("unchecked")
    private static AtomicReferenceArray<LevelChunk> chunkSlots(Object storage) {
        return (AtomicReferenceArray<LevelChunk>) read(storage, "chunks");
    }

    private static int slotIndex(ChunkPos pos, int range) {
        return Math.floorMod(pos.z(), range) * range + Math.floorMod(pos.x(), range);
    }

    private static void removeColumnLight(ClientLevel level, LevelLightEngine light, ChunkPos pos) {
        for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
            var section = SectionPos.of(pos, y);
            light.queueSectionData(LightLayer.BLOCK, section, null);
            light.queueSectionData(LightLayer.SKY, section, null);
        }
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
            light.updateSectionStatus(SectionPos.of(pos, y), true);
        }
    }

    private static void resetRenderer(Minecraft minecraft, ClientLevel level) throws IllegalAccessException {
        minecraft.hitResult = null;
        minecraft.crosshairPickEntity = null;
        if (minecraft.gameMode != null) {
            var mode = minecraft.gameMode;
            field(mode.getClass(), "isDestroying").setBoolean(mode, false);
            field(mode.getClass(), "destroyProgress").setFloat(mode, 0.0F);
            field(mode.getClass(), "destroyTicks").setFloat(mode, 0.0F);
        }
        ((Map<?, ?>) read(level, "destroyingBlocks")).clear();
        ((Map<?, ?>) read(level, "destructionProgress")).clear();
        ((Queue<?>) read(minecraft.levelExtractor, "transientBlockQueue")).clear();
        minecraft.levelRenderer.resetLevelRenderData();
        ((Map<?, ?>) read(minecraft.levelRenderer, "transientBlocks")).clear();
        ((Queue<?>) read(minecraft.levelRenderer, "transientBlockRemovalQueue")).clear();
        minecraft.levelExtractor.allChanged();
    }

    private static void shiftLastSentPosition(LocalPlayer player, String name, double delta) throws IllegalAccessException {
        var coordinate = field(LocalPlayer.class, name);
        coordinate.setDouble(player, coordinate.getDouble(player) + delta);
    }

    private static Method storageMethod(Object storage, String name, Class<?>... types)
            throws NoSuchMethodException {
        var method = storage.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }

    private static Field field(Class<?> type, String name) {
        try {
            var field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException failure) {
            throw new IllegalStateException("Missing 26.3 frame field: " + type.getName() + "." + name, failure);
        }
    }

    private static Object read(Object owner, String name) {
        return read(field(owner.getClass(), name), owner);
    }

    private static Object read(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read frame field " + field, failure);
        }
    }
}
