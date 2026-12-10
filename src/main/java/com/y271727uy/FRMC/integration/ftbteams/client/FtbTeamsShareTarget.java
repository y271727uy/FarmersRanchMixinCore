package com.y271727uy.FRMC.integration.ftbteams.client;

import com.y271727uy.FRMC.capability.teammap.client.TeamShareRouting;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.client.KnownClientPlayer;

/** Sends team shares through FTB Teams' team chat ({@code /ftbteams msg}), which only party members receive. */
public final class FtbTeamsShareTarget implements TeamShareRouting.Target {
    private FtbTeamsShareTarget() {
    }

    public static void install() {
        TeamShareRouting.setTarget(new FtbTeamsShareTarget());
    }

    @Override
    public boolean isAvailable() {
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isClientManagerLoaded()) {
            return false;
        }
        KnownClientPlayer self = api.getClientManager().self();
        return self != null && !self.isInternalTeam();
    }

    @Override
    public String command(String message) {
        return "ftbteams msg " + message;
    }
}
