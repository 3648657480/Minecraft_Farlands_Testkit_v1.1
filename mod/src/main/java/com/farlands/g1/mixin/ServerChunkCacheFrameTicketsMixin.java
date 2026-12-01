package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.storage.FrameTicketStorage;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheFrameTicketsMixin {
    @Shadow @Final private ServerLevel level;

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
