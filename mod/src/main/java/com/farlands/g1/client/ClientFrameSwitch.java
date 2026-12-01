package com.farlands.g1.client;

import com.farlands.g1.net.FrameAckPayload;
import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.slf4j.Logger;

public final class ClientFrameSwitch {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final boolean APPLY = Boolean.parseBoolean(System.getProperty("farlands.frame.clientApply", "true"));
    private static final boolean CLEAN = Boolean.parseBoolean(System.getProperty("farlands.frame.cleanSwitch", "true"));
    private static final Field FLAT = field(ClientLevel.ClientLevelData.class, "isFlat");
    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();

    private record Pending(PacketProcessor processor, ClientPacketListener listener, ClientLevel level,
                           FrameChangePayload payload) {}
    private record Column(LevelChunk oldChunk, LevelChunk newChunk) {}
    private record RekeyedCache(ClientChunkCache cache, List<LevelChunk> oldChunks, List<Column> columns) {}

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

            var oldCache = level.getChunkSource();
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
            chunks = oldCache.getLoadedChunksCount();
            var rekeyed = prepareChunkCache(level, oldCache, dx, dz);
            chunks = rekeyed.columns().size();

            frameLevel.farlands$setFrame(new ClientFrameLevel.State(packet.epoch(), origin));
            move(player, bx, bz);
            shiftLastSentPosition(player, "xLast", bx);
            shiftLastSentPosition(player, "zLast", bz);
            for (Entity entity : loaded) {
                move(entity, bx, bz);
            }
            installChunkCache(level, frameLevel, rekeyed);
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
            LOGGER.info("[Frame] client apply epoch={} origin=({},{},{}) ms={} chunks={} entities={} ok={}",
                    packet.epoch(), x, y, z, (System.nanoTime() - start) / 1_000_000,
                    chunks, entities, ok);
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

    private static RekeyedCache prepareChunkCache(ClientLevel level, ClientChunkCache oldCache,
                                                   int dx, int dz) throws ReflectiveOperationException {
        Field storageField = field(ClientChunkCache.class, "storage");
        Object oldStorage = read(storageField, oldCache);
        int radius = (int) read(oldStorage, "chunkRadius");
        var replacement = new ClientChunkCache(level, radius - 3);
        replacement.updateViewCenter(Math.subtractExact((int) read(oldStorage, "viewCenterX"), dx),
                Math.subtractExact((int) read(oldStorage, "viewCenterZ"), dz));
        Object storage = read(storageField, replacement);
        Method index = storageMethod(storage, "getIndex", int.class, int.class);
        Method insert = storageMethod(storage, "replace", int.class, LevelChunk.class);
        var oldSlots = (AtomicReferenceArray<?>) read(oldStorage, "chunks");
        List<LevelChunk> oldChunks = new ArrayList<>(oldCache.getLoadedChunksCount());
        List<Column> columns = new ArrayList<>(oldCache.getLoadedChunksCount());

        for (int i = 0; i < oldSlots.length(); i++) {
            var old = (LevelChunk) oldSlots.get(i);
            if (old == null) {
                continue;
            }
            oldChunks.add(old);
            var pos = old.getPos();
            // Recent center changes can leave out-of-range entries in the ring.
            if (oldCache.getChunk(pos.x(), pos.z(), ChunkStatus.FULL, false) != old) {
                continue;
            }
            if (!old.getBlockEntitiesPos().isEmpty()) {
                throw new IllegalStateException("block entities in clean-frame column " + old.getPos());
            }
            var shifted = new ChunkPos(Math.subtractExact(pos.x(), dx), Math.subtractExact(pos.z(), dz));
            // An old render task may still hold the original column position.
            var chunk = new LevelChunk(level, shifted, UpgradeData.EMPTY, new LevelChunkTicks<>(),
                    new LevelChunkTicks<>(), old.getInhabitedTime(), old.getSections(), null, null);
            for (var heightmap : old.getHeightmaps()) {
                chunk.setHeightmap(heightmap.getKey(), heightmap.getValue().getRawData());
            }
            insert.invoke(storage, index.invoke(storage, shifted.x(), shifted.z()), chunk);
            columns.add(new Column(old, chunk));
        }
        if (replacement.getLoadedChunksCount() != columns.size()) {
            throw new IllegalStateException("translated chunk slots collided");
        }
        for (Column column : columns) {
            var shifted = column.newChunk().getPos();
            if (replacement.getChunk(shifted.x(), shifted.z(), ChunkStatus.FULL, false) != column.newChunk()) {
                throw new IllegalStateException("translated column is outside the cache: " + shifted);
            }
            copyLight(oldCache.getLightEngine(), replacement.getLightEngine(), column);
        }
        return new RekeyedCache(replacement, oldChunks, columns);
    }

    private static void installChunkCache(ClientLevel level, ClientFrameLevel frameLevel, RekeyedCache rekeyed) {
        rekeyed.oldChunks().forEach(level::unload);
        frameLevel.farlands$replaceChunkCache(rekeyed.cache());
        for (Column column : rekeyed.columns()) {
            level.onChunkLoaded(column.newChunk().getPos());
        }
        rekeyed.cache().getLightEngine().runLightUpdates();
    }

    private static void copyLight(LevelLightEngine old, LevelLightEngine replacement, Column column) {
        var from = column.oldChunk().getPos();
        var to = column.newChunk().getPos();
        for (LightLayer layer : LightLayer.values()) {
            var source = old.getLayerListener(layer);
            for (int y = old.getMinLightSection(); y < old.getMaxLightSection(); y++) {
                var data = source.getDataLayerData(SectionPos.of(from, y));
                if (data != null) {
                    replacement.queueSectionData(layer, SectionPos.of(to, y), data.copy());
                }
            }
        }
        var chunk = column.newChunk();
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            replacement.updateSectionStatus(SectionPos.of(to, chunk.getSectionYFromSectionIndex(i)),
                    sections[i].hasOnlyAir());
        }
        replacement.setLightEnabled(to, true);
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
