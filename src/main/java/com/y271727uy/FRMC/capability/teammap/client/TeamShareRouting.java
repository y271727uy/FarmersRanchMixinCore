package com.y271727uy.FRMC.capability.teammap.client;

/**
 * Routes one map share to the player's team instead of public chat.
 * <p>
 * A "share to team" action runs the map mod's normal share flow inside {@link #runToTeam}; the map
 * mod's share handler picks the flag up with {@link #consumeArmed()} when the flow starts and, once
 * confirmed, sends {@link #teamCommand(String)} instead of a chat message. Client thread only.
 */
public final class TeamShareRouting {
    /** The team mod's side: whether the player has a team, and how to address it. */
    public interface Target {
        boolean isAvailable();

        /** A command (without the leading slash) that sends {@code message} to the player's team. */
        String command(String message);
    }

    /** Commands longer than this are rejected by the server (and get the player kicked). */
    public static final int MAX_COMMAND_LENGTH = 256;

    private static Target target;
    private static boolean armed;

    private TeamShareRouting() {
    }

    public static void setTarget(Target newTarget) {
        target = newTarget;
    }

    public static boolean isAvailable() {
        return target != null && target.isAvailable();
    }

    /** Runs a share flow that should go to the team; the flag never outlives the call. */
    public static void runToTeam(Runnable shareFlow) {
        if (!isAvailable()) {
            return;
        }
        armed = true;
        try {
            shareFlow.run();
        } finally {
            armed = false;
        }
    }

    public static boolean consumeArmed() {
        boolean wasArmed = armed;
        armed = false;
        return wasArmed;
    }

    /** The command to send, or null if there is no team target or it would be too long. */
    public static String teamCommand(String message) {
        Target current = target;
        if (current == null) {
            return null;
        }
        String command = current.command(message);
        return command.length() + 1 > MAX_COMMAND_LENGTH ? null : command;
    }
}
