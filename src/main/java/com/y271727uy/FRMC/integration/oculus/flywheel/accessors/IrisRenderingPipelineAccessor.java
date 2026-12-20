package com.y271727uy.FRMC.integration.oculus.flywheel.accessors;

import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.minecraft.client.renderer.ShaderInstance;

public interface IrisRenderingPipelineAccessor {
    ProgramSet frmc$getProgramSet();

    ShaderInstance frmc$callCreateShader(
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

    ShaderInstance frmc$callCreateShadowShader(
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
