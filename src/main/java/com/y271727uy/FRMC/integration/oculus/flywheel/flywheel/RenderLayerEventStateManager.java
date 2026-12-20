package com.y271727uy.FRMC.integration.oculus.flywheel.flywheel;

public final class RenderLayerEventStateManager {
    private static boolean renderingShadow = false;

    private RenderLayerEventStateManager() {
    }

    public static boolean isRenderingShadow() {
        return renderingShadow;
    }

    public static void setRenderingShadow(boolean renderingShadow) {
        RenderLayerEventStateManager.renderingShadow = renderingShadow;
    }
}
