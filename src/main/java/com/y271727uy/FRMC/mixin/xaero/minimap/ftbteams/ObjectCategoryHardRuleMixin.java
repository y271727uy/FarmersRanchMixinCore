package com.y271727uy.FRMC.mixin.xaero.minimap.ftbteams;

import com.y271727uy.FRMC.integration.ftbteams.FtbTeamsRadarTeams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.hud.category.rule.ObjectCategoryHardRule;
import xaero.hud.minimap.radar.category.rule.EntityRadarCategoryHardRules;

/**
 * Makes the radar's "same-team" and "in-a-team" rules understand FTB parties. Vanilla scoreboard
 * teams still decide whenever either side has one; FTB only fills in when both have none
 * (where vanilla would call every teamless player a teammate). "other-teams" and "teamless"
 * are defined through these two, so they follow along.
 */
@Mixin(value = ObjectCategoryHardRule.class, remap = false)
public abstract class ObjectCategoryHardRuleMixin {
    @Inject(method = "isFollowedBy", at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void frmc$ftbParties(Object object, Object context, CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (self == EntityRadarCategoryHardRules.IS_SAME_TEAM) {
            if (object instanceof Player entity && context instanceof Player viewer && entity != viewer
                    && entity.getTeam() == null && viewer.getTeam() == null
                    && FtbTeamsRadarTeams.hasData(entity)) {
                cir.setReturnValue(FtbTeamsRadarTeams.inSameParty(entity, viewer));
            }
        } else if (self == EntityRadarCategoryHardRules.IS_IN_TEAM) {
            if (!cir.getReturnValueZ() && object instanceof Entity entity
                    && FtbTeamsRadarTeams.partyId(entity) != null) {
                cir.setReturnValue(true);
            }
        }
    }
}
