package com.y271727uy.FRMC.integration.oculus.flywheel.backend;

import com.y271727uy.FRMC.mixin.oculus.flywheel.flw.FlwCompilationAccessor;
import dev.engine_room.flywheel.backend.compile.core.Compilation;
import dev.engine_room.flywheel.backend.compile.core.ShaderResult;
import dev.engine_room.flywheel.backend.gl.shader.ShaderType;

public class IrisCompilation extends Compilation {
    private final FlwCompilationAccessor compilationAccessor = (FlwCompilationAccessor) this;

    @Override
    public ShaderResult compile(ShaderType shaderType, String name) {
        String source = this.compilationAccessor.frmc$getFullSource().toString();
        String shaderName = name + "." + shaderType.extension;
        FlwCompilationAccessor.frmc$invokeDumpSource(source, shaderName);
        return ShaderResult.success(new IntermediateGlShader(source, shaderType, name), "");
    }
}
