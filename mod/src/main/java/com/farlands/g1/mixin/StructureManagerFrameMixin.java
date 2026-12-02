package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameStructureKeys;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.StructureAccess;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructureManager.class)
public abstract class StructureManagerFrameMixin {
    @Shadow @Final private LevelAccessor level;

    @Inject(method = "setStartForStructure", at = @At("HEAD"))
    private void farlands$bindStart(Structure structure, StructureStart start, StructureAccess owner, CallbackInfo ci) {
        if (owner instanceof ChunkAccess chunk) {
            FrameStructureKeys.bindStart(start, FrameStructureKeys.frame(level), chunk.getPos());
        }
    }

    @Inject(method = "getStartForStructure", at = @At("RETURN"))
    private void farlands$checkStart(Structure structure, StructureAccess owner,
            CallbackInfoReturnable<StructureStart> cir) {
        StructureStart start = cir.getReturnValue();
        var frame = FrameStructureKeys.frame(level);
        if (!frame.isIdentity() && start != null && start.isValid() && owner instanceof ChunkAccess chunk) {
            FrameStructureKeys.checkStart(start, frame, chunk.getPos());
        }
    }

    @ModifyVariable(method = "addReferenceForStructure", at = @At("HEAD"), argsOnly = true)
    private long farlands$storeAbsoluteReference(long key) {
        return FrameStructureKeys.absoluteReference(FrameStructureKeys.frame(level), key);
    }

    @Redirect(method = "fillStartsForStructure", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/ChunkPos;unpack(J)Lnet/minecraft/world/level/ChunkPos;"),
            require = 1, allow = 1)
    private ChunkPos farlands$lookupLocalStart(long key) {
        return FrameStructureKeys.localReference(FrameStructureKeys.frame(level), key);
    }
}
