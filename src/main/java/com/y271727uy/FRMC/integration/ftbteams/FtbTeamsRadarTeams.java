package com.y271727uy.FRMC.integration.ftbteams;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.client.KnownClientPlayer;
import dev.ftb.mods.ftbteams.api.property.TeamProperties;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * FTB party lookups for the map radar. Only parties count (not a player's personal team);
 * callers fall back to vanilla scoreboard teams whenever this has no answer.
 * Works on either side: the client reads FTB's synced team list, the server its manager.
 */
public final class FtbTeamsRadarTeams {
    private FtbTeamsRadarTeams() {
    }

    /** The party id of a player entity, or null if not a player, not in a party, or no data. */
    public static UUID partyId(Entity entity) {
        if (!(entity instanceof Player player)) {
            return null;
        }
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null) {
            return null;
        }
        UUID playerId = player.getUUID();
        if (player.level().isClientSide()) {
            if (!api.isClientManagerLoaded()) {
                return null;
            }
            KnownClientPlayer known = api.getClientManager().getKnownPlayer(playerId).orElse(null);
            return known == null || known.isInternalTeam() ? null : known.teamId();
        }
        if (!api.isManagerLoaded()) {
            return null;
        }
        Team team = api.getManager().getTeamForPlayerID(playerId).orElse(null);
        return team != null && team.isPartyTeam() ? team.getId() : null;
    }

    /** Whether FTB's team data is available on this entity's side. */
    public static boolean hasData(Entity entity) {
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null) {
            return false;
        }
        return entity.level().isClientSide() ? api.isClientManagerLoaded() : api.isManagerLoaded();
    }

    public static boolean inSameParty(Entity a, Entity b) {
        UUID party = partyId(a);
        return party != null && party.equals(partyId(b));
    }

    /** The party's colour as 0xRRGGBB, or -1 when there is none. */
    public static int partyColor(Entity entity) {
        UUID party = partyId(entity);
        if (party == null) {
            return -1;
        }
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        Team team = entity.level().isClientSide()
                ? api.getClientManager().getTeamByID(party).orElse(null)
                : api.getManager().getTeamByID(party).orElse(null);
        return team == null ? -1 : team.getProperty(TeamProperties.COLOR).rgb() & 0xFFFFFF;
    }
}
