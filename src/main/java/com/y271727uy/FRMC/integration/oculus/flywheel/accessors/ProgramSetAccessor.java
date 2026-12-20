package com.y271727uy.FRMC.integration.oculus.flywheel.accessors;

import java.util.Optional;
import java.util.function.Function;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;

public interface ProgramSetAccessor {
    ProgramSource frmc$callReadProgramSource(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String program,
        ProgramSet programSet,
        ShaderProperties properties,
        boolean readTesselation
    );

    ProgramSource frmc$callReadProgramSource(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String program,
        ProgramSet programSet,
        ShaderProperties properties,
        BlendModeOverride defaultBlendModeOverride,
        boolean readTesselation
    );

    Optional<ProgramSource> frmc$getGbuffersFlw();

    Optional<ProgramSource> frmc$getShadowFlw();
}
