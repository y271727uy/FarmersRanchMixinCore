package com.y271727uy.FRMC.integration.xaero;

import com.y271727uy.FRMC.capability.teammap.client.TeamShareRouting;
import net.minecraft.client.gui.screens.Screen;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.List;
import java.util.function.Consumer;

/** World map right-click entry that runs Xaero's share flow routed to the player's team. */
public final class TeamShareRightClickOption extends RightClickOption {
    private final Consumer<Screen> share;

    private TeamShareRightClickOption(String nameKey, int index, IRightClickableElement target, Consumer<Screen> share) {
        super(nameKey, index, target);
        this.share = share;
        setActive(TeamShareRouting.isAvailable());
    }

    @Override
    public void onAction(Screen screen) {
        TeamShareRouting.runToTeam(() -> share.accept(screen));
    }

    /** Inserts the team entry right after {@code afterIndex}; does nothing if that is -1. */
    public static void insertAfter(List<RightClickOption> options, int afterIndex, String nameKey,
                                   IRightClickableElement target, Consumer<Screen> share) {
        if (afterIndex < 0) {
            return;
        }
        options.add(afterIndex + 1, new TeamShareRightClickOption(nameKey, afterIndex + 1, target, share));
    }
}
