package com.farlands.g1;

import com.farlands.g1.util.WideChunkKeys;
import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.y.FarChunkStore;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * S-line server entry (P2b): force-load / inspect a wide chunk.
 *
 * <p>Server-only, opt-in with {@code -Dfarlands.wide_chunk_save=true} for the
 * sidecar read path. {@code load} registers the alias and adds a FORCED ticket
 * so the vanilla scheduler generates/loads the chunk; {@code read} reports the
 * persisted sidecar contents directly; {@code unload} clears the alias.</p>
 */
public final class WideCommands {

    private static ChunkPos lastLoaded;

    private WideCommands() {
    }

    public static void registerInto(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("farlands")
                .then(Commands.literal("wide")
                    .then(Commands.literal("load")
                        .then(Commands.argument("x", LongArgumentType.longArg())
                            .then(Commands.argument("z", LongArgumentType.longArg())
                                .executes(ctx -> load(ctx.getSource(),
                                    LongArgumentType.getLong(ctx, "x"),
                                    LongArgumentType.getLong(ctx, "z"))))))
                    .then(Commands.literal("read")
                        .then(Commands.argument("x", LongArgumentType.longArg())
                            .then(Commands.argument("z", LongArgumentType.longArg())
                                .executes(ctx -> read(ctx.getSource(),
                                    LongArgumentType.getLong(ctx, "x"),
                                    LongArgumentType.getLong(ctx, "z"))))))
                    .then(Commands.literal("unload")
                        .executes(ctx -> unload(ctx.getSource())))));
    }

    private static int load(CommandSourceStack source, long x, long z) {
        ServerLevel level = source.getServer().overworld();
        if (level == null) {
            source.sendFailure(Component.literal("no overworld"));
            return 0;
        }
        WideChunkKeys.beginAlias(x, z);
        ChunkPos pos = WideIdentity.chunkPos(x, z);
        level.getChunkSource().addTicketWithRadius(TicketType.FORCED, pos, 2);
        lastLoaded = pos;
        source.sendSuccess(() -> Component.literal("wide load scheduled chunk=" + x + "," + z
            + " intView=" + pos.x() + "," + pos.z()), false);
        return 1;
    }

    private static int read(CommandSourceStack source, long x, long z) {
        ServerLevel level = source.getServer().overworld();
        if (level == null) {
            source.sendFailure(Component.literal("no overworld"));
            return 0;
        }
        if (!Boolean.getBoolean("farlands.wide_chunk_save")) {
            source.sendFailure(Component.literal("farlands.wide_chunk_save=false"));
            return 0;
        }
        WideChunkKeys.beginAlias(x, z);
        ChunkPos pos = WideIdentity.chunkPos(x, z);
        if (!FarChunkStore.exists(level, pos)) {
            source.sendFailure(Component.literal("no sidecar for " + x + "," + z));
            return 0;
        }
        ChunkAccess chunk = FarChunkStore.load(level, pos);
        int nonAir = 0;
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < chunk.getSections().length; i++) {
            LevelChunkSection section = chunk.getSection(i);
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            for (int y = 0; y < 16; y++) {
                for (int zz = 0; zz < 16; zz++) {
                    for (int xx = 0; xx < 16; xx++) {
                        var state = section.getBlockState(xx, y, zz);
                        if (state.isAir()) {
                            continue;
                        }
                        nonAir++;
                        hash = (hash ^ state.toString().hashCode()) * 0x100000001b3L;
                    }
                }
            }
        }
        int finalNonAir = nonAir;
        long finalHash = hash;
        source.sendSuccess(() -> Component.literal("wide read chunk=" + x + "," + z
            + " nonAir=" + finalNonAir + " hash=" + Long.toHexString(finalHash)), false);
        return 1;
    }

    private static int send(CommandSourceStack source, long x, long z) {
        ServerLevel level = source.getServer().overworld();
        if (level == null) {
            source.sendFailure(Component.literal("no overworld"));
            return 0;
        }
        if (!Boolean.getBoolean("farlands.wide_chunk_save")) {
            source.sendFailure(Component.literal("farlands.wide_chunk_save=false"));
            return 0;
        }
        net.minecraft.world.level.ChunkPos pos = WideIdentity.chunkPos(x, z);
        byte[] data = FarChunkStore.rawBytes(level, pos);
        if (data == null) {
            source.sendFailure(Component.literal("no sidecar for " + x + "," + z));
            return 0;
        }
        try {
            var player = source.getPlayerOrException();
            player.connection.send(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(
                new com.farlands.g1.net.WideChunkPayload(x, z, data)));
            source.sendSuccess(() -> Component.literal("wide send chunk=" + x + "," + z
                + " bytes=" + data.length), false);
            return 1;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            source.sendFailure(Component.literal("send needs a player target"));
            return 0;
        }
    }

    private static int unload(CommandSourceStack source) {
        ServerLevel level = source.getServer().overworld();
        if (level != null && lastLoaded != null) {
            level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, lastLoaded, 2);
        }
        WideChunkKeys.endAlias();
        lastLoaded = null;
        source.sendSuccess(() -> Component.literal("wide unloaded"), false);
        return 1;
    }
}
