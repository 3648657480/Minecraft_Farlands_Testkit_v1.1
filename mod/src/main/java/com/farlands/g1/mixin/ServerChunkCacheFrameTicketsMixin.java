package com.farlands.g1.mixin;

import com.farlands.g1.window.BootTiming;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.storage.FrameTicketStorage;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheFrameTicketsMixin {
    @Unique private static final boolean FARLANDS_END_TICK_POLL =
            Boolean.getBoolean("farlands.worldgen.endTickPoll");
    @Unique private boolean farlands$loggedEndTickPoll;

    @Shadow public abstract boolean pollTask();

    @Inject(method = "tickChunks()V", at = @At("RETURN"))
    private void farlands$pollAfterChunkIteration(CallbackInfo ci) {
        if (!FARLANDS_END_TICK_POLL) return;
        if (!farlands$loggedEndTickPoll) {
            farlands$loggedEndTickPoll = true;
            com.mojang.logging.LogUtils.getLogger().info("[WorldGen] end-tick-poll-v1 dimension={}", level.dimension());
        }
        pollTask();
    }

    @Shadow @Final private ServerLevel level;

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At("HEAD"))
    private void farlands$firstColumnRequest(int x, int z, ChunkStatus status, boolean create,
            CallbackInfoReturnable<ChunkAccess> cir) {
        if (create) {
            farlands$recordBootRequest("getChunk");
        }
    }

    @Inject(method = "addTicketAndLoadWithRadius", at = @At("HEAD"))
    private void farlands$firstTicketAndLoad(TicketType type, ChunkPos pos, int radius,
            CallbackInfoReturnable<CompletableFuture<?>> cir) {
        farlands$recordBootRequest("addTicketAndLoadWithRadius");
    }

    @Unique
    private void farlands$recordBootRequest(String source) {
        var server = level.getServer();
        if (BootTiming.ENABLED && server.isSameThread()) {
            BootTiming boot = BootTiming.of(server);
            if (boot != null) {
                boot.firstRequest(source);
            }
        }
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/SavedDataStorage;computeIfAbsent("
                    + "Lnet/minecraft/world/level/saveddata/SavedDataType;)"
                    + "Lnet/minecraft/world/level/saveddata/SavedData;"), require = 1, allow = 1)
    private SavedData farlands$bindTicketCodec(SavedDataStorage storage, SavedDataType<?> type) {
        if (!TicketStorage.TYPE.equals(type)) {
            return storage.computeIfAbsent(type);
        }
        return storage.computeIfAbsent(FrameTicketStorage.type(
                () -> FrameCoordinates.of(level),
                tickets -> ((TicketStorageInvoker) tickets).farlands$packTickets(),
                TicketStorageInvoker::farlands$fromPacked));
    }
}
