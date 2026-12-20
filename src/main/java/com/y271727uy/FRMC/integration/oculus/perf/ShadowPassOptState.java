package com.y271727uy.FRMC.integration.oculus.perf;

public final class ShadowPassOptState {
    private static boolean skipShadowGlint;
    private static boolean skipShadowQuadSort;

    private ShadowPassOptState() {
    }

    public static boolean isSkipShadowGlint() {
        return skipShadowGlint;
    }

    public static void setSkipShadowGlint(boolean skip) {
        skipShadowGlint = skip;
    }

    public static boolean isSkipShadowQuadSort() {
        return skipShadowQuadSort;
    }

    public static void setSkipShadowQuadSort(boolean skip) {
        skipShadowQuadSort = skip;
    }
}
