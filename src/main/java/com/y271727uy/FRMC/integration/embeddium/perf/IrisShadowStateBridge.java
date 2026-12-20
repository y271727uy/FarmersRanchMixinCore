package com.y271727uy.FRMC.integration.embeddium.perf;

import net.irisshaders.iris.shadows.ShadowRenderingState;

public final class IrisShadowStateBridge {
    private static final boolean OCULUS_PRESENT = probeOculus();

    private IrisShadowStateBridge() {
    }

    private static boolean probeOculus() {
        try {
            ClassLoader cl = IrisShadowStateBridge.class.getClassLoader();
            return cl != null && cl.getResource("net/irisshaders/iris/Iris.class") != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isOculusPresent() {
        return OCULUS_PRESENT;
    }

    public static boolean isShadowPassActive() {
        return OCULUS_PRESENT && IrisHolder.isShadowActive();
    }

    private static final class IrisHolder {
        private static boolean isShadowActive() {
            return ShadowRenderingState.areShadowsCurrentlyBeingRendered();
        }
    }
}
