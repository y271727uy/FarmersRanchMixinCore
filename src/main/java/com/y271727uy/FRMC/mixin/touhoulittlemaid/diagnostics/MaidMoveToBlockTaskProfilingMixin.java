package com.y271727uy.FRMC.mixin.touhoulittlemaid.diagnostics;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.task.MaidMoveToBlockTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfiler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times each work search (BFS flood plus candidate checks) per task subclass. Read-only. */
@Mixin(value = MaidMoveToBlockTask.class, remap = false)
public abstract class MaidMoveToBlockTaskProfilingMixin {
    @Shadow
    private BlockPos currentWorkPos;

    @Inject(method = "searchForDestination", at = @At("HEAD"), require = 0)
    private void frmc$enterSearch(ServerLevel level, EntityMaid maid, CallbackInfo ci) {
        if (MaidProfiler.tracking()) {
            MaidProfiler.enterSearch(this, maid);
        }
    }

    @Inject(method = "searchForDestination", at = @At("RETURN"), require = 0)
    private void frmc$exitSearch(ServerLevel level, EntityMaid maid, CallbackInfo ci) {
        if (MaidProfiler.tracking()) {
            MaidProfiler.exitSearch(currentWorkPos != null);
        }
    }
}
