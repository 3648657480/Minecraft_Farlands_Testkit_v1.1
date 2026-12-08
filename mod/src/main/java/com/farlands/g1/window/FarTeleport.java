package com.farlands.g1.window;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.phys.Vec3;

/** One bounded, server-thread destination-frame request. No destination chunks are requested here. */
public final class FarTeleport {
    private static final java.util.Set<Entity> STAGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static boolean isStaged(Entity entity) {
        return STAGED.contains(entity);
    }
    public interface Access {
        void farlands$requestTeleport(FarTeleport request) throws CommandSyntaxException;
        void farlands$publishTeleportFrame(FrameCoordinates frame);
        boolean farlands$deferEagerSaves();
    }

    @FunctionalInterface
    public interface Completion {
        void run() throws CommandSyntaxException;
    }

    private static final boolean DEFER_EAGER_SAVES =
            Boolean.parseBoolean(System.getProperty("farlands.tp.deferEagerSaves", "true"));
    private static final int MAX_TICKS = 2400;
    private static final long MAX_NANOS = 120_000_000_000L;
    private static final net.minecraft.server.level.TicketType HOLD = new net.minecraft.server.level.TicketType(
            net.minecraft.server.level.TicketType.NO_TIMEOUT,
            net.minecraft.server.level.TicketType.FLAG_LOADING | net.minecraft.server.level.TicketType.FLAG_SIMULATION);
    private final CommandSourceStack source;
    private final Entity entity;
    private final ServerLevel level;
    private final FrameCoordinates destination;
    private final Vec3 target;
    private final Completion completion;
    private final Vec3 original;
    private final ServerLevel originalLevel;
    private final long started = System.nanoTime();
    private final int startedTick;
    private final ChunkWriteTiming.Sample initialWrites;
    private final Long2ObjectOpenHashMap<List<Ticket>> suspended = new Long2ObjectOpenHashMap<>();
    private final Map<String, Integer> gateWaitTicks = new LinkedHashMap<>();
    private int gateChecksBlocked;
    private boolean staged;
    private boolean detached;
    private String reason = "gate";
    private final Ticket hold = new Ticket(HOLD, 31);
    private final net.minecraft.world.level.ChunkPos originalColumn;
    private boolean published;

    public FarTeleport(CommandSourceStack source, Entity entity, ServerLevel level,
            FrameCoordinates destination, Vec3 target, Completion completion) {
        this.source = source;
        this.entity = entity;
        this.level = level;
        this.destination = destination;
        this.target = target;
        this.completion = completion;
        original = entity.position();
        originalLevel = (ServerLevel) entity.level();
        originalColumn = entity.chunkPosition();
        startedTick = level.getServer().getTickCount();
        initialWrites = writeTiming().sample();
    }

    private boolean loggedEagerSaveYield;

    public boolean deferEagerSaves() {
        if (!DEFER_EAGER_SAVES || staged || level != originalLevel || !level.getServer().isSingleplayer()
                || level.getServer().isPublished()
                || System.nanoTime() - started >= 5_000_000_000L
                || level.players().size() != 1 || level.players().getFirst() != entity
                || !(entity instanceof ServerPlayer player) || !level.getServer().isSingleplayerOwner(player.nameAndId())) {
            return false;
        }
        if (!loggedEagerSaveYield) {
            loggedEagerSaveYield = true;
            LogUtils.getLogger().info("[Frame] tp-eager-save-yield-v1 maxMs=5000");
        }
        return true;
    }

    public void retainSource() {
        originalLevel.getChunkSource().addTicket(hold, originalColumn);
    }

    public void cancel(String detail) {
        reject(detail);
    }

