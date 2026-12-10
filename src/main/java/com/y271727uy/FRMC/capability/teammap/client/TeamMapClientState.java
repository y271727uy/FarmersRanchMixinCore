package com.y271727uy.FRMC.capability.teammap.client;

import com.y271727uy.FRMC.capability.teammap.TeamMapNetwork;
import com.y271727uy.FRMC.capability.teammap.TeamMapPrefs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** The local player's team map choice as last reported by the server. Client thread only. */
public final class TeamMapClientState {
    private static TeamMapPrefs prefs = TeamMapPrefs.DEFAULT;
    private static boolean received;

    private TeamMapClientState() {
    }

    public static void accept(TeamMapPrefs serverPrefs) {
        prefs = serverPrefs;
        received = true;
    }

    public static TeamMapPrefs get() {
        return prefs;
    }

    /**
     * Whether the current server can store a choice: it has FRMC's channel and has sent this
     * player's stored state (it only does so when a team mod store is active).
     */
    public static boolean isAvailable() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || !TeamMapNetwork.CHANNEL.isRemotePresent(connection.getConnection())) {
            received = false;
            return false;
        }
        return received;
    }

    /** Sends a new choice; the server's echo replaces the optimistic local value. */
    public static void submit(TeamMapPrefs newPrefs) {
        prefs = newPrefs;
        TeamMapNetwork.CHANNEL.sendToServer(new TeamMapNetwork.SetPrefsPacket(newPrefs));
    }
}
