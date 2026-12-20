package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.y271727uy.FRMC.integration.oculus.flywheel.accessors.ProgramSourceAccessor;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ProgramSource.class, remap = false)
public class ProgramSourceMixin implements ProgramSourceAccessor {
    @Unique
    private ShaderProperties frmc$shaderProperties;
    @Unique
    private BlendModeOverride frmc$blendMode;

    @Override
    public ShaderProperties frmc$getShaderProperties() {
        return this.frmc$shaderProperties;
    }

    @Override
    public BlendModeOverride frmc$getBlendModeOverride() {
        return this.frmc$blendMode;
    }

    @Inject(
        method = "<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;Lnet/irisshaders/iris/shaderpack/properties/ShaderProperties;Lnet/irisshaders/iris/gl/blending/BlendModeOverride;)V",
        at = @At("TAIL")
    )
    private void frmc$captureProgramSourceMeta(
        String name,
        String vertexSource,
        String geometrySource,
        String tessControlSource,
        String tessEvalSource,
        String fragmentSource,
        ProgramSet parent,
        ShaderProperties properties,
        BlendModeOverride blendModeOverride,
        CallbackInfo ci
    ) {
        this.frmc$shaderProperties = properties;
        this.frmc$blendMode = blendModeOverride;
    }
}
