package com.y271727uy.FRMC.mixin.guideme;

import com.y271727uy.FRMC.integration.guideme.scene.SceneExtrasHost;
import com.y271727uy.FRMC.integration.guideme.scene.SceneExtrasState;
import guideme.document.block.LytVBox;
import guideme.scene.GuidebookScene;
import guideme.scene.LytGuidebookScene;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 给场景控件挂上分层/材料清单状态，并在工具栏末尾追加对应按钮（仅在 &lt;GameScene&gt; 写了属性时）。
 */
@Pseudo
@Mixin(value = LytGuidebookScene.class, remap = false)
public abstract class LytGuidebookSceneMixin implements SceneExtrasHost {
    @Shadow
    private GuidebookScene scene;
    @Shadow
    @Final
    private LytVBox toolbar;

    @Unique
    private final SceneExtrasState frmc$extras = new SceneExtrasState();

    @Shadow
    private void updateToolbar() {
    }

    @Override
    public SceneExtrasState frmc$extras() {
        return frmc$extras;
    }

    @Override
    public void frmc$refreshToolbar() {
        updateToolbar();
    }

    @Inject(method = "setScene", at = @At("HEAD"))
    private void frmc$bindScene(GuidebookScene newScene, CallbackInfo ci) {
        frmc$extras.bind(newScene);
    }

    @Inject(method = "updateToolbar", at = @At("TAIL"))
    private void frmc$appendControls(CallbackInfo ci) {
        if (scene == null) {
            return;
        }
        if (frmc$extras.showSlider()) {
            toolbar.append(frmc$extras.slider());
        }
        if (frmc$extras.showMaterialsToggle()) {
            toolbar.append(frmc$extras.toggle());
        }
    }
}
