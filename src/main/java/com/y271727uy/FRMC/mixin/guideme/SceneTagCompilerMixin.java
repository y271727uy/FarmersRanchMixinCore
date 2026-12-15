package com.y271727uy.FRMC.mixin.guideme;

import com.llamalad7.mixinextras.sugar.Local;
import com.y271727uy.FRMC.integration.guideme.scene.SceneExtras;
import guideme.compiler.PageCompiler;
import guideme.document.block.LytBlockContainer;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import guideme.scene.LytGuidebookScene;
import guideme.scene.SceneTagCompiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * &lt;GameScene&gt; 编译完、放进页面之前，读取 FRMC 的 layers / materials 属性。
 */
@Pseudo
@Mixin(value = SceneTagCompiler.class, remap = false)
public abstract class SceneTagCompilerMixin {
    @Inject(method = "compile", at = @At(value = "INVOKE",
            target = "Lguideme/document/block/LytBlockContainer;append(Lguideme/document/block/LytBlock;)V"))
    private void frmc$configureExtras(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el,
                                      CallbackInfo ci, @Local LytGuidebookScene scene) {
        SceneExtras.configure(compiler, parent, el, scene);
    }
}
