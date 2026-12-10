package com.y271727uy.FRMC.mixin.xaero.minimap.ftbteams;

import com.y271727uy.FRMC.integration.ftbteams.FtbTeamsRadarTeams;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.minimap.radar.color.RadarColorHelper;

/** The radar's "team colour" option uses the FTB party colour when there is no scoreboard colour. */
@Mixin(value = RadarColorHelper.class, remap = false)
public abstract class RadarColorHelperMixin {
    @Inject(method = "getTeamColor", at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void frmc$ftbPartyColor(Entity entity, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() == -1 && entity.getTeam() == null) {
            int color = FtbTeamsRadarTeams.partyColor(entity);
            if (color != -1) {
                cir.setReturnValue(color);
            }
        }
    }
}
