package com.y271727uy.FRMC.mixin.oculus.flywheel.flw;

import com.y271727uy.FRMC.integration.oculus.flywheel.backend.IrisPipelineCompiler;
import dev.engine_room.flywheel.backend.compile.PipelineCompiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PipelineCompiler.class, remap = false)
public class PipelineCompilerMixin {
    @Inject(method = "deleteAll", at = @At("TAIL"))
    private static void frmc$deleteAllIrisPipelines(CallbackInfo ci) {
        IrisPipelineCompiler.deleteAll();
    }
}
