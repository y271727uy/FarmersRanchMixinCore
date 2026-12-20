package com.y271727uy.FRMC.integration.oculus.perf;

import net.irisshaders.batchedentityrendering.impl.WrappableRenderType;
import net.minecraft.client.renderer.RenderType;

public final class ShadowGlintHelper {
    private ShadowGlintHelper() {
    }

    public static boolean isGlintRenderType(RenderType renderType) {
        if (renderType == null) {
            return false;
        }
        RenderType base = renderType;
        for (int i = 0; i < 8 && base instanceof WrappableRenderType wrappable; i++) {
            RenderType next = wrappable.unwrap();
            if (next == null || next == base) {
                break;
            }
            base = next;
        }
        return base == RenderType.glint()
            || base == RenderType.glintDirect()
            || base == RenderType.glintTranslucent()
            || base == RenderType.armorGlint()
            || base == RenderType.armorEntityGlint()
            || base == RenderType.entityGlint()
            || base == RenderType.entityGlintDirect();
    }
}
