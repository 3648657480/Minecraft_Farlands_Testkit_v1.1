package com.farlands.g1.mixin;

import com.farlands.g1.client.WideClientChunks;
import com.farlands.g1.net.WideChunkPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-slice 2: routes {@link WideChunkPayload} into the wide client store.
 *
 * <p>{@code handleCustomPayload} is the abstract dispatch point implemented by
 * {@code ClientPacketListener}; cancelling it after storing keeps vanilla's
 * unknown-payload path untouched.</p>
 */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerWidePayloadMixin {

    @Unique private static final boolean FARLANDS_CHUNK_PROBE =
            Boolean.parseBoolean(System.getProperty("farlands.testgen.clientChunkProbe", "true"));
    @Unique private static final Logger FARLANDS_CHUNK_LOGGER = LogUtils.getLogger();
    @Unique private boolean farlands$receivedFarChunk;
    @Unique private boolean farlands$acceptedFarChunk;
    @Unique private boolean farlands$rejectedFarChunk;
    @Unique private int farlands$cacheCenterX;
    @Unique private int farlands$cacheCenterZ;

    @Inject(method = "handleLogin", at = @At("RETURN"))
    private void farlands$logChunkProbeEnabled(CallbackInfo ci) {
        if (FARLANDS_CHUNK_PROBE) {
            FARLANDS_CHUNK_LOGGER.info("[ClientProbe] v1 enabled threshold=1000000");
        }
    }

    @Inject(method = "handleSetChunkCacheCenter", at = @At("RETURN"))
    private void farlands$recordCacheCenter(ClientboundSetChunkCacheCenterPacket packet, CallbackInfo ci) {
        if (FARLANDS_CHUNK_PROBE) {
            farlands$cacheCenterX = packet.getX();
            farlands$cacheCenterZ = packet.getZ();
        }
    }

    @Redirect(method = "handleLevelChunkWithLight",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;"
                    + "replaceWithPacketData(IILnet/minecraft/network/protocol/game/ClientboundLevelChunkPacketData;)"
                    + "Lnet/minecraft/world/level/chunk/LevelChunk;"))
    private LevelChunk farlands$probeChunkPacket(ClientChunkCache cache, int x, int z,
                                                 ClientboundLevelChunkPacketData data) {
        if (!FARLANDS_CHUNK_PROBE || (Math.abs((long) x) <= 1_000_000 && Math.abs((long) z) <= 1_000_000)) {
            return cache.replaceWithPacketData(x, z, data);
        }

        if (!farlands$receivedFarChunk) {
            farlands$receivedFarChunk = true;
            FARLANDS_CHUNK_LOGGER.info("[ClientProbe] chunk=({},{}) received", x, z);
        }

        LevelChunk chunk;
        try {
            chunk = cache.replaceWithPacketData(x, z, data);
        } catch (RuntimeException exception) {
            FARLANDS_CHUNK_LOGGER.error("[ClientProbe] chunk=({},{}) error stage=replaceWithPacketData", x, z,
                    exception);
            throw exception;
        }

        // In 26.3, the only null return follows Storage.inRange == false.
        if (chunk == null && !farlands$rejectedFarChunk) {
            farlands$rejectedFarChunk = true;
            FARLANDS_CHUNK_LOGGER.info("[ClientProbe] chunk=({},{}) reject reason=view-range lastCenterPacket=({},{})",
                    x, z, farlands$cacheCenterX, farlands$cacheCenterZ);
        }
        if (chunk != null && !farlands$acceptedFarChunk) {
            farlands$acceptedFarChunk = true;
            FARLANDS_CHUNK_LOGGER.info("[ClientProbe] chunk=({},{}) accept", x, z);
        }
        return chunk;
    }

    @Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V",
        at = @At("HEAD"), cancellable = true)
    private void farlands$widePayload(CustomPacketPayload payload, CallbackInfo ci) {
        if (payload instanceof WideChunkPayload wide) {
            var factory = net.minecraft.client.Minecraft.getInstance().level.palettedContainerFactory();
            WideClientChunks.accept(wide, factory);
            ci.cancel();
        }
    }
}
