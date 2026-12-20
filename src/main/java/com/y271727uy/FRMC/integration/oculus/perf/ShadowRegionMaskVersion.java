package com.y271727uy.FRMC.integration.oculus.perf;

public final class ShadowRegionMaskVersion {
    private static volatile long version = 1L;

    private ShadowRegionMaskVersion() {
    }

    public static long get() {
        return version;
    }

    public static void bump() {
        version++;
    }
}
