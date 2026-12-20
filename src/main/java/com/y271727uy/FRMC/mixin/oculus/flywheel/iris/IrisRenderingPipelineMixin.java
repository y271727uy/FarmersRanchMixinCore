package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.y271727uy.FRMC.integration.oculus.flywheel.accessors.IrisRenderingPipelineAccessor;
import java.io.IOException;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisRenderingPipelineMixin implements IrisRenderingPipelineAccessor {
    @Unique
    private ProgramSet frmc$programSet;

    @Override
    public ProgramSet frmc$getProgramSet() {
        return this.frmc$programSet;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void frmc$captureProgramSet(ProgramSet set, CallbackInfo ci) {
        this.frmc$programSet = set;
    }

    @Invoker("createShader")
    @Override
    public abstract ShaderInstance frmc$callCreateShader(
        String name,
        ProgramSource source,
        ProgramId programId,
        AlphaTest fallbackAlpha,
        VertexFormat vertexFormat,
        FogMode fogMode,
        boolean isIntensity,
        boolean isFullbright,
        boolean isGlint,
        boolean isText
    ) throws IOException;

    @Invoker("createShadowShader")
    @Override
    public abstract ShaderInstance frmc$callCreateShadowShader(
        String name,
        ProgramSource source,
        ProgramId programId,
        AlphaTest fallbackAlpha,
        VertexFormat vertexFormat,
        boolean isIntensity,
        boolean isFullbright,
        boolean isText
    ) throws IOException;
}
