package com.y271727uy.FRMC.mixin.touhoulittlemaid.diagnostics;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidNavigationManager;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfiler;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Counts ground/water navigation switches and failures. A failed switch has just run a full A* on the other
 * navigation and is retried on the next tick, so long failure streaks are the cost to look for. Read-only.
 */
@Mixin(value = MaidNavigationManager.class, remap = false)
public abstract class MaidNavigationManagerProfilingMixin {
    @Shadow
    @Final
    private EntityMaid maid;

    @Inject(method = "switchToNavigation", at = @At("RETURN"), require = 0)
    private void frmc$recordSwitch(MaidNavigationManager.Mode mode, PathNavigation navigation,
                                   CallbackInfoReturnable<Boolean> cir) {
        if (MaidProfiler.tracking()) {
            MaidProfiler.recordSwitch(maid, mode.name(), cir.getReturnValueZ());
        }
    }
}
