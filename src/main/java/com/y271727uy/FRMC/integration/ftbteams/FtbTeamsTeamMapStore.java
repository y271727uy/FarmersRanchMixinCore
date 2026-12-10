package com.y271727uy.FRMC.integration.ftbteams;

import com.y271727uy.FRMC.capability.teammap.TeamMapPrefs;
import com.y271727uy.FRMC.capability.teammap.TeamMapPrefsStore;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Keeps team map choices in each player's personal FTB team (the one that survives joining or
 * leaving a party), so the choice is per player and saved with FTB Teams' own data.
 */
final class FtbTeamsTeamMapStore implements TeamMapPrefsStore {
    @Override
    public TeamMapPrefs get(UUID playerId) {
        Team team = personalTeam(playerId);
        return team == null ? TeamMapPrefs.DEFAULT : TeamMapPrefs.readFrom(team.getExtraData());
    }

    @Override
    public boolean set(ServerPlayer player, TeamMapPrefs prefs) {
        Team team = personalTeam(player.getUUID());
        if (team == null) {
            return false;
        }
        prefs.writeTo(team.getExtraData());
        team.markDirty();
        return true;
    }

    private static Team personalTeam(UUID playerId) {
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded()) {
            return null;
        }
        return api.getManager().getPlayerTeamForPlayerID(playerId).orElse(null);
    }
}
