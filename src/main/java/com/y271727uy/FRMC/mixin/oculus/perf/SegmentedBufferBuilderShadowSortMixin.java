package com.y271727uy.FRMC.mixin.oculus.perf;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowPassOptState;
import net.irisshaders.batchedentityrendering.impl.SegmentedBufferBuilder;
import net.irisshaders.iris.shadows.ShadowRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SegmentedBufferBuilder.class, remap = false)
public abstract class SegmentedBufferBuilderShadowSortMixin {
    @ModifyReturnValue(
        method = "shouldSortOnUpload(Lnet/minecraft/client/renderer/RenderType;)Z",
        at = @At("RETURN"),
        require = 0
    )
    private static boolean frmc$skipShadowQuadSorting(boolean original) {
        if (!original) {
            return false;
        }
        return !(ShadowRenderer.ACTIVE && ShadowPassOptState.isSkipShadowQuadSort());
    }
}
