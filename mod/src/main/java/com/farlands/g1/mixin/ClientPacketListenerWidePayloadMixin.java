package com.farlands.g1.mixin;

import com.farlands.g1.client.WideClientChunks;
import com.farlands.g1.net.WideChunkPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.slf4j.Logger;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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
public abstract class ClientPacketListenerWidePayloadMixin {

    @Unique private static final boolean FARLANDS_CHUNK_PROBE =
            Boolean.parseBoolean(System.getProperty("farlands.testgen.clientChunkProbe", "true"));
    @Unique private static final Logger FARLANDS_CHUNK_LOGGER = LogUtils.getLogger();
    @Unique private boolean farlands$receivedFarChunk;
    @Unique private boolean farlands$acceptedFarChunk;
    @Unique private boolean farlands$rejectedFarChunk;
    @Unique private boolean farlands$targetAccept;
    @Unique private boolean farlands$targetReject;
    @Unique private boolean farlands$packetError;
    @Unique private int farlands$cacheCenterX;
    @Unique private int farlands$cacheCenterZ;
    @Unique private int farlands$targetTicks;

    @Shadow public abstract ClientLevel getLevel();

    @Inject(method = "tick", at = @At("RETURN"))
    private void farlands$sampleTargetBlock(CallbackInfo ci) {
        if (!FARLANDS_CHUNK_PROBE || farlands$targetTicks >= 160) {
            return;
        }
        var player = Minecraft.getInstance().player;
        ClientLevel level = getLevel();
        if (player == null || level == null || player.level() != level) {
            return;
        }
        BlockPos pos = player.blockPosition().below();
        int x = SectionPos.blockToSectionCoord(pos.getX());
        int z = SectionPos.blockToSectionCoord(pos.getZ());
        if (x != 134_217_727 || z != 0) {
            return;
        }
        int sample = ++farlands$targetTicks;
        if (sample != 1 && sample != 40 && sample != 160) {
            return;
        }

        ClientChunkCache cache = level.getChunkSource();
        LevelChunk chunk = cache.getChunk(x, z, ChunkStatus.FULL, false);
        var state = level.getBlockState(pos);
        boolean valid = level.isInValidBounds(pos);
        FARLANDS_CHUNK_LOGGER.info(
                "[ClientProbe] getBlock pos=({},{},{}) chunk=({},{}) {} tick={} bounds={} state={} lastCenterPacket=({},{})",
                pos.getX(), pos.getY(), pos.getZ(), x, z,
                valid && chunk != null && !state.is(Blocks.VOID_AIR) ? "hit" : "miss",
                sample, valid, state, farlands$cacheCenterX, farlands$cacheCenterZ);
        LevelLightEngine light = cache.getLightEngine();
        SectionPos section = SectionPos.of(x, SectionPos.blockToSectionCoord(pos.getY()), z);
        long node = section.asLong();
        long east = SectionPos.offset(node, Direction.EAST);
        int eastX = SectionPos.x(east);
        int eastZ = SectionPos.z(east);
        FARLANDS_CHUNK_LOGGER.info(
                "[ClientProbe] cache chunk=({},{}) {} east={} trackerEast=({},{}) trackerEastCached={}",
                x, z, chunk != null ? "hit" : "miss",
                cache.getChunk(x + 1, z, ChunkStatus.FULL, false) != null ? "hit" : "miss", eastX, eastZ,
                cache.getChunk(eastX, eastZ, ChunkStatus.FULL, false) != null);
        FARLANDS_CHUNK_LOGGER.info(
                "[ClientProbe] light chunk=({},{}) sectionY={} tick={} block={} sky={} columnOn={} trackerEastOn={}",
                x, z, section.y(), sample, farlands$lightData(light, LightLayer.BLOCK, section),
                farlands$lightData(light, LightLayer.SKY, section), light.lightOnInColumn(SectionPos.getZeroNode(node)),
                light.lightOnInColumn(SectionPos.getZeroNode(east)));
    }

    @Unique
    private static String farlands$lightData(LevelLightEngine light, LightLayer layer, SectionPos section) {
        var data = light.getLayerListener(layer).getDataLayerData(section);
        return data == null ? "absent" : data.isEmpty() ? "empty" : "present";
    }

    @Inject(method = "handleLogin", at = @At("RETURN"))
    private void farlands$logChunkProbeEnabled(CallbackInfo ci) {
        if (FARLANDS_CHUNK_PROBE) {
            FARLANDS_CHUNK_LOGGER.info("[ClientProbe] v2 enabled threshold=1000000 target=(134217727,0)");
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
            if (!farlands$packetError) {
                farlands$packetError = true;
                FARLANDS_CHUNK_LOGGER.error("[ClientProbe] chunk=({},{}) error stage=replaceWithPacketData", x, z,
                        exception);
            }
            throw exception;
        }

        if (x == 134_217_727 && z == 0
                && (chunk == null ? !farlands$targetReject : !farlands$targetAccept)) {
            if (chunk == null) {
                farlands$targetReject = true;
            } else {
                farlands$targetAccept = true;
            }
            FARLANDS_CHUNK_LOGGER.info("[ClientProbe] targetPacket chunk=({},{}) {} lastCenterPacket=({},{})",
                    x, z, chunk == null ? "reject" : "accept", farlands$cacheCenterX, farlands$cacheCenterZ);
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
