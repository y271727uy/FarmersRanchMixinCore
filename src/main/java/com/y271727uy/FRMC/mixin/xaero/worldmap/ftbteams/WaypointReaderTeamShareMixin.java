package com.y271727uy.FRMC.mixin.xaero.worldmap.ftbteams;

import com.y271727uy.FRMC.integration.xaero.TeamShareRightClickOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.gui.GuiMap;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;
import xaero.map.mods.SupportMods;
import xaero.map.mods.gui.Waypoint;
import xaero.map.mods.gui.WaypointReader;

import java.util.ArrayList;

/** Adds "share waypoint to team" right below Xaero's "share" on a waypoint's right-click menu. */
@Mixin(value = WaypointReader.class, remap = false)
public abstract class WaypointReaderTeamShareMixin {
    private static final String SHARE_WAYPOINT = "gui.xaero_right_click_waypoint_share";

    @Inject(method = "getRightClickOptions(Lxaero/map/mods/gui/Waypoint;Lxaero/map/gui/IRightClickableElement;)Ljava/util/ArrayList;",
            at = @At("RETURN"), remap = false, require = 1)
    private void frmc$addTeamShareWaypoint(Waypoint element, IRightClickableElement target,
                                           CallbackInfoReturnable<ArrayList<RightClickOption>> cir) {
        ArrayList<RightClickOption> options = cir.getReturnValue();
        int shareIndex = -1;
        for (int i = 0; i < options.size(); i++) {
            if (SHARE_WAYPOINT.equals(((RightClickOptionAccessor) options.get(i)).frmc$getNameKey())) {
                shareIndex = i;
                break;
            }
        }
        TeamShareRightClickOption.insertAfter(options, shareIndex, "frmc.teammap.share.waypoint_to_team", target,
                screen -> SupportMods.xaeroMinimap.shareWaypoint(element, (GuiMap) screen,
                        SupportMods.xaeroMinimap.getWaypointWorld()));
    }
}
