package com.farlands.g1.mixin;

import com.farlands.g1.WideCommands;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Registers the S-line {@code /farlands wide ...} commands without Fabric API. */
@Mixin(Commands.class)
public class CommandsWideMixin {

    @Inject(method = "<init>", at = @At("TAIL"))
    private void farlands$registerWideCommands(CallbackInfo ci) {
        WideCommands.registerInto(((Commands) (Object) this).getDispatcher());
    }
}
