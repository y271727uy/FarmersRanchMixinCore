package com.y271727uy.FRMC.mixin.touhoulittlemaid.diagnostics;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidNodeEvaluator;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfiler;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Counts per-block path type evaluations (the cache-miss side of A* and BFS), so the report shows how much
 * terrain classification each path costs. Count only, no timing. Read-only.
 */
@Mixin(value = MaidNodeEvaluator.class, remap = false)
public abstract class MaidNodeEvaluatorProfilingMixin {
    @Inject(method = "getBlockPathType(Lnet/minecraft/world/level/BlockGetter;III)Lnet/minecraft/world/level/pathfinder/BlockPathTypes;",
            at = @At("HEAD"), require = 0, remap = true)
    private void frmc$countEvaluation(BlockGetter level, int x, int y, int z, CallbackInfoReturnable<BlockPathTypes> cir) {
        if (MaidProfiler.tracking()) {
            MaidProfiler.countEvaluation();
        }
    }
}
