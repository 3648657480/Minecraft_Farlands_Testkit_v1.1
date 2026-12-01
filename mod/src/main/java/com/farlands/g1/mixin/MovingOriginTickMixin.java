package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.FrameSwitch;
import com.farlands.g1.window.FrameSwitchGate;
import com.farlands.g1.window.LocalFrame;
import com.farlands.g1.window.MovingOrigin;
import com.farlands.g1.window.MovingOrigin.Address;
import com.farlands.g1.window.MovingOrigin.Origin;
import com.farlands.g1.window.MovingOriginColumnLoader;
import com.farlands.g1.window.Section;
import com.farlands.g1.window.storage.MovingOriginStorage;
import com.mojang.logging.LogUtils;
import java.math.BigInteger;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.CustomSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import net.minecraft.world.level.storage.ServerLevelData;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public class MovingOriginTickMixin implements FrameCoordinates.Access {
    @Unique private static final Logger FARLANDS_MOVING_ORIGIN_LOGGER = LogUtils.getLogger();
    @Unique private static final int FARLANDS_MOVING_ORIGIN_RADIUS = 8;
    @Unique private static final boolean FARLANDS_GATE_PROBE =
            Boolean.getBoolean("farlands.frame.gate.probe");
    @Unique private static final boolean FARLANDS_CLEAN_SWITCH =
            Boolean.parseBoolean(System.getProperty("farlands.frame.cleanSwitch", "true"));
    @Unique private static final boolean FARLANDS_CLIENT_APPLY =
            Boolean.parseBoolean(System.getProperty("farlands.frame.clientApply", "true"));
    @Unique private static final boolean FARLANDS_LOAD_COLUMNS =
            Boolean.parseBoolean(System.getProperty("farlands.movingOrigin.loadColumns", "true"));

    @Unique private volatile FrameCoordinates farlands$runtimeFrame = FrameCoordinates.IDENTITY;
    @Unique private long farlands$switchDeferred;
    @Unique private MovingOriginColumnLoader farlands$columnLoader;
    @Unique private MovingOrigin<Section> farlands$movingOrigin;
    @Unique private boolean farlands$reportedMissingCenter;
    @Unique private MovingOriginStorage farlands$storage;
    @Unique private Address farlands$lastFrameOrigin;
    @Unique private long farlands$frameEpoch;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void farlands$loadOrigin(MinecraftServer server, Executor executor, LevelStorageAccess storage,
            ServerLevelData levelData, ResourceKey<Level> dimension, LevelStem stem, boolean debug,
            long seed, List<CustomSpawner> spawners, boolean tickTime, CallbackInfo ci) {
        farlands$storage = new MovingOriginStorage(storage.getDimensionPath(dimension));
    }

    @Inject(method = "saveLevelData(Z)V", at = @At("HEAD"))
    private void farlands$saveOrigin(boolean flush, CallbackInfo ci) {
        farlands$storage.saveOrigin();
    }

    @Override
    public FrameCoordinates farlands$runtimeFrame() {
        return farlands$runtimeFrame;
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    private void farlands$commitMovingOrigin(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        MinecraftServer server = level.getServer();
        if (!server.isSingleplayer() || server.isPublished()) {
            farlands$clearColumnLoader(level);
            return;
        }

        for (ServerPlayer player : level.players()) {
            if (server.isSingleplayerOwner(player.nameAndId())) {
                if (FARLANDS_CLEAN_SWITCH && level.isFlat()) {
                    farlands$switchCleanFrame(level, player);
                    return;
                }
                farlands$commitPlayerOrigin(level, player.blockPosition());
                return;
            }
        }
        farlands$clearColumnLoader(level);
    }

    @Unique
    private void farlands$switchCleanFrame(ServerLevel level, ServerPlayer owner) {
        var column = owner.chunkPosition();
        int dx = column.x();
        int dz = column.z();
        if (dx == 0 && dz == 0) {
            return;
        }
        long startedAt = System.nanoTime();
        var reason = new StringBuilder();
        if (!FrameSwitchGate.isQuiet(level, reason) || !FrameSwitch.hasSamples(level)
                || (FARLANDS_CLIENT_APPLY && !FrameSwitchGate.isLightQuiet(level))) {
            farlands$switchDeferred++;
            return;
        }

        var absolute = farlands$runtimeFrame.absoluteChunk(dx, dz);
        var origin = new Address(BigInteger.valueOf(absolute.x()), BigInteger.ZERO,
                BigInteger.valueOf(absolute.z()));
        var nextFrame = new FrameCoordinates(origin);
        long nextEpoch = Math.incrementExact(farlands$frameEpoch);
        FrameSwitch.migrate(level, owner, dx, dz, nextEpoch, farlands$switchDeferred, startedAt,
                FARLANDS_CLIENT_APPLY, () -> {
                    farlands$frameEpoch = nextEpoch;
                    farlands$runtimeFrame = nextFrame;
                });
        farlands$sendFrameChange(level, origin, nextEpoch);
        if (FARLANDS_CLIENT_APPLY) {
            FrameSwitch.resendVisibleChunks(level, owner, nextEpoch);
        }
    }

    @Unique
    private void farlands$clearColumnLoader(ServerLevel level) {
        if (farlands$columnLoader != null) {
            farlands$columnLoader.clear(level.getChunkSource());
            farlands$columnLoader = null;
            farlands$movingOrigin = null;
        }
    }

    @Unique
    private void farlands$commitPlayerOrigin(ServerLevel level, BlockPos position) {
        long startedAt = FARLANDS_LOAD_COLUMNS ? System.nanoTime() : 0L;
        if (farlands$movingOrigin == null) {
            farlands$movingOrigin = new MovingOrigin<>(FARLANDS_MOVING_ORIGIN_RADIUS);
        }

        int x = position.getX();
        int y = position.getY();
        int z = position.getZ();
        Address address = Address.fromBlocks(BigInteger.valueOf(x), BigInteger.valueOf(y), BigInteger.valueOf(z));
        var change = farlands$movingOrigin.commit(new Origin(address, x & 15, y & 15, z & 15));
        farlands$storage.setOrigin(farlands$movingOrigin.origin().section());
        if (FARLANDS_LOAD_COLUMNS) {
            if (farlands$columnLoader == null) {
                farlands$columnLoader = new MovingOriginColumnLoader();
            }
            farlands$columnLoader.tick(level, farlands$movingOrigin, change, startedAt);
        } else {
            for (var request : change.requests()) {
                farlands$movingOrigin.complete(request, new Section(request.address()));
            }
        }

        farlands$broadcastFrameChange(level, farlands$movingOrigin.origin().section());

        if (FARLANDS_GATE_PROBE && level.getGameTime() % 100L == 0L) {
            StringBuilder gateReason = new StringBuilder();
            boolean quiet = com.farlands.g1.window.FrameSwitchGate.isQuiet(level, gateReason);
            FARLANDS_MOVING_ORIGIN_LOGGER.info("[Frame] gate quiet={} reason={}", quiet, gateReason);
        }

        if (change.entered() != 0 || change.left() != 0) {
            FARLANDS_MOVING_ORIGIN_LOGGER.info(
                    "[MovingOrigin] level={} originSection={} entered={} left={} landingReady={}",
                    level.dimension().identifier(), address, change.entered(), change.left(), false);
            LocalFrame frame = new LocalFrame(farlands$movingOrigin.origin().section());
            int localX = frame.localBlockX(x);
            int localZ = frame.localBlockZ(z);
            long backX = frame.blockXFromLocal(localX);
            long backZ = frame.blockZFromLocal(localZ);
            FARLANDS_MOVING_ORIGIN_LOGGER.info(
                    "[LocalFrame] abs=({},{},{}) local=({},{},{}) back=({},{},{}) {}",
                    x, y, z, localX, y, localZ, backX, y, backZ,
                    (backX == x && backZ == z) ? "roundtrip=ok" : "roundtrip=MISMATCH");
        }
        if (FARLANDS_LOAD_COLUMNS) {
            return;
        }

        Section center = farlands$movingOrigin.get(0, 0, 0);
        boolean missingCenter = center == null || !address.equals(center.address());
        if (missingCenter && !farlands$reportedMissingCenter) {
            FARLANDS_MOVING_ORIGIN_LOGGER.error("[MovingOrigin] level={} missing player section={}",
                    level.dimension().identifier(), address);
        }
        farlands$reportedMissingCenter = missingCenter;
    }

    @Unique
    private void farlands$broadcastFrameChange(ServerLevel level, Address origin) {
        if (origin.equals(farlands$lastFrameOrigin)) {
            return;
        }

        farlands$lastFrameOrigin = origin;
        farlands$sendFrameChange(level, origin, ++farlands$frameEpoch);
    }

    @Unique
    private void farlands$sendFrameChange(ServerLevel level, Address origin, long epoch) {
        var packet = new ClientboundCustomPayloadPacket(new FrameChangePayload(epoch,
                origin.x().toByteArray(), origin.y().toByteArray(), origin.z().toByteArray()));
        FARLANDS_MOVING_ORIGIN_LOGGER.info("[Frame] send epoch={} origin=({},{},{}) players={}",
                epoch, origin.x(), origin.y(), origin.z(), level.players().size());
        for (ServerPlayer player : level.players()) {
            try {
                player.connection.send(packet, future -> {
                    if (!future.isSuccess()) {
                        FARLANDS_MOVING_ORIGIN_LOGGER.error("[Frame] send failed epoch={}", epoch, future.cause());
                    }
                });
            } catch (RuntimeException e) {
                FARLANDS_MOVING_ORIGIN_LOGGER.error("[Frame] send failed epoch={}", epoch, e);
            }
        }
    }
}
