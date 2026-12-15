package com.y271727uy.FRMC.mixin.guideme;

import com.y271727uy.FRMC.integration.guideme.scene.MaterialsOverlay;
import com.y271727uy.FRMC.integration.guideme.scene.SceneExtrasHost;
import guideme.document.block.LytBlock;
import guideme.render.RenderContext;
import guideme.scene.LytGuidebookScene;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在场景视口的裁剪区域内、GuideME 自己的覆盖标注之后画材料清单。
 */
@Pseudo
@Mixin(targets = "guideme.scene.LytGuidebookScene$Viewport", remap = false)
public abstract class LytGuidebookSceneViewportMixin {
    @Shadow
    @Final
    LytGuidebookScene this$0;

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lguideme/render/RenderContext;popScissor()V"))
    private void frmc$renderMaterials(RenderContext context, CallbackInfo ci) {
        MaterialsOverlay.render(context, ((LytBlock) (Object) this).getBounds(), ((SceneExtrasHost) this$0).frmc$extras());
    }
}
