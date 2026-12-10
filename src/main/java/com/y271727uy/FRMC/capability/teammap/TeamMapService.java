package com.y271727uy.FRMC.capability.teammap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Server-side policy for team map position sharing.
 * <p>
 * The map mod keeps deciding who belongs to whose team; this only lets each player opt out of
 * receiving positions ({@link TeamMapPrefs#showTeammates()}) or of sending their own
 * ({@link TeamMapPrefs#shareSelf()}). Without a registered store everything is allowed, which is
 * the map mod's own behaviour.
 */
public final class TeamMapService {
    private static volatile TeamMapPrefsStore store;

    private TeamMapService() {
    }

    public static void setStore(TeamMapPrefsStore newStore) {
        store = newStore;
    }

    public static TeamMapPrefs get(ServerPlayer player) {
        TeamMapPrefsStore current = store;
        return current == null ? TeamMapPrefs.DEFAULT : current.get(player.getUUID());
    }

    /** Whether {@code tracker} may receive {@code tracked}'s position. */
    public static boolean canTrack(Player tracker, Player tracked) {
        TeamMapPrefsStore current = store;
        if (current == null || tracker == null || tracked == null) {
            return true;
        }
        return current.get(tracker.getUUID()).showTeammates()
                && current.get(tracked.getUUID()).shareSelf();
    }

    /** Stores a player's new choice and echoes the stored state back to them. Server thread only. */
    static void update(ServerPlayer player, TeamMapPrefs prefs) {
        TeamMapPrefsStore current = store;
        if (current != null) {
            current.set(player, prefs);
        }
        sync(player);
    }

    /** Sends the player their stored choice, if their client has FRMC. */
    public static void sync(ServerPlayer player) {
        if (store != null && TeamMapNetwork.canSend(player)) {
            TeamMapNetwork.send(player, get(player));
        }
    }
}
