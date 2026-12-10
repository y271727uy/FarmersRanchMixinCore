package com.y271727uy.FRMC.mixin.xaero.worldmap.ftbteams;

import com.y271727uy.FRMC.capability.teammap.TeamMapService;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.server.mods.ftbteams.FTBTeamsSyncedPlayerTrackerSystem;

/** World map's copy of the FTB team tracker; same rule as the minimap one. */
@Mixin(value = FTBTeamsSyncedPlayerTrackerSystem.class, remap = false)
public abstract class FTBTeamsSyncedTrackerMixin {
    @Inject(method = "getTrackingLevel", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void frmc$applyTeamMapPrefs(Player tracker, Player tracked, CallbackInfoReturnable<Integer> cir) {
        if (!TeamMapService.canTrack(tracker, tracked)) {
            cir.setReturnValue(0);
        }
    }
}
