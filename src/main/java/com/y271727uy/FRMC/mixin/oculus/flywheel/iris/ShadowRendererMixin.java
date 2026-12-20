package com.y271727uy.FRMC.mixin.oculus.flywheel.iris;

import com.mojang.blaze3d.vertex.PoseStack;
import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import com.y271727uy.FRMC.integration.oculus.flywheel.flywheel.RenderLayerEventStateManager;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.impl.event.RenderContextImpl;
import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShadowRenderer.class, remap = false)
public abstract class ShadowRendererMixin {
    @Final
    @Shadow
    private boolean shouldRenderBlockEntities;

    @Final
    @Shadow
    private float sunPathRotation;

    @Final
    @Shadow
    private float intervalSize;

    @Final
    @Shadow
    private RenderBuffers buffers;

    @Shadow
    public static PoseStack createShadowModelView(float sunPathRotation, float intervalSize) {
        throw new AssertionError();
    }

    @Inject(
        method = "renderShadows(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/Camera;)V",
        at = @At("HEAD")
    )
    private void frmc$beginFlywheelShadow(LevelRendererAccessor levelRendererAccessor, Camera camera, CallbackInfo ci) {
        if (IrisFlwCompat.isEnabled() && this.shouldRenderBlockEntities) {
            RenderLayerEventStateManager.setRenderingShadow(true);
        }
    }

    @Inject(
        method = "renderShadows(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/Camera;)V",
        at = @At("RETURN")
    )
    private void frmc$endFlywheelShadow(LevelRendererAccessor levelRendererAccessor, Camera camera, CallbackInfo ci) {
        RenderLayerEventStateManager.setRenderingShadow(false);
    }

    @Inject(
        method = "renderShadows(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;Lnet/minecraft/client/Camera;)V",
        at = @At(
            value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
            args = "ldc=draw entities",
            remap = true
        )
    )
    private void frmc$renderFlywheelInShadowPass(LevelRendererAccessor levelRenderer, Camera playerCamera, CallbackInfo ci) {
        if (!IrisFlwCompat.isEnabled() || !this.shouldRenderBlockEntities) {
            return;
        }
        PoseStack poseStack = createShadowModelView(this.sunPathRotation, this.intervalSize);
        RenderContextImpl renderContext = RenderContextImpl.create(
            (LevelRenderer) levelRenderer,
            levelRenderer.getLevel(),
            this.buffers,
            poseStack,
            ShadowRenderer.PROJECTION,
            playerCamera,
            CapturedRenderingState.INSTANCE.getTickDelta()
        );
        VisualizationManager manager = VisualizationManager.get(levelRenderer.getLevel());
        if (manager != null) {
            manager.renderDispatcher().afterEntities(renderContext);
        }
    }
}
