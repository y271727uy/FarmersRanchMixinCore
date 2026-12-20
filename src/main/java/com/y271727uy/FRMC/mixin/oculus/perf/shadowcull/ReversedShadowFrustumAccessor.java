package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import net.irisshaders.iris.shadows.frustum.BoxCuller;
import net.irisshaders.iris.shadows.frustum.advanced.ReversedAdvancedShadowCullingFrustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ReversedAdvancedShadowCullingFrustum.class, remap = false)
public interface ReversedShadowFrustumAccessor {
    @Accessor("distanceCuller")
    BoxCuller frmc$getDistanceCuller();
}
