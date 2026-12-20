package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import net.irisshaders.iris.shadows.frustum.BoxCuller;
import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AdvancedShadowCullingFrustum.class, remap = false)
public interface AdvancedShadowCullingFrustumAccessor {
    @Accessor("planes")
    Vector4f[] frmc$getPlanes();

    @Accessor("planeCount")
    int frmc$getPlaneCount();

    @Accessor("boxCuller")
    BoxCuller frmc$getBoxCuller();
}
