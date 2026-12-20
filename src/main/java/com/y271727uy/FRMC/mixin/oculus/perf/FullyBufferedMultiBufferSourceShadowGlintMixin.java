package com.y271727uy.FRMC.mixin.oculus.perf;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.y271727uy.FRMC.integration.oculus.perf.NoOpVertexConsumer;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowGlintHelper;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowPassOptState;
import net.irisshaders.batchedentityrendering.impl.FullyBufferedMultiBufferSource;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FullyBufferedMultiBufferSource.class)
public abstract class FullyBufferedMultiBufferSourceShadowGlintMixin {
    @Inject(
        method = "getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void frmc$skipShadowGlintBuffer(RenderType renderType, CallbackInfoReturnable<VertexConsumer> cir) {
        if (ShadowRenderer.ACTIVE
            && ShadowPassOptState.isSkipShadowGlint()
            && ShadowGlintHelper.isGlintRenderType(renderType)) {
            cir.setReturnValue(NoOpVertexConsumer.get());
        }
    }
}
