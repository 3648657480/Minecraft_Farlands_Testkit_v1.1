package com.farlands.g1.mixin;

import com.farlands.g1.window.FarTeleport;
import com.farlands.g1.window.LoadingWindow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
abstract class PlayerChunkSenderLoadStatsMixin implements LoadingWindow.SendStats {
    @Unique private final int[] farlands$sendTicks = new int[2];
    @Unique private final int[] farlands$sendCounts = new int[2];

    @Inject(method = "sendChunk", at = @At("RETURN"))
    private static void farlands$countSend(ServerGamePacketListenerImpl connection, ServerLevel level,
            LevelChunk chunk, CallbackInfo ci) {
        ((FarTeleport.PlayerTiming) connection).farlands$targetChunkSent(level, chunk.getPos());
        ((LoadingWindow.SendStats) connection.chunkSender).farlands$recordChunkSent(level.getServer().getTickCount());
    }

    @Override
    public void farlands$recordChunkSent(int tick) {
        int slot = tick & 1;
        if (farlands$sendTicks[slot] != tick) {
            farlands$sendTicks[slot] = tick;
            farlands$sendCounts[slot] = 0;
        }
        farlands$sendCounts[slot]++;
    }

    @Override
    public int farlands$chunksSentAt(int tick) {
        int slot = tick & 1;
        return farlands$sendTicks[slot] == tick ? farlands$sendCounts[slot] : 0;
    }
}
