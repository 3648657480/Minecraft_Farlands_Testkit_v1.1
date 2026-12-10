package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalFrame;
import com.farlands.g1.window.storage.FrameEntityPositions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(EntityStorage.class)
public class EntityStorageFrameMixin {
    @Shadow @Final private ServerLevel level;
    @Unique private boolean farlands$reportedPosition;

    @Unique
    private static ChunkPos farlands$absolute(FrameCoordinates frame, ChunkPos local) {
        return frame.isIdentity() ? local : new ChunkPos(LocalFrame.absoluteIntNarrow(frame.absoluteChunkX(local.x()), "entity region chunk X"),
                LocalFrame.absoluteIntNarrow(frame.absoluteChunkZ(local.z()), "entity region chunk Z"));
    }

    // Only region addresses and the negative cache use absolute columns.
    // ChunkEntities keeps its local column for the in-memory section manager.
    @Redirect(method = {"loadEntities", "storeEntities", "lambda$loadEntities$0"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ChunkPos;pack()J"))
    private long farlands$absoluteEmptyKey(ChunkPos local) {
        return farlands$absolute(FrameCoordinates.of(level), local).pack();
    }

    @Redirect(method = "loadEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;read(Lnet/minecraft/world/level/ChunkPos;)"
                    + "Ljava/util/concurrent/CompletableFuture;"), require = 1, allow = 1)
    private CompletableFuture<Optional<CompoundTag>> farlands$readAbsolute(SimpleRegionStorage storage,
            ChunkPos local) {
        return storage.read(farlands$absolute(FrameCoordinates.of(level), local));
    }

    @Redirect(method = "lambda$loadEntities$0", at = @At(value = "INVOKE", target =
            "Ljava/util/Objects;equals(Ljava/lang/Object;Ljava/lang/Object;)Z"), require = 1, allow = 1)
    private boolean farlands$checkAbsoluteColumn(Object local, Object saved) {
        return Objects.equals(farlands$absolute(FrameCoordinates.of(level), (ChunkPos) local), saved);
    }

    @Redirect(method = "storeEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;"
                    + "Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Void> farlands$deleteAbsolute(SimpleRegionStorage storage, ChunkPos local,
            Supplier<CompoundTag> empty) {
        return storage.write(farlands$absolute(FrameCoordinates.of(level), local), empty);
    }

    @Redirect(method = "storeEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;"
                    + "Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;"),
            require = 1, allow = 1)
    private CompletableFuture<Void> farlands$writeAbsolute(SimpleRegionStorage storage, ChunkPos local,
            CompoundTag tag) {
        var frame = FrameCoordinates.of(level);
        ChunkPos absolute = farlands$absolute(frame, local);
        if (!frame.isIdentity()) {
            tag.store("Position", ChunkPos.CODEC, absolute);
            FrameEntityPositions.entities(tag, "Entities", frame, true);
        }
        return storage.write(absolute, tag);
    }

    @Redirect(method = "lambda$loadEntities$0", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/TagValueInput;create(Lnet/minecraft/util/ProblemReporter;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;)"
                    + "Lnet/minecraft/world/level/storage/ValueInput;"), require = 1, allow = 1)
    private ValueInput farlands$decodeLocal(ProblemReporter reporter, HolderLookup.Provider registries,
            CompoundTag tag) {
        // FrameSwitchGate drains entity loads before changing the published frame.
        var frame = FrameCoordinates.of(level);
        if (!frame.isIdentity()) {
            tag = tag.copy();
            FrameEntityPositions.entities(tag, "Entities", frame, false);
        }
        return TagValueInput.create(reporter, registries, tag);
    }

    @Inject(method = "lambda$loadEntities$0", at = @At(value = "NEW",
            target = "net/minecraft/world/level/entity/ChunkEntities"),
            locals = LocalCapture.CAPTURE_FAILHARD, require = 1, allow = 1)
    private void farlands$verifyLoaded(ChunkPos local, Optional<CompoundTag> source,
            CallbackInfoReturnable<ChunkEntities<Entity>> cir, CompoundTag upgraded,
            ProblemReporter.ScopedCollector reporter, ValueInput input, ValueInput.ValueInputList entries,
            List<Entity> loaded) {
        var frame = FrameCoordinates.of(level);
        if (frame.isIdentity() || loaded.isEmpty()) {
            return;
        }
        Map<UUID, Vec3> expected = new HashMap<>();
        for (var element : upgraded.getListOrEmpty("Entities")) {
            if (element instanceof CompoundTag entity) {
                entity.read("UUID", UUIDUtil.CODEC).ifPresent(uuid ->
                        entity.read("Pos", Vec3.CODEC).ifPresent(pos -> expected.put(uuid, pos)));
            }
        }
        for (Entity entity : loaded) {
            Vec3 saved = expected.get(entity.getUUID());
            if (saved != null) {
                double error = FrameEntityPositions.verify(entity, saved, frame);
                if (!farlands$reportedPosition && entity instanceof net.minecraft.world.entity.Mob) {
                    farlands$reportedPosition = true;
                    FrameEntityPositions.report(entity, error);
                }
            }
        }
    }
}
