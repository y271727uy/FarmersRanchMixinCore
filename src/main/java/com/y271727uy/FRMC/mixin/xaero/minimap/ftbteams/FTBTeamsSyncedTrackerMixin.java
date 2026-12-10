package com.y271727uy.FRMC.mixin.xaero.minimap.ftbteams;

import com.y271727uy.FRMC.capability.teammap.TeamMapService;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.common.server.mods.ftbteams.FTBTeamsSyncedPlayerTrackerSystem;

/** Applies each player's team map choice on top of Xaero's FTB team/ally check. */
@Mixin(value = FTBTeamsSyncedPlayerTrackerSystem.class, remap = false)
public abstract class FTBTeamsSyncedTrackerMixin {
    @Inject(method = "getTrackingLevel", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void frmc$applyTeamMapPrefs(Player tracker, Player tracked, CallbackInfoReturnable<Integer> cir) {
        if (!TeamMapService.canTrack(tracker, tracked)) {
            cir.setReturnValue(0);
        }
    }
}
