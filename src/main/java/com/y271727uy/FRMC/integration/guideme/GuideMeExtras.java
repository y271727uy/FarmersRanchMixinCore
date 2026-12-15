package com.y271727uy.FRMC.integration.guideme;

import com.y271727uy.FRMC.integration.guideme.graph.FunctionGraphTagCompiler;
import com.y271727uy.FRMC.integration.guideme.latex.LatexTagCompiler;
import guideme.compiler.TagCompiler;
import guideme.extensions.ExtensionCollection;
import guideme.extensions.ExtensionPoint;

import java.util.Set;

/**
 * FRMC 给 GuideME 追加的标签。只由 {@code DefaultExtensionsMixin} 调用，
 * 因此只在 GuideME 加载并组装指南时才会加载这些类。
 */
public final class GuideMeExtras {
    private GuideMeExtras() {
    }

    public static void register(ExtensionCollection.Builder builder, Set<ExtensionPoint<?>> disabledExtensionPoints) {
        if (disabledExtensionPoints.contains(TagCompiler.EXTENSION_POINT)) {
            return;
        }
        builder.add(TagCompiler.EXTENSION_POINT, new LatexTagCompiler());
        builder.add(TagCompiler.EXTENSION_POINT, new FunctionGraphTagCompiler());
    }
}
