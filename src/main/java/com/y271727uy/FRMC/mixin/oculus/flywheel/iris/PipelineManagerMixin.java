package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.y271727uy.FRMC.integration.oculus.flywheel.backend.IrisPipelineCompiler;
import net.irisshaders.iris.pipeline.PipelineManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PipelineManager.class, remap = false)
public class PipelineManagerMixin {
    @Inject(method = "destroyPipeline", at = @At("TAIL"))
    private void frmc$destroyIrisFlwPipelines(CallbackInfo ci) {
        IrisPipelineCompiler.deleteAll();
    }
}
