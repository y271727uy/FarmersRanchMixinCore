package com.y271727uy.FRMC.mixin.oculus.perf;

import com.y271727uy.FRMC.integration.embeddium.EmbeddiumPortConfig;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowPassOptState;
import com.y271727uy.FRMC.integration.oculus.perf.ShadowQuadSortGuard;
import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shadows.ShadowCompositeRenderer;
import net.irisshaders.iris.shadows.ShadowRenderTargets;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.custom.CustomUniforms;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShadowRenderer.class, remap = false)
public abstract class ShadowRendererLosslessPerfMixin {
    @Shadow
    private boolean packHasVoxelization;

    @Unique
    private boolean frmc$shadowBlendDisabled;

    @Unique
    private boolean frmc$usesImages;

    @Inject(
        method = "<init>(Lnet/irisshaders/iris/shaderpack/programs/ProgramSource;Lnet/irisshaders/iris/shaderpack/properties/PackDirectives;Lnet/irisshaders/iris/shadows/ShadowRenderTargets;Lnet/irisshaders/iris/shadows/ShadowCompositeRenderer;Lnet/irisshaders/iris/uniforms/custom/CustomUniforms;Z)V",
        at = @At("RETURN"),
        require = 0
    )
    private void frmc$captureShadowBlendState(
        ProgramSource shadow,
        PackDirectives directives,
        ShadowRenderTargets shadowRenderTargets,
        ShadowCompositeRenderer compositeRenderer,
        CustomUniforms customUniforms,
        boolean separateHardwareSamplers,
        CallbackInfo ci
    ) {
        this.frmc$shadowBlendDisabled = ShadowQuadSortGuard.isShadowBlendDisabled(shadow);
    }

    @Inject(method = "setUsesImages(Z)V", at = @At("HEAD"), require = 0)
    private void frmc$trackShadowUsesImages(boolean usesImages, CallbackInfo ci) {
        this.frmc$usesImages = usesImages;
    }

    @Inject(
        method = "renderShadows(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/Camera;)V",
        at = @At("HEAD"),
        require = 0
    )
    private void frmc$beginLosslessShadowOpt(LevelRendererAccessor levelRenderer, Camera playerCamera, CallbackInfo ci) {
        boolean enabled = EmbeddiumPortConfig.oculusShadowLosslessPerf();
        ShadowPassOptState.setSkipShadowGlint(enabled && !this.packHasVoxelization);
        ShadowPassOptState.setSkipShadowQuadSort(
            ShadowQuadSortGuard.canSkipShadowQuadSort(
                enabled,
                true,
                this.packHasVoxelization,
                this.frmc$usesImages,
                this.frmc$shadowBlendDisabled
            )
        );
    }

    @Inject(
        method = "renderShadows(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/Camera;)V",
        at = @At("RETURN"),
        require = 0
    )
    private void frmc$endLosslessShadowOpt(LevelRendererAccessor levelRenderer, Camera playerCamera, CallbackInfo ci) {
        ShadowPassOptState.setSkipShadowGlint(false);
        ShadowPassOptState.setSkipShadowQuadSort(false);
    }
}
