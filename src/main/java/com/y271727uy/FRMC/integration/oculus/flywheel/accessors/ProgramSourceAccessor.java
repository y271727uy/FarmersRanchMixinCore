package com.y271727uy.FRMC.integration.oculus.flywheel.accessors;

import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;

public interface ProgramSourceAccessor {
    ShaderProperties frmc$getShaderProperties();

    BlendModeOverride frmc$getBlendModeOverride();
}
