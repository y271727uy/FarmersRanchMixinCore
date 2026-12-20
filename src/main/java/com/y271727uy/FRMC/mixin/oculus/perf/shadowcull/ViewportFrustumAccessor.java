package com.y271727uy.FRMC.mixin.oculus.perf.shadowcull;

import me.jellysquid.mods.sodium.client.render.viewport.Viewport;
import me.jellysquid.mods.sodium.client.render.viewport.frustum.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Viewport.class, remap = false)
public interface ViewportFrustumAccessor {
    @Accessor("frustum")
    Frustum frmc$getFrustum();
}
