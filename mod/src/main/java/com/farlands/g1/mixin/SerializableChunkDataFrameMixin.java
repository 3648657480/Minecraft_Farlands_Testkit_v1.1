package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.storage.FramePositionTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SerializableChunkData.class)
public class SerializableChunkDataFrameMixin {
    @Unique private FrameCoordinates farlands$snapshotFrame;

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void farlands$capture(ServerLevel level, ChunkAccess chunk,
            CallbackInfoReturnable<SerializableChunkData> cir) {
        if (cir.getReturnValue() != null) {
            ((SerializableChunkDataFrameMixin) (Object) cir.getReturnValue()).farlands$snapshotFrame =
                    FrameCoordinates.of(level);
        }
    }

    @Inject(method = "write", at = @At("RETURN"), cancellable = true)
    private void farlands$writeAbsolute(CallbackInfoReturnable<CompoundTag> cir) {
        if (farlands$snapshotFrame != null && !farlands$snapshotFrame.isIdentity()) {
            cir.setReturnValue(FramePositionTags.chunk(cir.getReturnValue(), farlands$snapshotFrame, true));
        }
    }

    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag farlands$readLocal(CompoundTag tag, LevelHeightAccessor height,
            PalettedContainerFactory factory, CompoundTag original) {
        return height instanceof ServerLevel level
                ? FramePositionTags.chunk(tag, FrameCoordinates.of(level), false) : tag;
    }
}
