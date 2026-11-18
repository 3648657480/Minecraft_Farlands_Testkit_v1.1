package com.farlands.g1.mixin;

import com.farlands.g1.client.FarLandsI18n;
import com.farlands.g1.client.FarLandsSettingsScreen;
import com.farlands.g1.client.FarLandsTestMachineScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Title-screen entries (ported from G2): [Test Rig] and [Settings].
 *
 * <p>Placed bottom-left instead of beside vanilla's Singleplayer/Multiplayer
 * buttons so the layout does not depend on the vanilla menu geometry.</p>
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {

    private static final int MIN_WIDTH = 56;
    private static final int PADDING = 14;

    @Inject(method = "init", at = @At("TAIL"))
    private void farlands$addEntries(CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        Minecraft minecraft = Minecraft.getInstance();
        Component testLabel = FarLandsI18n.t("\u6d4b\u8bd5\u673a", "Test Rig");
        Component settingsLabel = FarLandsI18n.t("\u5168\u5c40\u8bbe\u7f6e", "Settings");
        int x = 8;
        int y = self.height - 52;
        ScreenAccessor accessor = (ScreenAccessor) (Object) this;
        accessor.farlands$addRenderableWidget(Button.builder(testLabel,
            b -> minecraft.setScreenAndShow(new FarLandsTestMachineScreen(self)))
            .bounds(x, y, width(minecraft, testLabel), 20).build());
        accessor.farlands$addRenderableWidget(Button.builder(settingsLabel,
            b -> minecraft.setScreenAndShow(new FarLandsSettingsScreen(self)))
            .bounds(x, y + 24, width(minecraft, settingsLabel), 20).build());
    }

    private static int width(Minecraft minecraft, Component label) {
        return Math.max(MIN_WIDTH, minecraft.font.width(label) + PADDING);
    }
}
