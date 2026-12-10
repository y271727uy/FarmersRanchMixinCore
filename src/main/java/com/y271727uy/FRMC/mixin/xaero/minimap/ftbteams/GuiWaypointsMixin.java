package com.y271727uy.FRMC.mixin.xaero.minimap.ftbteams;

import com.y271727uy.FRMC.capability.teammap.client.TeamShareRouting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.gui.GuiWaypoints;

/**
 * "Share to team" next to the Done button of the waypoint menu. It presses Xaero's own Share
 * button with team routing armed, so selection checks and the message format stay Xaero's.
 */
@Mixin(value = GuiWaypoints.class, remap = false)
public abstract class GuiWaypointsMixin extends Screen {
    @Shadow
    private Button shareButton;

    @Unique
    private Button frmc$teamShareButton;

    protected GuiWaypointsMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"), remap = true, require = 1)
    private void frmc$addTeamShareButton(CallbackInfo ci) {
        frmc$teamShareButton = null;
        if (shareButton == null || !TeamShareRouting.isAvailable()) {
            return;
        }
        Button xaeroShare = shareButton;
        frmc$teamShareButton = addRenderableWidget(Button.builder(
                        Component.translatable("frmc.teammap.share.to_team"),
                        button -> TeamShareRouting.runToTeam(xaeroShare::onPress))
                .bounds(width / 2 - 203, height - 29, 100, 20)
                .build());
        frmc$teamShareButton.active = xaeroShare.active;
    }

    @Inject(method = "updateButtons", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$updateTeamShareButton(CallbackInfo ci) {
        if (frmc$teamShareButton != null && shareButton != null) {
            frmc$teamShareButton.active = shareButton.active;
        }
    }
}
