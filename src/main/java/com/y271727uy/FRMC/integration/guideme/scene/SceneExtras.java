package com.y271727uy.FRMC.integration.guideme.scene;

import guideme.compiler.PageCompiler;
import guideme.compiler.tags.MdxAttrs;
import guideme.document.LytErrorSink;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import guideme.scene.LytGuidebookScene;

/**
 * 读取 &lt;GameScene&gt; 上 FRMC 追加的属性：layers 打开分层滑条，materials 打开材料清单。
 * 两者默认关闭，没写这两个属性的场景与 GuideME 原版完全一致。
 */
public final class SceneExtras {
    private SceneExtras() {
    }

    public static void configure(PageCompiler compiler, LytErrorSink errors, MdxJsxElementFields el,
                                 LytGuidebookScene scene) {
        boolean layers = MdxAttrs.getBoolean(compiler, errors, el, "layers", false);
        boolean materials = MdxAttrs.getBoolean(compiler, errors, el, "materials", false);
        if (!layers && !materials) {
            return;
        }
        SceneExtrasHost host = (SceneExtrasHost) scene;
        host.frmc$extras().configure(layers, materials);
        host.frmc$refreshToolbar();
    }
}
