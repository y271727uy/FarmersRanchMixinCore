package com.y271727uy.FRMC.mixin.xaero.minimap.ftbteams;

import com.y271727uy.FRMC.capability.teammap.client.TeamShareRouting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.minimap.waypoint.WaypointSharingHandler;

/**
 * When a share was started as "share to team", Xaero's own share message is sent through the
 * team's chat command instead of public chat. Every other share is untouched.
 */
@Mixin(value = WaypointSharingHandler.class, remap = false)
public abstract class WaypointSharingHandlerMixin {
    @Unique
    private boolean frmc$toTeam;

    @Inject(method = "shareWaypoint", at = @At("HEAD"), remap = false, require = 1)
    private void frmc$captureTeamShare(CallbackInfo ci) {
        frmc$toTeam = TeamShareRouting.consumeArmed();
    }

    /** Xaero's prompt warns about sharing with everyone; a team share gets its own wording. */
    @ModifyArg(method = "shareWaypoint", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/ConfirmScreen;<init>(Lit/unimi/dsi/fastutil/booleans/BooleanConsumer;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;)V",
            remap = true), index = 1, remap = false, require = 1)
    private Component frmc$teamConfirmTitle(Component title) {
        return frmc$toTeam ? Component.translatable("frmc.teammap.share.confirm") : title;
    }

    @Redirect(method = "onShareConfirmationResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent;addRecentChat(Ljava/lang/String;)V",
            remap = true), remap = false, require = 1)
    private void frmc$recentChat(ChatComponent chat, String message) {
        if (!frmc$toTeam) {
            chat.addRecentChat(message);
            return;
        }
        String command = TeamShareRouting.teamCommand(message);
        if (command != null) {
            chat.addRecentChat("/" + command);
        }
    }

    @Redirect(method = "onShareConfirmationResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;sendChat(Ljava/lang/String;)V",
            remap = true), remap = false, require = 1)
    private void frmc$sendToTeam(ClientPacketListener connection, String message) {
        if (!frmc$toTeam) {
            connection.sendChat(message);
            return;
        }
        String command = TeamShareRouting.teamCommand(message);
        if (command != null) {
            connection.sendCommand(command);
        } else if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(
                    Component.translatable("frmc.teammap.share.too_long").withStyle(ChatFormatting.RED), false);
        }
    }

    @Inject(method = "onShareConfirmationResult", at = @At("TAIL"), remap = false, require = 1)
    private void frmc$clearTeamShare(boolean confirmed, CallbackInfo ci) {
        frmc$toTeam = false;
    }
}