    /** Called once per level tick; true releases this request, including after rejection. */
    public boolean tick() {
        if (level.getServer().getTickCount() - startedTick >= MAX_TICKS
                || System.nanoTime() - started >= MAX_NANOS) {
            if (staged) {
                var tickets = activeTickets();
                LogUtils.getLogger().warn("[Frame] tp-staged-timeout-v1 ticketColumns={} sample={}",
                        tickets.size(), tickets.entrySet().stream().limit(8)
                                .map(entry -> ChunkPos.unpack(entry.getKey()) + "=" + entry.getValue()).toList());
            }
            return reject("timed out waiting for " + reason);
        }
        try {
            if (!staged) {
                if (entity.isRemoved() || entity.level() != originalLevel) {
                    return reject("entity no longer available");
                }
                if (level.players().stream().anyMatch(player -> player != entity)) {
                    reason = "other players in destination dimension";
                    return false;
                }
                if (entity.isPassenger() || entity.isVehicle()) {
                    return reject("dismount before requesting a far teleport");
                }
                StringBuilder gate = new StringBuilder();
                if (!FrameSwitchGate.isQuiet(level, gate)) {
                    reason = gate.toString();
                    gateWaitTicks.merge(reason, 1, Integer::sum);
                    if (++gateChecksBlocked % 40 == 0) logGate("waiting");
                    return false;
                }
                TicketStorage storage = tickets();
                if (activeTickets().values().stream().flatMap(List::stream)
                        .anyMatch(ticket -> ticket.getType().persist())) {
                    reason = "persistent destination tickets";
                    return false;
                }
                logGate("ready");
                LogUtils.getLogger().info("[Frame] tp-stage version=tp-far-v1 origin={} chunks={} entities={}",
                        FrameCoordinates.of(level).sectionOrigin(), level.getChunkSource().getLoadedChunksCount(),
                        ((Map<?, ?>) FrameSwitchGate.field(level.getChunkSource().chunkMap, "entityMap")).size());
                // Detaching keeps the same object and position available for rollback. No intermediate teleport.
                if (entity.level() == level) {
                    STAGED.add(entity);
                    if (entity instanceof ServerPlayer player) {
                        level.removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION);
                    } else {
                        entity.setRemoved(Entity.RemovalReason.CHANGED_DIMENSION);
                    }
                    detached = true;
                }
                storage.removeTicketIf((ticket, key) -> true, suspended);
                staged = true;
                reason = "old-frame unload";
                return false;
            }
            if (!EmptyFrameSwitch.ready(level)) {
                reason = "old-frame unload/save";
                if ((level.getServer().getTickCount() - startedTick) % 100 == 0) {
                    Object chunks = level.getChunkSource().chunkMap;
                    var tickets = activeTickets();
                    long visible = ((Map<?, ?>) FrameSwitchGate.field(chunks, "visibleChunkMap")).size();
                    long pending = ((Map<?, ?>) FrameSwitchGate.field(chunks, "pendingUnloads")).size();
                    long entities = ((Map<?, ?>) FrameSwitchGate.field(chunks, "entityMap")).size();
                    LogUtils.getLogger().info("[Frame] tp-wait tickets={} visible={} pendingUnloads={} entities={} ticks={} ticketSample={}",
                            tickets.size(), visible, pending, entities, level.getServer().getTickCount() - startedTick,
                            tickets.entrySet().stream().limit(8)
                                    .map(entry -> ChunkPos.unpack(entry.getKey()) + "=" + entry.getValue()).toList());
                }
                return false;
            }
            EmptyFrameSwitch.commit(level, destination);
            published = true;
            if (detached) {
                // Re-register directly in the published frame, then let vanilla send the teleport.
                restore(destination, false);
            }
            completion.run();
            STAGED.remove(entity);
            ((TicketStorage) FrameSwitchGate.field(originalLevel.getChunkSource().chunkMap, "ticketStorage"))
                    .removeTicket(hold, originalColumn);
            return true;
        } catch (CommandSyntaxException | RuntimeException failure) {
            if (published) throw new IllegalStateException("Teleport failed after destination frame publication", failure);
            return reject(failure.getMessage());
        }
    }

    public void sendMarker(long epoch) {
        if (detached && entity instanceof ServerPlayer player) {
            var origin = destination.sectionOrigin();
            try {
                player.connection.send(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(
                    new com.farlands.g1.net.FrameChangePayload(epoch, origin.x().toByteArray(),
                            origin.y().toByteArray(), origin.z().toByteArray())));
            } catch (RuntimeException failure) {
                LogUtils.getLogger().warn("[Frame] tp marker send failed", failure);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, List<Ticket>> activeTickets() {
        return (Map<Long, List<Ticket>>) FrameSwitchGate.field(tickets(), "tickets");
    }

    private TicketStorage tickets() {
        return (TicketStorage) FrameSwitchGate.field(level.getChunkSource().chunkMap, "ticketStorage");
    }

    private void restore(FrameCoordinates frame, boolean rollback) {
        try {
            FrameFields.writeField(entity, FrameFields.access(entity.getClass(), "removalReason"), null);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot restore staged teleport entity", failure);
        }
        if (rollback) {
            entity.setPos(original.x, original.y, original.z);
        } else {
            entity.setPos(target.x - frame.blocks().blockXFromLocal(0), target.y,
                    target.z - frame.blocks().blockZFromLocal(0));
        }
        if (entity instanceof ServerPlayer player) {
            level.addRespawnedPlayer(player);
        } else {
            level.addDuringTeleport(entity);
        }
        detached = false;
    }

    private ChunkWriteTiming writeTiming() {
        return ((ChunkWriteTiming.Access) level.getChunkSource().chunkMap).farlands$chunkWriteTiming();
    }

    private void logGate(String outcome) {
        var writes = writeTiming().sample();
        LogUtils.getLogger().info(
                "[Frame] tp-writes-v1 outcome={} submitted={} completed={} pendingAtRequest={} pending={} oldestMs={}",
                outcome, writes.submitted() - initialWrites.submitted(),
                writes.completed() - initialWrites.completed(), initialWrites.pending(), writes.pending(), writes.oldestMs());
        LogUtils.getLogger().info("[Frame] tp-gate-v1 outcome={} waitMs={} firstBlockerTicks={}",
                outcome, (System.nanoTime() - started) / 1_000_000.0, gateWaitTicks);
    }

    private boolean reject(String detail) {
        if (!staged) logGate("rejected");
        if (detached) {
            restore(FrameCoordinates.of(level), true);
        }
        STAGED.remove(entity);
        for (var entry : suspended.long2ObjectEntrySet()) {
            for (Ticket ticket : new ArrayList<>(entry.getValue())) {
                if (ticket.getType() != HOLD) tickets().addTicket(entry.getLongKey(), ticket);
            }
        }
        ((TicketStorage) FrameSwitchGate.field(originalLevel.getChunkSource().chunkMap, "ticketStorage"))
                .removeTicket(hold, originalColumn);
        source.sendFailure(Component.literal("Far teleport rejected: " + detail));
        LogUtils.getLogger().warn("[Frame] tp-far rejected reason={} staged={} ms={}",
                detail, staged, (System.nanoTime() - started) / 1_000_000.0);
        return true;
    }
}
