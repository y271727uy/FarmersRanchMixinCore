package com.y271727uy.FRMC.mixin.xaero.minimap.ftbteams;

import com.y271727uy.FRMC.integration.ftbteams.FtbTeamsRadarTeams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.minimap.radar.state.RadarStateUpdater;

/** Sneaking party members stay on the radar, like sneaking scoreboard teammates already do. */
@Mixin(value = RadarStateUpdater.class, remap = false)
public abstract class RadarStateUpdaterMixin {
    @Inject(method = "shouldHideForSneaking", at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void frmc$showSneakingPartyMembers(Entity entity, Player viewer, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && entity.getTeam() == null && viewer.getTeam() == null
                && FtbTeamsRadarTeams.inSameParty(entity, viewer)) {
            cir.setReturnValue(false);
        }
    }
}
