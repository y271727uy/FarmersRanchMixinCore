package com.y271727uy.FRMC.integration.ftbteams.client;

import com.y271727uy.FRMC.capability.teammap.TeamMapPrefs;
import com.y271727uy.FRMC.capability.teammap.client.TeamMapClientState;
import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftblibrary.ui.SimpleButton;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;

import java.util.List;

/** "Team map" button on FTB Teams' My Team screen; edits only the local player's own choice. */
public final class TeamMapSettingsButton extends SimpleButton {
    private TeamMapSettingsButton(BaseScreen screen) {
        super(screen, List.of(
                        Component.translatable("frmc.teammap.button"),
                        Component.translatable("frmc.teammap.button.tooltip").withStyle(ChatFormatting.GRAY)),
                Icons.MAP, (button, mouseButton) -> openConfig(screen));
    }

    /** Null when there is no map mod or the server cannot store the choice. */
    public static Button createIfAvailable(BaseScreen screen) {
        ModList mods = ModList.get();
        if (!mods.isLoaded("xaerominimap") && !mods.isLoaded("xaeroworldmap")) {
            return null;
        }
        return TeamMapClientState.isAvailable() ? new TeamMapSettingsButton(screen) : null;
    }

    private static void openConfig(BaseScreen parent) {
        TeamMapPrefs current = TeamMapClientState.get();
        boolean[] values = {current.showTeammates(), current.shareSelf()};
        ConfigGroup group = new ConfigGroup("frmc_teammap", accepted -> {
            if (accepted) {
                TeamMapPrefs edited = new TeamMapPrefs(values[0], values[1]);
                if (!edited.equals(current)) {
                    TeamMapClientState.submit(edited);
                }
            }
            parent.openGui();
        }).setNameKey("frmc.teammap.config");
        group.addBool("show_teammates", values[0], value -> values[0] = value, true)
                .setNameKey("frmc.teammap.config.show_teammates");
        group.addBool("share_self", values[1], value -> values[1] = value, true)
                .setNameKey("frmc.teammap.config.share_self");
        new EditConfigScreen(group).openGui();
    }
}
