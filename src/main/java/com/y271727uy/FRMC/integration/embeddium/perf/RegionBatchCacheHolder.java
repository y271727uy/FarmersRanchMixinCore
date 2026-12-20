package com.y271727uy.FRMC.integration.embeddium.perf;

public interface RegionBatchCacheHolder {
    RegionBatchCache frmc$getOrCreateBatchCache();

    void frmc$clearBatchCache();
}
