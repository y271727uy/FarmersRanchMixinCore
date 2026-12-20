package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import net.irisshaders.iris.shadows.frustum.BoxCuller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BoxCuller.class, remap = false)
public interface BoxCullerAccessor {
    @Accessor("maxDistance")
    double frmc$getMaxDistance();
}
