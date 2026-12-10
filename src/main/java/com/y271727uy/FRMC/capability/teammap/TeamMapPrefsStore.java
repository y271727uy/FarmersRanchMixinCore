package com.y271727uy.FRMC.capability.teammap;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Server-side persistence for {@link TeamMapPrefs}; supplied by the team mod integration. */
public interface TeamMapPrefsStore {
    /** Never null: players without saved choices get {@link TeamMapPrefs#DEFAULT}. */
    TeamMapPrefs get(UUID playerId);

    /** @return false if the choice could not be stored (e.g. team data not loaded) */
    boolean set(ServerPlayer player, TeamMapPrefs prefs);
}
