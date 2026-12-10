package com.y271727uy.FRMC.mixin.xaero.worldmap.ftbteams;

import com.y271727uy.FRMC.integration.xaero.TeamShareRightClickOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.gui.GuiMap;
import xaero.map.gui.dropdown.rightclick.RightClickOption;
import xaero.map.mods.SupportMods;

import java.util.ArrayList;

/** Adds "share this location to team" right below Xaero's "share location" on the map's right-click menu. */
@Mixin(value = GuiMap.class, remap = false)
public abstract class GuiMapTeamShareMixin {
    private static final String SHARE_LOCATION = "gui.xaero_right_click_map_share_location";

    @Shadow
    private int rightClickX;
    @Shadow
    private int rightClickY;
    @Shadow
    private int rightClickZ;

    @Inject(method = "getRightClickOptions", at = @At("RETURN"), remap = false, require = 1)
    private void frmc$addTeamShareLocation(CallbackInfoReturnable<ArrayList<RightClickOption>> cir) {
        ArrayList<RightClickOption> options = cir.getReturnValue();
        GuiMap self = (GuiMap) (Object) this;
        // Captured now: the right-click coordinates change if the player right-clicks elsewhere.
        int x = rightClickX;
        int y = rightClickY == 32767 ? 32767 : rightClickY + 1;
        int z = rightClickZ;
        TeamShareRightClickOption.insertAfter(options, indexOf(options, SHARE_LOCATION),
                "frmc.teammap.share.location_to_team", self,
                screen -> SupportMods.xaeroMinimap.shareLocation(self, x, y, z));
    }

    private static int indexOf(ArrayList<RightClickOption> options, String nameKey) {
        for (int i = 0; i < options.size(); i++) {
            if (nameKey.equals(((RightClickOptionAccessor) options.get(i)).frmc$getNameKey())) {
                return i;
            }
        }
        return -1;
    }
}
