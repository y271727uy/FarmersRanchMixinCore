package com.y271727uy.FRMC.mixin.touhoulittlemaid.diagnostics;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidPathFindingBFS;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfiler;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Counts expanded nodes and step time of each reachability flood, and whether it ran out of nodes (a full flood
 * of the search area). Only floods built on the server thread during a session are tracked. Read-only.
 */
@Mixin(value = MaidPathFindingBFS.class, remap = false)
public abstract class MaidPathFindingBFSProfilingMixin {
    @Unique
    private static long frmc$stepStart;
    @Unique
    private static boolean frmc$wasFinished;

    @Shadow
    private boolean isFinished;

    @Unique
    private String frmc$owner;
    @Unique
    private int frmc$expansions;
    @Unique
    private long frmc$stepNanos;
    @Unique
    private boolean frmc$fullFlood;

    @Inject(method = "<init>(Lnet/minecraft/world/level/pathfinder/NodeEvaluator;Lnet/minecraft/server/level/ServerLevel;Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;Lnet/minecraft/core/BlockPos;FI)V",
            at = @At("TAIL"), require = 0)
    private void frmc$track(CallbackInfo ci) {
        frmc$owner = MaidProfiler.bfsOwner();
    }

    @Inject(method = "searchStep", at = @At("HEAD"), require = 0)
    private void frmc$beforeStep(CallbackInfoReturnable<BlockPos> cir) {
        if (frmc$owner != null) {
            frmc$wasFinished = isFinished;
            frmc$stepStart = System.nanoTime();
        }
    }

    @Inject(method = "searchStep", at = @At("RETURN"), require = 0)
    private void frmc$afterStep(CallbackInfoReturnable<BlockPos> cir) {
        if (frmc$owner == null) {
            return;
        }
        frmc$stepNanos += System.nanoTime() - frmc$stepStart;
        if (cir.getReturnValue() != null) {
            frmc$expansions++;
        } else if (!frmc$wasFinished) {
            frmc$fullFlood = true;
        }
    }

    @Inject(method = "finish", at = @At("HEAD"), require = 0)
    private void frmc$report(CallbackInfo ci) {
        String owner = frmc$owner;
        if (owner != null) {
            frmc$owner = null;
            MaidProfiler.recordBfs(owner, frmc$expansions, frmc$stepNanos, frmc$fullFlood);
        }
    }
}
