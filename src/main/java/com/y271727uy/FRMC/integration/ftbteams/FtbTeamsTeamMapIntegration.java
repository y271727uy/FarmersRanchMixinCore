package com.y271727uy.FRMC.integration.ftbteams;

import com.y271727uy.FRMC.capability.teammap.TeamMapService;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** Wires team map choices to FTB Teams. Call only when ftbteams is loaded. */
public final class FtbTeamsTeamMapIntegration {
    private FtbTeamsTeamMapIntegration() {
    }

    public static void register() {
        TeamMapService.setStore(new FtbTeamsTeamMapStore());
        // Fires once the player's team is known, so the stored choice can be read.
        TeamEvent.PLAYER_LOGGED_IN.register(event -> TeamMapService.sync(event.getPlayer()));
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.y271727uy.FRMC.integration.ftbteams.client.FtbTeamsShareTarget.install());
    }
}
