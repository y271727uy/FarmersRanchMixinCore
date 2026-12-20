package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import com.y271727uy.FRMC.integration.oculus.flywheel.accessors.ProgramSetAccessor;
import java.util.Optional;
import java.util.function.Function;
import net.irisshaders.iris.features.FeatureFlags;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ProgramSet.class, remap = false)
public abstract class ProgramSetMixin implements ProgramSetAccessor {
    @Unique
    private ProgramSource frmc$gbuffersFlw;
    @Unique
    private ProgramSource frmc$shadowFlw;

    @Invoker("readProgramSource")
    @Override
    public abstract ProgramSource frmc$callReadProgramSource(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String program,
        ProgramSet programSet,
        ShaderProperties properties,
        boolean readTesselation
    );

    @Invoker("readProgramSource")
    @Override
    public abstract ProgramSource frmc$callReadProgramSource(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        String program,
        ProgramSet programSet,
        ShaderProperties properties,
        BlendModeOverride defaultBlendModeOverride,
        boolean readTesselation
    );

    @Inject(method = "<init>", at = @At("RETURN"))
    private void frmc$initFlywheelPrograms(
        AbsolutePackPath directory,
        Function<AbsolutePackPath, String> sourceProvider,
        ShaderProperties shaderProperties,
        ShaderPack pack,
        CallbackInfo ci
    ) {
        if (!IrisFlwCompat.isEnabled()) {
            return;
        }
        FeatureFlags tessellationFlag = FeatureFlags.getValue("TESSELLATION_SHADERS");
        if (tessellationFlag == FeatureFlags.UNKNOWN) {
            tessellationFlag = FeatureFlags.getValue("TESSELATION_SHADERS");
        }
        boolean readTessellation = pack.hasFeature(tessellationFlag);
        ProgramSet self = (ProgramSet) (Object) this;
        this.frmc$gbuffersFlw = this.frmc$callReadProgramSource(directory, sourceProvider, "gbuffers_flw", self, shaderProperties, readTessellation);
        this.frmc$shadowFlw = this.frmc$callReadProgramSource(directory, sourceProvider, "shadow_flw", self, shaderProperties, BlendModeOverride.OFF, readTessellation);
    }

    @Override
    public Optional<ProgramSource> frmc$getGbuffersFlw() {
        return this.frmc$gbuffersFlw == null ? Optional.empty() : this.frmc$gbuffersFlw.requireValid();
    }

    @Override
    public Optional<ProgramSource> frmc$getShadowFlw() {
        return this.frmc$shadowFlw == null ? Optional.empty() : this.frmc$shadowFlw.requireValid();
    }
}
