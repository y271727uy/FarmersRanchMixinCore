package com.y271727uy.FRMC.mixin.touhoulittlemaid;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidNavigationManager;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfiler;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A failed ground/water switch has just run a full A* on the other navigation, and tick() retries it every tick
 * while the maid stays in the same spot (for example standing in a one-deep irrigation channel). After a failure,
 * the same switch towards the same path end is not retried for {@link #COOLDOWN_TICKS}. A different mode, a
 * different path end, or a navigation with no path goes straight through, and a success clears the cooldown.
 */
@Mixin(value = MaidNavigationManager.class, remap = false)
public abstract class MaidNavigationSwitchCooldownMixin {
    @Unique
    private static final int COOLDOWN_TICKS = 10;
    /** {@code -Dfrmc.maid.switchCooldown=false} restores TLM's every-tick retry (A/B runs, emergency off). */
    @Unique
    private static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("frmc.maid.switchCooldown"));

    @Shadow
    @Final
    private EntityMaid maid;

    @Unique
    private MaidNavigationManager.Mode frmc$failedMode;
    @Unique
    private long frmc$failedTarget;
    @Unique
    private int frmc$failedTick;

    @WrapOperation(method = "tick", require = 0,
            at = @At(value = "INVOKE", target = "Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/MaidNavigationManager;switchToNavigation(Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/MaidNavigationManager$Mode;Lnet/minecraft/world/entity/ai/navigation/PathNavigation;)Z"))
    private boolean frmc$throttleFailedSwitch(MaidNavigationManager manager, MaidNavigationManager.Mode mode,
                                              PathNavigation navigation, Operation<Boolean> original) {
        if (!ENABLED) {
            return original.call(manager, mode, navigation);
        }
        Path path = maid.getNavigation().getPath();
        Node end = path == null || path.isDone() ? null : path.getEndNode();
        if (end == null) {
            // No path to carry over: switchToNavigation takes its cheap branch without an A*.
            return original.call(manager, mode, navigation);
        }
        long target = end.asBlockPos().asLong();
        if (mode == frmc$failedMode && target == frmc$failedTarget
                && maid.tickCount - frmc$failedTick < COOLDOWN_TICKS) {
            if (MaidProfiler.tracking()) {
                MaidProfiler.countSwitchSkip();
            }
            return false;
        }
        boolean switched = original.call(manager, mode, navigation);
        if (switched) {
            frmc$failedMode = null;
        } else {
            frmc$failedMode = mode;
            frmc$failedTarget = target;
            frmc$failedTick = maid.tickCount;
        }
        return switched;
    }
}
