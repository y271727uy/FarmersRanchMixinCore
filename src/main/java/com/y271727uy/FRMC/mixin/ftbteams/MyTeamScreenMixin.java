package com.y271727uy.FRMC.mixin.ftbteams;

import com.y271727uy.FRMC.integration.ftbteams.client.TeamMapSettingsButton;
import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftbteams.client.gui.MyTeamScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the per-player team map button left of FTB's ally/invite/settings buttons. */
@Mixin(value = MyTeamScreen.class, remap = false)
public abstract class MyTeamScreenMixin {
    @Unique
    private Button frmc$teamMapButton;

    @Inject(method = "addWidgets", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$addTeamMapButton(CallbackInfo ci) {
        BaseScreen screen = (BaseScreen) (Object) this;
        frmc$teamMapButton = TeamMapSettingsButton.createIfAvailable(screen);
        if (frmc$teamMapButton != null) {
            screen.add(frmc$teamMapButton);
        }
    }

    @Inject(method = "alignWidgets", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$alignTeamMapButton(CallbackInfo ci) {
        if (frmc$teamMapButton != null) {
            frmc$teamMapButton.setPosAndSize(((BaseScreen) (Object) this).width - 73, 3, 16, 16);
        }
    }
}
