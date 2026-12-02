package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates.AbsoluteChunk;
import com.farlands.g1.window.FrameStructureKeys.StartAccess;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(StructureStart.class)
public abstract class StructureStartFrameMixin implements StartAccess {
    @Unique private AbsoluteChunk farlands$absoluteStart;

    @Override
    public AbsoluteChunk farlands$absoluteStart() {
        return farlands$absoluteStart;
    }

    @Override
    public void farlands$setAbsoluteStart(AbsoluteChunk column) {
        farlands$absoluteStart = column;
    }
}
