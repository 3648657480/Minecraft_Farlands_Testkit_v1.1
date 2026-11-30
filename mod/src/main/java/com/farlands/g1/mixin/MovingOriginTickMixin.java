package com.farlands.g1.mixin;

import com.farlands.g1.window.LocalBlockLookup;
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
public class MovingOriginTickMixin implements MovingOriginStorage.Access {
    @Unique private static final Logger FARLANDS_MOVING_ORIGIN_LOGGER = LogUtils.getLogger();
    @Unique private static final int FARLANDS_MOVING_ORIGIN_RADIUS = 8;
    @Unique private static final boolean FARLANDS_LOAD_COLUMNS =
            Boolean.parseBoolean(System.getProperty("farlands.movingOrigin.loadColumns", "true"));

    @Unique private MovingOriginColumnLoader farlands$columnLoader;
    @Unique private MovingOrigin<Section> farlands$movingOrigin;
    @Unique private boolean farlands$reportedMissingCenter;
    @Unique private boolean farlands$reportedRebaseLookup;
    @Unique private MovingOriginStorage farlands$storage;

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
    public MovingOriginStorage farlands$movingOriginStorage() {
        return farlands$storage;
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
                farlands$commitPlayerOrigin(level, (Vec3iLongAccessor) player.blockPosition());
                return;
            }
        }
        farlands$clearColumnLoader(level);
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
    private void farlands$commitPlayerOrigin(ServerLevel level, Vec3iLongAccessor position) {
        long startedAt = FARLANDS_LOAD_COLUMNS ? System.nanoTime() : 0L;
        if (farlands$movingOrigin == null) {
            farlands$movingOrigin = new MovingOrigin<>(FARLANDS_MOVING_ORIGIN_RADIUS);
        }

        long x = position.farlands$getLongX();
        long y = position.farlands$getLongY();
        long z = position.farlands$getLongZ();
        Address address = Address.fromBlocks(BigInteger.valueOf(x), BigInteger.valueOf(y), BigInteger.valueOf(z));
        var change = farlands$movingOrigin.commit(new Origin(address, x & 15L, y & 15L, z & 15L));
        farlands$storage.setOrigin(farlands$movingOrigin.origin().section());
        if (LocalBlockLookup.PROBE && !farlands$reportedRebaseLookup
                && (address.x().signum() != 0 || address.z().signum() != 0)
                && address.x().bitLength() <= 31 && address.z().bitLength() <= 31
                && y >= Integer.MIN_VALUE && y <= Integer.MAX_VALUE
                && level.getChunkSource().getChunkNow(address.x().intValueExact(),
                        address.z().intValueExact()) != null) {
            // The committed origin is the player's section. Section-local offsets are 0..15.
            LocalBlockLookup.getBlockState(level, address, Math.floorMod(x, 16),
                    Math.toIntExact(y), Math.floorMod(z, 16));
            farlands$reportedRebaseLookup = true;
        }
        if (FARLANDS_LOAD_COLUMNS) {
            if (farlands$columnLoader == null) {
                farlands$columnLoader = new MovingOriginColumnLoader();
            }
            farlands$columnLoader.tick(level, farlands$movingOrigin, change, startedAt);
            return;
        }
        for (var request : change.requests()) {
            farlands$movingOrigin.complete(request, new Section(request.address()));
        }

        if (change.entered() != 0 || change.left() != 0) {
            // The observation window carries addresses. Landing requires terrain data.
            FARLANDS_MOVING_ORIGIN_LOGGER.info(
                    "[MovingOrigin] level={} originSection={} entered={} left={} landingReady={}",
                    level.dimension().identifier(), address, change.entered(), change.left(), false);
        }

        Section center = farlands$movingOrigin.get(0, 0, 0);
        boolean missingCenter = center == null || !address.equals(center.address());
        if (missingCenter && !farlands$reportedMissingCenter) {
            FARLANDS_MOVING_ORIGIN_LOGGER.error("[MovingOrigin] level={} missing player section={}",
                    level.dimension().identifier(), address);
        }
        farlands$reportedMissingCenter = missingCenter;
    }
}
