package com.y271727uy.FRMC.integration.betterfoliage;

import java.util.function.BooleanSupplier;

/** One guard per grass model. Publish the completed array to all chunk builders. */
public final class GrassModelReadiness {
    private volatile boolean ready;
    private boolean initializing;
    private volatile RuntimeException failure;
    private boolean reported;

    public boolean isReady() {
        return ready;
    }

    public synchronized void initialize(Object[] variants, Runnable bake, BooleanSupplier hasTexture) {
        if (ready || initializing || failure != null) return;
        initializing = true;
        try {
            if (!complete(variants) || !hasTexture.getAsBoolean()) bake.run();
            if (!complete(variants) || !hasTexture.getAsBoolean()) {
                throw new IllegalStateException("Incomplete grass model after init()");
            }
            ready = true;
        } catch (RuntimeException ex) {
            failure = ex;
        } finally {
            initializing = false;
        }
    }

    private static boolean complete(Object[] variants) {
        if (variants.length != 16) return false;
        for (Object variant : variants) if (variant == null) return false;
        return true;
    }

    public boolean usable(Object[] variants, int meta) {
        return ready && meta >= 0 && meta < variants.length && variants[meta] != null;
    }

    public synchronized boolean firstFailure() {
        if (reported) return false;
        reported = true;
        return true;
    }

    public RuntimeException failure() {
        return failure;
    }
}
